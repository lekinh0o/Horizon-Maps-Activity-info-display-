package com.headunit.launcher.ui.lighting

import org.json.JSONArray
import org.json.JSONObject

/**
 * The fixed lighting ids: one per optical set and side, the same fifteen
 * on every vehicle, whatever the model is. A profile maps these ids to
 * that model's materials; nothing else is a light. [PAINT] rides along
 * for the body colour and [NONE] is the editor's "unassigned" - neither
 * is one of the fifteen, and neither appears in the template.
 *
 * [label] is the English source string the menus translate; the id's
 * [key] is what profiles, preferences and the template carry.
 */
enum class LightId(val key: String, val label: String) {
    DRL_L("drl_l", "DRL left"), DRL_R("drl_r", "DRL right"),
    HIGH_BEAM_L("high_beam_l", "High beam left"),
    HIGH_BEAM_R("high_beam_r", "High beam right"),
    LOW_BEAM_L("low_beam_l", "Low beam left"),
    LOW_BEAM_R("low_beam_r", "Low beam right"),
    TURN_FRONT_L("turn_front_l", "Front indicator left"),
    TURN_FRONT_R("turn_front_r", "Front indicator right"),
    BRAKE_L("brake_l", "Brake light left"),
    BRAKE_R("brake_r", "Brake light right"),
    TAIL_L("tail_l", "Taillight left"), TAIL_R("tail_r", "Taillight right"),
    TURN_REAR_L("turn_rear_l", "Rear indicator left"),
    TURN_REAR_R("turn_rear_r", "Rear indicator right"),
    BRAKE_LIGHT_TRUNK("brake_light_trunk", "Trunk brake light"),
    PAINT("paint", "Paint"), NONE("none", "Off");

    /** Left is +X in the models as authored; the trunk light is centred. */
    val isLeft: Boolean get() = key.endsWith("_l")
    val isRight: Boolean get() = key.endsWith("_r")
    val isTurn: Boolean get() = key.startsWith("turn_")
    val isFront: Boolean get() = this in FRONT
    val isRear: Boolean get() = this in REAR

    companion object {
        /**
         * The blank template the editor offers for download: the fifteen
         * fixed ids with no materials yet, ready to fill with a model's
         * material indices and import back as a profile.
         */
        fun templateJson(): String {
            val lights = JSONObject()
            for (id in LightId.ALL) lights.put(id.key, JSONArray())
            return JSONObject()
                .put("model", "nome_do_modelo")
                .put("lights", lights)
                .toString()
        }

        /** The fifteen fixed ids, in menu order. */
        val ALL: List<LightId> = entries.filter { it != PAINT && it != NONE }
        val FRONT: List<LightId> = listOf(DRL_L, DRL_R, HIGH_BEAM_L,
            HIGH_BEAM_R, LOW_BEAM_L, LOW_BEAM_R, TURN_FRONT_L, TURN_FRONT_R)
        val REAR: List<LightId> = listOf(BRAKE_L, BRAKE_R, TAIL_L, TAIL_R,
            TURN_REAR_L, TURN_REAR_R, BRAKE_LIGHT_TRUNK)

        fun of(key: String): LightId =
            entries.firstOrNull { it.key == key } ?: NONE

        /**
         * A pre-ids function name as the fixed ids it covered, so a
         * profile saved before the fifteen ids migrates whole: the old
         * headlight was both beams on both sides, the old brake the two
         * lamps and the trunk light, an old indicator its side's front
         * and rear. Fog folds into the low beams (the bumper lamp the
         * low beam now wears); reverse has no id and is dropped.
         */
        fun expandLegacy(key: String): List<LightId> = when (key) {
            "headlight" -> listOf(HIGH_BEAM_L, HIGH_BEAM_R,
                LOW_BEAM_L, LOW_BEAM_R)
            "drl" -> listOf(DRL_L, DRL_R)
            "taillight" -> listOf(TAIL_L, TAIL_R)
            "brake" -> listOf(BRAKE_L, BRAKE_R, BRAKE_LIGHT_TRUNK)
            "fog" -> listOf(LOW_BEAM_L, LOW_BEAM_R)
            "indicator_left" -> listOf(TURN_FRONT_L, TURN_REAR_L)
            "indicator_right" -> listOf(TURN_FRONT_R, TURN_REAR_R)
            "paint" -> listOf(PAINT)
            else -> listOf(of(key)).filter { it != NONE }
        }
    }
}

