package com.headunit.launcher

/**
 * How alert pop-ups share the screen and when each one goes away, as pure rules the engine
 * feeds with distances and the clock (stage 1 of the driver's-display alerts work: the engine
 * only, no new look and no new controls yet).
 *
 * The defaults (queue, by time, automatic time) are the behaviour the app has always had:
 * one pop-up at a time in arrival order, a camera takes over from the one showing (which
 * comes back after it), a waiting pop-up goes stale after 12 s (a bend's never does, it is
 * taken away once you're through the bend), and each kind stays for its own time. That exact
 * combination is [Cfg.legacy] and keeps those rules untouched. Picking anything else (a pile,
 * a chosen time, "until you pass it" or "from X metres") turns on the newer rules: the ready
 * pop-up nearest its target goes first (a camera still takes over), one that has been passed
 * while waiting is dropped unseen, and a target pop-up can stay until you pass it or only
 * appear inside a chosen distance.
 */
internal object AlertPolicy {
    enum class Dismiss { TIME, PASS, DIST }

    /**
     * The four preferences, already tidied: [timeSec] 0 = automatic (each kind's own time),
     * otherwise 3..60 s for every kind; [distM] the "show from" window, 100..1500 m in 50 m
     * steps; [pile] up to three at once instead of a queue of one.
     */
    data class Cfg(val dismiss: Dismiss, val timeSec: Int, val distM: Int, val pile: Boolean) {
        /** Queue + by time + automatic: exactly the behaviour before these preferences existed. */
        val legacy: Boolean get() = !pile && dismiss == Dismiss.TIME && timeSec == 0
        val maxVisible: Int get() = if (pile) 3 else 1
    }

    fun cfg(dismissRaw: String, timeSec: Int, distM: Int, stackRaw: String): Cfg = Cfg(
        dismiss = when (dismissRaw) { "pass" -> Dismiss.PASS; "dist" -> Dismiss.DIST; else -> Dismiss.TIME },
        timeSec = if (timeSec <= 0) 0 else timeSec.coerceIn(3, 60),
        distM = ((distM.coerceIn(100, 1500) + 25) / 50 * 50).coerceIn(100, 1500),
        pile = stackRaw == "pile",
    )

    /**
     * One pop-up as the rules see it. [distNow] is metres to the target (the bend's start, the
     * camera, the incident...), negative once past it, or null when it has no target or the
     * distance isn't known. [passDistNow] is metres to the point that counts as "passed"
     * (a bend's end; the same as [distNow] for everything else). [startDist] is [distNow] when
     * the warning was raised and [passStartDist] the same for the pass point: the bar's full
     * length in PASS mode. [visibleSince] is when the current showing started, null while it
     * waits. [lastApproachAt] is the last time it got meaningfully nearer its target.
     */
    data class Item(
        val id: Long,
        val kind: String,
        val seq: Long,
        val raisedAt: Long,
        val visibleSince: Long?,
        val ms: Long,
        val distNow: Double?,
        val passDistNow: Double?,
        val startDist: Double?,
        val passStartDist: Double?,
        val lastApproachAt: Long,
        val readySince: Long?,
    ) {
        /** It has a target ahead of it to count down to (one raised already past its point hasn't). */
        val hasTarget: Boolean get() = passStartDist != null && passStartDist > 0.0
        val bend: Boolean get() = kind.startsWith("bend")
    }

    /** How long a waiting pop-up stays true (a bend's until you're through it, taken away elsewhere). */
    const val WAITING_MS = 12_000L
    /** Metres past the point before a target pop-up counts as passed (the bend rule's margin). */
    const val PASS_MARGIN_M = 10.0
    /** A target pop-up that hasn't got nearer for this long (stopped, diverted, target lost) goes. */
    const val NO_APPROACH_MS = 30_000L
    /** And none stays up (or ready and waiting) longer than this, however slowly it approaches. */
    const val MAX_SHOW_MS = 180_000L

    /** The time a pop-up stays in TIME mode (and the fallback for one with no target). */
    fun showMs(item: Item, cfg: Cfg): Long = if (cfg.timeSec > 0) cfg.timeSec * 1000L else item.ms

    /**
     * Ready to compete for a place on screen. In DIST mode a target pop-up outside the chosen
     * window is pending: invisible, taking no place and not counted in the "+N" badge, until
     * its distance comes inside the window (one raised already inside is ready at once).
     */
    fun ready(item: Item, cfg: Cfg): Boolean {
        if (cfg.dismiss != Dismiss.DIST || !item.hasTarget) return true
        val d = item.distNow ?: return false
        return d <= cfg.distM && !passed(item)
    }

    /** Past its point (with the margin), so there is nothing left to warn about. */
    fun passed(item: Item): Boolean = item.hasTarget && (item.passDistNow ?: Double.MAX_VALUE) <= -PASS_MARGIN_M

    /**
     * A camera with no identified point of its own, judged from the nearest-camera
     * distance alone: it counts as passed once that reading vanishes or jumps to a
     * much further camera after this one was already close. The close bound is
     * 160 m, not 80: positions can arrive a second apart, and the demo drive at
     * 4x moves up to 108 m between fixes, so the last reading before the point
     * can be 90 m and the next one already past it. An 80 m bound never fired
     * then, leaving the banner frozen at 90 m (or morphing into the next camera
     * 1.8 km away) instead of going away 10 m past the point.
     */
    fun cameraPassed(bestDist: Double?, liveDist: Double?): Boolean =
        bestDist != null && bestDist <= 160.0 &&
            (liveDist == null || liveDist > bestDist + 150.0)

