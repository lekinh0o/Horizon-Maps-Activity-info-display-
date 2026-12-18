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

    // material names that are never body paint, whatever the nodes above
    // them say: trim, glass, rubber and the whole interior. A material that
    // names itself paint is exempt - "car_paint_c2" under a black-plastic
    // node is the roof paint, not the plastic
    private val notPaintWords = listOf(
        "plastic", "plaslic", "chrome", "chrom", "leather", "couro", "glass",
        "vidro", "tyre", "tire", "pneu", "rubber", "borracha", "carpet",
        "tapete", "chair", "chairs", "seat", "seats", "inner", "interior",
        "mirror", "chassis", "tecido",
        // the rolling gear, by every name it wears: a wheel that names
        // itself locked chrome (the optics v3 Polo's WHEEL_FINISH_CHROME_
        // LOCKED / WHEEL_HUB_BLACK_LOCKED) is still a wheel, and the body
        // colour must never reach it, the tyre or the brake behind it
        "wheel", "wheels", "hub", "rim", "rims", "aro", "aros", "roda",
        "rodas", "brake", "breaks", "caliper", "disc", "disco", "freio")

    // lamp furniture, not the lamp: a housing, bezel, recess or clear lens
    // that declares no emissive of its own must not glow as the headlight
    // just because its nodes say "projector" and "fog" (the optics v3
    // Polo's graphite housing, precision chrome and projector glass all
    // scored as the headlight that way, and lit the whole lamp shell)
    private val notLampWords = listOf(
        "housing", "bezel", "recess", "lens", "glass", "chrome", "graphite",
        "reflector", "bucket", "carcaca", "moldura")

    /**
     * A name as whole words: "13_car_top_black_plastic_car_paint_c2" is
     * [13, car, top, black, plastic, car, paint, c2]. Keywords match whole
     * words (or a word they head, "paintwork", "foglight"), never a bare
     * substring - substring matching read the German paint word "lack"
     * inside every "black" on the car and painted the plastic, the chrome
     * and the leather seats along with the body.
     */
    private fun tokenise(text: String): List<String> =
        text.lowercase().split(Regex("[^a-z0-9à-ÿ]+")).filter { it.isNotEmpty() }

    private fun named(words: List<String>, keywords: List<String>): Boolean =
        keywords.any { keyword ->
            val parts = tokenise(keyword)
            parts.isNotEmpty() && words.indices.any { at ->
                at + parts.size <= words.size && parts.indices.all { k ->
                    val word = words[at + k]
                    word == parts[k] ||
                        ((parts[k].length >= 4 || parts.size == 1) &&
                        word.startsWith(parts[k]))
                }
            }
        }

    /** The material names itself paint, in so many words. */
    private fun saysPaint(material: ModelMaterial): Boolean =
        named(tokenise(material.name), keywords[LightFunction.PAINT] ?: emptyList())

    /** Trim/interior/glass/rubber by its own name: never the body paint. */
    private fun neverPaint(material: ModelMaterial): Boolean =
        material.colourLocked ||
            (!saysPaint(material) && named(tokenise(material.name), notPaintWords))

    /** Score one material against one function; higher is surer. */
    private fun score(info: VehicleModelInfo, material: ModelMaterial,
                      function: LightFunction): Int {
        val bounds = info.bounds[material.index] ?: return 0
        if (bounds.triangles == 0) return 0
        var score = 0
        var kinds = 0
        val nameWords = tokenise(
            (listOf(material.name) + bounds.nodeNames).joinToString(" "))
        // a legacy lens kept for looks (the Polo's old fused atlas split) is not
        // the light itself; the editor can still assign it by hand
        if ("_old" in material.name.lowercase()) return 0
        // plastic, chrome, leather and friends are not paint, even when a
        // node above them mentions the painted panel they sit on
        if (function == LightFunction.PAINT && neverPaint(material)) return 0
        // lamp furniture with no emissive of its own is not the emitter
        if (function != LightFunction.PAINT &&
            material.emissive?.any { it > 0.02f } != true &&
            named(tokenise(material.name), notLampWords)) return 0
        // a declared emissive colour that cannot be this function vetoes
        // it outright: the red LED guide at the tail is not the DRL just
        // because both are called a light guide, and a white guide is
        // not the taillight. Colour alone never assigns (below), but a
        // colour that contradicts the function disqualifies it
        val declared = material.emissive
        if (function != LightFunction.PAINT && declared != null &&
            declared.any { it > 0.02f } && !colourFits(function, declared))
            return 0
        // name semantics: the strongest single signal, still not enough alone
        val named = named(nameWords, keywords[function] ?: emptyList()) ||
            (function == LightFunction.INDICATOR_LEFT || function == LightFunction.INDICATOR_RIGHT) &&
            named(nameWords, indicatorWords)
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
            // body paint covers the car: many triangles, or a span that
            // runs the car's length or width. Triangles alone missed the
            // Polo's second paint (the black roof, 1,996 of them) by four
            LightFunction.PAINT -> bounds.triangles > 2000 ||
                bounds.maxZ - bounds.minZ >= info.length * 0.4f ||
                bounds.maxX - bounds.minX >= info.width * 0.7f
            LightFunction.NONE -> false
        }
        if (place) { score += 25; kinds++ }
        // a named paint that is opaque, unlit and carries its own colour is
        // paint even in a small piece (a mirror cap, a spoiler): the
        // material itself is the second kind of evidence
        if (function == LightFunction.PAINT && named && material.baseColour != null &&
            !material.alphaBlend &&
            material.emissive?.any { it > 0.02f } != true) {
            score += 10; kinds++
        }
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
            val scores = LightFunction.entries
                .filter { it != LightFunction.NONE }
                .map { it to score(info, material, it) }
                .filter { it.second >= 45 }
            val bestScore = scores.maxOfOrNull { it.second } ?: continue
            // One material often wears several functions in a fused model:
            // the white guide is DRL and fog emitter at once, the red
            // guide is taillight and brake, the amber bar blinks both
            // sides. Assigning only the best left the other controls
            // dead on exactly the models that fuse their optics, so every
            // function that scores near the best shares the material -
            // the controller arbitrates the shared emissive by whichever
            // channel is lit strongest. Paint never shares: a piece is
            // bodywork or it is a lamp.
            val paintScore = scores.firstOrNull {
                it.first == LightFunction.PAINT }?.second ?: 0
            val assigned = if (paintScore >= bestScore)
                scores.filter { it.first == LightFunction.PAINT }
            else scores.filter {
                it.first != LightFunction.PAINT &&
                    it.second >= 55 && it.second >= bestScore - 15
            }
            for ((function, s) in assigned) {
                byFunction.getOrPut(function) { ArrayList() }.add(material.index)
                val c = when {
                    s >= 75 -> LightConfidence.HIGH
                    s >= 58 -> LightConfidence.MEDIUM
                    else -> LightConfidence.LOW
                }
                val old = confidence[function]
                if (old == null || c.ordinal > old.ordinal) confidence[function] = c
            }
        }
        return VehicleLightingProfile(
            model,
            byFunction.map { (function, materials) ->
                LightAssignment(function, materials.sorted(),
                    confidence[function] ?: LightConfidence.LOW)
            },
        )
    }

    /**
     * A saved profile with the paint detection's old mistakes taken out:
     * materials that name themselves trim/interior/glass/rubber leave the
     * paint set, so a profile saved while "lack" still matched inside
     * "black" stops painting the seats without a reset. A paint set the
     * driver mapped by hand is left exactly as they set it.
     */
    fun cleanPaint(profile: VehicleLightingProfile,
                   info: VehicleModelInfo): VehicleLightingProfile {
        val paint = profile.assignments.firstOrNull {
            it.function == LightFunction.PAINT } ?: return profile
        // the rolling gear leaves the paint set even from a hand-mapped
        // profile: no mapping the driver made on purpose paints the
        // wheels with the body, so a wheel in there is a leftover from
        // an older detection, not a choice
        val wheelWords = listOf("wheel", "wheels", "hub", "rim", "rims",
            "aro", "aros", "roda", "rodas", "tyre", "tire", "pneu",
            "brake", "breaks", "caliper")
        val kept = paint.materials.filter { index ->
            info.materials.getOrNull(index)?.let { material ->
                !material.colourLocked &&
                    !named(tokenise(material.name), wheelWords) &&
                    (paint.manual || !neverPaint(material))
            } ?: false
        }
        if (kept == paint.materials) return profile
        return profile.copy(assignments = profile.assignments.mapNotNull { a ->
            when {
                a.function != LightFunction.PAINT -> a
                kept.isEmpty() -> null
                else -> a.copy(materials = kept)
            }
        })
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
