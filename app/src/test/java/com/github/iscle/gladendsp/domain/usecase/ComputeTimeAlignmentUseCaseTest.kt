package com.github.iscle.gladendsp.domain.usecase

import com.github.iscle.gladendsp.domain.model.TimeDelaySettings
import org.junit.Assert.assertEquals
import org.junit.Test

class ComputeTimeAlignmentUseCaseTest {

    private val align = ComputeTimeAlignmentUseCase()

    @Test fun `closer speakers wait for the farthest one`() {
        val distances = listOf(100.0, 134.3, null, null, null, null, null, 65.7)
        val result = align(TimeDelaySettings(), distances)
        assertEquals(1.0, result.ms(0), 1e-9)
        assertEquals(0.0, result.ms(1), 1e-9)
        assertEquals(2.0, result.ms(7), 1e-9)
    }

    @Test fun `channels without a distance keep their delay`() {
        val current = TimeDelaySettings().withChannel(3, 100)
        assertEquals(current, align(current, List(8) { null }))
        assertEquals(100, align(current, List(8) { if (it < 2) 50.0 + it else null }).unitsPerChannel[3])
    }

    @Test fun `delays stop at the limit of the device`() {
        val result = align(TimeDelaySettings(), List(8) { it * 200.0 })
        assertEquals(TimeDelaySettings.UNIT_RANGE.last, result.unitsPerChannel[0])
    }
}
