package com.headunit.launcher.ui.lighting

/**
 * The manual editor's logic, apart from any screen: given a model's analysis
 * and the profile in force (detected, or the saved one), it lists the
 * candidate materials, moves a material to a function, and hands back the
 * profile to save. The GLB is never altered - the mapping lives in the
 * profile JSON alone, per model.
 */
class VehicleLightingEditor(
    val info: VehicleModelInfo,
    detected: VehicleLightingProfile,
    saved: VehicleLightingProfile?,
) {
    /** The profile in force: the saved one when there is one, else detection. */
    var profile: VehicleLightingProfile = saved ?: detected
        private set

    private val detectedProfile: VehicleLightingProfile = detected

    /** Materials worth offering: detected, emissive, or lamp-sized at an end. */
    fun candidates(): List<ModelMaterial> = VehicleLightDetector.candidates(info, profile)

    fun functionOf(material: Int): LightFunction = profile.functionOf(material)

    /** Assign one material to a function (or NONE to unassign); returns the profile to save. */
    fun assign(material: Int, function: LightFunction): VehicleLightingProfile {
        profile = profile.withMaterial(material, function)
        return profile
    }

    /** Back to pure detection, forgetting every manual assignment. */
    fun resetToDetected(): VehicleLightingProfile {
        profile = detectedProfile
        return profile
    }

    /** Detection status per function, for the editor's list. */
    fun status(): List<Pair<LightFunction, LightConfidence?>> =
        LightFunction.entries
            .filter { it != LightFunction.NONE }
            .map { it to profile.confidenceOf(it) }
}
