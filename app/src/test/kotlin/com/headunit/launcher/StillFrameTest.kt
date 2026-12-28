package com.headunit.launcher

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** No new frame when nothing moved: the deadband, moving and standing. */
class StillFrameTest {
    @Test fun identicalSkips() {
        assertTrue(StillFrame.skip(-19.9, -44.2, 90.0, -19.9, -44.2, 90.0, still = false))
        assertTrue(StillFrame.skip(-19.9, -44.2, 90.0, -19.9, -44.2, 90.0, still = true))
    }

    @Test fun gpsWanderSkipsOnlyStanding() {
        // about 0.3 m of wander and half a degree of compass jitter
        assertTrue(StillFrame.skip(-19.9, -44.2, 90.0, -19.9 + 3e-6, -44.2, 90.5, still = true))
        assertFalse(StillFrame.skip(-19.9, -44.2, 90.0, -19.9 + 3e-6, -44.2, 90.5, still = false))
    }

    @Test fun realMovementNeverSkips() {
        // about 5 m, or a real turn of the wheel, standing or not
        assertFalse(StillFrame.skip(-19.9, -44.2, 90.0, -19.9 + 5e-5, -44.2, 90.0, still = true))
        assertFalse(StillFrame.skip(-19.9, -44.2, 90.0, -19.9, -44.2, 92.0, still = true))
        assertFalse(StillFrame.skip(-19.9, -44.2, 90.0, -19.9, -44.2, 90.5, still = false))
    }

    @Test fun cameraWanderSkipsOnlyStanding() {
        // the parked video: wander inside the wide band, pitch/zoom/pads settled
        assertTrue(StillFrame.cameraSkip(-19.9, -44.2, 90.0, -19.9 + 3e-6, -44.2, 90.5,
            55.0, 55.0, 16.5, 16.5, 0.5, 0.5, 0.0, 0.0, still = true))
        // moving keeps the old hair-thin camera thresholds: same wander draws
        assertFalse(StillFrame.cameraSkip(-19.9, -44.2, 90.0, -19.9 + 3e-6, -44.2, 90.5,
            55.0, 55.0, 16.5, 16.5, 0.5, 0.5, 0.0, 0.0, still = false))
        assertFalse(StillFrame.cameraSkip(-19.9, -44.2, 90.0, -19.9, -44.2, 90.1,
            55.0, 55.0, 16.5, 16.5, 0.5, 0.5, 0.0, 0.0, still = false))
    }

    @Test fun cameraEasingAndRealMovementNeverSkip() {
        // easing pitch/zoom/pads draws even standing still
        assertFalse(StillFrame.cameraSkip(-19.9, -44.2, 90.0, -19.9, -44.2, 90.0,
            55.0, 55.1, 16.5, 16.5, 0.5, 0.5, 0.0, 0.0, still = true))
        assertFalse(StillFrame.cameraSkip(-19.9, -44.2, 90.0, -19.9, -44.2, 90.0,
            55.0, 55.0, 16.5, 16.51, 0.5, 0.5, 0.0, 0.0, still = true))
        assertFalse(StillFrame.cameraSkip(-19.9, -44.2, 90.0, -19.9, -44.2, 90.0,
            55.0, 55.0, 16.5, 16.5, 0.5, 0.501, 0.0, 0.0, still = true))
        // circling past the band and real movement draw standing still
        assertFalse(StillFrame.cameraSkip(-19.9, -44.2, 90.0, -19.9, -44.2, 91.5,
            55.0, 55.0, 16.5, 16.5, 0.5, 0.5, 0.0, 0.0, still = true))
        assertFalse(StillFrame.cameraSkip(-19.9, -44.2, 90.0, -19.9 + 5e-5, -44.2, 90.0,
            55.0, 55.0, 16.5, 16.5, 0.5, 0.5, 0.0, 0.0, still = true))
    }

    @Test fun headingWraps() {
        assertTrue(StillFrame.skip(-19.9, -44.2, 359.8, -19.9, -44.2, 0.1, still = true))
        assertFalse(StillFrame.skip(-19.9, -44.2, 358.0, -19.9, -44.2, 1.0, still = true))
    }
}