    /**
     * Signed metres to a point along the heading: positive while it is ahead,
     * negative once its plane is behind, however far to the side it stands.
     * This is an identified camera's own distance off the route, so the next
     * camera ahead can never be mistaken for this one.
     */
    fun signedAhead(distance: Double, bearing: Double, heading: Double): Double {
        val diff = ((bearing - heading + 540.0) % 360.0) - 180.0
        return distance * kotlin.math.cos(Math.toRadians(diff))
    }

    /**
     * Whether this pop-up is finished at [now], showing or waiting. A showing one goes when
     * its time is up, when its point is passed, or by the safety rules in the target modes.
     * A waiting one goes stale, or (outside the legacy defaults) is dropped unseen once passed.
     */
    fun expired(item: Item, cfg: Cfg, now: Long): Boolean {
        val since = item.visibleSince
        if (since != null) {
            if (cfg.dismiss == Dismiss.TIME || !item.hasTarget) return now - since >= showMs(item, cfg)
            return passed(item) || now - item.lastApproachAt >= NO_APPROACH_MS || now - since >= MAX_SHOW_MS
        }
        // waiting its turn
        if (cfg.legacy) return !item.bend && now - item.raisedAt >= WAITING_MS
        if (passed(item)) return true
        if (cfg.dismiss == Dismiss.TIME || !item.hasTarget) return !item.bend && now - item.raisedAt >= WAITING_MS
        // target modes: a pending one (still outside the DIST window) only goes if it stops
        // approaching; once ready and waiting, the same safety rules as a showing one apply
        if (now - item.lastApproachAt >= NO_APPROACH_MS) return true
        val readyAt = item.readySince ?: return false
        return now - readyAt >= MAX_SHOW_MS
    }

    /**
     * Who goes first among the ready ones: a camera before everything (it can't wait), then
     * the nearest target, then the ones with no target in arrival order. The legacy defaults
     * keep plain arrival order (the camera's take-over is handled in [selectVisible]).
     */
    fun priority(cfg: Cfg): Comparator<Item> = if (cfg.legacy) compareBy { it.seq } else compareBy<Item>(
        { if (it.kind == "camera") 0 else 1 },
        { if (it.hasTarget && it.distNow != null) 0 else 1 },
        { it.distNow ?: Double.MAX_VALUE },
        { it.seq },
    )

    /** The ready ones in the order they would take a place (pending ones left out). */
    fun ordered(items: List<Item>, cfg: Cfg): List<Item> =
        items.filter { ready(it, cfg) && (cfg.legacy || !passed(it)) }.sortedWith(priority(cfg))

    class Selection(val visibleIds: List<Long>, val hiddenReady: Int)

    /**
     * Which pop-ups are on screen after this tick, in display order, and how many ready ones
     * are hidden behind them (the "+N" badge; pending DIST ones never count). A showing
     * pop-up keeps its place until it expires: a nearer one arriving later does not push it
     * off, only a camera takes over (in a full pile, from the lowest-priority one showing).
     * Free places go to the ready ones in priority order, except [holdIds] (the short gap
     * between one pop-up going and the next in queue mode).
     */
    fun selectVisible(items: List<Item>, cfg: Cfg, holdIds: Set<Long> = emptySet()): Selection {
        val readyItems = ordered(items, cfg)
        val visible = readyItems.filter { it.visibleSince != null }.toMutableList()
        // a camera that is ready but not showing takes over: in a queue from the one showing,
        // in a full pile from the one that would go last
        val camera = readyItems.firstOrNull { it.kind == "camera" && it.visibleSince == null && it.id !in holdIds }
        if (camera != null && visible.isNotEmpty() && visible.none { it.kind == "camera" } && visible.size >= cfg.maxVisible) {
            visible.removeAt(visible.lastIndex)
            visible.add(camera)
        }
        if (visible.size < cfg.maxVisible) {
            for (item in readyItems) {
                if (visible.size >= cfg.maxVisible) break
                if (item.visibleSince == null && item.id !in holdIds && visible.none { it.id == item.id }) visible.add(item)
            }
        }
        val shown = visible.sortedWith(priority(cfg)).take(cfg.maxVisible)
        val shownIds = shown.map { it.id }.toSet()
        return Selection(shown.map { it.id }, readyItems.count { it.id !in shownIds })
    }

    /**
     * The bar under the banner as the share still to go, 1 down to 0: the chosen distance
     * window in DIST mode (always X to 0, even when the warning came inside X), the distance
     * at the warning to the pass point in PASS mode, and the time left otherwise.
     */
    fun progressFrac(item: Item, cfg: Cfg, now: Long): Float {
        if (item.hasTarget && cfg.dismiss == Dismiss.DIST) {
            val d = item.distNow ?: return 1f
            return (d / cfg.distM).toFloat().coerceIn(0f, 1f)
        }
        if (item.hasTarget && cfg.dismiss == Dismiss.PASS) {
            val d = item.passDistNow ?: return 1f
            val from = item.passStartDist ?: return 1f
            if (from <= 0.0) return 0f
            return (d / from).toFloat().coerceIn(0f, 1f)
        }
        val since = item.visibleSince ?: return 1f
        val total = showMs(item, cfg).coerceAtLeast(1L)
        return (1.0 - (now - since).toDouble() / total).toFloat().coerceIn(0f, 1f)
    }
}
