package com.headunit.launcher.ui.lighting

import com.google.android.filament.MaterialInstance

/**
 * The vehicle's lighting, and nothing else: each of the fifteen fixed
 * ids ([LightId.ALL]) gets its own emissive channel, driven from the
 * elapsed time the render loop hands in - no timers, no tasks, no
 * material created or recreated per frame, and no allocation in
 * [update] (the state is primitives and fixed arrays filled once when
 * the model loads). A channel only writes its emissiveFactor when the
 * value actually moves, so a parked car with steady lights costs no
 * native calls at all.
 *
 * Every id wears the same modes, the settings' own words: "auto",
 * "on", "off", "breath" and "blink". Automatic is the daytime rule:
 * the DRLs lit day and night, the beams and taillights by night only,
 * the indicators and brake lights dark until picked - exactly the old
 * automatic, now per id. Each id also has its own intensity in
 * percent. The master breathing switch only gates the breathing
 * animation itself: off, a light in breathing mode holds steady at
 * full intensity.
 *
 * Breathing is the spec's sine: a 3 s cycle between 25% and 100%,
 * smooth at both ends, a function of elapsed seconds alone, so the
 * frame rate cannot change it. Blinking is 90 a minute with soft
 * edges, likewise from elapsed time.
 */
class VehicleLightingController {

    /** One id's channel: its material instances and emissive at full. */
    private class Channel(
        val mats: Array<MaterialInstance>,
        val r: Float, val g: Float, val b: Float,
    ) {
        var last = -1.0f
    }

    // one channel per fixed id, in LightId.ALL order
    private var channels: Array<Channel?> = arrayOfNulls(LightId.ALL.size)
    private val modes = IntArray(LightId.ALL.size) { MODE_AUTO }
    private val pcts = IntArray(LightId.ALL.size) { 100 }
    private var breathingOn = true
    private var night = false
    private var breathingEffect = BreathingEffect()
    private var testId: LightId? = null
    private var highlight: Channel? = null

    /**
     * The high and low beam levels as last computed, test override and
     * breathing included, each the stronger of its two sides: the
     * view's light beams read these, so the cone in the air follows
     * the very same state as the lens emissive. The high beam throws
     * the long cone, the low beam the shorter, wider, lower one.
     */
    var highBeamLevel = 0.0f
        private set
    var lowBeamLevel = 0.0f
        private set

    /** The profile's breathing shape; ids not listed hold steady in breath mode. */
    fun setBreathingEffect(effect: BreathingEffect) { breathingEffect = effect }

    /** Editor test: force one id lit, whatever its mode says. */
    fun setTestId(id: LightId?) { testId = id }

    /** Editor selection: one material shown in magenta so it can be found. */
    fun setHighlight(mats: Array<MaterialInstance>?) {
        highlight?.let { applyDirect(it, 0.0f) }
        highlight = mats?.let { Channel(it, 2.4f, 0.2f, 2.4f) }
    }

    /**
     * Hand over the model's material instances, already split by fixed
     * id (see VehicleMaterialMapper). Called once, when the model
     * loads; the arrays are kept as they are. Emissive past 1 is a
     * light, not a colour: the high beam strongest, the low beam
     * warm, the DRL discreet, the taillight red, the brake redder and
     * stronger still, the indicators amber.
     */
    fun bind(byId: Map<LightId, Array<MaterialInstance>>) {
        channels = Array(LightId.ALL.size) { i ->
            val id = LightId.ALL[i]
            val mats = byId[id] ?: emptyArray()
            val (r, g, b) = when (id) {
                LightId.HIGH_BEAM_L, LightId.HIGH_BEAM_R ->
                    Triple(1.9f, 2.05f, 2.25f)
                LightId.LOW_BEAM_L, LightId.LOW_BEAM_R ->
                    Triple(1.6f, 1.45f, 1.1f)
                LightId.DRL_L, LightId.DRL_R -> Triple(0.9f, 1.02f, 1.2f)
                LightId.TAIL_L, LightId.TAIL_R -> Triple(1.6f, 0.08f, 0.10f)
                LightId.BRAKE_L, LightId.BRAKE_R, LightId.BRAKE_LIGHT_TRUNK ->
                    Triple(2.6f, 0.10f, 0.12f)
                else -> Triple(2.2f, 0.85f, 0.08f) // the four indicators
            }
            Channel(mats, r, g, b)
        }
    }

    /** The settings as they stand; applied on the next [update], straight away. */
    fun setState(
        modesById: Map<LightId, String>, pctById: Map<LightId, Int>,
        breathingOn: Boolean, night: Boolean,
    ) {
        for (i in LightId.ALL.indices) {
            val id = LightId.ALL[i]
            modes[i] = modeOf(modesById[id])
            pcts[i] = (pctById[id] ?: 100).coerceIn(0, 200)
        }
        this.breathingOn = breathingOn
        this.night = night
    }

