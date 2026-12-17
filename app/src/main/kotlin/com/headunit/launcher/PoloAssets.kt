package com.headunit.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException

/**
 * The Polo's files (the 3D model in two halves and the waiting turntable's frame sheets,
 * Ddiaz Design, CC BY-NC-SA — see assets/models/POLO-LICENSE.txt). They are kept in the
 * assets as base64 text (".b64") so they travel as plain text, and decoded here: the model
 * halves to files in the app's own storage, once, for the map to load by "file://" URI (the
 * way your own model is loaded), and the frame sheets a frame at a time: only the
 * 768x768 frame on show is decoded (a region of the sheet), sampled down for the
 * phone preview's miniature, so the sheets never sit decoded whole in memory.
 * Null when a file won't decode, and the caller falls back as it did when the asset wouldn't load.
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

    /**
     * The whole model as one GLB, for the Filament preview on the driver
     * display, decoded from its base64 asset. The asset is split into
     * [FILAMENT_PARTS] part files ("polo_filament.glb.b64.part1" and so on,
     * joined back in order here) because the single file grew past what can
     * be pushed in one go; when no parts are present the single
     * "polo_filament.glb.b64" is read instead, as before. Null when it won't
     * decode; the preview keeps the sprite.
     */
    fun filamentModelBytes(ctx: Context): ByteArray? = try {
        val first = try {
            ctx.assets.open("models/polo_filament.glb.b64.part1").use { it.readBytes() }
        } catch (e: FileNotFoundException) { null }
        if (first == null) decode(ctx, "polo_filament.glb.b64") else {
            val joined = ByteArrayOutputStream()
            joined.write(first)
            for (part in 2..FILAMENT_PARTS)
                ctx.assets.open("models/polo_filament.glb.b64.part$part").use {
                    joined.write(it.readBytes())
                }
            android.util.Base64.decode(joined.toByteArray(), android.util.Base64.DEFAULT)
        }
    } catch (e: Throwable) { null }

    // how many ".partN" files polo_filament.glb.b64 is split into; a missing
    // part fails the whole decode (sprite fallback) rather than loading a
    // truncated model
    private const val FILAMENT_PARTS = 5

    private val decoders = HashMap<String, BitmapRegionDecoder?>()

    /** One 768x768 frame of a sheet ("polo_paint.webp", 12x3 frames: the view
     *  angle round the car), decoded from its region of the sheet at [sample]
     *  (1 full size on the driver's display, more for the preview miniature, so
     *  the downscale there is the decoder's and not a bilinear shrink). Falls
     *  back to decoding the sheet whole and cropping, if region decoding of
     *  the WebP is refused. */
    @Synchronized
    fun frame(ctx: Context, name: String, frame: Int, sample: Int): Bitmap? = try {
        val decoder = decoders.getOrPut(name) {
            val bytes = decode(ctx, "$name.b64")
            if (android.os.Build.VERSION.SDK_INT >= 31)
                BitmapRegionDecoder.newInstance(ByteArrayInputStream(bytes))
            else @Suppress("DEPRECATION")
                BitmapRegionDecoder.newInstance(ByteArrayInputStream(bytes), false)
        }
        if (decoder == null) null else {
            val fw = decoder.width / 12; val fh = decoder.height / 3
            val rect = Rect((frame % 12) * fw, (frame / 12) * fh,
                (frame % 12 + 1) * fw, (frame / 12 + 1) * fh)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            decoder.decodeRegion(rect, opts) ?: run {
                val bytes = decode(ctx, "$name.b64")
                val whole = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                if (whole == null) null else {
                    val cropped = Bitmap.createBitmap(whole,
                        rect.left / sample, rect.top / sample, fw / sample, fh / sample)
                    if (cropped !== whole) whole.recycle()
                    cropped
                }
            }
        }
    } catch (e: Throwable) { null }

    private fun decode(ctx: Context, asset: String): ByteArray =
        ctx.assets.open("models/$asset").use {
            android.util.Base64.decode(it.readBytes(), android.util.Base64.DEFAULT)
        }
}
