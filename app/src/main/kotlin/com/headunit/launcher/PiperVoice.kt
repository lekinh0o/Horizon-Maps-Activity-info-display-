package com.headunit.launcher

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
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
 * The neural voice (Settings › Sound & voice › Neural voice (Piper)): a Piper VITS voice run on the phone
 * itself by sherpa-onnx, so the directions sound like a person instead of the system text-to-speech. There
 * are five to pick from - the four Brazilian Portuguese voices (faber, cadu, edresson, jeff) and tugão for
 * European Portuguese - each downloaded once, when asked for, from the sherpa-onnx project's own release
 * (the same converted packages its Android engine uses), kept beside the others and removable on its own.
 * A voice only speaks in its own language. Everything here fails soft: no voice, a broken download or a
 * synthesis error all leave the system voice to say the line, exactly as before.
 *
 * Licences: sherpa-onnx Apache-2.0; Piper MIT; espeak-ng (the phonemiser data inside each package) GPL-3.0,
 * like this app; the voices come from the piper-voices collection - check a voice's dataset licence before
 * redistributing the voice itself, which is another reason they are downloaded rather than bundled.
 */
object PiperVoice {
    /** One downloadable voice: its id (the preference value and its folder), the language it speaks
     *  ("ptbr" or "pt", as [L.lang] has them) and its package in the sherpa-onnx release. */
    data class Voice(val id: String, val label: String, val lang: String, val pkg: String, val model: String)

    val voices: List<Voice> = listOf(
        Voice("faber", "Faber", "ptbr", "vits-piper-pt_BR-faber-medium", "pt_BR-faber-medium.onnx"),
        Voice("cadu", "Cadu", "ptbr", "vits-piper-pt_BR-cadu-medium", "pt_BR-cadu-medium.onnx"),
        Voice("edresson", "Edresson", "ptbr", "vits-piper-pt_BR-edresson-low", "pt_BR-edresson-low.onnx"),
        Voice("jeff", "Jeff", "ptbr", "vits-piper-pt_BR-jeff-medium", "pt_BR-jeff-medium.onnx"),
        Voice("tugao", "Tugão", "pt", "vits-piper-pt_PT-tugao-medium", "pt_PT-tugao-medium.onnx"),
    )

    fun voice(id: String): Voice = voices.firstOrNull { it.id == id } ?: voices[0]

    /** Per voice: "absent" (not downloaded), "downloading", "ready" or "error" - read by the settings screens. */
    val states = mutableStateMapOf<String, String>()
    /** Download progress, 0-100, of the voice downloading now (one at a time). */
    var progress by mutableIntStateOf(0)
        private set
    /** The voice downloading now, if any. */
    var downloading by mutableStateOf<String?>(null)
        private set

    fun state(id: String): String = states[id] ?: "absent"

    /** One synthesis at a time, and never while a voice is being removed. */
    private val lock = Any()
    private var tts: OfflineTts? = null
    private var ttsVoice: String? = null
    /** [installed] is asked on every spoken line, so its answer is kept per voice until it is downloaded or removed. */
    private val installedCache = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

    private fun dir(ctx: Context, id: String) = File(ctx.filesDir, "piper/$id")
    private fun cacheDir(ctx: Context) = File(ctx.cacheDir, "piper-cache").apply { mkdirs() }

    /** The voice is on the phone and whole: the model, its tokens and the phonemiser data. */
    fun installed(ctx: Context, id: String): Boolean {
        installedCache[id]?.let { return it }
        val d = dir(ctx, id)
        val ok = File(d, voice(id).model).length() > 10_000_000L && File(d, "tokens.txt").length() > 100 &&
            File(d, "espeak-ng-data").walkTopDown().any { it.isFile }
        installedCache[id] = ok
        return ok
    }

    /** Brings every voice's state in line with what's on disk (called when a settings screen opens). */
    fun refresh(ctx: Context) {
        for (v in voices) if (downloading != v.id) states[v.id] = if (installed(ctx, v.id)) "ready" else "absent"
    }

    /** Downloads and unpacks one voice in the background; its state and [progress] follow it. Safe to call twice. */
    fun download(ctx: Context, id: String) {
        val v = voice(id)
        synchronized(lock) {
            if (downloading != null) return
            if (installed(ctx, id)) { states[id] = "ready"; return }
            downloading = id; states[id] = "downloading"; progress = 0
        }
        val app = ctx.applicationContext
        Thread({
            try {
                PackDownloadService.start(app, L.t("Neural voice (Piper)"))
                val part = File(app.cacheDir, "piper-voice-$id.tar.bz2.part")
                val c = URL("https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/${v.pkg}.tar.bz2")
                    .openConnection() as HttpURLConnection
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
                // (a short or wrong file is an error, not a voice: even the low voice's model is tens of MB)
                if (done < 10_000_000L) throw java.io.IOException("short download: $done")
                unpack(app, v, part)
                part.delete()
                installedCache.remove(id)
                if (!installed(app, id)) throw java.io.IOException("voice incomplete after unpacking")
                states[id] = "ready"; progress = 100
                warm(app, id)
            } catch (e: Throwable) {
                states[id] = "error"
            } finally {
                synchronized(lock) { if (downloading == id) downloading = null }
                PackDownloadService.stop(app)
            }
        }, "piper-download").apply { isDaemon = true; priority = Thread.MIN_PRIORITY; start() }
    }

