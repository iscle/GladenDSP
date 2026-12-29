package com.github.iscle.gladendsp.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.github.iscle.gladendsp.MainActivity
import com.github.iscle.gladendsp.data.transport.SerialTransport
import com.github.iscle.gladendsp.di.Bluetooth
import com.github.iscle.gladendsp.di.HardwareModule
import com.github.iscle.gladendsp.di.Usb
import com.github.iscle.gladendsp.domain.model.BiQuadFilter.FilterType
import com.github.iscle.gladendsp.domain.model.CrossoverSlope
import com.github.iscle.gladendsp.domain.model.Problem
import com.github.iscle.gladendsp.domain.model.crossoverEdge
import com.github.iscle.gladendsp.domain.repository.Adapter
import com.github.iscle.gladendsp.domain.repository.AdapterRepository
import com.github.iscle.gladendsp.domain.repository.TuningRepository
import com.github.iscle.gladendsp.testing.FakeAdapterRepository
import com.github.iscle.gladendsp.testing.FakeDspDevice
import com.github.iscle.gladendsp.testing.saveScreenshot
import com.github.iscle.gladendsp.ui.designsystem.FrequencyScale
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import dagger.hilt.android.testing.UninstallModules
import javax.inject.Inject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The whole app, from the screen down to the bytes a processor receives. */
@HiltAndroidTest
@UninstallModules(HardwareModule::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = HiltTestApplication::class, qualifiers = "w411dp-h891dp-420dpi")
class AppTest {

    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()

    private val dsp = FakeDspDevice()

    @BindValue @Usb @JvmField val usb: SerialTransport = dsp
    @BindValue @Bluetooth @JvmField val bluetooth: SerialTransport = FakeDspDevice()
    @BindValue @JvmField val adapters: AdapterRepository = FakeAdapterRepository().apply {
        adapters.value = listOf(Adapter("usb:1:2:3", "USB serial cable", Adapter.Kind.Usb))
    }

    @Inject lateinit var tuning: TuningRepository

    @Before fun leaveOnboarding() {
        waitFor("Get started").performClick()
        waitFor("USB serial cable")
    }

    @Test fun `tuning a processor over USB`() {
        connectAndLoad()

        open("Channels")
        waitForDescription("Level of output 1").performSemanticsAction(SemanticsActions.SetProgress) { it(0.5f) }
        // Half way down the fader is −20 dB, 40 steps of 0.5 dB.
        waitForDevice { slots[0].levels[0].toInt() == 40 }

        waitFor("Invert").performScrollTo().performClick()
        waitForDevice { slots[0].phase.toInt() == 1 }

        waitFor("Preset 3").performClick()
        waitForDevice { activeSlot == 2 }
        compose.waitUntil(TIMEOUT) {
            compose.onAllNodes(hasContentDescription("Level of output 1") and hasStateDescription("0.0 dB"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        waitFor("Everything is on the processor")
        assertEquals(40, dsp.slots[0].levels[0].toInt())
    }

    @Test fun `pulling the cable leads back to the devices`() {
        connectAndLoad()
        dsp.dropLink(Problem.UsbUnplugged)
        waitFor("Connection lost. The USB adapter was unplugged.")
        waitFor("Your processors").assertIsDisplayed()
    }

    @Test fun `a protected processor asks for its PIN`() {
        dsp.setPin("1234")
        waitFor("USB serial cable").performClick()
        val pin = waitForDescription("PIN")
        compose.saveScreenshot("dialogs/pin")
        pin.performSemanticsAction(SemanticsActions.SetText) { it(AnnotatedString("9999")) }
        waitFor("That PIN is not right.")
        pin.performSemanticsAction(SemanticsActions.SetText) { it(AnnotatedString("1234")) }
        waitFor("Load from processor")
    }

    @Test fun `an offline setup needs no processor`() {
        waitFor("Work without a device").performClick()
        waitFor("6to8 V8").performScrollTo().performClick()
        waitFor("Offline · saved on this phone")
        assertTrue(dsp.requests.isEmpty())
    }

    @Test fun `building a setup by hand`() {
        hilt.inject()
        waitFor("Work without a device").performClick()
        waitFor("6to8").performScrollTo().performClick()
        val preset = { tuning.session.value!!.preset }

        open("Sound")
        waitFor("Start from a speaker setup").performScrollTo().performClick()
        waitFor("2-way front + subwoofer").performClick()
        waitFor("Apply").performClick()
        waitFor("2.5 kHz")

        waitForDescription("Crossover response").performTouchInput {
            val highPass = Offset(28.dp.toPx() + FrequencyScale.position(2_500.0) * (width - 36.dp.toPx()), 57.dp.toPx())
            swipe(highPass, highPass - Offset(80.dp.toPx(), 0f))
        }
        compose.waitForIdle()
        val dragged = preset().filters(0, 0).crossoverEdge(FilterType.HighPass)!!
        assertTrue("dragged to ${dragged.frequencyHz} Hz", dragged.frequencyHz in 500..1_200)
        assertEquals(CrossoverSlope.LinkwitzRiley24, dragged.slope)

        waitFor("Add filter").performScrollTo().performClick()
        waitFor("Notch").performClick()
        waitFor("Bandwidth")
        compose.saveScreenshot("dialogs/filter")
        compose.onNodeWithText("Remove").performClick()
        compose.waitUntil(TIMEOUT) { compose.onAllNodesWithText("Bandwidth").fetchSemanticsNodes().isEmpty() }
        assertEquals(2, preset().filters(0, 1).count { it.enabled })

        open("Channels")
        waitFor("Align by speaker distance").performScrollTo().performClick()
        typeInto("Output 1", "100")
        typeInto("Output 2", "134.3")
        compose.saveScreenshot("dialogs/distance")
        waitFor("Set delays").performClick()
        compose.waitUntil(TIMEOUT) { Math.round(preset().timeDelay.ms(0) * 100) == 100L }

        open("Presets")
        waitForDescription("Options for preset 1").performClick()
        waitFor("Copy to preset 2").performClick()
        waitFor("Copy").performClick()
        waitFor("Preset 1 copied to 2")
        assertEquals(preset(), tuning.session.value!!.presets[1])
    }

    private fun typeInto(field: String, text: String) {
        compose.waitUntil(TIMEOUT) { compose.onAllNodes(hasText(field) and hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasText(field) and hasSetTextAction()).performTextInput(text)
    }

    private fun connectAndLoad() {
        waitFor("USB serial cable").performClick()
        waitFor("Load from processor")
        compose.saveScreenshot("dialogs/sync")
        compose.onNodeWithText("Load from processor").performClick()
        waitFor("Everything is on the processor")
    }

    private fun waitForDevice(condition: FakeDspDevice.() -> Boolean) = compose.waitUntil(TIMEOUT) {
        // Some requests are sent from the main thread, which only runs when asked to.
        compose.waitForIdle()
        dsp.condition()
    }

    private fun open(tab: String) = waitFor(tab).performClick()

    private fun waitFor(text: String): SemanticsNodeInteraction {
        compose.waitUntil(TIMEOUT) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNodeWithText(text)
    }

    private fun waitForDescription(text: String): SemanticsNodeInteraction {
        compose.waitUntil(TIMEOUT) { compose.onAllNodes(hasContentDescription(text)).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNode(hasContentDescription(text))
    }

    private companion object {
        const val TIMEOUT = 30_000L
    }
}
