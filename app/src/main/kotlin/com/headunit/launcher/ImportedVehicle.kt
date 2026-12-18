package com.headunit.launcher

import android.content.Context
import android.net.Uri
import com.headunit.launcher.ui.lighting.LightAssignment
import com.headunit.launcher.ui.lighting.VehicleLightDetector
import com.headunit.launcher.ui.lighting.VehicleLightingProfile
import com.headunit.launcher.ui.lighting.VehicleModelAnalyzer
import java.io.File

/**
 * A vehicle GLB the driver imported themselves (driver's display > Arrow HUD >
 * Import vehicle GLB), kept in the app's own storage next to its lighting
 * profile. The built-in Polo is never touched: switching back to it is one
 * preference, and the imported model and its profile stay saved for when it
 * is picked again. A new import replaces the old file and starts from
 * automatic detection again, so a profile is never worn by the wrong model.
 */
object ImportedVehicle {
    /** The biggest GLB taken: the processor guide's limit. */
    const val MAX_BYTES = 20L * 1024 * 1024
    /** Over this the import still works, with a warning: heavy models can stutter. */
    const val HEAVY_BYTES = 8L * 1024 * 1024
    private const val PREFIX = "vehicle_imported_"
    private const val MAX_PROFILE_BYTES = 1024 * 1024

    /** What was imported: its stamp, size in bytes and the file's own name. */
    data class Info(val stamp: String, val size: Long, val name: String) {
        /** The profile's model id for this import, unique per file. */
        val modelId: String get() = "imported_$stamp"
        val heavy: Boolean get() = size > HEAVY_BYTES
    }

    fun info(prefs: Prefs): Info? {
        val p = prefs.s(PreferenceKeys.CLUSTER_VEHICLE_IMPORTED, "").split('|')
        if (p.size < 3 || p[0].isBlank()) return null
        return Info(p[0], p[1].toLongOrNull() ?: 0L, p.drop(2).joinToString("|"))
    }

    /** The imported model is the one in force (not the built-in Polo). */
    fun active(prefs: Prefs): Boolean =
        prefs.b(PreferenceKeys.CLUSTER_VEHICLE_USE_IMPORTED, false) && info(prefs) != null

    /** The model id in force, for profiles and detection. */
    fun modelId(prefs: Prefs): String =
        if (active(prefs)) info(prefs)!!.modelId else "polo_mk6"

    private fun file(ctx: Context, info: Info): File =
        File(ctx.filesDir, "$PREFIX${info.stamp}.glb")

    /** The imported model's bytes, or null when there is none or it won't read. */
    fun bytes(ctx: Context, prefs: Prefs): ByteArray? = try {
        val info = info(prefs) ?: return null
        val f = file(ctx, info)
        if (!f.isFile || f.length() == 0L || f.length() > MAX_BYTES) null
        else f.readBytes()
    } catch (e: Throwable) {
        null
    }

