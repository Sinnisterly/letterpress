package com.alkeyboard

import com.alkeyboard.data.BackgroundCrop
import com.alkeyboard.data.BackgroundLimits
import com.alkeyboard.data.BackgroundStore
import com.alkeyboard.data.animationAllowed
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class M4MediaTest {
    @get:Rule val temp = TemporaryFolder()
    @Test fun cropCoordinatesAreNormalizedAndBounded() {
        val crop = BackgroundCrop.fromFrame(1000, 500, 1f, -250f, -100f, 500f, 300f)
        assertEquals(.25f, crop.left, .0001f)
        assertEquals(.2f, crop.top, .0001f)
        assertEquals(.5f, crop.width, .0001f)
        assertEquals(.6f, crop.height, .0001f)
        assertFalse(BackgroundCrop(-1f, 0f, 1f, 1f).valid)
    }
    @Test fun highResolutionPhonePhotosCanBeSampledWithoutAdmittingHugeDimensions() {
        assertTrue(BackgroundLimits.acceptsStill(12000, 9000, 20_000_000))
        assertFalse(BackgroundLimits.acceptsStill(50000, 50000, 20_000_000))
        assertFalse(BackgroundLimits.acceptsStill(12000, 9000, 30_000_000))
    }
    @Test fun hugeOrInvalidAnimationsAreRejected() {
        assertTrue(BackgroundLimits.acceptsAnimation(640, 360, 2_000_000))
        assertFalse(BackgroundLimits.acceptsAnimation(9000, 360, 2_000_000))
        assertFalse(BackgroundLimits.acceptsAnimation(640, 360, Long.MAX_VALUE))
        assertFalse(BackgroundLimits.acceptsAnimation(0, 10, 100))
    }
    @Test fun animationPolicyHonorsVisibilityAndBatterySaver() {
        assertTrue(animationAllowed(enabled = true, visible = true, powerSave = false, expensiveEffects = false))
        assertFalse(animationAllowed(true, false, false, false))
        assertFalse(animationAllowed(true, true, true, false))
        assertFalse(animationAllowed(true, true, false, true))
    }
    @Test fun replacingBackgroundAlsoRemovesItsSourceAndMetadata() = runBlocking {
        val old = File(temp.root, "bg_old.jpg").apply { writeText("poster") }
        val source = File(temp.root, "bg_old.source").apply { writeText("source") }
        val meta = File(temp.root, "bg_old.json").apply { writeText("meta") }
        val next = File(temp.root, "bg_next.jpg").apply { writeText("next") }
        BackgroundStore(temp.root).commitReplacement(next.name) { old.name }
        assertFalse(old.exists()); assertFalse(source.exists()); assertFalse(meta.exists()); assertTrue(next.exists())
    }
}
