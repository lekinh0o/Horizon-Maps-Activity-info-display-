package com.headunit.launcher.ui.lighting

import kotlin.math.abs

/**
 * Guesses which material wears which light, from several weak signals at once -
 * never from colour alone. A red piece is not a taillight and a white piece is
 * not a headlight until its place on the car agrees: every candidate is scored
 * on name semantics (material and node names, several languages), emissive
 * colour, spatial region (front/rear, height, side, all relative to the
 * model's own bounds), size, and left/right symmetry, and only a score built
 * from at least two kinds of evidence is assigned at all. Confidence says how
 * much evidence agreed; anything under the bar is left unassigned for the
 * manual editor rather than guessed.
 *
 * The model's nose is +Z and its left is +X, as glTF cars are usually authored
 * (and as the Polo is). A model authored the other way round will score its
 * front lights as rear ones at low confidence - the editor fixes it in one
 * tap per set, and the saved profile keeps the fix.
 */
object VehicleLightDetector {

    private val keywords: Map<LightFunction, List<String>> = mapOf(
        LightFunction.HEADLIGHT to listOf(
            "headlight", "headlamp", "head_light", "projector", "farol", "scheinwerfer",
            "phare", "faro", "lowbeam", "low_beam", "highbeam", "high_beam"),
        LightFunction.DRL to listOf(
            "drl", "daytime", "running_light", "luz_diurna", "tagfahrlicht", "led_guide",
            "light_guide", "guia_de_luz"),
        LightFunction.TAILLIGHT to listOf(
            "taillight", "tail_light", "tail_lamp", "tail_position", "lanterna",
            "rucklicht", "feu_arriere", "piloto_trasero", "position_light", "posicao"),
        LightFunction.BRAKE to listOf(
            "brake", "freio", "travão", "brems", "stop_light", "stoplight", "high_brake"),
        LightFunction.REVERSE to listOf(
            "reverse", "reversing", "marcha_atras", "marcha-atrás", "luz_de_re", "ruckfahr"),
        LightFunction.FOG to listOf(
            "fog", "neblina", "milha", "nevoeiro", "nebelscheinwerfer", "antibrouillard"),
        LightFunction.INDICATOR_LEFT to listOf(
            "indicator_left", "left_indicator", "seta_esquerda", "blinker_links"),
        LightFunction.INDICATOR_RIGHT to listOf(
            "indicator_right", "right_indicator", "seta_direita", "blinker_rechts"),
        LightFunction.PAINT to listOf(
            "carpaint", "car_paint", "paint", "pintura", "lack", "body_colour", "body_color"),
    )

    private val indicatorWords = listOf(
        "indicator", "blinker", "seta", "pisca", "turn_signal", "flasher", "clignotant")

