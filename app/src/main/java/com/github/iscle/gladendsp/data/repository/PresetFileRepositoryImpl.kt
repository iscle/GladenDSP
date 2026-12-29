package com.github.iscle.gladendsp.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.net.toUri
import com.github.iscle.gladendsp.data.presetio.PresetJsonCodec
import com.github.iscle.gladendsp.data.presetio.PresetXmlCodec
import com.github.iscle.gladendsp.di.IoDispatcher
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.Preset
import com.github.iscle.gladendsp.domain.model.Problem
import com.github.iscle.gladendsp.domain.model.ProblemException
import com.github.iscle.gladendsp.domain.repository.PresetFile
import com.github.iscle.gladendsp.domain.repository.PresetFileRepository
import com.github.iscle.gladendsp.domain.repository.PresetFormat
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

@Singleton
class PresetFileRepositoryImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val xml: PresetXmlCodec,
    private val json: PresetJsonCodec,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : PresetFileRepository {

    override suspend fun read(uri: String): Result<PresetFile> = attempt(Problem.FileNotOpened) {
        val document = uri.toUri()
        val text = context.contentResolver.openInputStream(document)
            ?.use { it.readAtMost(MAX_FILE_BYTES) }
            ?: throw ProblemException(Problem.FileNotOpened)
        val name = displayName(document)
        if (text.trimStart('\uFEFF', ' ', '\r', '\n').startsWith("{")) {
            json.decode(text).getOrThrow().let { PresetFile(name, it.preset, it.model) }
        } else {
            PresetFile(name, xml.decode(text).getOrThrow(), model = null)
        }
    }

    override suspend fun write(uri: String, format: PresetFormat, preset: Preset, model: DspModel) = attempt(Problem.FileNotWritten) {
        val text = when (format) {
            PresetFormat.Windows -> xml.encode(preset)
            PresetFormat.App -> json.encode(preset, model)
        }
        // "wt" truncates; plain "w" would leave the tail of a longer file behind.
        context.contentResolver.openOutputStream(uri.toUri(), "wt")
            ?.use { it.write(text.toByteArray()) }
            ?: throw ProblemException(Problem.FileNotWritten)
    }

    /** @param otherwise what to report when the system refuses access or fails midway. */
    private suspend fun <T> attempt(otherwise: Problem, block: () -> T): Result<T> = withContext(io) {
        try {
            Result.success(block())
        } catch (e: ProblemException) {
            Result.failure(e)
        } catch (e: IOException) {
            Result.failure(ProblemException(otherwise, e))
        } catch (e: IllegalArgumentException) {
            Result.failure(ProblemException(otherwise, e))
        } catch (e: SecurityException) {
            Result.failure(ProblemException(otherwise, e))
        }
    }

    private fun displayName(uri: Uri): String =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
            ?: uri.lastPathSegment.orEmpty()

    private fun InputStream.readAtMost(limit: Int): String {
        val buffer = ByteArray(limit + 1)
        var size = 0
        while (size < buffer.size) {
            val n = read(buffer, size, buffer.size - size)
            if (n < 0) break
            size += n
        }
        if (size > limit) throw ProblemException(Problem.FileTooBig)
        return String(buffer, 0, size)
    }

    private companion object {
        /** A preset of the Windows app has about 150 kB. */
        const val MAX_FILE_BYTES = 2_000_000
    }
}
