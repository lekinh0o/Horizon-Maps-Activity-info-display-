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
    // the model itself locks this material out of the body colour
    // (extras.colorChangeTarget=false, or a wheel/tyre/brake role):
    // the optics v3 Polo marks its locked wheel finishes this way
    val colourLocked: Boolean = false,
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

/** Everything the detector and the menus need to know about a model. */
data class VehicleModelInfo(
    val materials: List<ModelMaterial>,
    val bounds: Map<Int, MaterialBounds>,
    val minX: Float, val minY: Float, val minZ: Float,
    val maxX: Float, val maxY: Float, val maxZ: Float,
    // node name -> the material its mesh wears, first primitive wins:
    // a processor config that names pieces by node (the optics v3
    // Polo's left_DRL_segment_1, left_fog_emitter) binds through this
    val nodeMaterial: Map<String, Int> = emptyMap(),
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
 * those primitives - and with every node's world transform applied, scene
 * root to leaf. That last part is load-bearing: Sketchfab-style exports (the
 * Virtus the driver imported, for one) keep centimetre geometry under a
 * 0.01 root scale, so the raw accessor bounds read a hundred times the
 * model's real size; fitting the camera to those bounds shrank the imported
 * car to a speck and the preview looked like the import had done nothing.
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
                colourLocked = m.optJSONObject("extras")?.let { extras ->
                    (extras.has("colorChangeTarget") &&
                        !extras.optBoolean("colorChangeTarget", true)) ||
                        extras.optString("role").lowercase() in
                            listOf("wheel", "tyre", "tire", "brake") ||
                        // the setas Polo marks its wheel finishes
                        // "wheel-isolated" in this extra; that is the
                        // model saying the same lock in other words
                        "wheel" in extras.optString("vehicleLightingProfile")
                            .lowercase()
                } ?: false,
            ))
        }
        val accessors = json.optJSONArray("accessors")
        val meshes = json.optJSONArray("meshes")
        val nodes = json.optJSONArray("nodes")
        val acc = HashMap<Int, Acc>()
        val nodeMaterial = HashMap<String, Int>()
        var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE; var minZ = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE; var maxZ = -Float.MAX_VALUE

        // one primitive's accessor box, carried into model space by the world
        // matrix of the node that places it (its eight corners, since a
        // rotation can move any of them to an extreme)
        fun growPrimitive(meshIndex: Int, world: FloatArray, names: List<String>) {
            val prims = meshes?.optJSONObject(meshIndex)?.optJSONArray("primitives") ?: return
            for (pi in 0 until prims.length()) {
                val prim = prims.optJSONObject(pi) ?: continue
                val posIndex = prim.optJSONObject("attributes")?.optInt("POSITION", -1) ?: -1
                val pos = if (posIndex >= 0) accessors?.optJSONObject(posIndex) else null
                val lo = pos?.optJSONArray("min"); val hi = pos?.optJSONArray("max")
                if (lo == null || hi == null) continue
                var x0 = Float.MAX_VALUE; var y0 = Float.MAX_VALUE; var z0 = Float.MAX_VALUE
                var x1 = -Float.MAX_VALUE; var y1 = -Float.MAX_VALUE; var z1 = -Float.MAX_VALUE
                for (cx in floatArrayOf(lo.optDouble(0).toFloat(), hi.optDouble(0).toFloat()))
                    for (cy in floatArrayOf(lo.optDouble(1).toFloat(), hi.optDouble(1).toFloat()))
                        for (cz in floatArrayOf(lo.optDouble(2).toFloat(), hi.optDouble(2).toFloat())) {
                            val x = world[0] * cx + world[4] * cy + world[8] * cz + world[12]
                            val y = world[1] * cx + world[5] * cy + world[9] * cz + world[13]
                            val z = world[2] * cx + world[6] * cy + world[10] * cz + world[14]
                            if (x < x0) x0 = x; if (y < y0) y0 = y; if (z < z0) z0 = z
                            if (x > x1) x1 = x; if (y > y1) y1 = y; if (z > z1) z1 = z
                        }
                if (x0 < minX) minX = x0; if (y0 < minY) minY = y0; if (z0 < minZ) minZ = z0
                if (x1 > maxX) maxX = x1; if (y1 > maxY) maxY = y1; if (z1 > maxZ) maxZ = z1
                if (!prim.has("material")) continue
                // the leaf node's own name, for configs that name pieces
                names.lastOrNull()?.takeIf { it.isNotBlank() }
                    ?.let { nodeMaterial.putIfAbsent(it, prim.optInt("material")) }
                val idx = accessors?.optJSONObject(prim.optInt("indices", -1))
                val a = acc.getOrPut(prim.optInt("material")) { Acc() }
                a.grow(x0, y0, z0, x1, y1, z1)
                a.triangles += (idx?.optInt("count", 0) ?: 0) / 3
                a.nodeNames.addAll(names)
            }
        }

        if (meshes != null && accessors != null) {
            // walk the scene as the renderer does: roots from the scene, each
            // node's matrix (or translation/rotation/scale) composed onto its
            // parent's, so bounds land where the model is actually drawn
            val identity = floatArrayOf(
                1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f,
                0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f)
            fun walk(nodeIndex: Int, parent: FloatArray, names: List<String>, depth: Int) {
                if (depth > 64) return
                val n = nodes?.optJSONObject(nodeIndex) ?: return
                val world = multiply(parent, nodeMatrix(n))
                val here = names + n.optString("name", "")
                if (n.has("mesh")) growPrimitive(n.optInt("mesh"), world, here)
                val children = n.optJSONArray("children") ?: return
                for (i in 0 until children.length())
                    walk(children.optInt(i, -1), world, here, depth + 1)
            }
            val scenes = json.optJSONArray("scenes")
            val scene = scenes?.optJSONObject(json.optInt("scene", 0))
            val roots = scene?.optJSONArray("nodes")
            if (nodes != null && roots != null && roots.length() > 0) {
                for (i in 0 until roots.length())
                    walk(roots.optInt(i, -1), identity, emptyList(), 0)
            } else if (nodes != null && nodes.length() > 0) {
                // no scene declared: the roots are the nodes nobody parents
                val parented = HashSet<Int>()
                for (i in 0 until nodes.length()) {
                    val children = nodes.optJSONObject(i)?.optJSONArray("children")
                    if (children != null) for (j in 0 until children.length())
                        parented.add(children.optInt(j, -1))
                }
                for (i in 0 until nodes.length())
                    if (i !in parented) walk(i, identity, emptyList(), 0)
            }
            if (minX == Float.MAX_VALUE) {
                // nothing placed by nodes at all: the meshes as they stand
                for (mi in 0 until meshes.length()) growPrimitive(mi, identity, emptyList())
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
            nodeMaterial,
        )
    } catch (e: Throwable) {
        null
    }

    /** Column-major 4x4 product, as glTF stores matrices: [a] after [b]. */
    private fun multiply(a: FloatArray, b: FloatArray): FloatArray {
        val out = FloatArray(16)
        for (col in 0..3) for (row in 0..3) {
            var sum = 0f
            for (k in 0..3) sum += a[k * 4 + row] * b[col * 4 + k]
            out[col * 4 + row] = sum
        }
        return out
    }

    /** One node's local matrix: its declared matrix, or T * R * S. */
    private fun nodeMatrix(n: JSONObject): FloatArray {
        n.optJSONArray("matrix")?.let { m ->
            if (m.length() == 16)
                return FloatArray(16) { m.optDouble(it).toFloat() }
        }
        val t = n.optJSONArray("translation")
        val s = n.optJSONArray("scale")
        val q = n.optJSONArray("rotation")
        val tx = t?.optDouble(0)?.toFloat() ?: 0f
        val ty = t?.optDouble(1)?.toFloat() ?: 0f
        val tz = t?.optDouble(2)?.toFloat() ?: 0f
        val sx = s?.optDouble(0)?.toFloat() ?: 1f
        val sy = s?.optDouble(1)?.toFloat() ?: 1f
        val sz = s?.optDouble(2)?.toFloat() ?: 1f
        val x = q?.optDouble(0)?.toFloat() ?: 0f
        val y = q?.optDouble(1)?.toFloat() ?: 0f
        val z = q?.optDouble(2)?.toFloat() ?: 0f
        val w = q?.optDouble(3)?.toFloat() ?: 1f
        return floatArrayOf(
            (1f - 2f * (y * y + z * z)) * sx, (2f * (x * y + z * w)) * sx,
            (2f * (x * z - y * w)) * sx, 0f,
            (2f * (x * y - z * w)) * sy, (1f - 2f * (x * x + z * z)) * sy,
            (2f * (y * z + x * w)) * sy, 0f,
            (2f * (x * z + y * w)) * sz, (2f * (y * z - x * w)) * sz,
            (1f - 2f * (x * x + y * y)) * sz, 0f,
            tx, ty, tz, 1f,
        )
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
