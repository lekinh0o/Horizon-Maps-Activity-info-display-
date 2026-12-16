package com.headunit.launcher

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * The neural voice (Settings › Sound & voice › Neural voice (Piper)): a Piper VITS voice for Brazilian Portuguese
 * (faber, medium) run on the phone itself by sherpa-onnx, so the directions sound like a person instead of the
 * system text-to-speech. The voice itself (~63 MB) is not in the APK: it's downloaded once, when asked for, from
 * the sherpa-onnx project's own release (the same converted package its Android engine uses), and can be removed
 * again. Everything here fails soft: no voice, a broken download or a synthesis error all leave the system voice
 * to say the line, exactly as before.
 *
 * Licences: sherpa-onnx Apache-2.0; Piper MIT; espeak-ng (the phonemiser data inside the package) GPL-3.0, like
 * this app; the faber voice comes from the piper-voices collection — check its dataset licence before
 * redistributing the voice itself, which is another reason it's downloaded rather than bundled.
 */
object PiperVoice {
    /** "absent" (not downloaded), "downloading", "ready" or "error" — read by the settings screens. */
    var state by mutableStateOf("absent")
        private set
    /** Download progress, 0–100, while [state] is "downloading". */
    var progress by mutableIntStateOf(0)
        private set

    private const val URL_VOICE = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-pt_BR-faber-medium.tar.bz2"
    private const val MODEL = "pt_BR-faber-medium.onnx"

    /** One synthesis at a time, and never while the voice is being removed. */
    private val lock = Any()
    private var tts: OfflineTts? = null
    /** [installed] is asked on every spoken line, so its answer is kept until the voice is downloaded or removed. */
    @Volatile private var installedCache: Boolean? = null

    private fun dir(ctx: Context) = File(ctx.filesDir, "piper/faber")
    private fun cacheDir(ctx: Context) = File(ctx.cacheDir, "piper-cache").apply { mkdirs() }

    /** The voice is on the phone and whole: the model, its tokens and the phonemiser data. */
    fun installed(ctx: Context): Boolean {
        installedCache?.let { return it }
        val d = dir(ctx)
        val ok = File(d, MODEL).length() > 40_000_000L && File(d, "tokens.txt").length() > 100 &&
            File(d, "espeak-ng-data").walkTopDown().any { it.isFile }
        installedCache = ok
        return ok
    }

    /** Brings [state] in line with what's on disk (called when a settings screen opens). */
    fun refresh(ctx: Context) {
        if (state != "downloading") state = if (installed(ctx)) "ready" else "absent"
    }

