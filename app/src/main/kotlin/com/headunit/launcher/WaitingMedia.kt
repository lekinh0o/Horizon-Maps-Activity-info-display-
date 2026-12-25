package com.headunit.launcher

import android.content.Context
import android.net.Uri
import java.io.File

/**
 * The video or GIF the driver imported for the waiting face (Vehicle
 * settings > Import video or GIF), kept in the app's own storage and
 * played in a loop while no route guides. It replaces the drawn neon
 * logo: the driver's own file, exactly as it is, fitted proportionally
 * to whatever window shows it. Importing checks the file's own magic
 * bytes (MP4/MOV, WebM or GIF) and its size before anything is saved;
 * a refused pick leaves the file in force exactly as it was.
 */
object WaitingMedia {
    /** The biggest file taken: a waiting loop, not a film. */
    const val MAX_BYTES = 50L * 1024 * 1024
    private const val PREFIX = "waiting_media_"

    /** What was imported: its stamp, size, kind ("video" or "gif") and name. */
    data class Info(val stamp: String, val size: Long, val kind: String,
                    val name: String) {
        val mediaId: String get() = "waiting_$stamp"
    }

    private fun parse(raw: String): Info? {
        val p = raw.split('|')
        if (p.size < 4 || p[0].isBlank()) return null
        return Info(p[0], p[1].toLongOrNull() ?: 0L, p[2],
            p.drop(3).joinToString("|"))
    }

    private fun keyOf(night: Boolean): String =
        if (night) PreferenceKeys.CLUSTER_WAITING_MEDIA_NIGHT
        else PreferenceKeys.CLUSTER_WAITING_MEDIA_DAY

    /** The file imported for one light alone: night also reads the
     *  single file from before the day/night split, as its own. */
    fun infoSlot(prefs: Prefs, night: Boolean): Info? =
        parse(prefs.s(keyOf(night), ""))
            ?: if (night) parse(prefs.s(
                PreferenceKeys.CLUSTER_WAITING_MEDIA, "")) else null

    /** The file for the light showing now, falling back to the other
     *  light's file while only one is imported. */
    fun info(prefs: Prefs, night: Boolean): Info? =
        infoSlot(prefs, night) ?: infoSlot(prefs, !night)

    /** Any waiting file at all, either light. */
    fun info(prefs: Prefs): Info? = info(prefs, true)

    fun hasAny(prefs: Prefs): Boolean = info(prefs) != null

    fun mediaId(prefs: Prefs): String? = info(prefs)?.mediaId

    private fun file(ctx: Context, info: Info): File =
        File(ctx.filesDir, "$PREFIX${info.stamp}." +
            if (info.kind == "gif") "gif" else "mp4")

    /** The imported file itself, or null with none imported or it gone. */
    fun file(ctx: Context, prefs: Prefs): File? = file(ctx, prefs, true)

    /** The file for the light showing now (the other light's as fallback). */
    fun file(ctx: Context, prefs: Prefs, night: Boolean): File? {
        val info = info(prefs, night) ?: return null
        val f = file(ctx, info)
        return if (f.isFile && f.length() > 0L) f else null
    }

    /**
     * Imports the picked file, replacing any previous one. Runs off the
     * main thread. Returns null on success, or a short refusal reason:
     * "unreadable", "too big" or "not media".
     */
    fun import(ctx: Context, prefs: Prefs, src: Uri, night: Boolean = true): String? {
        val cr = ctx.contentResolver
        val name = try {
            cr.query(src, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        } catch (e: Exception) { null } ?: "waiting.mp4"
        val stamp = System.currentTimeMillis().toString()
        val tmp = File(ctx.filesDir, "$PREFIX$stamp.tmp")
        return try {
            val input = cr.openInputStream(src) ?: return "unreadable"
            var total = 0L
            val head = ByteArray(16)
            var headLen = 0
            input.use { stream ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = stream.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > MAX_BYTES) return "too big"
                        if (headLen < head.size) {
                            val take = minOf(head.size - headLen, n)
                            System.arraycopy(buf, 0, head, headLen, take)
                            headLen += take
                        }
                        out.write(buf, 0, n)
                    }
                }
            }
            val kind = kindOf(head, headLen) ?: return "not media"
            val info = Info(stamp, total, kind, name)
            val dest = file(ctx, info)
            if (!tmp.renameTo(dest)) {
                tmp.copyTo(dest, overwrite = true); tmp.delete()
            }
            // this light's old file goes only once the new one stands;
            // the other light's file is untouched. A night import also
            // retires the single pre-split file it replaces
            infoSlot(prefs, night)?.let { old ->
                if (old.stamp != stamp) file(ctx, old).delete()
            }
            prefs.put(keyOf(night), "$stamp|$total|$kind|$name")
            if (night) prefs.put(PreferenceKeys.CLUSTER_WAITING_MEDIA, "")
            null
        } catch (e: Exception) {
            "unreadable"
        } finally {
            tmp.delete()
        }
    }

    /** Removes one light's file; the other light's keeps showing in
     *  both lights, and only with none left does the phrase return. */
    fun remove(ctx: Context, prefs: Prefs, night: Boolean = true) {
        infoSlot(prefs, night)?.let { file(ctx, it).delete() }
        prefs.put(keyOf(night), "")
        if (night) prefs.put(PreferenceKeys.CLUSTER_WAITING_MEDIA, "")
        if (!hasAny(prefs) &&
            prefs.s(PreferenceKeys.CLUSTER_WAITING_FACE, "") == "media")
            prefs.setClusterWaitingFace("phrase")
    }

    /** "gif" or "video" from the file's own first bytes, null for neither. */
    private fun kindOf(head: ByteArray, len: Int): String? {
        if (len >= 6 && head[0] == 'G'.code.toByte() &&
            head[1] == 'I'.code.toByte() && head[2] == 'F'.code.toByte() &&
            head[3] == '8'.code.toByte()) return "gif"
        // WebM/Matroska EBML header
        if (len >= 4 && head[0] == 0x1A.toByte() && head[1] == 0x45.toByte() &&
            head[2] == 0xDF.toByte() && head[3] == 0xA3.toByte()) return "video"
        // MP4/MOV: a size then "ftyp" at offset 4
        if (len >= 8 && head[4] == 'f'.code.toByte() &&
            head[5] == 't'.code.toByte() && head[6] == 'y'.code.toByte() &&
            head[7] == 'p'.code.toByte()) return "video"
        return null
    }
}
