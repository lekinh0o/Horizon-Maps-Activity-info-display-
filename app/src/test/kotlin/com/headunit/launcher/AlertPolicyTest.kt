package com.headunit.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The alert rules behind the defaults: queue/pile, time/pass/distance, the X window and the safety rules. */
class AlertPolicyTest {
    private fun item(
        id: Long, kind: String = "incident", seq: Long = id, raisedAt: Long = 0L,
        visibleSince: Long? = null, ms: Long = 5000L,
        distNow: Double? = null, passDistNow: Double? = distNow,
        startDist: Double? = distNow, passStartDist: Double? = startDist,
        lastApproachAt: Long = raisedAt, readySince: Long? = null,
    ) = AlertPolicy.Item(id, kind, seq, raisedAt, visibleSince, ms, distNow, passDistNow,
        startDist, passStartDist, lastApproachAt, readySince)

    private val legacy = AlertPolicy.cfg("time", 0, 500, "queue")
    private val pile = AlertPolicy.cfg("time", 0, 500, "pile")
    private val pass = AlertPolicy.cfg("pass", 0, 500, "queue")
    private val dist = AlertPolicy.cfg("dist", 0, 500, "queue")

    @Test fun cfgTidiesThePreferences() {
        assertTrue(legacy.legacy)
        assertFalse(pile.legacy)
        assertFalse(AlertPolicy.cfg("time", 8, 500, "queue").legacy)
        assertEquals(AlertPolicy.Dismiss.TIME, AlertPolicy.cfg("rubbish", 0, 500, "queue").dismiss)
        assertEquals(0, AlertPolicy.cfg("time", -5, 500, "queue").timeSec)
        assertEquals(3, AlertPolicy.cfg("time", 1, 500, "queue").timeSec)
        assertEquals(60, AlertPolicy.cfg("time", 90, 500, "queue").timeSec)
        assertEquals(100, AlertPolicy.cfg("dist", 0, 10, "queue").distM)
        assertEquals(1500, AlertPolicy.cfg("dist", 0, 9000, "queue").distM)
        assertEquals(550, AlertPolicy.cfg("dist", 0, 530, "queue").distM)
        assertEquals(1, legacy.maxVisible)
        assertEquals(3, pile.maxVisible)
    }

    @Test fun legacyQueueIsArrivalOrderWithCameraTakeover() {
        val bend = item(1, kind = "bend", distNow = 300.0)
        val jam = item(2, kind = "jam", distNow = 100.0)
        // arrival order, not nearest first, while the defaults are untouched
        assertEquals(listOf(1L), AlertPolicy.selectVisible(listOf(bend, jam), legacy).visibleIds)
        assertEquals(1, AlertPolicy.selectVisible(listOf(bend, jam), legacy).hiddenReady)
        // a camera takes over from the one showing, which waits again
        val showing = item(1, kind = "bend", visibleSince = 0L, distNow = 300.0)
        val camera = item(2, kind = "camera", distNow = 400.0)
        val sel = AlertPolicy.selectVisible(listOf(showing, camera), legacy)
        assertEquals(listOf(2L), sel.visibleIds)
        assertEquals(1, sel.hiddenReady)
        // a showing one is not pushed off by a nearer one that is not a camera
        val near = item(3, kind = "jam", distNow = 50.0)
        assertEquals(listOf(1L), AlertPolicy.selectVisible(listOf(showing, near), legacy).visibleIds)
    }

    @Test fun legacyExpiryIsTheOldBehaviour() {
        // showing: its own time
        assertFalse(AlertPolicy.expired(item(1, visibleSince = 0L, ms = 5000L), legacy, 4999L))
        assertTrue(AlertPolicy.expired(item(1, visibleSince = 0L, ms = 5000L), legacy, 5000L))
        // waiting: stale after 12 s, a bend's never (it goes when you're through the bend)
        assertFalse(AlertPolicy.expired(item(1), legacy, 11_999L))
        assertTrue(AlertPolicy.expired(item(1), legacy, 12_000L))
        assertFalse(AlertPolicy.expired(item(1, kind = "bend"), legacy, 600_000L))
        // passed while waiting is still shown in the defaults, as it always was
        assertFalse(AlertPolicy.expired(item(1, distNow = -50.0, startDist = 300.0), legacy, 1000L))
    }

