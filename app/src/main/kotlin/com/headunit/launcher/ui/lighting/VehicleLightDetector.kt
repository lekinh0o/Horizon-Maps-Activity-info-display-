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
 * much evidence agreed; anything under the bar is left unassigned rather than guessed.
 *
 * The model's nose is +Z and its left is +X, as glTF cars are usually authored
 * (and as the Polo is). A model authored the other way round will score its
 * front lights as rear ones at low confidence - an imported
 * profile fixes it, and the saved profile keeps the fix.
 */
object VehicleLightDetector {

    // name semantics per fixed id. The generic headlight words sit in
    // both beams: a lamp that only says "farol" scores for high and
    // low alike and wears both, until a profile splits it. The fog
    // words sit in the low beam, where the bumper lamp now lives.
    private val headlightWords = listOf(
        "headlight", "headlamp", "head_light", "projector", "farol",
        "scheinwerfer", "phare", "faro")
    private val keywords: Map<LightId, List<String>> = mapOf(
        LightId.HIGH_BEAM_L to headlightWords + listOf(
            "highbeam", "high_beam", "farol_alto", "fernlicht"),
        LightId.HIGH_BEAM_R to headlightWords + listOf(
            "highbeam", "high_beam", "farol_alto", "fernlicht"),
        LightId.LOW_BEAM_L to headlightWords + listOf(
            "lowbeam", "low_beam", "farol_baixo", "abblendlicht",
            "fog", "neblina", "milha", "nevoeiro", "nebelscheinwerfer",
            "antibrouillard"),
        LightId.LOW_BEAM_R to headlightWords + listOf(
            "lowbeam", "low_beam", "farol_baixo", "abblendlicht",
            "fog", "neblina", "milha", "nevoeiro", "nebelscheinwerfer",
            "antibrouillard"),
        LightId.DRL_L to listOf(
            "drl", "daytime", "running_light", "luz_diurna", "tagfahrlicht",
            "led_guide", "light_guide", "guia_de_luz"),
        LightId.DRL_R to listOf(
            "drl", "daytime", "running_light", "luz_diurna", "tagfahrlicht",
            "led_guide", "light_guide", "guia_de_luz"),
        LightId.TAIL_L to listOf(
            "taillight", "tail_light", "tail_lamp", "tail_position",
            "lanterna", "rucklicht", "feu_arriere", "piloto_trasero",
            "position_light", "posicao"),
        LightId.TAIL_R to listOf(
            "taillight", "tail_light", "tail_lamp", "tail_position",
            "lanterna", "rucklicht", "feu_arriere", "piloto_trasero",
            "position_light", "posicao"),
        LightId.BRAKE_L to listOf(
            "brake", "freio", "travão", "brems", "stop_light", "stoplight"),
        LightId.BRAKE_R to listOf(
            "brake", "freio", "travão", "brems", "stop_light", "stoplight"),
        LightId.BRAKE_LIGHT_TRUNK to listOf(
            "brake_light_trunk", "third_brake", "high_brake", "trunk_brake",
            "high_mount", "break_light"),
        LightId.PAINT to listOf(
            "carpaint", "car_paint", "paint", "pintura", "lack",
            "body_colour", "body_color"),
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

    // the rolling gear itself: a wheel, hub, tyre or brake disc is
    // never a lamp and never body paint, whatever else its name or
    // place suggests - the setas Polo's alloy finish is named
    // "Wheel | alloy finish (isolated)" and still came up lit salmon
    // in the import confirmation, because a channel's emissive
    // reached its instance through the material matching (see
    // PoloFilamentView.orderedMaterials). The veto here, in
    // cleanProfile and in the mapper is the belt to that fix's
    // braces: no profile, detected or hand-mapped, lights a wheel
    private val wheelGearWords = listOf(
        "wheel", "wheels", "hub", "rim", "rims", "aro", "aros", "roda",
        "rodas", "tyre", "tire", "pneu", "caliper", "breaks", "disc",
        "disco")

    /** Rolling gear by its own name, or locked by the model itself. */
    fun isWheelGear(material: ModelMaterial): Boolean =
        material.colourLocked ||
            named(tokenise(material.name), wheelGearWords)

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
        named(tokenise(material.name), keywords[LightId.PAINT] ?: emptyList())

    /** Trim/interior/glass/rubber by its own name: never the body paint. */
    private fun neverPaint(material: ModelMaterial): Boolean =
        material.colourLocked ||
            (!saysPaint(material) && named(tokenise(material.name), notPaintWords))

    /** Score one material against one fixed id; higher is surer. */
    private fun score(info: VehicleModelInfo, material: ModelMaterial,
                      id: LightId): Int {
        val bounds = info.bounds[material.index] ?: return 0
        if (bounds.triangles == 0) return 0
        var score = 0
        var kinds = 0
        val nameWords = tokenise(
            (listOf(material.name) + bounds.nodeNames).joinToString(" "))
        // a legacy lens kept for looks (the Polo's old fused atlas split) is not
        // the light itself; a profile can still assign it
        if ("_old" in material.name.lowercase()) return 0
        // rolling gear is not a lamp and not paint, full stop
        if (isWheelGear(material)) return 0
        // plastic, chrome, leather and friends are not paint, even when a
        // node above them mentions the painted panel they sit on
        if (id == LightId.PAINT && neverPaint(material)) return 0
        // lamp furniture with no emissive of its own is not the emitter
        if (id != LightId.PAINT &&
            material.emissive?.any { it > 0.02f } != true &&
            named(tokenise(material.name), notLampWords)) return 0
        // a declared emissive colour that cannot be this function vetoes
        // it outright: the red LED guide at the tail is not the DRL just
        // because both are called a light guide, and a white guide is
        // not the taillight. Colour alone never assigns (below), but a
        // colour that contradicts the function disqualifies it
        val declared = material.emissive
        if (id != LightId.PAINT && declared != null &&
            declared.any { it > 0.02f } && !colourFits(id, declared))
            return 0
        // a piece that names itself the trunk brake light is that id
        // alone, not the pair beside it
        if ((id == LightId.BRAKE_L || id == LightId.BRAKE_R) &&
            named(nameWords, keywords[LightId.BRAKE_LIGHT_TRUNK] ?: emptyList()))
            return 0
        // name semantics: the strongest single signal, still not enough alone
        val named = named(nameWords, keywords[id] ?: emptyList()) ||
            id.isTurn && named(nameWords, indicatorWords)
        if (named) { score += 40; kinds++ }
        // emissive colour: a light that declares it glows, in the function's colour
        val emissive = material.emissive
        if (emissive != null && emissive.any { it > 0.02f }) {
            score += 15; kinds++
            if (colourFits(id, emissive)) score += 15
        } else if (material.hasEmissiveTexture) {
            score += 8; kinds++
        }
        // place on the car, relative to the model's own bounds
        val front = (bounds.centreZ - info.minZ) / info.length.coerceAtLeast(0.001f)
        val height = (bounds.centreY - info.minY) / info.height.coerceAtLeast(0.001f)
        val side = abs(bounds.centreX) / (info.width / 2.0f).coerceAtLeast(0.001f)
        val place = when {
            id in LightId.FRONT && !id.isTurn ->
                front > 0.78f && height in 0.2f..0.8f
            id == LightId.TURN_FRONT_L || id == LightId.TURN_FRONT_R ->
                front > 0.78f && (side > 0.35f ||
                    (bounds.minX < -0.05f && bounds.maxX > 0.05f))
            id == LightId.TURN_REAR_L || id == LightId.TURN_REAR_R ->
                front < 0.22f && (side > 0.35f ||
                    (bounds.minX < -0.05f && bounds.maxX > 0.05f))
            id == LightId.BRAKE_LIGHT_TRUNK ->
                front < 0.22f && height > 0.55f && side < 0.45f
            id in LightId.REAR ->
                front < 0.22f && height in 0.25f..0.95f
            // body paint covers the car: many triangles, or a span that
            // runs the car's length or width. Triangles alone missed the
            // Polo's second paint (the black roof, 1,996 of them) by four
            id == LightId.PAINT -> bounds.triangles > 2000 ||
                bounds.maxZ - bounds.minZ >= info.length * 0.4f ||
                bounds.maxX - bounds.minX >= info.width * 0.7f
            else -> false
        }
        if (place) { score += 25; kinds++ }
        // a named paint that is opaque, unlit and carries its own colour is
        // paint even in a small piece (a mirror cap, a spoiler): the
        // material itself is the second kind of evidence
        if (id == LightId.PAINT && named && material.baseColour != null &&
            !material.alphaBlend &&
            material.emissive?.any { it > 0.02f } != true) {
            score += 10; kinds++
        }
        // the side an id claims must be the side the piece sits on
        // (left is +X); a piece spanning both sides is a fused pair
        // and scores for both, wearing both ids
        if (id.isLeft && bounds.maxX <= 0.0f) return 0
        if (id.isRight && bounds.minX >= 0.0f) return 0
        if (id.isTurn && bounds.minX < -0.05f && bounds.maxX > 0.05f &&
            !named) score -= 20
        // small, lamp-sized geometry; a whole body panel is not a lamp
        val span = maxOf(bounds.maxX - bounds.minX, bounds.maxY - bounds.minY,
            bounds.maxZ - bounds.minZ)
        if (id != LightId.PAINT && span < info.length * 0.45f) score += 5
        // colour alone, or name alone, never assigns: two kinds or nothing
        return if (kinds >= 2) score else 0
    }

    private fun colourFits(id: LightId, rgb: FloatArray): Boolean {
        val (r, g, b) = Triple(rgb[0], rgb[1], rgb[2])
        return when {
            id in LightId.FRONT && !id.isTurn ->
                r > 0.4f && g > 0.4f && b > 0.3f
            id == LightId.TAIL_L || id == LightId.TAIL_R ||
                id == LightId.BRAKE_L || id == LightId.BRAKE_R ||
                id == LightId.BRAKE_LIGHT_TRUNK ->
                r > 0.4f && g < r * 0.35f
            id.isTurn ->
                r > 0.4f && g in r * 0.15f..r * 0.65f && b < r * 0.3f
            else -> false
        }
    }

    /**
     * Detect a whole profile: each material goes to its best-scoring ids
     * when the score clears the bar, confidence from the score. Materials that
     * clear nothing stay unassigned.
     */
    fun detect(model: String, info: VehicleModelInfo): VehicleLightingProfile {
        val byId = HashMap<LightId, MutableList<Int>>()
        val confidence = HashMap<LightId, LightConfidence>()
        for (material in info.materials) {
            val scores = (LightId.ALL + LightId.PAINT)
                .map { it to score(info, material, it) }
                .filter { it.second >= 45 }
            val bestScore = scores.maxOfOrNull { it.second } ?: continue
            // One material often wears several ids in a fused model:
            // the white guide is both DRLs and both low beams at once,
            // the red guide is taillight and brake, the amber bar
            // blinks both sides. Assigning only the best left the other
            // controls dead on exactly the models that fuse their
            // optics, so every id that scores near the best shares it -
            // the controller arbitrates the shared emissive by whichever
            // channel is lit strongest. Paint never shares: a piece is
            // bodywork or it is a lamp.
            val paintScore = scores.firstOrNull {
                it.first == LightId.PAINT }?.second ?: 0
            val assigned = if (paintScore >= bestScore)
                scores.filter { it.first == LightId.PAINT }
            else scores.filter {
                it.first != LightId.PAINT &&
                    it.second >= 55 && it.second >= bestScore - 15
            }
            for ((id, s) in assigned) {
                byId.getOrPut(id) { ArrayList() }.add(material.index)
                val c = when {
                    s >= 75 -> LightConfidence.HIGH
                    s >= 58 -> LightConfidence.MEDIUM
                    else -> LightConfidence.LOW
                }
                val old = confidence[id]
                if (old == null || c.ordinal > old.ordinal) confidence[id] = c
            }
        }
        return VehicleLightingProfile(
            model,
            byId.map { (id, materials) ->
                LightAssignment(id, materials.sorted(),
                    confidence[id] ?: LightConfidence.LOW)
            },
        )
    }

    /**
     * A saved profile with the detection's old mistakes taken out.
     * Rolling gear leaves every set, paint and lamps alike, even from
     * a hand-mapped profile: no mapping the driver made on purpose
     * paints or lights the wheels, so a wheel in there is a leftover
     * from an older detection (or a config written against another
     * model's indices), not a choice. Trim/interior/glass/rubber
     * leave the paint set, so a profile saved while "lack" still
     * matched inside "black" stops painting the seats without a
     * reset; a paint set mapped by hand keeps everything else.
     */
    fun cleanProfile(profile: VehicleLightingProfile,
                     info: VehicleModelInfo): VehicleLightingProfile {
        var changed = false
        val cleaned = profile.assignments.mapNotNull { a ->
            val kept = a.materials.filter { index ->
                info.materials.getOrNull(index)?.let { material ->
                    !isWheelGear(material) &&
                        (a.id != LightId.PAINT || a.manual ||
                            !neverPaint(material))
                } ?: false
            }
            if (kept == a.materials) a
            else {
                changed = true
                if (kept.isEmpty()) null else a.copy(materials = kept)
            }
        }
        return if (changed) profile.copy(assignments = cleaned) else profile
    }
}