    /**
     * Checks and saves the picked GLB. Returns null when it worked, or a short
     * reason it didn't ("unreadable", "too big", "not a glb"). Runs off the
     * main thread. Nothing changes unless the whole file checks out, so a bad
     * pick leaves the model in force exactly as it was.
     */
    fun saveGlb(ctx: Context, src: Uri, prefs: Prefs): String? {
        val cr = ctx.contentResolver
        val name = try {
            cr.query(src, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        } catch (e: Exception) { null } ?: "vehicle.glb"
        val tmp = File(ctx.filesDir, "vehicle_imported.tmp")
        var total = 0L
        try {
            (cr.openInputStream(src) ?: return "unreadable").use { input ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > MAX_BYTES) return "too big"
                        out.write(buf, 0, n)
                    }
                }
            }
            if (total == 0L) return "not a glb"
            val bytes = tmp.readBytes()
            if (!isSoundGlb(bytes)) return "not a glb"
            // the universal analysis must read it too: materials and bounds
            // the detector and the editor can work with
            val info = VehicleModelAnalyzer.analyze(bytes) ?: return "not a glb"
            if (info.materials.isEmpty() || info.length <= 0f || info.width <= 0f)
                return "not a glb"
            val stamp = System.currentTimeMillis().toString()
            val dest = File(ctx.filesDir, "$PREFIX$stamp.glb")
            if (!tmp.renameTo(dest)) { tmp.copyTo(dest, true); tmp.delete() }
            // the older imports go; each import is one vehicle
            ctx.filesDir.listFiles()
                ?.filter { it.name.startsWith(PREFIX) && it.name.endsWith(".glb") && it != dest }
                ?.forEach { it.delete() }
            prefs.put(PreferenceKeys.CLUSTER_VEHICLE_IMPORTED,
                "$stamp|$total|${name.replace('|', ' ')}")
            prefs.put(PreferenceKeys.CLUSTER_VEHICLE_USE_IMPORTED, true)
            // a new model starts from its own detection: the old profile,
            // test and highlight belonged to the old model's materials
            prefs.put(PreferenceKeys.CLUSTER_VEHICLE_IMPORTED_PROFILE, "")
            prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_LIGHT_TEST, "")
            prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_LIGHT_HIGHLIGHT, -1)
            return null
        } catch (e: Exception) {
            return "unreadable"
        } finally {
            try { tmp.delete() } catch (e: Exception) { }
        }
    }

    /**
     * Saves a picked lighting profile for the imported model, in either
     * format the guide produces: the app's own JSON (function -> material
     * indices), taken as it stands, or the GLB processor's descriptive
     * profile (components, status, pendências), converted against this
     * model's materials. Returns null when an app profile worked,
     * "converted" when a processor profile did, or a short reason
     * ("no model", "not a profile", "no mapping", "bad index",
     * "unreadable"). Nothing is saved unless the whole file checks out, so
     * a bad pick leaves the profile in force exactly as it was. The
     * profile's model id is rewritten to this import's, so a profile
     * prepared elsewhere still binds to the model it was picked for.
     */
    fun saveProfile(ctx: Context, src: Uri, prefs: Prefs): String? {
        val info = info(prefs) ?: return "no model"
        val text = try {
            val stream = ctx.contentResolver.openInputStream(src) ?: return "unreadable"
            stream.use {
                val bytes = it.readBytes()
                if (bytes.size > MAX_PROFILE_BYTES) return "not a profile"
                String(bytes, Charsets.UTF_8)
            }
        } catch (e: Exception) {
            return "unreadable"
        }
        val model = bytes(ctx, prefs) ?: return "no model"
        val analysis = VehicleModelAnalyzer.analyze(model) ?: return "no model"
        val count = analysis.materials.size

        val appProfile = VehicleLightingProfile.fromJson(text)
            ?.takeIf { it.assignments.isNotEmpty() }
        if (appProfile != null) {
            val indices = appProfile.assignments.flatMap { it.materials }
            if (indices.any { it !in 0 until count }) return "bad index"
            prefs.put(PreferenceKeys.CLUSTER_VEHICLE_IMPORTED_PROFILE,
                appProfile.copy(model = info.modelId).toJson())
            prefs.put(PreferenceKeys.CLUSTER_VEHICLE_USE_IMPORTED, true)
            return null
        }

        val converted = VehicleLightingProfile.fromProcessorJson(text, analysis.materials)
            ?: return "not a profile"
        if (converted.badMaterial) return "bad index"
        if (converted.profile.assignments.isEmpty()) return "no mapping"
        // the descriptive profile is partial by design, so detection fills
        // only the materials it did not claim (the paint, above all) and
        // never overrides a piece the processor named; what neither maps
        // stays the editor's. One assignment per function in the end: the
        // saved JSON is keyed by function, so a second DRL assignment
        // would silently overwrite the converted one
        val claimed = converted.profile.assignments.flatMap { it.materials }.toSet()
        val detected = VehicleLightDetector.detect(info.modelId, analysis)
        val filled = detected.assignments.mapNotNull { a ->
            val rest = a.materials.filter { it !in claimed }
            if (rest.isEmpty()) null else a.copy(materials = rest)
        }
        val coalesced = (converted.profile.assignments + filled)
            .groupBy { it.function }
            .map { (function, group) ->
                LightAssignment(
                    function,
                    group.flatMap { it.materials }.distinct().sorted(),
                    group.maxByOrNull { it.confidence.ordinal }!!.confidence,
                    group.any { it.manual },
                )
            }
        val merged = converted.profile.copy(
            model = info.modelId,
            assignments = coalesced,
        )
        prefs.put(PreferenceKeys.CLUSTER_VEHICLE_IMPORTED_PROFILE, merged.toJson())
        prefs.put(PreferenceKeys.CLUSTER_VEHICLE_USE_IMPORTED, true)
        return "converted"
    }

    /** Back to the built-in Polo; the import and its profile stay saved. */
    fun useBuiltIn(prefs: Prefs) {
        prefs.put(PreferenceKeys.CLUSTER_VEHICLE_USE_IMPORTED, false)
        prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_LIGHT_TEST, "")
        prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_LIGHT_HIGHLIGHT, -1)
    }

    /** The imported model again, when one is saved. */
    fun useImported(prefs: Prefs) {
        if (info(prefs) == null) return
        prefs.put(PreferenceKeys.CLUSTER_VEHICLE_USE_IMPORTED, true)
        prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_LIGHT_TEST, "")
        prefs.put(PreferenceKeys.CLUSTER_ARROW_POLO_LIGHT_HIGHLIGHT, -1)
    }

    /**
     * A sound GLB 2.0 binary: the magic, version 2, the declared length the
     * file's own, and every chunk inside the file, the first of them JSON.
     * (The analyser reads the JSON; this is the container around it.)
     */
    private fun isSoundGlb(glb: ByteArray): Boolean {
        if (glb.size < 20) return false
        fun u32(at: Int): Long =
            (glb[at].toLong() and 0xFF) or ((glb[at + 1].toLong() and 0xFF) shl 8) or
                ((glb[at + 2].toLong() and 0xFF) shl 16) or
                ((glb[at + 3].toLong() and 0xFF) shl 24)
        if (u32(0) != 0x46546C67L) return false // "glTF"
        if (u32(4) != 2L) return false // version 2
        if (u32(8) != glb.size.toLong()) return false // declared length
        var at = 12L
        var first = true
        while (at + 8 <= glb.size) {
            val len = u32(at.toInt())
            val type = u32(at.toInt() + 4)
            if (first && type != 0x4E4F534AL) return false // first chunk is JSON
            if (len % 4L != 0L || at + 8 + len > glb.size) return false
            first = false
            at += 8 + len
        }
        return !first && at == glb.size.toLong()
    }
}