    @Test fun chosenTimeAppliesToEveryKindFromWhenItShows() {
        val cfg = AlertPolicy.cfg("time", 8, 500, "queue")
        assertEquals(8000L, AlertPolicy.showMs(item(1, ms = 40_000L), cfg))
        assertFalse(AlertPolicy.expired(item(1, visibleSince = 20_000L, ms = 40_000L), cfg, 27_999L))
        assertTrue(AlertPolicy.expired(item(1, visibleSince = 20_000L, ms = 40_000L), cfg, 28_000L))
        // outside the defaults, one passed while waiting is dropped unseen
        assertTrue(AlertPolicy.expired(item(1, distNow = -50.0, startDist = 300.0), cfg, 1000L))
        assertEquals(0.5f, AlertPolicy.progressFrac(item(1, visibleSince = 0L), cfg, 4000L), 0.001f)
    }

    @Test fun passModeStaysUntilThePointIsPassed() {
        val cam = item(1, kind = "camera", visibleSince = 0L, distNow = 120.0, startDist = 500.0, lastApproachAt = 9000L)
        assertFalse(AlertPolicy.expired(cam, pass, 10_000L))
        assertTrue(AlertPolicy.expired(cam.copy(distNow = -10.0, passDistNow = -10.0), pass, 10_000L))
        assertFalse(AlertPolicy.expired(cam.copy(distNow = -9.0, passDistNow = -9.0), pass, 10_000L))
        // the bar runs from the warning distance to the pass point
        assertEquals(0.24f, AlertPolicy.progressFrac(cam, pass, 10_000L), 0.001f)
        // a bend counts as passed at its end, not its start
        val bend = item(2, kind = "bend", visibleSince = 0L, distNow = -30.0, passDistNow = 40.0,
            startDist = 200.0, passStartDist = 270.0, lastApproachAt = 9000L)
        assertFalse(AlertPolicy.expired(bend, pass, 10_000L))
        assertTrue(AlertPolicy.expired(bend.copy(passDistNow = -11.0), pass, 10_000L))
    }

    @Test fun passModeWithoutTargetFallsBackToTime() {
        val rain = item(1, kind = "rain", visibleSince = 0L, ms = 6000L)
        assertFalse(AlertPolicy.expired(rain, pass, 5999L))
        assertTrue(AlertPolicy.expired(rain, pass, 6000L))
        // and a chosen time is that fallback
        val cfg = AlertPolicy.cfg("pass", 8, 500, "queue")
        assertFalse(AlertPolicy.expired(rain, cfg, 7999L))
        assertTrue(AlertPolicy.expired(rain, cfg, 8000L))
    }

    @Test fun distModeWindowPendingAndBornInside() {
        val far = item(1, distNow = 800.0, startDist = 800.0)
        assertFalse(AlertPolicy.ready(far, dist))
        // pending: no place taken, not counted in the badge
        val sel = AlertPolicy.selectVisible(listOf(far), dist)
        assertEquals(emptyList<Long>(), sel.visibleIds)
        assertEquals(0, sel.hiddenReady)
        // crossing X makes it ready; raised already inside X shows at once, bar already part-way
        assertTrue(AlertPolicy.ready(far.copy(distNow = 500.0, passDistNow = 500.0), dist))
        val born = item(2, kind = "camera", visibleSince = 0L, distNow = 320.0, startDist = 320.0)
        assertTrue(AlertPolicy.ready(born, dist))
        assertEquals(0.64f, AlertPolicy.progressFrac(born, dist, 0L), 0.001f)
        // the bar is always X to 0, even when the warning came from further out than X
        val fromFar = item(3, visibleSince = 0L, distNow = 250.0, startDist = 8000.0, lastApproachAt = 0L)
        assertEquals(0.5f, AlertPolicy.progressFrac(fromFar, dist, 0L), 0.001f)
        // gone once passed, and one with no target still falls back to time
        assertTrue(AlertPolicy.expired(fromFar.copy(distNow = -11.0, passDistNow = -11.0), dist, 1000L))
        assertTrue(AlertPolicy.expired(item(4, kind = "rain", visibleSince = 0L, ms = 6000L), dist, 6000L))
        assertTrue(AlertPolicy.ready(item(4, kind = "rain"), dist))
    }

