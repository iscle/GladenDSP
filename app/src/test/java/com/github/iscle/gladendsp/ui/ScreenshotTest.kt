package com.github.iscle.gladendsp.ui

import androidx.annotation.StringRes
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import com.github.iscle.gladendsp.MainActivity
import com.github.iscle.gladendsp.R
import com.github.iscle.gladendsp.domain.connection.ConnectionState
import com.github.iscle.gladendsp.domain.model.DspModel
import com.github.iscle.gladendsp.domain.model.EqBand
import com.github.iscle.gladendsp.domain.model.LevelSettings
import com.github.iscle.gladendsp.domain.model.MixerSource
import com.github.iscle.gladendsp.domain.repository.ConnectionRepository
import com.github.iscle.gladendsp.domain.repository.SettingsRepository
import com.github.iscle.gladendsp.domain.repository.ThemeMode
import com.github.iscle.gladendsp.domain.repository.TuningRepository
import com.github.iscle.gladendsp.domain.usecase.CrossoverTemplate
import com.github.iscle.gladendsp.testing.saveScreenshot
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Draws every screen with a realistic setup, in both themes, layouts and
 * languages, to
 * `app/build/outputs/screenshots`.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = HiltTestApplication::class, qualifiers = "w411dp-h891dp-420dpi")
class ScreenshotTest {

    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()

    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var connection: ConnectionRepository
    @Inject lateinit var tuning: TuningRepository

    @Before fun setUp() = hilt.inject()

    @Test fun `phone, dark`() = drawAll("phone-dark", ThemeMode.Dark)

    @Test fun `phone, light`() = drawAll("phone-light", ThemeMode.Light)

    @Test @Config(qualifiers = "w1280dp-h800dp-land-240dpi")
    fun `tablet, dark`() = drawAll("tablet-dark", ThemeMode.Dark)

    @Test @Config(qualifiers = "w360dp-h640dp-320dpi", fontScale = 1.3f)
    fun `small phone with large text`() = drawAll("small-large-text", ThemeMode.Dark)

    @Test @Config(qualifiers = "es-w411dp-h891dp-420dpi")
    fun `phone, Spanish`() = drawAll("phone-spanish", ThemeMode.Light)

    @Test @Config(qualifiers = "es-w360dp-h640dp-320dpi", fontScale = 1.3f)
    fun `small phone with large Spanish text`() = drawAll("small-large-spanish", ThemeMode.Dark)

    private fun drawAll(name: String, theme: ThemeMode) {
        runBlocking { settings.setTheme(theme) }
        waitFor(R.string.onboarding_start)
        draw(name, "onboarding")
        click(R.string.onboarding_start)
        waitFor(R.string.devices_usb)
        draw(name, "devices")

        runBlocking { connection.enterOfflineMode(DspModel.Mode6to8) }
        compose.waitUntil(TIMEOUT) { connection.state.value is ConnectionState.OfflineEditing && tuning.session.value != null }
        tuning.edit { preset ->
            CrossoverTemplate.ThreeWaySub.applyTo(preset)
                .copy(levels = LevelSettings(intArrayOf(8, 9, 4, 4, 0, 1, 12, 12)))
                .editEq(0, 0..1) { bands -> bands.mapIndexed { i, band -> band.shaped(i) } }
                .run {
                    copy(
                        timeDelay = timeDelay.withChannel(0, 86).withChannel(1, 41).withChannel(3, 24),
                        phase = phase.withChannel(6, true),
                        mixer = mixer.withInput(MixerSource.AuxA) { it.withCell(0, 2, 100).withCell(1, 2, 70).copy(enabled = true) },
                    )
                }
        }
        waitFor(R.string.overview_outputs)
        draw(name, "overview")
        click(R.string.tab_channels)
        draw(name, "channels")
        click(R.string.tab_sound)
        draw(name, "crossover")
        click(R.string.sound_equalizer)
        draw(name, "equalizer")
        click(R.string.tab_inputs)
        draw(name, "inputs-main")
        click("AUX 5")
        draw(name, "inputs-aux")
        click(R.string.tab_presets)
        draw(name, "presets")
        compose.onNode(hasContentDescription(compose.activity.getString(R.string.settings_title))).performClick()
        waitFor(R.string.settings_appearance)
        draw(name, "settings")
    }

    private fun EqBand.shaped(index: Int) = copy(gainDb = listOf(0f, 0f, 0f, 2.5f, 4f, 1.5f, 0f, -2f, -4.5f, -1f).getOrElse(index % 13) { 0f })

    private fun waitFor(@StringRes text: Int) = waitFor(compose.activity.getString(text))

    private fun click(@StringRes text: Int) = click(compose.activity.getString(text))

    private fun waitFor(text: String) =
        compose.waitUntil(TIMEOUT) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

    private fun click(text: String) {
        waitFor(text)
        compose.onAllNodes(hasText(text)).get(0).performClick()
        // Curves are calculated in the background.
        Thread.sleep(150)
        compose.waitForIdle()
    }

    private fun draw(name: String, screen: String) = compose.saveScreenshot("$name/$screen")

    private companion object {
        const val TIMEOUT = 60_000L
    }
}