    /** Downloads and unpacks the voice in the background; [state]/[progress] follow it. Safe to call twice. */
    fun download(ctx: Context) {
        synchronized(lock) {
            if (state == "downloading") return
            if (installed(ctx)) { state = "ready"; return }
            state = "downloading"; progress = 0
        }
        val app = ctx.applicationContext
        Thread({
            try {
                PackDownloadService.start(app, L.t("Neural voice (Piper)"))
                val part = File(app.cacheDir, "piper-voice.tar.bz2.part")
                val c = URL(URL_VOICE).openConnection() as HttpURLConnection
                c.connectTimeout = 15_000; c.readTimeout = 60_000
                c.instanceFollowRedirects = true
                if (c.responseCode !in 200..299) throw java.io.IOException("HTTP ${c.responseCode}")
                val total = c.contentLengthLong
                var done = 0L
                BufferedInputStream(c.inputStream).use { input ->
                    FileOutputStream(part).use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buf); if (n < 0) break
                            out.write(buf, 0, n); done += n
                            if (total > 0) {
                                progress = (done * 100 / total).toInt().coerceIn(0, 100)
                                PackDownloadService.update(app, L.t("Downloading voice… {0}%", progress))
                            }
                        }
                    }
                }
                // (a short or wrong file is an error, not a voice: the model alone is ~63 MB)
                if (done < 40_000_000L) throw java.io.IOException("short download: $done")
                unpack(app, part)
                part.delete()
                installedCache = null
                if (!installed(app)) throw java.io.IOException("voice incomplete after unpacking")
                state = "ready"; progress = 100
                warm(app)
            } catch (e: Throwable) {
                state = "error"
            } finally {
                PackDownloadService.stop(app)
            }
        }, "piper-download").apply { isDaemon = true; priority = Thread.MIN_PRIORITY; start() }
    }

    /** Unpacks the .tar.bz2 beside the live voice and swaps it in only once it's whole. */
    private fun unpack(ctx: Context, archive: File) {
        val tmp = File(ctx.filesDir, "piper/faber.tmp")
        tmp.deleteRecursively(); tmp.mkdirs()
        TarArchiveInputStream(BZip2CompressorInputStream(BufferedInputStream(FileInputStream(archive)))).use { tar ->
            var e = tar.nextEntry
            while (e != null) {
                // (the package wraps everything in one folder: vits-piper-pt_BR-faber-medium/…)
                val rel = e.name.substringAfter('/', "")
                if (rel.isNotEmpty() && !e.isDirectory) {
                    val out = File(tmp, rel)
                    // (nothing in an archive may write outside its folder)
                    if (out.canonicalPath.startsWith(tmp.canonicalPath + File.separator)) {
                        out.parentFile?.mkdirs()
                        FileOutputStream(out).use { tar.copyTo(it) }
                    }
                }
                e = tar.nextEntry
            }
        }
        synchronized(lock) {
            releaseLocked()
            dir(ctx).deleteRecursively()
            if (!tmp.renameTo(dir(ctx))) throw java.io.IOException("could not put the voice in place")
        }
    }

    /** Removes the voice and its phrase cache (the system voice carries on). */
    fun remove(ctx: Context) {
        if (state == "downloading") return
        synchronized(lock) {
            releaseLocked()
            dir(ctx).deleteRecursively()
            cacheDir(ctx).deleteRecursively()
            installedCache = false
        }
        state = "absent"; progress = 0
    }

    private fun releaseLocked() {
        try { tts?.release() } catch (e: Throwable) { }
        tts = null
    }

    /** Loads the model ahead of the first direction, so its first synthesis isn't also the model load. */
    fun warm(ctx: Context) {
        if (!installed(ctx)) return
        Thread({
            try { synchronized(lock) { engine(ctx) } } catch (e: Throwable) { synchronized(lock) { releaseLocked() } }
        }, "piper-warm").apply { isDaemon = true; start() }
    }

    private fun engine(ctx: Context): OfflineTts = tts ?: OfflineTts(
        config = OfflineTtsConfig(
            model = OfflineTtsModelConfig(
                vits = OfflineTtsVitsModelConfig(
                    model = File(dir(ctx), MODEL).absolutePath,
                    tokens = File(dir(ctx), "tokens.txt").absolutePath,
                    dataDir = File(dir(ctx), "espeak-ng-data").absolutePath
                ),
                numThreads = 2,
                debug = false,
                provider = "cpu"
            ),
            // (sentences processed per batch, not a limit on the line: a direction with a lane call after it
            // is two or three sentences and all of them are said)
            maxNumSentences = 4
        )
    ).also { tts = it }

    /**
     * Says [text] into [out] as a WAV file, true when the file is ready to play. Repeated phrases come from a
     * small on-disk cache (directions repeat a lot), so they're instant the second time. Any failure at all —
     * no voice, a native error, an empty result — is false, and the caller falls back to the system voice.
     *
     * [cancelled] is asked before the (slow) synthesis starts and again before the result is handed over: a
     * direction cuts off whatever was queued before it, and those cut-off lines must not hold the one synthesis
     * lock ahead of it — that queueing, on a minimum-priority thread, is what pushed long direction lines past
     * the caller's timeout while short alerts and the test line got through. A line cut off after it was made
     * still lands in the cache, so the next time it's instant.
     */
    fun synth(ctx: Context, text: String, out: File, cancelled: () -> Boolean = { false }): Boolean {
        // (the "·" in "destination · on the left" and the like is a pause to a reader, not a word)
        val clean = text.replace('·', ',').replace(Regex("\\s+"), " ").trim()
        if (!installed(ctx) || clean.isBlank()) return false
        return try {
            synchronized(lock) {
                val key = MessageDigest.getInstance("SHA-256").digest(clean.toByteArray(Charsets.UTF_8))
                    .joinToString("") { "%02x".format(it) }
                val cached = File(cacheDir(ctx), "$key.wav")
                if (cached.length() > 100) {
                    cached.setLastModified(System.currentTimeMillis())
                    if (cancelled()) return@synchronized false
                    cached.copyTo(out, overwrite = true)
                    return@synchronized out.length() > 100
                }
                if (cancelled()) return@synchronized false
                val audio = engine(ctx).generate(clean)
                if (audio.samples.isEmpty() || audio.sampleRate <= 0) return@synchronized false
                // (into the cache first, then copied out: the caller may give up on a slow line and delete
                // [out] while this is still writing, and that mustn't lose the made phrase)
                val tmp = File(cacheDir(ctx), "$key.tmp.wav")
                if (!audio.save(tmp.absolutePath) || tmp.length() <= 100) { tmp.delete(); return@synchronized false }
                try { tmp.copyTo(cached, overwrite = true); trimCache(ctx) } catch (e: Exception) { }
                tmp.delete()
                if (cancelled()) return@synchronized false
                cached.copyTo(out, overwrite = true)
                out.length() > 100
            }
        } catch (e: Throwable) {
            // (a native failure mustn't take the directions with it: drop the engine and let the system voice speak)
            synchronized(lock) { releaseLocked() }
            false
        }
    }

    /** Keeps the phrase cache under ~50 MB, oldest first out. */
    private fun trimCache(ctx: Context) {
        val files = cacheDir(ctx).listFiles()?.filter { it.isFile } ?: return
        var total = files.sumOf { it.length() }
        for (f in files.sortedBy { it.lastModified() }) {
            if (total <= 50_000_000L) break
            total -= f.length(); f.delete()
        }
    }
}
