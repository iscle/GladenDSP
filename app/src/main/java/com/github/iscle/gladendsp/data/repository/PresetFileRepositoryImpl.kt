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
import com.github.iscle.gladendsp.domain.repository.PresetFile
import com.github.iscle.gladendsp.domain.repository.PresetFileRepository
import com.github.iscle.gladendsp.domain.repository.PresetFormat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PresetFileRepositoryImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val xml: PresetXmlCodec,
    private val json: PresetJsonCodec,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : PresetFileRepository {

    override suspend fun read(uri: String): Result<PresetFile> = attempt {
        val document = uri.toUri()
        val text = context.contentResolver.openInputStream(document)
            ?.use { it.readAtMost(MAX_FILE_BYTES) }
            ?: throw IOException("The file could not be opened")
        val name = displayName(document)
        if (text.trimStart('\uFEFF', ' ', '\r', '\n').startsWith("{")) {
            json.decode(text).getOrThrow().let { PresetFile(name, it.preset, it.model) }
        } else {
            PresetFile(name, xml.decode(text).getOrThrow(), model = null)
        }
    }

    override suspend fun write(uri: String, format: PresetFormat, preset: Preset, model: DspModel) = attempt {
        val text = when (format) {
            PresetFormat.Windows -> xml.encode(preset)
            PresetFormat.App -> json.encode(preset, model)
        }
        // "wt" truncates; plain "w" would leave the tail of a longer file behind.
        context.contentResolver.openOutputStream(uri.toUri(), "wt")
            ?.use { it.write(text.toByteArray()) }
            ?: throw IOException("The file could not be written")
    }

    private suspend fun <T> attempt(block: () -> T): Result<T> = withContext(io) {
        try {
            Result.success(block())
        } catch (e: IOException) {
            Result.failure(e)
        } catch (e: IllegalArgumentException) {
            Result.failure(e)
        } catch (e: SecurityException) {
            Result.failure(e)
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
        require(size <= limit) { "This file is too big to be a preset" }
        return String(buffer, 0, size)
    }

    private companion object {
        /** A preset of the Windows app has about 150 kB. */
        const val MAX_FILE_BYTES = 2_000_000
    }
}
