package com.headunit.launcher

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * The app's own diagnostic log (Settings > Performance > Diagnostics,
 * off until picked): events and handled errors from this app only, no
 * root and no other app's logcat. While off, [note] returns at once
 * and nothing is written. While on, lines are redacted before they
 * reach the file and appended off the calling thread; the file is a
 * ring of about 2 MB, trimmed back when it grows past that.
 *
 * Redaction is the point: a shared log must never carry a Mapbox or
 * TomTom key, a Gemini key, precise coordinates, a full address or
 * backup contents. Callers still pass short, place-free messages;
 * [redact] is the second lock on the door.
 */
internal object AppLog {
    private const val FILE = "diaglog.txt"
    private const val MAX_BYTES = 2_000_000L
    private const val KEEP_BYTES = 1_500_000

    @Volatile var enabled: Boolean = false
        private set
    @Volatile private var appCtx: Context? = null
    private val io = Executors.newSingleThreadExecutor { r ->
        Thread(r, "diaglog").apply { isDaemon = true }
    }
    private val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.UK)

    /** Called when an engine starts: remembers where the file lives and
     *  whether capture was left on. No note is written while off. */
    fun init(ctx: Context, on: Boolean) {
        appCtx = ctx.applicationContext
        enabled = on
        if (on) note("diag", "capture on (engine start)")
    }

    /** The Diagnostics switch, on either surface: same preference. */
    fun setEnabled(ctx: Context, on: Boolean) {
        appCtx = ctx.applicationContext
        if (on && !enabled) {
            enabled = true
            note("diag", "capture turned on")
        } else if (!on && enabled) {
            note("diag", "capture turned off")
            enabled = false
        }
    }

    fun note(tag: String, msg: String) {
        if (!enabled) return
        val ctx = appCtx ?: return
        val line = synchronized(stamp) { stamp.format(Date()) } +
            " [" + tag.take(24) + "] " + redact(msg).replace('\n', ' ').take(500) + "\n"
        io.execute {
            try {
                val f = File(ctx.filesDir, FILE)
                f.appendText(line)
                if (f.length() > MAX_BYTES) {
                    val tail = trimText(f.readText(), KEEP_BYTES)
                    f.writeText(tail)
                }
            } catch (e: Throwable) { }
        }
    }

    /** A handled error: class and redacted message, plus the top frames
     *  (class, method, line) so the place in the code is findable. */
    fun error(tag: String, e: Throwable) {
        if (!enabled) return
        val frames = e.stackTrace.take(6).joinToString(" <- ") {
            it.className.substringAfterLast('.') + "." + it.methodName + ":" + it.lineNumber
        }
        note(tag, e.javaClass.simpleName + ": " + (e.message ?: "") + " at " + frames)
    }

    fun sizeBytes(ctx: Context): Long =
        try { File(ctx.filesDir, FILE).length() } catch (e: Throwable) { 0L }

    fun text(ctx: Context): String =
        try { File(ctx.filesDir, FILE).takeIf { it.exists() }?.readText().orEmpty() }
        catch (e: Throwable) { "" }

    fun clear(ctx: Context) {
        appCtx = ctx.applicationContext
        io.execute { try { File(ctx.filesDir, FILE).delete() } catch (e: Throwable) { } }
    }

    /** Keeps the newest [keepBytes] of [text], starting at a line break. */
    internal fun trimText(text: String, keepBytes: Int): String {
        val bytes = text.toByteArray(Charsets.UTF_8)
        if (bytes.size <= keepBytes) return text
        var cut = String(bytes, bytes.size - keepBytes, keepBytes, Charsets.UTF_8)
        val nl = cut.indexOf('\n')
        if (nl in 0 until cut.length - 1) cut = cut.substring(nl + 1)
        return cut
    }

    /**
     * Takes secrets and places out of text that may be shared: keys and
     * tokens in any shape we know, web addresses down to their host,
     * coordinate pairs and labelled latitude/longitude, plus codes and
     * e-mail addresses. What is left still says what happened.
     */
    internal fun redact(text: String): String {
        var t = text
        // keys/tokens named in a web address or a header-like pair
        t = t.replace(Regex("(?i)\\b(key|access_token|token|apikey|api_key|subscription-key|authorization)\\s*[:=]\\s*[^&\\s'\")]+"), "$1=[redacted]")
        // Mapbox public/secret tokens and Google-style API keys, bare
        t = t.replace(Regex("\\b(pk|sk)\\.[A-Za-z0-9._-]{16,}"), "[redacted]")
        t = t.replace(Regex("\\bAIza[A-Za-z0-9._-]{16,}"), "[redacted]")
        // long opaque secrets (a pasted key with no label)
        t = t.replace(Regex("\\b[A-Za-z0-9_-]{40,}\\b"), "[redacted]")
        // web addresses: host only, the path can carry a place
        t = t.replace(Regex("https?://([^/\\s'\"]+)[^\\s'\"]*"), "$1/[redacted]")
        // coordinate pairs and labelled latitude/longitude
        t = t.replace(Regex("-?\\d{1,3}\\.\\d{4,}\\s*,\\s*-?\\d{1,3}\\.\\d{4,}"), "[redacted]")
        t = t.replace(Regex("(?i)\\b(lat|latitude|lng|lon|longitude)\\s*[:=]?\\s*-?\\d{1,3}\\.\\d{3,}"), "$1 [redacted]")
        // plus codes and e-mail addresses
        t = t.replace(Regex("\\b[23456789CFGHJMPQRVWX]{4,8}\\+[23456789CFGHJMPQRVWX]{2,3}\\b"), "[redacted]")
        t = t.replace(Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}"), "[redacted]")
        return t
    }
}