    /**
     * One frame's worth of light, from the seconds since the view
     * started. The breathing and the blink read that clock and
     * nothing else, so 30 fps and 120 fps breathe and blink alike.
     */
    fun update(elapsedSeconds: Double) {
        val breath = if (breathingOn)
            VehicleLightingAnimator.breathing(elapsedSeconds, breathingEffect)
            else 1.0f
        val blink = VehicleLightingAnimator.blink(elapsedSeconds)
        // every channel's desired level first, the editor's test
        // included, so shared materials can be arbitrated below
        // instead of the last channel written winning by order
        val desired = FloatArray(LightId.ALL.size)
        for (i in LightId.ALL.indices) {
            val id = LightId.ALL[i]
            desired[i] = level(modes[i], autoLit(id),
                if (id in breathingEffect.sets) breath else 1.0f,
                blink) * pcts[i] / 100.0f
        }
        testId?.let { id ->
            val i = LightId.ALL.indexOf(id)
            if (i >= 0) desired[i] = if (id.isTurn) blink else 1.0f
        }
        highBeamLevel = maxOf(
            desired[LightId.ALL.indexOf(LightId.HIGH_BEAM_L)],
            desired[LightId.ALL.indexOf(LightId.HIGH_BEAM_R)],
        ).coerceIn(0.0f, 2.0f)
        lowBeamLevel = maxOf(
            desired[LightId.ALL.indexOf(LightId.LOW_BEAM_L)],
            desired[LightId.ALL.indexOf(LightId.LOW_BEAM_R)],
        ).coerceIn(0.0f, 2.0f)
        applyArbitrated(desired)
        highlight?.let { applyDirect(it, 1.0f) }
    }

    /** Automatic: DRLs always, beams and taillights by night, the rest dark. */
    private fun autoLit(id: LightId): Boolean = when (id) {
        LightId.DRL_L, LightId.DRL_R -> true
        LightId.HIGH_BEAM_L, LightId.HIGH_BEAM_R,
        LightId.LOW_BEAM_L, LightId.LOW_BEAM_R,
        LightId.TAIL_L, LightId.TAIL_R -> night
        else -> false // indicators and brake lights wait to be picked
    }

    /**
     * Write every channel's emissive, arbitrating materials several
     * ids share - the fused optics of imported models, where one
     * white guide is both DRLs and one red guide is taillight and
     * brake. A shared material wears the strongest lit id's colour
     * and level, so either control lights it and neither can switch
     * the other off by writing zero over it.
     */
    private fun applyArbitrated(desired: FloatArray) {
        for (i in channels.indices) {
            val channel = channels[i] ?: continue
            val v = desired[i].coerceIn(0.0f, 2.0f)
            if (kotlin.math.abs(v - channel.last) < 0.004f) continue
            channel.last = v
            for (mat in channel.mats) {
                if (mat in unwritable) continue
                var best = channel
                var bestLevel = v
                for (j in channels.indices) {
                    if (j == i) continue
                    val other = channels[j] ?: continue
                    val otherLevel = desired[j].coerceIn(0.0f, 2.0f)
                    if (otherLevel > bestLevel &&
                        other.mats.any { it === mat }) {
                        best = other
                        bestLevel = otherLevel
                    }
                }
                writeEmissive(mat, best, bestLevel)
            }
        }
    }

    /** One channel written straight, for the editor's magenta highlight. */
    private fun applyDirect(channel: Channel, level: Float) {
        channel.last = level
        for (mat in channel.mats) writeEmissive(mat, channel, level)
    }

    private fun writeEmissive(mat: MaterialInstance, channel: Channel,
                              level: Float) {
        if (mat in unwritable) return
        // a lamp that cannot be lit this way stays as the model made
        // it; it must never take the whole render down with it
        try {
            mat.setParameter("emissiveFactor",
                channel.r * level, channel.g * level, channel.b * level)
        } catch (e: Throwable) {
            unwritable.add(mat)
        }
    }

    /** A mode's level now. */
    private fun level(mode: Int, autoLit: Boolean, breath: Float,
                      blink: Float): Float = when (mode) {
        MODE_OFF -> 0.0f
        MODE_ON -> 1.0f
        MODE_BREATH -> breath
        MODE_BLINK -> blink
        else -> if (autoLit) 1.0f else 0.0f
    }

    // materials whose ubershader variant has no emissiveFactor to write (a
    // clear lens or a chrome reflector the detector took for a lamp,
    // say): remembered so the write is not retried, and thrown, every frame
    private val unwritable = java.util.Collections.newSetFromMap(
        java.util.IdentityHashMap<MaterialInstance, Boolean>())

    private fun modeOf(mode: String?): Int = when (mode) {
        "off" -> MODE_OFF
        "on" -> MODE_ON
        "breath" -> MODE_BREATH
        "blink" -> MODE_BLINK
        else -> MODE_AUTO
    }

    private companion object {
        const val MODE_AUTO = 0
        const val MODE_ON = 1
        const val MODE_OFF = 2
        const val MODE_BREATH = 3
        const val MODE_BLINK = 4
    }
}
