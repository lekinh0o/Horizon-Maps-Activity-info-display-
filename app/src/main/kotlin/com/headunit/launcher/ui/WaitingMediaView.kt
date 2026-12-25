package com.headunit.launcher.ui

import android.content.Context
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.os.Build
import android.view.Surface
import android.view.TextureView
import android.widget.FrameLayout
import android.widget.ImageView
import java.io.File

/**
 * The imported waiting video or GIF, played in a loop over the waiting
 * phrase while no route guides - on the driver's display and in the
 * phone preview alike, from the same preferences. The file is fitted
 * by its tighter side into whatever window shows it (the AID's
 * 1010x376, the preview miniature, a DHU), scaled by the waiting
 * face's own percent and nudged by its 20 px steps, so the proportion
 * never stretches at any display size. Video is the platform
 * MediaPlayer on a TextureView, muted and looping; a GIF is an
 * AnimatedImageDrawable where the platform has one (API 28+), its
 * first frame below that. Inactive it pauses; let go whole on detach.
 * A file that will not play is said through [onFailed], never a silent
 * black box.
 */
class WaitingMediaView(ctx: Context) : FrameLayout(ctx) {
    var onFailed: ((String) -> Unit)? = null

    private val texture = TextureView(ctx)
    private val image = ImageView(ctx).apply {
        scaleType = ImageView.ScaleType.FIT_CENTER
        visibility = GONE
    }
    private var player: MediaPlayer? = null
    private var surface: Surface? = null
    private var prepared = false
    private var active = false
    private var mediaKey: String? = null
    private var kind = "video"
    private var mediaW = 0
    private var mediaH = 0
    private var sizePct = 100
    private var px = 0
    private var py = 0
    private var gifDrawable: android.graphics.drawable.Drawable? = null
    private var layoutSig = ""

    init {
        setBackgroundColor(android.graphics.Color.TRANSPARENT)
        addView(texture, LayoutParams(LayoutParams.MATCH_PARENT,
            LayoutParams.MATCH_PARENT))
        addView(image, LayoutParams(LayoutParams.MATCH_PARENT,
            LayoutParams.MATCH_PARENT))
        texture.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                surface = Surface(st)
                player?.setSurface(surface)
                if (active && prepared) startPlayer()
            }
            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                player?.setSurface(null)
                surface?.release(); surface = null
                return true
            }
            override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
        }
    }

    /**
     * Points the view at [file] (reloaded only when [key] changes) and
     * plays or pauses with [active]. [sizePct]/[px]/[py] are the waiting
     * face's own size percent and 20 px nudges, in cluster units.
     */
    fun setState(active: Boolean, file: File, kind: String, key: String,
                 sizePct: Int, px: Int, py: Int) {
        this.active = active
        this.sizePct = sizePct; this.px = px; this.py = py
        if (key != mediaKey) {
            mediaKey = key
            this.kind = kind
            releasePlayer()
            gifDrawable = null
            mediaW = 0; mediaH = 0
            if (kind == "gif") loadGif(file) else loadVideo(file)
        }
        if (kind == "gif") {
            texture.visibility = GONE
            image.visibility = VISIBLE
            val d = gifDrawable
            if (Build.VERSION.SDK_INT >= 28 &&
                d is android.graphics.drawable.AnimatedImageDrawable) {
                if (active && isShown) d.start() else d.stop()
            }
        } else {
            image.visibility = GONE
            texture.visibility = VISIBLE
            if (active && prepared) startPlayer()
            else if (!active) try { player?.pause() } catch (e: Exception) {}
        }
        // setState lands every tick; layout only when what it places changed
        val sig = "$active|$key|$kind|$sizePct|$px|$py|$mediaW|$mediaH"
        if (sig != layoutSig) { layoutSig = sig; requestLayout() }
    }

    private fun loadVideo(file: File) {
        prepared = false
        try {
            val p = MediaPlayer()
            player = p
            p.setDataSource(file.absolutePath)
            p.isLooping = true
            p.setVolume(0f, 0f)
            surface?.let { p.setSurface(it) }
            p.setOnPreparedListener { mp ->
                prepared = true
                mediaW = mp.videoWidth; mediaH = mp.videoHeight
                requestLayout()
                if (active) startPlayer()
            }
            p.setOnVideoSizeChangedListener { _, w, h ->
                mediaW = w; mediaH = h; requestLayout()
            }
            p.setOnErrorListener { _, what, extra ->
                onFailed?.invoke("MediaPlayer $what/$extra")
                true
            }
            p.prepareAsync()
        } catch (e: Exception) {
            onFailed?.invoke(e.javaClass.simpleName)
        }
    }

    private fun loadGif(file: File) {
        try {
            val d: android.graphics.drawable.Drawable =
                if (Build.VERSION.SDK_INT >= 28) {
                    val src = android.graphics.ImageDecoder.createSource(file)
                    android.graphics.ImageDecoder.decodeDrawable(src)
                } else {
                    val bmp = android.graphics.BitmapFactory.decodeFile(
                        file.absolutePath)
                        ?: throw IllegalStateException("unreadable gif")
                    android.graphics.drawable.BitmapDrawable(resources, bmp)
                }
            if (Build.VERSION.SDK_INT >= 28 &&
                d is android.graphics.drawable.AnimatedImageDrawable) {
                d.repeatCount =
                    android.graphics.drawable.AnimatedImageDrawable.REPEAT_INFINITE
            }
            gifDrawable = d
            mediaW = d.intrinsicWidth; mediaH = d.intrinsicHeight
            image.setImageDrawable(d)
            requestLayout()
        } catch (e: Exception) {
            onFailed?.invoke(e.javaClass.simpleName)
        }
    }

    private fun startPlayer() {
        try { player?.start() } catch (e: Exception) {}
    }

    private fun releasePlayer() {
        prepared = false
        try { player?.release() } catch (e: Exception) {}
        player = null
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (active && prepared) startPlayer()
        val d = gifDrawable
        if (active && Build.VERSION.SDK_INT >= 28 &&
            d is android.graphics.drawable.AnimatedImageDrawable) d.start()
    }

    override fun onDetachedFromWindow() {
        val d = gifDrawable
        if (Build.VERSION.SDK_INT >= 28 &&
            d is android.graphics.drawable.AnimatedImageDrawable) d.stop()
        releasePlayer()
        mediaKey = null
        super.onDetachedFromWindow()
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val w = r - l; val h = b - t
        if (w <= 0 || h <= 0) return
        // one cluster unit in pixels, as the waiting phrase is placed:
        // the window is about 1010x376, the preview a miniature of it
        val u = minOf(w / 1010f, h / 376f)
        val mw = if (mediaW > 0) mediaW else 16
        val mh = if (mediaH > 0) mediaH else 9
        val fit = minOf(w.toFloat() / mw, h.toFloat() / mh) *
            sizePct.coerceIn(50, 200) / 100f
        val cw = (mw * fit).toInt().coerceAtLeast(1)
        val ch = (mh * fit).toInt().coerceAtLeast(1)
        val cx = (w / 2f + px * u).toInt()
        val cy = (h / 2f + py * u).toInt()
        val child = if (kind == "gif") image else texture
        child.layout(cx - cw / 2, cy - ch / 2, cx - cw / 2 + cw,
            cy - ch / 2 + ch)
        val other = if (kind == "gif") texture else image
        other.layout(0, 0, 0, 0)
    }
}
