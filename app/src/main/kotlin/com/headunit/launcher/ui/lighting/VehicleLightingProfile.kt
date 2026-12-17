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

    companion object {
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
