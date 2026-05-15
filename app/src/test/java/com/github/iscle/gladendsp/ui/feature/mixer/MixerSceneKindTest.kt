package com.github.iscle.gladendsp.ui.feature.mixer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The scene enum drives copy AND the conditional UI (trigger toggle, sensitivity
 * slider, volume-adaption switch). If a future edit removes a description or
 * forgets to mark Main as the no-toggle case, the UI silently degrades — these
 * tests pin the contract.
 */
class MixerSceneKindTest {

    @Test fun `entries are indexed 0 through 3 in order`() {
        val ordered = MixerSceneKind.entries.sortedBy { it.index }
        assertEquals(4, ordered.size)
        ordered.forEachIndexed { expectedIndex, scene ->
            assertEquals(expectedIndex, scene.index)
        }
    }

    @Test fun `Main has no sensitivity copy`() {
        assertNull("Main must not expose a sensitivity hint", MixerSceneKind.Main.sensitivityHint)
    }

    @Test fun `trigger scenes expose a sensitivity hint`() {
        val triggers = listOf(MixerSceneKind.Aux5, MixerSceneKind.Aux6, MixerSceneKind.Optical)
        for (scene in triggers) {
            assertNotNull("${scene.name} missing sensitivity hint", scene.sensitivityHint)
            assertFalse("${scene.name} sensitivity hint is blank", scene.sensitivityHint!!.isBlank())
        }
    }

    @Test fun `every scene carries chip, title, and description copy`() {
        for (scene in MixerSceneKind.entries) {
            assertFalse("${scene.name} chipLabel blank", scene.chipLabel.isBlank())
            assertFalse("${scene.name} sceneTitle blank", scene.sceneTitle.isBlank())
            assertFalse("${scene.name} sceneDescription blank", scene.sceneDescription.isBlank())
        }
    }

    @Test fun `chip labels are unique`() {
        val labels = MixerSceneKind.entries.map { it.chipLabel }
        assertEquals(labels.size, labels.toSet().size)
    }

    @Test fun `scene copy names the physical source`() {
        // Future-proof against accidental copy/paste between scenes.
        assertTrue(MixerSceneKind.Aux5.sceneTitle.contains("Input 5"))
        assertTrue(MixerSceneKind.Aux6.sceneTitle.contains("Input 6"))
        assertTrue(MixerSceneKind.Optical.sceneTitle.contains("SP-DIF", ignoreCase = true))
    }
}
