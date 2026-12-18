package com.headunit.launcher.ui.lighting

import com.google.android.filament.MaterialInstance

/**
 * The Polo's lighting, and nothing else: every optical set of the model gets its
 * own emissive channel, driven from the elapsed time the render loop hands in -
 * no timers, no tasks, no material created or recreated per frame, and no
 * allocation in [update] (the state is primitives, the channels are fixed arrays
 * filled once when the model loads). A channel only writes its emissiveFactor
 * when the value actually moves, so a parked car with steady lights costs no
 * native calls at all.
 *
 * Modes are the settings' own words. Headlight and taillight: "off", "auto"
 * (night only), "on", "breath". DRL: "off", "auto" (always, day and night, as
 * the sprite wore it), "on". Fog: "off", "auto" (with the headlight, by night),
 * "on". Indicators: "off", "left", "right", "hazard" - front and rear together,
 * as a car blinks them. Brake and reverse are plain switches. The master
 * breathing switch only gates the breathing animation itself: off, a light in
 * breathing mode holds steady at full intensity.
 *
 * Breathing is the spec's sine: a 3 s cycle between 25% and 100%, smooth at both
 * ends, a function of elapsed seconds alone, so the frame rate cannot change it.
 * Indicators blink at 90 a minute with soft edges, likewise from elapsed time.
 */
class VehicleLightingController {

    /** One optical set: its material instances and the emissive colour at full. */
    private class Channel(
        val mats: Array<MaterialInstance>,
        val r: Float, val g: Float, val b: Float,
    ) {
        var last = -1.0f
    }

    private var headlight: Channel? = null
    private var drl: Channel? = null
    private var taillight: Channel? = null
    private var brake: Channel? = null
    private var reverse: Channel? = null
    private var fog: Channel? = null
    private var indicatorLeft: Channel? = null
    private var indicatorRight: Channel? = null

    // the settings, as primitives (see the class note: nothing allocates per frame)
    private var headlightMode = MODE_AUTO
    private var drlMode = MODE_AUTO
    private var taillightMode = MODE_AUTO
    private var fogMode = MODE_OFF
    private var indicatorMode = IND_OFF
    private var brakeOn = false
    private var reverseOn = false
    private var breathingOn = true
    private var night = false
    private var breathingEffect = BreathingEffect()
    private var testFunction: LightFunction? = null
    private var highlight: Channel? = null
    /**
     * The headlight and fog levels as last computed, test override and
     * breathing included: the view's light beams read these, so the cone
     * in the air follows the very same state as the lens emissive
     */
    var headlightLevel = 0.0f
        private set
    var fogLevel = 0.0f
        private set
    private var headlightPct = 100
    private var drlPct = 100
    private var taillightPct = 100

    /**
     * Hand over the model's material instances, already split by optical set in
     * the GLB (see PoloFilamentView.collectMaterials for the index map). Called
     * once, when the model loads; the arrays are kept as they are.
     */
    /** The profile's breathing shape; sets not listed hold steady in breath mode. */
    fun setBreathingEffect(effect: BreathingEffect) { breathingEffect = effect }

    /** Editor test: force one function lit, whatever its mode says. */
    fun setTestFunction(function: LightFunction?) { testFunction = function }

    /** Editor selection: one material shown in magenta so it can be found. */
    fun setHighlight(mats: Array<MaterialInstance>?) {
        highlight?.let { applyDirect(it, 0.0f) }
        highlight = mats?.let { Channel(it, 2.4f, 0.2f, 2.4f) }
    }

    fun bind(
        headlight: Array<MaterialInstance>,
        drl: Array<MaterialInstance>,
        taillight: Array<MaterialInstance>,
        brake: Array<MaterialInstance>,
        reverse: Array<MaterialInstance>,
        fog: Array<MaterialInstance>,
        indicatorLeft: Array<MaterialInstance>,
        indicatorRight: Array<MaterialInstance>,
    ) {
        // emissive past 1 is a light, not a colour: the headlight strongest, the
        // DRL discreet, the taillight red, the brake redder and stronger still,
        // the reverse white, the fog warm, the indicators amber
        this.headlight = Channel(headlight, 1.8f, 2.0f, 2.2f)
        this.drl = Channel(drl, 0.9f, 1.02f, 1.2f)
        this.taillight = Channel(taillight, 1.6f, 0.08f, 0.10f)
        this.brake = Channel(brake, 2.6f, 0.10f, 0.12f)
        this.reverse = Channel(reverse, 1.7f, 1.8f, 1.9f)
        this.fog = Channel(fog, 1.5f, 1.35f, 1.0f)
        this.indicatorLeft = Channel(indicatorLeft, 2.2f, 0.85f, 0.08f)
        this.indicatorRight = Channel(indicatorRight, 2.2f, 0.85f, 0.08f)
    }