/**
 * The conjugated options: one row that sets every id in the set at once.
 * A group holds no state of its own - picking its mode or intensity
 * writes each member id, and the individual rows below can then move
 * one side alone. Its row shows the members' common value, or "Mixed"
 * when they differ.
 */
enum class LightGroup(val key: String, val label: String,
                      val ids: List<LightId>) {
    HAZARD("hazard", "Hazard lights", listOf(
        LightId.TURN_FRONT_L, LightId.TURN_FRONT_R,
        LightId.TURN_REAR_L, LightId.TURN_REAR_R)),
    HIGH_BEAMS("high_beams", "High beams (left + right)",
        listOf(LightId.HIGH_BEAM_L, LightId.HIGH_BEAM_R)),
    LOW_BEAMS("low_beams", "Low beams (left + right)",
        listOf(LightId.LOW_BEAM_L, LightId.LOW_BEAM_R)),
    DRL("drl", "DRL (left + right)",
        listOf(LightId.DRL_L, LightId.DRL_R)),
    BRAKES("brakes", "Brake lights", listOf(
        LightId.BRAKE_L, LightId.BRAKE_R, LightId.BRAKE_LIGHT_TRUNK)),
    TAILS("tails", "Taillights (left + right)",
        listOf(LightId.TAIL_L, LightId.TAIL_R)),
    TURN_LEFT("turn_left", "Left indicators",
        listOf(LightId.TURN_FRONT_L, LightId.TURN_REAR_L)),
    TURN_RIGHT("turn_right", "Right indicators",
        listOf(LightId.TURN_FRONT_R, LightId.TURN_REAR_R)),
}

enum class LightConfidence { HIGH, MEDIUM, LOW }

/**
 * One id's materials in one model: which material indices wear it, how
 * sure the detection was, and whether a person set it by hand in the editor
 * (manual always wins over detection and is never overwritten by it).
 */
data class LightAssignment(
    val id: LightId,
    val materials: List<Int>,
    val confidence: LightConfidence = LightConfidence.HIGH,
    val manual: Boolean = false,
)

/** The breathing effect's shape, per profile and per set it applies to. */
data class BreathingEffect(
    val durationSeconds: Double = 3.0,
    val minLevel: Float = 0.25f,
    val maxLevel: Float = 1.0f,
    val sets: List<LightId> = listOf(LightId.LOW_BEAM_L, LightId.LOW_BEAM_R,
        LightId.HIGH_BEAM_L, LightId.HIGH_BEAM_R,
        LightId.TAIL_L, LightId.TAIL_R),
)

/**
 * A vehicle's lighting profile: the mapping from the fifteen fixed ids
 * to this model's materials plus the effects, as JSON, saved per model
 * without ever touching the GLB. A new vehicle needs a new profile -
 * detected, then corrected by hand if need be - and no new code. One
 * material may wear several ids (the fused optics of imported models:
 * one white guide is both DRLs), so assignments may overlap; paint
 * never overlaps a light.
 *
 * {"model":"polo_mk6","lights":{"low_beam_l":[8],"drl_l":[20],...},
 *  "confidence":{"low_beam_l":"high",...},"manual":["drl_l"],
 *  "effects":{"breathing":{"duration":3.0,"min":0.25,"max":1.0,
 *                          "sets":["low_beam_l","tail_l"]}}}
 *
 * A profile saved before the fixed ids (headlight/drl/taillight/brake/
 * fog/indicator_left/indicator_right keys) still loads: each old key
 * expands to the ids it covered (see [LightId.expandLegacy]) and the
 * next save writes only the fifteen ids.
 */
