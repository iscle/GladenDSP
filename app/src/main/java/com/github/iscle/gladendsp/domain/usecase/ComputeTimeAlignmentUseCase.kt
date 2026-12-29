package com.github.iscle.gladendsp.domain.usecase

import com.github.iscle.gladendsp.domain.model.TimeDelaySettings
import javax.inject.Inject

/**
 * Turns measured speaker distances into the delays that make every speaker
 * arrive together at the listening position.
 *
 * The farthest speaker is not delayed; each closer one waits for the difference
 * in travel time. Channels without a measurement keep the delay they have.
 */
class ComputeTimeAlignmentUseCase @Inject constructor() {

    /** @param distancesCm distance by channel, null where not measured. */
    operator fun invoke(current: TimeDelaySettings, distancesCm: List<Double?>): TimeDelaySettings {
        val farthest = distancesCm.filterNotNull().maxOrNull() ?: return current
        return distancesCm.foldIndexed(current) { channel, delays, cm ->
            if (cm == null) delays
            else delays.withChannel(
                channel,
                TimeDelaySettings.unitsFromMs((farthest - cm) / TimeDelaySettings.CM_PER_MS),
            )
        }
    }
}