    /** Score one material against one function; higher is surer. */
    private fun score(info: VehicleModelInfo, material: ModelMaterial,
                      function: LightFunction): Int {
        val bounds = info.bounds[material.index] ?: return 0
        if (bounds.triangles == 0) return 0
        var score = 0
        var kinds = 0
        val names = (listOf(material.name) + bounds.nodeNames).joinToString(" ").lowercase()
        // a legacy lens kept for looks (the Polo's old fused atlas split) is not
        // the light itself; the editor can still assign it by hand
        if ("_old" in material.name.lowercase()) return 0
        // name semantics: the strongest single signal, still not enough alone
        val named = keywords[function]?.any { it in names } == true ||
            (function == LightFunction.INDICATOR_LEFT || function == LightFunction.INDICATOR_RIGHT) &&
            indicatorWords.any { it in names }
        if (named) { score += 40; kinds++ }
        // emissive colour: a light that declares it glows, in the function's colour
        val emissive = material.emissive
        if (emissive != null && emissive.any { it > 0.02f }) {
            score += 15; kinds++
            if (colourFits(function, emissive)) score += 15
        } else if (material.hasEmissiveTexture) {
            score += 8; kinds++
        }
        // place on the car, relative to the model's own bounds
        val front = (bounds.centreZ - info.minZ) / info.length.coerceAtLeast(0.001f)
        val height = (bounds.centreY - info.minY) / info.height.coerceAtLeast(0.001f)
        val side = abs(bounds.centreX) / (info.width / 2.0f).coerceAtLeast(0.001f)
        val place = when (function) {
            LightFunction.HEADLIGHT, LightFunction.DRL ->
                front > 0.78f && height in 0.25f..0.75f
            LightFunction.FOG -> front > 0.78f && height < 0.45f
            LightFunction.TAILLIGHT, LightFunction.BRAKE, LightFunction.REVERSE ->
                front < 0.22f && height in 0.25f..0.95f
            LightFunction.INDICATOR_LEFT, LightFunction.INDICATOR_RIGHT ->
                (front > 0.78f || front < 0.22f) && side > 0.35f
            LightFunction.PAINT -> bounds.triangles > 2000
            LightFunction.NONE -> false
        }
        if (place) { score += 25; kinds++ }
        // the side an indicator claims must be the side it sits on (left is +X);
        // a material spanning both sides is a pair, and pairs belong to hazard
        // duty through both channels only when split - unsplit, it scores for
        // neither side and the editor decides
        if (function == LightFunction.INDICATOR_LEFT && bounds.maxX <= 0.0f) return 0
        if (function == LightFunction.INDICATOR_RIGHT && bounds.minX >= 0.0f) return 0
        if ((function == LightFunction.INDICATOR_LEFT ||
                function == LightFunction.INDICATOR_RIGHT) &&
            bounds.minX < -0.05f && bounds.maxX > 0.05f && !named) score -= 20
        // small, lamp-sized geometry; a whole body panel is not a lamp
        val span = maxOf(bounds.maxX - bounds.minX, bounds.maxY - bounds.minY,
            bounds.maxZ - bounds.minZ)
        if (function != LightFunction.PAINT && span < info.length * 0.45f) score += 5
        // colour alone, or name alone, never assigns: two kinds or nothing
        return if (kinds >= 2) score else 0
    }

    private fun colourFits(function: LightFunction, rgb: FloatArray): Boolean {
        val (r, g, b) = Triple(rgb[0], rgb[1], rgb[2])
        return when (function) {
            LightFunction.HEADLIGHT, LightFunction.DRL, LightFunction.REVERSE,
            LightFunction.FOG -> r > 0.4f && g > 0.4f && b > 0.3f
            LightFunction.TAILLIGHT, LightFunction.BRAKE -> r > 0.4f && g < r * 0.35f
            LightFunction.INDICATOR_LEFT, LightFunction.INDICATOR_RIGHT ->
                r > 0.4f && g in r * 0.15f..r * 0.65f && b < r * 0.3f
            else -> false
        }
    }

    /**
     * Detect a whole profile: each material goes to its best-scoring function
     * when the score clears the bar, confidence from the score. Materials that
     * clear nothing stay unassigned - the editor lists them as candidates.
     */
    fun detect(model: String, info: VehicleModelInfo): VehicleLightingProfile {
        val byFunction = HashMap<LightFunction, MutableList<Int>>()
        val confidence = HashMap<LightFunction, LightConfidence>()
        for (material in info.materials) {
            var best: LightFunction? = null
            var bestScore = 0
            for (function in LightFunction.entries) {
                if (function == LightFunction.NONE) continue
                val s = score(info, material, function)
                if (s > bestScore) { bestScore = s; best = function }
            }
            if (best == null || bestScore < 45) continue
            byFunction.getOrPut(best) { ArrayList() }.add(material.index)
            val c = when {
                bestScore >= 75 -> LightConfidence.HIGH
                bestScore >= 58 -> LightConfidence.MEDIUM
                else -> LightConfidence.LOW
            }
            val old = confidence[best]
            if (old == null || c.ordinal > old.ordinal) confidence[best] = c
        }
        return VehicleLightingProfile(
            model,
            byFunction.map { (function, materials) ->
                LightAssignment(function, materials.sorted(),
                    confidence[function] ?: LightConfidence.LOW)
            },
        )
    }

    /** Materials worth offering in the editor: detected, emissive, or lamp-sized at an end. */
    fun candidates(info: VehicleModelInfo, profile: VehicleLightingProfile): List<ModelMaterial> =
        info.materials.filter { material ->
            val bounds = info.bounds[material.index]
            profile.functionOf(material.index) != LightFunction.NONE ||
                material.emissive?.any { it > 0.02f } == true ||
                (bounds != null && bounds.triangles in 1..4000 &&
                    ((bounds.centreZ - info.minZ) / info.length.coerceAtLeast(0.001f))
                        .let { it > 0.8f || it < 0.2f })
        }
}
