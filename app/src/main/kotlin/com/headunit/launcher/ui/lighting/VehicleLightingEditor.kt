package com.headunit.launcher.ui.lighting

/**
 * The manual editor's logic, apart from any screen: given a model's analysis
 * and the profile in force (detected, or the saved one), it lists the
 * candidate materials, assigns a material to a fixed id, and hands back the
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

    fun idOf(material: Int): LightId = profile.idOf(material)

    /** Assign one material to an id (or NONE to unassign); returns the profile to save. */
    fun assign(material: Int, id: LightId): VehicleLightingProfile {
        profile = profile.withMaterial(material, id)
        return profile
    }

    /** Back to pure detection, forgetting every manual assignment. */
    fun resetToDetected(): VehicleLightingProfile {
        profile = detectedProfile
        return profile
    }

    /** Detection status per fixed id, for the editor's list. */
    fun status(): List<Pair<LightId, LightConfidence?>> =
        LightId.ALL.map { it to profile.confidenceOf(it) }
}
