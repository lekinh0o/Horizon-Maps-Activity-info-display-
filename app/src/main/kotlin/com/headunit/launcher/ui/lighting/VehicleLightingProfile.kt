package com.headunit.launcher.ui.lighting

import org.json.JSONArray
import org.json.JSONObject

/** Every optical function a vehicle model can wear, whatever the model is. */
enum class LightFunction(val key: String) {
    HEADLIGHT("headlight"), DRL("drl"), TAILLIGHT("taillight"), BRAKE("brake"),
    REVERSE("reverse"), FOG("fog"), INDICATOR_LEFT("indicator_left"),
    INDICATOR_RIGHT("indicator_right"), PAINT("paint"), NONE("none");

    companion object {
        fun of(key: String): LightFunction = entries.firstOrNull { it.key == key } ?: NONE
    }
}

enum class LightConfidence { HIGH, MEDIUM, LOW }

/**
 * One function's materials in one model: which material indices wear it, how
 * sure the detection was, and whether a person set it by hand in the editor
 * (manual always wins over detection and is never overwritten by it).
 */
data class LightAssignment(
    val function: LightFunction,
    val materials: List<Int>,
    val confidence: LightConfidence = LightConfidence.HIGH,
    val manual: Boolean = false,
)

/** The breathing effect's shape, per profile and per set it applies to. */
data class BreathingEffect(
    val durationSeconds: Double = 3.0,
    val minLevel: Float = 0.25f,
    val maxLevel: Float = 1.0f,
    val sets: List<LightFunction> = listOf(LightFunction.HEADLIGHT, LightFunction.TAILLIGHT),
)

/**
 * A vehicle's lighting profile: the mapping from functions to this model's
 * materials plus the effects, as JSON, saved per model without ever touching
 * the GLB. A new vehicle needs a new profile - detected, then corrected by
 * hand if need be - and no new code.
 *
 * {"model":"polo_mk6","lights":{"headlight":[8],"drl":[20],...},
 *  "confidence":{"headlight":"high",...},"manual":["fog"],
 *  "effects":{"breathing":{"duration":3.0,"min":0.25,"max":1.0,
 *                          "sets":["headlight","taillight"]}}}
 */