data class VehicleLightingProfile(
    val model: String,
    val assignments: List<LightAssignment>,
    val breathing: BreathingEffect = BreathingEffect(),
) {
    fun materialsOf(id: LightId): List<Int> =
        assignments.firstOrNull { it.id == id }?.materials ?: emptyList()

    fun idOf(material: Int): LightId =
        assignments.firstOrNull { material in it.materials }?.id ?: LightId.NONE

    /** Every id one material wears (fused optics wear several). */
    fun idsOf(material: Int): List<LightId> =
        assignments.filter { material in it.materials }.map { it.id }

    fun confidenceOf(id: LightId): LightConfidence? =
        assignments.firstOrNull { it.id == id }?.confidence

    /**
     * The same profile with one material assigned to [id] by hand
     * (editor). Lights may share a material, so assigning one id keeps
     * the others it already wears; paint never shares, so assigning
     * paint takes the material off every light and assigning a light
     * takes it off the paint. [LightId.NONE] unassigns it everywhere.
     */
    fun withMaterial(material: Int, id: LightId): VehicleLightingProfile {
        val next = assignments.map { a ->
            val strip = id == LightId.NONE ||
                (id == LightId.PAINT && a.id != LightId.PAINT) ||
                (id != LightId.PAINT && a.id == LightId.PAINT)
            if (strip) a.copy(materials = a.materials - material) else a
        }.filter { it.materials.isNotEmpty() }.toMutableList()
        if (id != LightId.NONE) {
            val i = next.indexOfFirst { it.id == id }
            if (i >= 0) next[i] = next[i].copy(
                materials = (next[i].materials + material).distinct().sorted(),
                confidence = LightConfidence.HIGH, manual = true)
            else next.add(LightAssignment(id, listOf(material), manual = true))
        }
        return copy(assignments = next)
    }

    fun toJson(): String {
        val lights = JSONObject()
        val confidence = JSONObject()
        val manual = JSONArray()
        for (a in assignments) {
            lights.put(a.id.key, JSONArray(a.materials))
            confidence.put(a.id.key, a.confidence.name.lowercase())
            if (a.manual) manual.put(a.id.key)
        }
        val breathingJson = JSONObject()
            .put("duration", breathing.durationSeconds)
            .put("min", breathing.minLevel.toDouble())
            .put("max", breathing.maxLevel.toDouble())
            .put("sets", JSONArray(breathing.sets.map { it.key }))
        return JSONObject()
            .put("model", model)
            .put("lights", lights)
            .put("confidence", confidence)
            .put("manual", manual)
            .put("effects", JSONObject().put("breathing", breathingJson))
            .toString()
    }

    /** What a processor profile converted to, or why it didn't. */
    data class ProcessorImport(
        val profile: VehicleLightingProfile,
        /** A named or indexed material this model doesn't have. */
        val badMaterial: Boolean = false,
    )

    companion object {
        /**
         * The blank template the editor offers for download: the fifteen
         * fixed ids with no materials yet, ready to fill with a model's
         * material indices and import back as a profile.
         */
        fun templateJson(): String {
            val lights = JSONObject()
            for (id in LightId.ALL) lights.put(id.key, JSONArray())
            return JSONObject()
                .put("model", "nome_do_modelo")
                .put("lights", lights)
                .toString()
        }

        /**
         * The descriptive profile the GLB processor writes
         * (docs/vehicle-glb-processor.md): components with a semantic, a
         * status and the material they wear, plus the pendências it could
         * not map. Converted here to the app's own profile, checked against
         * [materials], the model in force: a material is found by name
         * first (the index only breaks a tie between same-named materials),
         * so a profile prepared against a reordered GLB still binds to the
         * right pieces, and a name this model doesn't have refuses the
         * whole file rather than wearing another car's mapping.
         *
         * A component the processor left as manual mapping is skipped, never
         * guessed; a candidate enters at the confidence its status earns.
         * A semantic names fixed ids (sided when it says a side, the pair
         * when it doesn't), and one material may wear several ids - the
         * fused guide that is DRL and low beam at once keeps both, the
         * controller arbitrating the shared emissive by the strongest
         * lit id. Paint alone never shares: a piece claimed as paint and
         * as a light keeps whichever claim was surer, the light on a tie.
         *
         * Null when the file is not a processor profile at all; a profile
         * with no assignments when it is one but nothing in it is mapped
         * yet, so the caller can say so instead of calling it invalid.
         */
        fun fromProcessorJson(text: String, materials: List<ModelMaterial>,
                              nodeMaterial: Map<String, Int> = emptyMap()):
            ProcessorImport? = try {
            val root = JSONObject(text)
            val recognised = root.optJSONArray("components") != null ||
                root.optJSONObject("materialControls") != null ||
                root.optJSONArray("manualMappingRequired") != null ||
                (root.optJSONObject("vehicle") != null &&
                    root.optJSONObject("scene") != null) ||
                // the lighting config the processor now writes beside the
                // GLB (profileVersion 2): colour isolation by material
                // name, DRL/fog pieces by node name, low beam as KHR spots
                root.optJSONObject("colorIsolation") != null ||
                root.optJSONObject("lighting")?.let {
                    it.has("lowBeam") || it.has("drl") || it.has("fog")
                } == true
            if (!recognised) null else {
                // material index -> the ids claimed for it so far, each
                // with the surest confidence and rank that claimed it
                val claims = HashMap<Int,
                    MutableMap<LightId, Pair<LightConfidence, Int>>>()
                // a profile describing a model with another material count
                // was prepared for another car, however generic its names
                val sceneMaterials = root.optJSONObject("scene")
                    ?.optInt("materials", 0) ?: 0
                var bad = sceneMaterials > 0 && sceneMaterials != materials.size

                fun resolve(name: String, index: Int): Int? {
                    val wanted = name.trim()
                    if (wanted.isNotEmpty()) {
                        val named = materials.filter { it.name.equals(wanted, true) }
                        return when {
                            named.any { it.index == index } -> index
                            named.size == 1 -> named[0].index
                            else -> { bad = true; null }
                        }
                    }
                    if (index < 0) return null
                    if (materials.none { it.index == index }) { bad = true; return null }
                    return index
                }

                // materials the config locks away from the body colour
                // (wheels, tyres, brakes): no claim may paint them, and
                // a paint claim naming one is the config contradicting
                // itself, so it is dropped rather than obeyed
                val paintBlocked = HashSet<Int>()
                fun claim(id: LightId, confidence: LightConfidence,
                          rank: Int, material: Int) {
                    if (id == LightId.PAINT && material in paintBlocked) return
                    val mine = claims.getOrPut(material) { HashMap() }
                    val old = mine[id]
                    if (old == null || rank > old.second)
                        mine[id] = confidence to rank
                }

                fun addComponent(semantic: String, status: String, confidenceText: String,
                                 refs: List<Pair<String, Int>>) {
                    val ids = idsOfSemantic(semantic).ifEmpty { return }
                    val st = status.lowercase()
                    if ("manual_mapping" in st || st == "manual" || "pending" in st ||
                        "not_found" in st || "rejected" in st || "unmapped" in st ||
                        "unknown" in st || "missing" in st || "absent" in st)
                        return // a pendência, not a mapping
                    val confidence = when {
                        confidenceText.isNotEmpty() -> when (confidenceText.lowercase()) {
                            "high", "alta" -> LightConfidence.HIGH
                            "medium", "média", "media" -> LightConfidence.MEDIUM
                            else -> LightConfidence.LOW
                        }
                        "unconfirm" in st -> LightConfidence.LOW
                        "candidate" in st || "shared" in st || "suggest" in st ->
                            LightConfidence.MEDIUM
                        st.isEmpty() || "confirm" in st || "identif" in st ||
                            "mapped" in st || "detect" in st || "exact" in st ->
                            LightConfidence.HIGH
                        else -> LightConfidence.MEDIUM // a status we don't know
                    }
                    val rank = when (confidence) {
                        LightConfidence.HIGH -> 2
                        LightConfidence.MEDIUM -> 1
                        LightConfidence.LOW -> 0
                    }
                    for ((name, index) in refs)
                        resolve(name, index)?.let { material ->
                            for (id in ids) claim(id, confidence, rank, material)
                        }
                }

                fun refsOf(obj: JSONObject): List<Pair<String, Int>> {
                    val refs = ArrayList<Pair<String, Int>>()
                    val name = obj.optString("materialName",
                        obj.optString("material_name",
                            (obj.opt("material") as? String) ?: ""))
                    val index = when {
                        obj.has("materialIndex") -> obj.optInt("materialIndex", -1)
                        obj.has("material_index") -> obj.optInt("material_index", -1)
                        else -> -1
                    }
                    if (name.isNotBlank() || index >= 0) refs.add(name to index)
                    val many = obj.optJSONArray("materials")
                    if (many != null) for (i in 0 until many.length()) {
                        val entry = many.opt(i)
                        when (entry) {
                            is Number -> refs.add("" to entry.toInt())
                            is String -> refs.add(entry to -1)
                            is JSONObject -> refs.addAll(refsOf(entry).ifEmpty {
                                listOf(entry.optString("name", "") to
                                    entry.optInt("index", -1))
                            })
                        }
                    }
                    return refs
                }

                // the profileVersion 2 lighting config, converted with
                // the same claim machinery: paint and locked wheel
                // materials by name, DRL/fog pieces by the node names
                // they wear. The low beam arrives as KHR spot lights,
                // which name no material - detection fills the headlight
                // channel, and the view drives the beam itself
                val isolation = root.optJSONObject("colorIsolation")
                if (isolation != null) {
                    fun namedMaterials(key: String): List<Int> {
                        val arr = isolation.optJSONArray(key) ?: return emptyList()
                        return (0 until arr.length()).mapNotNull {
                            resolve(arr.optString(it), -1)
                        }
                    }
                    paintBlocked.addAll(namedMaterials("wheelMaterials"))
                    for (material in namedMaterials("bodyPaintMaterials"))
                        claim(LightId.PAINT, LightConfidence.HIGH, 2, material)
                }
                val configLighting = root.optJSONObject("lighting")
                if (configLighting != null) {
                    fun nodeMaterials(obj: JSONObject?, vararg keys: String):
                            List<Int> {
                        if (obj == null) return emptyList()
                        val out = ArrayList<Int>()
                        for (key in keys) {
                            val arr = obj.optJSONArray(key) ?: continue
                            for (i in 0 until arr.length()) {
                                val node = arr.optString(i)
                                val material = nodeMaterial[node]
                                if (material == null) bad = true
                                else out.add(material)
                            }
                        }
                        return out
                    }
                    val drlConfig = configLighting.optJSONObject("drl")
                    for (material in nodeMaterials(drlConfig, "leftNodes"))
                        claim(LightId.DRL_L, LightConfidence.HIGH, 2, material)
                    for (material in nodeMaterials(drlConfig, "rightNodes"))
                        claim(LightId.DRL_R, LightConfidence.HIGH, 2, material)
                    for (material in nodeMaterials(drlConfig, "nodes")) {
                        claim(LightId.DRL_L, LightConfidence.HIGH, 2, material)
                        claim(LightId.DRL_R, LightConfidence.HIGH, 2, material)
                    }
                    // the fog pieces fold into the low beams, as everywhere
                    for (material in nodeMaterials(
                            configLighting.optJSONObject("fog"), "nodes")) {
                        claim(LightId.LOW_BEAM_L, LightConfidence.HIGH, 2, material)
                        claim(LightId.LOW_BEAM_R, LightConfidence.HIGH, 2, material)
                    }
                }

                val components = root.optJSONArray("components")
                if (components != null) for (i in 0 until components.length()) {
                    val c = components.optJSONObject(i) ?: continue
                    addComponent(
                        c.optString("semantic", c.optString("function",
                            c.optString("component", c.optString("name", "")))),
                        c.optString("status", ""),
                        c.optString("confidence", ""),
                        refsOf(c),
                    )
                }
                // a descriptive "lights" map: semantic -> the piece that wears
                // it (the app's own format is semantic -> bare indices, and
                // never reaches here)
                val lights = root.optJSONObject("lights")
                if (lights != null) for (key in lights.keys()) {
                    val value = lights.optJSONObject(key)
                    if (value != null) addComponent(key,
                        value.optString("status", ""),
                        value.optString("confidence", ""), refsOf(value))
                }
                // no components at all: the emissive materials the
                // processor found, by the use it suggested for each. With
                // components present their pendências stay pendências -
                // this fallback never resurrects a manual mapping
                if (claims.isEmpty() && !bad &&
                    (components == null || components.length() == 0)) {
                    val emissive = root.optJSONObject("materialControls")
                        ?.optJSONArray("existingEmissiveMaterials")
                    if (emissive != null) for (i in 0 until emissive.length()) {
                        val m = emissive.optJSONObject(i) ?: continue
                        val use = m.optString("suggestedUse",
                            m.optString("function", m.optString("semantic", "")))
                        addComponent(use, "candidate", "", listOf(
                            m.optString("name", "") to m.optInt("index", -1)))
                    }
                }

                // paint never shares a piece with a light: the surer
                // claim keeps it, the light on a tie
                for ((_, mine) in claims) {
                    val paint = mine[LightId.PAINT] ?: continue
                    val lightRank = mine.entries
                        .filter { it.key != LightId.PAINT }
                        .maxOfOrNull { it.value.second } ?: continue
                    if (paint.second > lightRank)
                        mine.keys.retainAll(setOf(LightId.PAINT))
                    else mine.remove(LightId.PAINT)
                }
                val byId = HashMap<LightId, MutableList<Int>>()
                for ((material, mine) in claims)
                    for (id in mine.keys)
                        byId.getOrPut(id) { ArrayList() }.add(material)
                val assignments = byId.map { (id, mats) ->
                    LightAssignment(id, mats.sorted(),
                        mats.mapNotNull { claims[it]?.get(id)?.first }
                            .maxByOrNull { it.ordinal } ?: LightConfidence.MEDIUM)
                }.sortedBy { it.id.ordinal }
                val vehicle = root.optJSONObject("vehicle")
                val title = vehicle?.optString("title", "")?.takeIf { it.isNotBlank() }
                    ?: vehicle?.optString("name", "")?.takeIf { it.isNotBlank() }
                    ?: root.optString("model", "vehicle")
                ProcessorImport(
                    VehicleLightingProfile(
                        title,
                        assignments,
                        processorBreathing(root),
                    ),
                    bad,
                )
            }
        } catch (e: Throwable) {
            null
        }

        /**
         * The processor's semantic names as fixed ids: sided when the
         * name says a side, the pair (or the four, for indicators and
         * generic headlights) when it doesn't. Empty for a semantic
         * with no id - reverse above all - which stays unmapped for
         * the editor rather than guessed onto a lamp it isn't.
         */
        private fun idsOfSemantic(semantic: String): List<LightId> {
            val s = semantic.lowercase().replace('-', '_').replace(' ', '_')
            val left = "left" in s || "esquerda" in s || s.endsWith("_l")
            val right = "right" in s || "direita" in s || s.endsWith("_r")
            fun pair(l: LightId, r: LightId): List<LightId> = when {
                left && !right -> listOf(l)
                right && !left -> listOf(r)
                else -> listOf(l, r)
            }
            return when {
                "trunk" in s || "third_brake" in s || "high_mount" in s ||
                    "brake_light_trunk" in s -> listOf(LightId.BRAKE_LIGHT_TRUNK)
                "brake" in s || "freio" in s || "stop_light" in s ->
                    pair(LightId.BRAKE_L, LightId.BRAKE_R)
                "reverse" in s || "marcha_atras" in s -> emptyList()
                "fog" in s || "neblina" in s || "milha" in s ->
                    pair(LightId.LOW_BEAM_L, LightId.LOW_BEAM_R)
                "drl" in s || "daytime" in s || "running_light" in s ->
                    pair(LightId.DRL_L, LightId.DRL_R)
                "indicator" in s || "turn" in s || "blinker" in s ||
                    "seta" in s || "pisca" in s -> when {
                        "front" in s || "dianteir" in s ->
                            pair(LightId.TURN_FRONT_L, LightId.TURN_FRONT_R)
                        "rear" in s || "traseir" in s ->
                            pair(LightId.TURN_REAR_L, LightId.TURN_REAR_R)
                        left && !right -> listOf(
                            LightId.TURN_FRONT_L, LightId.TURN_REAR_L)
                        right && !left -> listOf(
                            LightId.TURN_FRONT_R, LightId.TURN_REAR_R)
                        else -> LightGroup.HAZARD.ids
                    }
                "high_beam" in s || "farol_alto" in s ->
                    pair(LightId.HIGH_BEAM_L, LightId.HIGH_BEAM_R)
                "low_beam" in s || "farol_baixo" in s ->
                    pair(LightId.LOW_BEAM_L, LightId.LOW_BEAM_R)
                "taillight" in s || "tail" in s || "position" in s ||
                    "lanterna" in s || "rear" in s ->
                    pair(LightId.TAIL_L, LightId.TAIL_R)
                "headlight" in s || "headlamp" in s || "farol" in s ||
                    "projector" in s -> when {
                        left && !right -> listOf(
                            LightId.HIGH_BEAM_L, LightId.LOW_BEAM_L)
                        right && !left -> listOf(
                            LightId.HIGH_BEAM_R, LightId.LOW_BEAM_R)
                        else -> listOf(LightId.HIGH_BEAM_L, LightId.HIGH_BEAM_R,
                            LightId.LOW_BEAM_L, LightId.LOW_BEAM_R)
                    }
                "paint" in s || "pintura" in s || "body_colour" in s ||
                    "body_color" in s -> listOf(LightId.PAINT)
                else -> LightId.expandLegacy(s)
            }
        }

        /** The breathing shape the processor suggested, kept in sane bounds. */
        private fun processorBreathing(root: JSONObject): BreathingEffect {
            val b = root.optJSONObject("materialControls")?.optJSONObject("breathing")
                ?: root.optJSONObject("breathing")
                ?: root.optJSONObject("effects")?.optJSONObject("breathing")
                ?: return BreathingEffect()
            // a breathing the processor declared off was never authored;
            // the app's own default shape stands instead of its numbers
            if (b.has("enabled") && !b.optBoolean("enabled", true))
                return BreathingEffect()
            fun number(vararg keys: String, fallback: Double): Double {
                for (key in keys) if (b.has(key)) return b.optDouble(key, fallback)
                return fallback
            }
            val min = number("suggestedMinimumIntensity", "minimumIntensity",
                "minIntensity", "min", fallback = 0.25).coerceIn(0.0, 0.95)
            val max = number("suggestedMaximumIntensity", "maximumIntensity",
                "maxIntensity", "max", fallback = 1.0).coerceIn(min + 0.05, 1.5)
            val setsJson = b.optJSONArray("sets") ?: b.optJSONArray("functions")
            val sets = if (setsJson == null) BreathingEffect().sets
                else (0 until setsJson.length())
                    .flatMap { idsOfSemantic(setsJson.optString(it)) }
                    .distinct().ifEmpty { BreathingEffect().sets }
            return BreathingEffect(
                number("suggestedCycleSeconds", "cycleSeconds", "durationSeconds",
                    "duration", fallback = 3.0).coerceIn(0.5, 10.0),
                min.toFloat(), max.toFloat(), sets,
            )
        }

        fun fromJson(text: String): VehicleLightingProfile? = try {
            val root = JSONObject(text)
            val lights = root.optJSONObject("lights") ?: JSONObject()
            val confidence = root.optJSONObject("confidence") ?: JSONObject()
            val manual = root.optJSONArray("manual") ?: JSONArray()
            val manualKeys = (0 until manual.length()).map { manual.optString(it) }.toSet()
            // a key is a fixed id, or a pre-ids function expanding to
            // the ids it covered; ids reached twice (an old fog beside
            // a new low_beam_l) merge, materials unioned
            val expanded = ArrayList<LightAssignment>()
            for (key in lights.keys()) {
                val arr = lights.optJSONArray(key) ?: continue
                val mats = (0 until arr.length()).map { arr.optInt(it) }
                if (mats.isEmpty()) continue
                val conf = when (confidence.optString(key)) {
                    "medium" -> LightConfidence.MEDIUM
                    "low" -> LightConfidence.LOW
                    else -> LightConfidence.HIGH
                }
                for (id in LightId.expandLegacy(key))
                    expanded.add(LightAssignment(id, mats, conf,
                        key in manualKeys || id.key in manualKeys))
            }
            val assignments = expanded.groupBy { it.id }
                .map { (id, group) ->
                    LightAssignment(id,
                        group.flatMap { it.materials }.distinct().sorted(),
                        group.maxByOrNull { it.confidence.ordinal }!!.confidence,
                        group.any { it.manual })
                }.sortedBy { it.id.ordinal }
            val b = root.optJSONObject("effects")?.optJSONObject("breathing")
            val sets = b?.optJSONArray("sets")
            VehicleLightingProfile(
                root.optString("model", "vehicle"),
                assignments,
                BreathingEffect(
                    b?.optDouble("duration", 3.0) ?: 3.0,
                    (b?.optDouble("min", 0.25) ?: 0.25).toFloat(),
                    (b?.optDouble("max", 1.0) ?: 1.0).toFloat(),
                    if (sets == null) BreathingEffect().sets
                    else (0 until sets.length())
                        .flatMap { LightId.expandLegacy(sets.optString(it)) }
                        .distinct().ifEmpty { BreathingEffect().sets },
                ),
            )
        } catch (e: Throwable) {
            null
        }
    }
}
