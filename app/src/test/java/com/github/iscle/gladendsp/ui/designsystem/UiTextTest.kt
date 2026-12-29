package com.github.iscle.gladendsp.ui.designsystem

import android.content.res.Resources
import com.github.iscle.gladendsp.R
import com.github.iscle.gladendsp.domain.model.Problem
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class UiTextTest {

    private val resources: Resources get() = RuntimeEnvironment.getApplication().resources

    private val message = UiText(R.string.workspace_switch_failed, listOf(2, Problem.Rejected(5).text))

    @Test fun `a message contains its reason`() =
        assertEquals("Could not switch to preset 2. The DSP rejected the change (error 5).", message.resolve(resources))

    @Test @Config(qualifiers = "es")
    fun `both are in the language of the phone`() =
        assertEquals("No se pudo cambiar al preset 2. El DSP rechazó el cambio (error 5).", message.resolve(resources))

    @Test @Config(qualifiers = "es")
    fun `figures use the decimal separator of the language`() = assertEquals("2,5 kHz", Format.frequency(2_500))

    @Test @Config(qualifiers = "de")
    fun `other languages get English`() = assertEquals("Settings", UiText(R.string.settings_title).resolve(resources))
}