    /** Unpacks the .tar.bz2 beside the live voice and swaps it in only once it's whole. */
    private fun unpack(ctx: Context, v: Voice, archive: File) {
        val tmp = File(ctx.filesDir, "piper/${v.id}.tmp")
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
            if (ttsVoice == v.id) releaseLocked()
            dir(ctx, v.id).deleteRecursively()
            if (!tmp.renameTo(dir(ctx, v.id))) throw java.io.IOException("could not put the voice in place")
        }
    }

    /** Removes one voice and its own phrase cache (the others, and the system voice, carry on). */
    fun remove(ctx: Context, id: String) {
        if (downloading == id) return
        synchronized(lock) {
            if (ttsVoice == id) releaseLocked()
            dir(ctx, id).deleteRecursively()
            cacheDir(ctx).listFiles()?.filter { it.name.startsWith("$id-") }?.forEach { it.delete() }
            installedCache[id] = false
        }
        states[id] = "absent"
    }

    private fun releaseLocked() {
        try { tts?.release() } catch (e: Throwable) { }
        tts = null; ttsVoice = null
    }

    /** Loads the model ahead of the first direction, so its first synthesis isn't also the model load. */
    fun warm(ctx: Context, id: String) {
        if (!installed(ctx, id)) return
        Thread({
            try { synchronized(lock) { engine(ctx, id) } } catch (e: Throwable) { synchronized(lock) { releaseLocked() } }
        }, "piper-warm").apply { isDaemon = true; start() }
    }

    /** The synthesis engine for [id], swapping the loaded model when the voice changes. Call under [lock]. */
    private fun engine(ctx: Context, id: String): OfflineTts {
        tts?.let { if (ttsVoice == id) return it }
        releaseLocked()
        val v = voice(id)
        return OfflineTts(
            config = OfflineTtsConfig(
                model = OfflineTtsModelConfig(
                    vits = OfflineTtsVitsModelConfig(
                        model = File(dir(ctx, id), v.model).absolutePath,
                        tokens = File(dir(ctx, id), "tokens.txt").absolutePath,
                        dataDir = File(dir(ctx, id), "espeak-ng-data").absolutePath
                    ),
                    numThreads = 2,
                    debug = false,
                    provider = "cpu"
                ),
                // (sentences processed per batch, not a limit on the line: a direction with a lane call after it
                // is two or three sentences and all of them are said)
                maxNumSentences = 4
            )
        ).also { tts = it; ttsVoice = id }
    }

    /**
     * Says [text] into [out] as a WAV file, in voice [id] at [speedPct] percent of its natural pace, true
     * when the file is ready to play. Repeated phrases come from a small on-disk cache, kept per voice and
     * pace (directions repeat a lot), so they're instant the second time and swapping voice or pace never
     * plays another setting's recording. Any failure at all - no voice, a native error, an empty result -
     * is false, and the caller falls back to the system voice.
     *
     * [cancelled] is asked before the (slow) synthesis starts and again before the result is handed over: a
     * direction cuts off whatever was queued before it, and those cut-off lines must not hold the one synthesis
     * lock ahead of it - that queueing, on a minimum-priority thread, is what pushed long direction lines past
     * the caller's timeout while short alerts and the test line got through. A line cut off after it was made
     * still lands in the cache, so the next time it's instant.
     */
    fun synth(ctx: Context, id: String, speedPct: Int, text: String, out: File, cancelled: () -> Boolean = { false }): Boolean {
        // (the "·" in "destination · on the left" and the like is a pause to a reader, not a word)
        val clean = text.replace('·', ',').replace(Regex("\\s+"), " ").trim()
        if (!installed(ctx, id) || clean.isBlank()) return false
        return try {
            synchronized(lock) {
                val speed = speedPct.coerceIn(70, 130)
                val key = id + "-" + speed + "-" + MessageDigest.getInstance("SHA-256")
                    .digest(clean.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
                val cached = File(cacheDir(ctx), "$key.wav")
                if (cached.length() > 100) {
                    cached.setLastModified(System.currentTimeMillis())
                    if (cancelled()) return@synchronized false
                    cached.copyTo(out, overwrite = true)
                    return@synchronized out.length() > 100
                }
                if (cancelled()) return@synchronized false
                val audio = engine(ctx, id).generate(clean, speed = speed / 100f)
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

    /** Keeps the phrase cache under ~50 MB across every voice, oldest first out. */
    private fun trimCache(ctx: Context) {
        val files = cacheDir(ctx).listFiles()?.filter { it.isFile } ?: return
        var total = files.sumOf { it.length() }
        for (f in files.sortedBy { it.lastModified() }) {
            if (total <= 50_000_000L) break
            total -= f.length(); f.delete()
        }
    }
}
