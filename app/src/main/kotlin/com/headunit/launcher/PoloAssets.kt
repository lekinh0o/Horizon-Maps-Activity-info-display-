package com.headunit.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File

/**
 * The Polo's files (the 3D model in two halves and the waiting turntable's frame sheets,
 * Ddiaz Design, CC BY-NC-SA — see assets/models/POLO-LICENSE.txt). They are kept in the
 * assets as base64 text (".b64") so they travel as plain text, and decoded here: the model
 * halves to files in the app's own storage, once, for the map to load by "file://" URI (the
 * way your own model is loaded), and the sheets straight to bitmaps in memory. Null when a
 * file won't decode, and the caller falls back as it did when the asset wouldn't load.
 */
object PoloAssets {
    // bump when the model files change, so an older decoded copy is never reused
    private const val VERSION = 1
    private val uris = HashMap<String, String?>()

    /** "file://…" for one half of the model ("body" or "parts"), decoded on first use. */
    @Synchronized
    fun modelUri(ctx: Context, part: String): String? {
        if (uris.containsKey(part)) return uris[part]
        val uri = try {
            val dir = File(ctx.filesDir, "models").apply { mkdirs() }
            val dest = File(dir, "car_${part}_polo_v$VERSION.glb")
            if (!dest.isFile || dest.length() == 0L) {
                val tmp = File(dir, dest.name + ".tmp")
                tmp.writeBytes(decode(ctx, "car_${part}_polo.glb.b64"))
                if (!tmp.renameTo(dest)) { tmp.copyTo(dest, true); tmp.delete() }
            }
            "file://" + dest.absolutePath
        } catch (e: Throwable) { null }
        uris[part] = uri
        return uri
    }

    /** One frame sheet ("polo_paint.webp" or "polo_parts.webp") as a bitmap. */
    fun sheet(ctx: Context, name: String): Bitmap? = try {
        val bytes = decode(ctx, "$name.b64")
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    } catch (e: Throwable) { null }

    private fun decode(ctx: Context, asset: String): ByteArray =
        ctx.assets.open("models/$asset").use {
            android.util.Base64.decode(it.readBytes(), android.util.Base64.DEFAULT)
        }
}