    /** The settings as they stand; applied on the next [update], straight away. */
    fun setState(
        headlightMode: String, drlMode: String, taillightMode: String, fogMode: String,
        indicatorMode: String, brakeOn: Boolean, reverseOn: Boolean, breathingOn: Boolean,
        night: Boolean, headlightPct: Int, drlPct: Int, taillightPct: Int,
    ) {
        this.headlightMode = modeOf(headlightMode)
        this.drlMode = modeOf(drlMode)
        this.taillightMode = modeOf(taillightMode)
        this.fogMode = modeOf(fogMode)
        this.indicatorMode = when (indicatorMode) {
            "left" -> IND_LEFT; "right" -> IND_RIGHT; "hazard" -> IND_HAZARD; else -> IND_OFF
        }
        this.brakeOn = brakeOn
        this.reverseOn = reverseOn
        this.breathingOn = breathingOn
        this.night = night
        this.headlightPct = headlightPct.coerceIn(0, 200)
        this.drlPct = drlPct.coerceIn(0, 200)
        this.taillightPct = taillightPct.coerceIn(0, 200)
    }

    /**
     * One frame's worth of light, from the seconds since the view started. The
     * breathing and the blink read that clock and nothing else, so 30 fps and
     * 120 fps breathe and blink exactly alike.
     */
    fun update(elapsedSeconds: Double) {
        val breath = if (breathingOn)
            VehicleLightingAnimator.breathing(elapsedSeconds, breathingEffect) else 1.0f
        val blink = VehicleLightingAnimator.blink(elapsedSeconds)
        // every channel's desired level first, the editor's test included,
        // so shared materials can be arbitrated below instead of the last
        // channel written winning by accident of order
        val desired = floatArrayOf(
            level(headlightMode, night,
                if (LightFunction.HEADLIGHT in breathingEffect.sets) breath
                else 1.0f) * headlightPct / 100.0f,
            // the DRL's automatic is the daytime one: on by day, still on by night
            level(drlMode, true, breath) * drlPct / 100.0f,
            level(taillightMode, night,
                if (LightFunction.TAILLIGHT in breathingEffect.sets) breath
                else 1.0f) * taillightPct / 100.0f,
            if (brakeOn) 1.0f else 0.0f,
            if (reverseOn) 1.0f else 0.0f,
            level(fogMode, night, breath),
            if (indicatorMode == IND_LEFT || indicatorMode == IND_HAZARD)
                blink else 0.0f,
            if (indicatorMode == IND_RIGHT || indicatorMode == IND_HAZARD)
                blink else 0.0f,
        )
        when (testFunction) {
            LightFunction.HEADLIGHT -> desired[0] = 1.0f
            LightFunction.DRL -> desired[1] = 1.0f
            LightFunction.TAILLIGHT -> desired[2] = 1.0f
            LightFunction.BRAKE -> desired[3] = 1.0f
            LightFunction.REVERSE -> desired[4] = 1.0f
            LightFunction.FOG -> desired[5] = 1.0f
            LightFunction.INDICATOR_LEFT -> desired[6] = blink
            LightFunction.INDICATOR_RIGHT -> desired[7] = blink
            else -> Unit
        }
        headlightLevel = desired[0].coerceIn(0.0f, 2.0f)
        fogLevel = desired[5].coerceIn(0.0f, 2.0f)
        applyArbitrated(desired)
        highlight?.let { applyDirect(it, 1.0f) }
    }

    /**
     * Write every channel's emissive, arbitrating materials several
     * channels share - the fused optics of imported models, where one
     * white guide is DRL and fog emitter at once and one red guide is
     * taillight and brake. A shared material wears the strongest lit
     * channel's colour and level, so either control lights it and
     * neither can switch the other off by writing zero over it (which
     * is what made the fog control look dead: it wrote after the DRL).
     */
    private fun applyArbitrated(desired: FloatArray) {
        val channels = arrayOf(headlight, drl, taillight, brake, reverse,
            fog, indicatorLeft, indicatorRight)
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
                    val other = channels[j] ?: continue
                    if (other === channel) continue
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

    /** A mode's level now: off is dark, on is full, auto follows [autoLit], breath breathes. */
    private fun level(mode: Int, autoLit: Boolean, breath: Float): Float = when (mode) {
        MODE_OFF -> 0.0f
        MODE_ON -> 1.0f
        MODE_BREATH -> breath
        else -> if (autoLit) 1.0f else 0.0f
    }

    // materials whose ubershader variant has no emissiveFactor to write (a
    // clear lens or a chrome reflector the detector took for the headlight,
    // say): remembered so the write is not retried, and thrown, every frame
    private val unwritable = java.util.Collections.newSetFromMap(
        java.util.IdentityHashMap<MaterialInstance, Boolean>())

    private fun modeOf(mode: String): Int = when (mode) {
        "off" -> MODE_OFF
        "on" -> MODE_ON
        "breath" -> MODE_BREATH
        else -> MODE_AUTO
    }

    private companion object {
        const val MODE_AUTO = 0
        const val MODE_ON = 1
        const val MODE_OFF = 2
        const val MODE_BREATH = 3
        const val IND_OFF = 0
        const val IND_LEFT = 1
        const val IND_RIGHT = 2
        const val IND_HAZARD = 3
    }
}
