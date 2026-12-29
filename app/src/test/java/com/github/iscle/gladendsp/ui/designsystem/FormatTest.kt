package com.github.iscle.gladendsp.ui.designsystem

import com.github.iscle.gladendsp.domain.model.TimeDelaySettings
import com.github.iscle.gladendsp.domain.repository.DelayUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.util.Locale

class FormatTest {

    private val systemLocale = Locale.getDefault()

    @Before fun setUp() = Locale.setDefault(Locale.US)
    @After fun tearDown() = Locale.setDefault(systemLocale)

    @Test fun `decibels carry a sign, except zero`() {
        assertEquals("+6.0", Format.decibels(6.0))
        assertEquals("−12.5", Format.decibels(-12.5))
        assertEquals("0.0", Format.decibels(-0.01))
    }

    @Test fun `frequencies switch to kilohertz`() {
        assertEquals("63 Hz", Format.frequency(63))
        assertEquals("2 kHz", Format.frequency(2_000))
        assertEquals("2.5 kHz", Format.frequency(2_500))
        assertEquals("3.15 kHz", Format.frequency(3_150))
        assertEquals("12.5k", Format.shortFrequency(12_500))
        assertEquals("1.25k", Format.shortFrequency(1_250))
    }

    @Test fun `delays read the same in every unit`() {
        assertEquals("0.00 ms", Format.delay(TimeDelaySettings.MIN_UNITS, DelayUnit.Milliseconds))
        assertEquals("1.00 ms", Format.delay(49, DelayUnit.Milliseconds))
        assertEquals("34.3 cm", Format.delay(49, DelayUnit.Centimeters))
        assertEquals("13.5 in", Format.delay(49, DelayUnit.Inches))
        for (unit in DelayUnit.entries) for (units in TimeDelaySettings.UNIT_RANGE) {
            assertEquals(units, Format.delayUnits(Format.delayValue(units, unit), unit))
        }
    }

    @Test fun `numbers can be typed with either separator`() {
        assertEquals(1.5, Format.parse("1,5")!!, 0.0)
        assertEquals(-3.0, Format.parse("−3")!!, 0.0)
        assertNull(Format.parse("1.2.3"))
        assertNull(Format.parse("NaN"))
    }

    @Test fun `stepping a frequency always reaches a different, round value`() {
        for (hz in listOf(20, 199, 200, 995, 1_000, 9_950, 10_000)) {
            assert(hz.stepFrequency(1) > hz)
            assert(hz.stepFrequency(-1) < hz)
        }
        assertEquals(2_500, 2_512.0.roundToFrequency())
    }
}
