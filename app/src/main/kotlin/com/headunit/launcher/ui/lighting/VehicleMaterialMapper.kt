package com.headunit.launcher.ui.lighting

import com.google.android.filament.MaterialInstance

/**
 * Turns a profile into live channels: the gltfio material instances, in GLB
 * material order, grouped by the fixed id the profile assigns them. An
 * id the model has no material for gets an empty channel - the control
 * simply has nothing to light on that vehicle, and no auxiliary geometry or
 * body-wide glow is faked in its place. Paint, glass, chrome and textures are
 * never touched here; only the assigned materials' emissiveFactor moves.
 */
object VehicleMaterialMapper {

    /**
     * [instances] is in GLB material order, null where no instance
     * could be matched to that material by name - a null is skipped,
     * never replaced by another material's instance. [excluded]
     * holds the rolling-gear indices: whatever a profile says, a
     * wheel is bound to no channel and takes no body colour.
     */
    fun bind(controller: VehicleLightingController, profile: VehicleLightingProfile,
             instances: Array<MaterialInstance?>,
             excluded: Set<Int> = emptySet()) {
        fun mats(id: LightId): Array<MaterialInstance> =
            profile.materialsOf(id)
                .filter { it in instances.indices && it !in excluded }
                .mapNotNull { instances[it] }
                .toTypedArray()
        controller.bind(LightId.ALL.associateWith { mats(it) })
        controller.setBreathingEffect(profile.breathing)
    }

    /** The paint materials, for the colour picker; empty when none was detected. */
    fun paint(profile: VehicleLightingProfile,
              instances: Array<MaterialInstance?>,
              excluded: Set<Int> = emptySet()): List<MaterialInstance> =
        profile.materialsOf(LightId.PAINT)
            .filter { it in instances.indices && it !in excluded }
            .mapNotNull { instances[it] }
}
