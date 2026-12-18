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

    fun bind(controller: VehicleLightingController, profile: VehicleLightingProfile,
             instances: Array<MaterialInstance>) {
        fun mats(id: LightId): Array<MaterialInstance> =
            profile.materialsOf(id)
                .filter { it in instances.indices }
                .map { instances[it] }
                .toTypedArray()
        controller.bind(LightId.ALL.associateWith { mats(it) })
        controller.setBreathingEffect(profile.breathing)
    }

    /** The paint materials, for the colour picker; empty when none was detected. */
    fun paint(profile: VehicleLightingProfile,
              instances: Array<MaterialInstance>): List<MaterialInstance> =
        profile.materialsOf(LightId.PAINT)
            .filter { it in instances.indices }
            .map { instances[it] }
}
