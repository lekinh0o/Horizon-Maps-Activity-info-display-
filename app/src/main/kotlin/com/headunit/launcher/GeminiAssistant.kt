package com.headunit.launcher

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.security.KeyStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * The optional Gemini assistant pilot: the driver's own Gemini API key, pasted in Settings, a
 * short text question in Settings (stage 0) and a read-only trip copilot on the phone's Drive
 * screen (stage 1). Nothing else in the app talks to Gemini - this object is the single call
 * site, so context is added here instead of spreading requests around.
 *
 * The key never lives in the normal settings: it is encrypted with an AES-GCM key that stays in
 * the Android Keystore (non-exportable) and the ciphertext sits in its own preferences file, so
 * the Horizon backup, the problem report and the diagnostics can never carry it, and Android
 * backup is off for the app anyway. Removing the key deletes the ciphertext and the Keystore
 * entry. If the Keystore fails, nothing is saved in plain text.
 */
object GeminiAssistant {

    /** The short model list the settings offer; the first is the default. */
    val MODELS = listOf(
        "gemini-3.5-flash-lite" to "Gemini 3.5 Flash-Lite",
        "gemini-3.1-flash-lite" to "Gemini 3.1 Flash-Lite",
    )
    val DEFAULT_MODEL: String get() = MODELS[0].first

    enum class Kind { NO_KEY, KEY, MODEL, LIMIT, DAILY, OFFLINE, NETWORK, BLOCKED, EMPTY, STORE }

    class GeminiException(val kind: Kind) : Exception(kind.name)

    class Answer(val text: String, val tokens: Int)

    private const val PREFS_FILE = "gemini_assistant"
    private const val CIPHER_TEXT = "key_cipher"
    private const val KEY_ALIAS = "horizon_gemini_key"

    // ------------------------------------------------------------------ the key at rest

    private fun store(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)

    fun hasKey(ctx: Context): Boolean = store(ctx).getString(CIPHER_TEXT, null) != null

    /** Encrypts and saves [raw]; throws [Kind.STORE] and saves nothing when the Keystore fails. */
    fun saveKey(ctx: Context, raw: String) {
        val key = raw.trim()
        if (key.isEmpty()) throw GeminiException(Kind.NO_KEY)
        val sealed = try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, keystoreKey(create = true))
            val iv = cipher.iv ?: throw IllegalStateException("no iv")
            Base64.encodeToString(iv + cipher.doFinal(key.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
        } catch (e: Exception) {
            throw GeminiException(Kind.STORE)
        }
        if (!store(ctx).edit().putString(CIPHER_TEXT, sealed).commit()) throw GeminiException(Kind.STORE)
    }

    /** Deletes the ciphertext and the Keystore entry; the caller also switches the assistant off. */
    fun removeKey(ctx: Context) {
        store(ctx).edit().remove(CIPHER_TEXT).commit()
        try {
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (ks.containsAlias(KEY_ALIAS)) ks.deleteEntry(KEY_ALIAS)
        } catch (e: Exception) { }
    }

    private fun loadKey(ctx: Context): String {
        val sealed = store(ctx).getString(CIPHER_TEXT, null) ?: throw GeminiException(Kind.NO_KEY)
        return try {
            val bytes = Base64.decode(sealed, Base64.NO_WRAP)
            // (the first 12 bytes are the GCM iv the cipher chose when sealing)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, keystoreKey(create = false),
                GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
            String(cipher.doFinal(bytes.copyOfRange(12, bytes.size)), Charsets.UTF_8)
        } catch (e: Exception) {
            // (the Keystore entry is gone or the ciphertext is damaged: treat it as no key,
            // so the settings ask for the key again instead of failing every question)
            throw GeminiException(Kind.NO_KEY)
        }
    }

    private fun keystoreKey(create: Boolean): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        if (!create) throw IllegalStateException("no keystore entry")
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    // ------------------------------------------------------------------ asking

    /** Today's local question count, resetting itself on a new day. No question or answer is kept. */
    fun usedToday(prefs: Prefs): Int {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        if (prefs.s(PreferenceKeys.GEMINI_DAY, "") != today) {
            prefs.put(PreferenceKeys.GEMINI_DAY, today)
            prefs.put(PreferenceKeys.GEMINI_COUNT, 0)
            return 0
        }
        return prefs.i(PreferenceKeys.GEMINI_COUNT, 0)
    }

    fun dailyLimit(prefs: Prefs): Int = prefs.i(PreferenceKeys.GEMINI_DAILY, 30).coerceIn(1, 200)

    fun model(prefs: Prefs): String =
        prefs.s(PreferenceKeys.GEMINI_MODEL, DEFAULT_MODEL).takeIf { m -> MODELS.any { it.first == m } } ?: DEFAULT_MODEL

