package com.headunit.launcher.ui.lighting

import org.json.JSONObject

/** One material of a model, as the GLB declares it. */
data class ModelMaterial(
    val index: Int,
    val name: String,
    val emissive: FloatArray?,      // emissiveFactor, null when the material has none
    val baseColour: FloatArray?,    // pbr baseColorFactor, null when textured/absent
    val hasEmissiveTexture: Boolean,
    val hasBaseTexture: Boolean,
    val alphaBlend: Boolean,
)

/** Where one material's geometry sits in the model, in model units. */
data class MaterialBounds(
    val minX: Float, val minY: Float, val minZ: Float,
    val maxX: Float, val maxY: Float, val maxZ: Float,
    val triangles: Int,
    val nodeNames: List<String>,
) {
    val centreX: Float get() = (minX + maxX) / 2.0f
    val centreY: Float get() = (minY + maxY) / 2.0f
    val centreZ: Float get() = (minZ + maxZ) / 2.0f
}

/** Everything the detector and the editor need to know about a model. */
data class VehicleModelInfo(
    val materials: List<ModelMaterial>,
    val bounds: Map<Int, MaterialBounds>,
    val minX: Float, val minY: Float, val minZ: Float,
    val maxX: Float, val maxY: Float, val maxZ: Float,
) {
    val length: Float get() = maxZ - minZ
    val width: Float get() = maxX - minX
    val height: Float get() = maxY - minY
}

/**
 * Reads a GLB's JSON chunk - materials, meshes, nodes, accessor bounds - and
 * nothing else: no geometry is decoded, the model is never modified. Bounds
 * come from the POSITION accessors' declared min/max, gathered per material
 * across every primitive that wears it, with the names of the nodes above
 * those primitives. Node transforms are not applied (the models this serves
 * bake their geometry in model space, as the Polo does); a model that hides
 * its optics behind node transforms will read with low confidence and fall
 * back to the manual editor, which is the honest outcome.
 */
object VehicleModelAnalyzer {

    fun analyze(glb: ByteArray): VehicleModelInfo? = try {
        val json = glbJson(glb) ?: return null
        val materialsJson = json.optJSONArray("materials")
        val materials = ArrayList<ModelMaterial>()
        if (materialsJson != null) for (i in 0 until materialsJson.length()) {
            val m = materialsJson.optJSONObject(i) ?: JSONObject()
            val pbr = m.optJSONObject("pbrMetallicRoughness")
            materials.add(ModelMaterial(
                index = i,
                name = m.optString("name", ""),
                emissive = m.optJSONArray("emissiveFactor")?.let { a ->
                    floatArrayOf(a.optDouble(0).toFloat(), a.optDouble(1).toFloat(),
                        a.optDouble(2).toFloat())
                },
                baseColour = pbr?.optJSONArray("baseColorFactor")?.let { a ->
                    floatArrayOf(a.optDouble(0).toFloat(), a.optDouble(1).toFloat(),
                        a.optDouble(2).toFloat())
                },
                hasEmissiveTexture = m.has("emissiveTexture"),
                hasBaseTexture = pbr?.has("baseColorTexture") == true,
                alphaBlend = m.optString("alphaMode") == "BLEND",
            ))
        }
        val accessors = json.optJSONArray("accessors")
        val meshes = json.optJSONArray("meshes")
        // mesh index -> the node names that place it
        val meshNodes = HashMap<Int, MutableList<String>>()
        val nodes = json.optJSONArray("nodes")
        if (nodes != null) for (i in 0 until nodes.length()) {
            val n = nodes.optJSONObject(i) ?: continue
            if (n.has("mesh")) meshNodes.getOrPut(n.optInt("mesh")) { ArrayList() }
                .add(n.optString("name", ""))
        }
        val acc = HashMap<Int, Acc>()
        var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE; var minZ = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE; var maxZ = -Float.MAX_VALUE
        if (meshes != null && accessors != null) for (mi in 0 until meshes.length()) {
            val prims = meshes.optJSONObject(mi)?.optJSONArray("primitives") ?: continue
            for (pi in 0 until prims.length()) {
                val prim = prims.optJSONObject(pi) ?: continue
                val posIndex = prim.optJSONObject("attributes")?.optInt("POSITION", -1) ?: -1
                val pos = if (posIndex >= 0) accessors.optJSONObject(posIndex) else null
                val lo = pos?.optJSONArray("min"); val hi = pos?.optJSONArray("max")
                if (lo == null || hi == null) continue
                val x0 = lo.optDouble(0).toFloat(); val y0 = lo.optDouble(1).toFloat()
                val z0 = lo.optDouble(2).toFloat()
                val x1 = hi.optDouble(0).toFloat(); val y1 = hi.optDouble(1).toFloat()
                val z1 = hi.optDouble(2).toFloat()
                if (x0 < minX) minX = x0; if (y0 < minY) minY = y0; if (z0 < minZ) minZ = z0
                if (x1 > maxX) maxX = x1; if (y1 > maxY) maxY = y1; if (z1 > maxZ) maxZ = z1
                if (!prim.has("material")) continue
                val material = prim.optInt("material")
                val idx = accessors.optJSONObject(prim.optInt("indices", -1))
                val a = acc.getOrPut(material) { Acc() }
                a.grow(x0, y0, z0, x1, y1, z1)
                a.triangles += (idx?.optInt("count", 0) ?: 0) / 3
                meshNodes[mi]?.let { a.nodeNames.addAll(it) }
            }
        }
        if (materials.isEmpty() || minX == Float.MAX_VALUE) null
        else VehicleModelInfo(
            materials,
            acc.mapValues { (_, a) ->
                MaterialBounds(a.minX, a.minY, a.minZ, a.maxX, a.maxY, a.maxZ,
                    a.triangles, a.nodeNames.distinct())
            },
            minX, minY, minZ, maxX, maxY, maxZ,
        )
    } catch (e: Throwable) {
        null
    }

    private class Acc {
        var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE; var minZ = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE; var maxZ = -Float.MAX_VALUE
        var triangles = 0
        val nodeNames = ArrayList<String>()
        fun grow(x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float) {
            if (x0 < minX) minX = x0; if (y0 < minY) minY = y0; if (z0 < minZ) minZ = z0
            if (x1 > maxX) maxX = x1; if (y1 > maxY) maxY = y1; if (z1 > maxZ) maxZ = z1
        }
    }

    /** The GLB's first chunk, when it is the JSON chunk the format promises. */
    private fun glbJson(glb: ByteArray): JSONObject? {
        if (glb.size < 20) return null
        fun u32(at: Int): Long =
            (glb[at].toLong() and 0xFF) or ((glb[at + 1].toLong() and 0xFF) shl 8) or
                ((glb[at + 2].toLong() and 0xFF) shl 16) or ((glb[at + 3].toLong() and 0xFF) shl 24)
        if (u32(0) != 0x46546C67L) return null // "glTF"
        val length = u32(12).toInt()
        if (u32(16) != 0x4E4F534AL || 20 + length > glb.size) return null // "JSON"
        return JSONObject(String(glb, 20, length, Charsets.UTF_8))
    }
}