    @Test fun safetyRulesStopTargetAlertsHanging() {
        // 30 s without getting nearer, showing
        val stuck = item(1, kind = "camera", visibleSince = 0L, distNow = 300.0, startDist = 500.0, lastApproachAt = 0L)
        assertFalse(AlertPolicy.expired(stuck, pass, 29_999L))
        assertTrue(AlertPolicy.expired(stuck, pass, 30_000L))
        // 180 s continuously showing, even while still approaching
        val slow = stuck.copy(lastApproachAt = 179_000L)
        assertFalse(AlertPolicy.expired(slow, pass, 179_999L))
        assertTrue(AlertPolicy.expired(slow, pass, 180_000L))
        // pending outside the window: approaching keeps it alive past 180 s, stopping does not
        val pending = item(2, distNow = 3000.0, startDist = 8000.0, lastApproachAt = 200_000L)
        assertFalse(AlertPolicy.expired(pending, dist, 210_000L))
        assertTrue(AlertPolicy.expired(pending.copy(lastApproachAt = 180_000L), dist, 210_000L))
        // ready and waiting behind others: the 180 s cap runs from when it became ready
        val waiting = item(3, distNow = 400.0, startDist = 800.0, lastApproachAt = 179_000L, readySince = 0L)
        assertTrue(AlertPolicy.expired(waiting, dist, 180_000L))
    }

    @Test fun cameraPassedSurvivesTheNinetyMetreStep() {
        // the reported freeze: last fix 90 m before the camera, next fix already past
        // it (the demo at 4x moves up to 108 m between fixes), so the nearest-camera
        // reading vanishes or jumps to the next camera 1.8 km away. Both count as
        // passed; the old 80 m bound counted neither and the banner hung at 90 m.
        assertTrue(AlertPolicy.cameraPassed(90.0, null))
        assertTrue(AlertPolicy.cameraPassed(90.0, 1800.0))
        assertTrue(AlertPolicy.cameraPassed(160.0, null))
        // still approaching the same camera, or never got close: not passed
        assertFalse(AlertPolicy.cameraPassed(90.0, 100.0))
        assertFalse(AlertPolicy.cameraPassed(161.0, null))
        assertFalse(AlertPolicy.cameraPassed(500.0, 1800.0))
        assertFalse(AlertPolicy.cameraPassed(null, null))
    }

    @Test fun signedAheadCrossesZeroAtTheCameraPlane() {
        // straight ahead, then 20 m past the plane: the pass margin fires from here
        assertEquals(90.0, AlertPolicy.signedAhead(90.0, 40.0, 40.0), 0.001)
        assertEquals(-20.0, AlertPolicy.signedAhead(20.0, 220.0, 40.0), 0.001)
        // beside the road: the plane is crossed at the camera, not at closest approach
        assertEquals(0.0, AlertPolicy.signedAhead(30.0, 130.0, 40.0), 0.001)
        // heading wrap does not flip the sign
        assertEquals(46.985, AlertPolicy.signedAhead(50.0, 10.0, 350.0), 0.001)
    }

    @Test fun pileShowsThreeNearestFirstAndCountsTheRest() {
        val items = listOf(
            item(1, distNow = 400.0), item(2, distNow = 100.0), item(3, kind = "rain"),
            item(4, distNow = 200.0), item(5, distNow = 300.0),
        )
        val sel = AlertPolicy.selectVisible(items, pile)
        assertEquals(listOf(2L, 4L, 5L), sel.visibleIds)
        assertEquals(2, sel.hiddenReady)
        // each showing one expires on its own time
        val showing = item(1, visibleSince = 0L, ms = 5000L)
        assertTrue(AlertPolicy.expired(showing, pile, 5000L))
        // a camera arriving at a full pile takes the lowest-priority place
        val full = listOf(
            item(1, distNow = 100.0, visibleSince = 0L), item(2, distNow = 200.0, visibleSince = 0L),
            item(3, kind = "rain", visibleSince = 0L), item(4, kind = "camera", distNow = 450.0),
        )
        assertEquals(listOf(4L, 1L, 2L), AlertPolicy.selectVisible(full, pile).visibleIds)
    }

    @Test fun queueOutsideDefaultsPutsNearestReadyFirst() {
        val cfg = AlertPolicy.cfg("pass", 0, 500, "queue")
        val items = listOf(item(1, distNow = 400.0), item(2, kind = "rain"), item(3, distNow = 100.0))
        val sel = AlertPolicy.selectVisible(items, cfg)
        assertEquals(listOf(3L), sel.visibleIds)
        assertEquals(2, sel.hiddenReady)
        // but the one already showing keeps its place against a nearer non-camera
        val showing = listOf(item(1, distNow = 400.0, visibleSince = 0L), item(3, distNow = 100.0))
        assertEquals(listOf(1L), AlertPolicy.selectVisible(showing, cfg).visibleIds)
        // the gap holds the waiting ones back, not a newly raised one
        assertEquals(emptyList<Long>(), AlertPolicy.selectVisible(items, cfg, holdIds = setOf(1L, 2L, 3L)).visibleIds)
        assertEquals(listOf(3L), AlertPolicy.selectVisible(items, cfg, holdIds = setOf(1L, 2L)).visibleIds)
    }
}