    /**
     * One short question, answered in Portuguese. Blocking: call it off the main thread.
     * No route or location context goes with it - only the question itself (the Settings test).
     */
    fun ask(ctx: Context, prefs: Prefs, question: String): Answer =
        call(ctx, prefs, question.trim(), maxTokens = 320,
            system = "You are the assistant inside Horizon Nav, a navigation app. " +
                "Answer in Brazilian Portuguese, briefly, in at most three short sentences. " +
                "You have no live traffic, route or location data in this version: never invent any.")

    /**
     * Stage 1, the read-only trip copilot: [context] is the small summary the Drive screen builds
     * at the moment of the question (guiding or not, destination in short form, ETA, distance,
     * delay, next turn, known alerts, panel style) - never precise location, history or settings.
     * The model may only explain that context; it executes nothing. Blocking, like [ask].
     */
    fun askTrip(ctx: Context, prefs: Prefs, question: String, context: String): Answer =
        call(ctx, prefs,
            "Trip context from the app (the only facts you may use):\n" + context.trim() +
                "\n\nDriver's question: " + question.trim(),
            maxTokens = 220,
            system = "You are the read-only trip copilot inside Horizon Nav, a navigation app. " +
                "Answer in Brazilian Portuguese, in one or two short sentences a driver can grasp at a glance. " +
                "Use only the trip context in the message: never invent traffic, cameras, places, prices, times or delays. " +
                "If the context does not hold the answer, say the app does not show that. " +
                "You cannot change anything in this version: if asked to add a stop, avoid tolls or roads, " +
                "change the panel style or any setting, say confirmed actions come in the next stage and, " +
                "when you know it, give the short manual path in the app instead.")

    /** The smallest possible call, to prove the key and the model work. Counts towards the day. */
    fun test(ctx: Context, prefs: Prefs): Answer =
        call(ctx, prefs, "Reply with exactly: OK", maxTokens = 16,
            system = "You are the assistant inside Horizon Nav, a navigation app. " +
                "Answer in Brazilian Portuguese, briefly, in at most three short sentences. " +
                "You have no live traffic, route or location data in this version: never invent any.")

    private fun call(ctx: Context, prefs: Prefs, question: String, maxTokens: Int, system: String): Answer {
        if (question.isEmpty()) throw GeminiException(Kind.EMPTY)
        val key = loadKey(ctx)
        if (usedToday(prefs) >= dailyLimit(prefs)) throw GeminiException(Kind.DAILY)
        // (counted before the call, so a failing key or a dead network cannot be hammered for free)
        prefs.put(PreferenceKeys.GEMINI_COUNT, usedToday(prefs) + 1)

        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(
                JSONObject().put("text", system))))
            .put("contents", JSONArray().put(
                JSONObject().put("role", "user")
                    .put("parts", JSONArray().put(JSONObject().put("text", question)))))
            .put("generationConfig", JSONObject()
                .put("maxOutputTokens", maxTokens)
                .put("temperature", 0.4))
            .toString()

        val reply = try {
            Http.request(
                "https://generativelanguage.googleapis.com/v1beta/models/${model(prefs)}:generateContent",
                method = "POST", body = body, contentType = "application/json",
                // (the key rides in the header, never in the address, so it cannot land in a log)
                headers = mapOf("x-goog-api-key" to key),
                connectMs = 8_000, readMs = 20_000, maxBytes = 256 * 1024, what = "Gemini",
            )
        } catch (e: IOException) {
            throw GeminiException(if (Net.offline) Kind.OFFLINE else Kind.NETWORK)
        }

        if (!reply.ok) throw GeminiException(when (reply.code) {
            400 -> Kind.KEY
            401, 403 -> Kind.KEY
            404 -> Kind.MODEL
            429 -> Kind.LIMIT
            else -> Kind.NETWORK
        })

        val o = try { JSONObject(reply.body) } catch (e: Exception) { throw GeminiException(Kind.EMPTY) }
        if (o.optJSONObject("promptFeedback")?.optString("blockReason")?.isNotBlank() == true)
            throw GeminiException(Kind.BLOCKED)
        val parts = o.optJSONArray("candidates")?.optJSONObject(0)
            ?.optJSONObject("content")?.optJSONArray("parts")
        val text = buildString {
            if (parts != null) for (i in 0 until parts.length()) append(parts.optJSONObject(i)?.optString("text").orEmpty())
        }.trim()
        if (text.isEmpty()) throw GeminiException(Kind.EMPTY)
        val tokens = o.optJSONObject("usageMetadata")?.optInt("totalTokenCount", 0) ?: 0
        return Answer(text, tokens)
    }
}
