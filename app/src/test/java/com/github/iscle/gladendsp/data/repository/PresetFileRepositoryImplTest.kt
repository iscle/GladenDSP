package com.github.iscle.gladendsp.data.repository

import android.app.Application
import com.github.iscle.gladendsp.data.presetio.PresetJsonCodec
import com.github.iscle.gladendsp.data.presetio.PresetXmlCodec
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.Problem
import com.github.iscle.gladendsp.domain.model.problem
import com.github.iscle.gladendsp.domain.repository.PresetFormat
import com.github.iscle.gladendsp.testing.desktopFile
import com.github.iscle.gladendsp.testing.desktopPreset
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class PresetFileRepositoryImplTest {

    @get:Rule val folder = TemporaryFolder()

    private val repository = PresetFileRepositoryImpl(
        RuntimeEnvironment.getApplication(), PresetXmlCodec(), PresetJsonCodec(), Dispatchers.Unconfined,
    )

    private fun file(name: String, text: String = ""): File = folder.newFile(name).apply { writeText(text) }

    @Test fun `both formats can be written and read`() = runTest {
        for (format in PresetFormat.entries) {
            // A longer file must not leave its tail behind.
            val uri = file("Front.${format.extension}", "x".repeat(500_000)).toURI().toString()
            repository.write(uri, format, desktopPreset, DspModel.ModeD26).getOrThrow()
            val read = repository.read(uri).getOrThrow()
            assertEquals(desktopPreset, read.preset)
            assertEquals("Front.${format.extension}", read.name)
            assertEquals(DspModel.ModeD26.takeIf { format == PresetFormat.App }, read.model)
        }
    }

    @Test fun `reads a desktop preset whatever its extension`() = runTest {
        val read = repository.read(file("renamed.txt", desktopFile("pc-preset.628")).toURI().toString()).getOrThrow()
        assertEquals(desktopPreset, read.preset)
        assertNull(read.model)
    }

    @Test fun `refuses files that cannot be presets`() = runTest {
        assertEquals(Problem.NotAPreset, problemOf(file("photo.jpg", "\u0000\u0001")))
        assertEquals(Problem.FileTooBig, problemOf(file("movie.628", "<".repeat(2_000_001))))
        assertEquals(Problem.FileNotOpened, problemOf(File(folder.root, "gone.628")))
    }

    private suspend fun problemOf(file: File) = repository.read(file.toURI().toString()).exceptionOrNull()?.problem
}