data class VehicleLightingProfile(
    val model: String,
    val assignments: List<LightAssignment>,
    val breathing: BreathingEffect = BreathingEffect(),
) {
    fun materialsOf(function: LightFunction): List<Int> =
        assignments.firstOrNull { it.function == function }?.materials ?: emptyList()

    fun functionOf(material: Int): LightFunction =
        assignments.firstOrNull { material in it.materials }?.function ?: LightFunction.NONE

    fun confidenceOf(function: LightFunction): LightConfidence? =
        assignments.firstOrNull { it.function == function }?.confidence

    /** The same profile with one material moved to [function] by hand (editor). */
    fun withMaterial(material: Int, function: LightFunction): VehicleLightingProfile {
        val next = assignments.map { a ->
            a.copy(materials = a.materials - material)
        }.filter { it.materials.isNotEmpty() }.toMutableList()
        if (function != LightFunction.NONE) {
            val i = next.indexOfFirst { it.function == function }
            if (i >= 0) next[i] = next[i].copy(
                materials = (next[i].materials + material).sorted(),
                confidence = LightConfidence.HIGH, manual = true)
            else next.add(LightAssignment(function, listOf(material), manual = true))
        }
        return copy(assignments = next)
    }

    fun toJson(): String {
        val lights = JSONObject()
        val confidence = JSONObject()
        val manual = JSONArray()
        for (a in assignments) {
            lights.put(a.function.key, JSONArray(a.materials))
            confidence.put(a.function.key, a.confidence.name.lowercase())
            if (a.manual) manual.put(a.function.key)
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
         * One material wears one function: when two semantics claim the
         * same piece, the surer status wins, then the function that stays
         * lit in ordinary use (position over brake, DRL over headlight),
         * because the controller writes one emissive per material.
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
                // material index -> the claim that won it so far
                val claims = HashMap<Int, Triple<LightFunction, LightConfidence, Int>>()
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
                fun claim(function: LightFunction, confidence: LightConfidence,
                          rank: Int, material: Int) {
                    if (function == LightFunction.PAINT &&
                        material in paintBlocked) return
                    val old = claims[material]
                    val wins = old == null || rank > old.third ||
                        rank == old.third &&
                        basePriority(function) > basePriority(old.first)
                    if (wins) claims[material] = Triple(function, confidence, rank)
                }

                fun addComponent(semantic: String, status: String, confidenceText: String,
                                 refs: List<Pair<String, Int>>) {
                    val function = functionOfSemantic(semantic) ?: return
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
                        resolve(name, index)?.let { claim(function, confidence, rank, it) }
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
                        claim(LightFunction.PAINT, LightConfidence.HIGH, 2, material)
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
                    for (material in nodeMaterials(
                            configLighting.optJSONObject("drl"),
                            "leftNodes", "rightNodes", "nodes"))
                        claim(LightFunction.DRL, LightConfidence.HIGH, 2, material)
                    for (material in nodeMaterials(
                            configLighting.optJSONObject("fog"), "nodes"))
                        claim(LightFunction.FOG, LightConfidence.HIGH, 2, material)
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

                val byFunction = claims.entries.groupBy({ it.value.first }, { it.key })
                val assignments = byFunction.map { (function, mats) ->
                    LightAssignment(function, mats.sorted(),
                        mats.mapNotNull { claims[it]?.second }
                            .maxByOrNull { it.ordinal } ?: LightConfidence.MEDIUM)
                }.sortedBy { it.function.ordinal }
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

        /** The processor's semantic names, in the app's functions. */
        private fun functionOfSemantic(semantic: String): LightFunction? {
            val s = semantic.lowercase().replace('-', '_').replace(' ', '_')
            val left = "left" in s || "esquerda" in s || s.endsWith("_l")
            val right = "right" in s || "direita" in s || s.endsWith("_r")
            return when {
                "brake" in s || "freio" in s || "stop_light" in s -> LightFunction.BRAKE
                "reverse" in s || "marcha_atras" in s -> LightFunction.REVERSE
                "fog" in s || "neblina" in s || "milha" in s -> LightFunction.FOG
                "drl" in s || "daytime" in s || "running_light" in s -> LightFunction.DRL
                "indicator" in s || "turn" in s || "blinker" in s || "seta" in s ||
                    "pisca" in s -> when {
                        left && !right -> LightFunction.INDICATOR_LEFT
                        right && !left -> LightFunction.INDICATOR_RIGHT
                        else -> null // an unsided pair is the editor's to split
                    }
                "taillight" in s || "tail" in s || "position" in s ||
                    "lanterna" in s || "rear" in s -> LightFunction.TAILLIGHT
                "headlight" in s || "headlamp" in s || "low_beam" in s ||
                    "high_beam" in s || "farol" in s || "projector" in s ->
                    LightFunction.HEADLIGHT
                "paint" in s || "pintura" in s || "body_colour" in s ||
                    "body_color" in s -> LightFunction.PAINT
                else -> LightFunction.of(s).takeIf { it != LightFunction.NONE }
            }
        }

        /** Which function keeps a shared material, all else equal. */
        private fun basePriority(function: LightFunction): Int = when (function) {
            LightFunction.TAILLIGHT -> 7
            LightFunction.DRL -> 6
            LightFunction.HEADLIGHT -> 5
            LightFunction.FOG -> 4
            LightFunction.INDICATOR_LEFT, LightFunction.INDICATOR_RIGHT -> 3
            LightFunction.REVERSE -> 2
            LightFunction.BRAKE -> 1
            LightFunction.PAINT -> 0
            LightFunction.NONE -> -1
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
                    .mapNotNull { functionOfSemantic(setsJson.optString(it)) }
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
            val assignments = lights.keys().asSequence().mapNotNull { key ->
                val function = LightFunction.of(key)
                if (function == LightFunction.NONE) null else {
                    val arr = lights.optJSONArray(key) ?: JSONArray()
                    LightAssignment(
                        function,
                        (0 until arr.length()).map { arr.optInt(it) },
                        when (confidence.optString(key)) {
                            "medium" -> LightConfidence.MEDIUM
                            "low" -> LightConfidence.LOW
                            else -> LightConfidence.HIGH
                        },
                        key in manualKeys,
                    )
                }
            }.filter { it.materials.isNotEmpty() }.toList()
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
                    else (0 until sets.length()).map { LightFunction.of(sets.optString(it)) },
                ),
            )
        } catch (e: Throwable) {
            null
        }
    }
}
