package app.chompass.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import app.chompass.models.AIProvider
import app.chompass.models.SpeechProvider
import java.util.UUID

private val INVISIBLE_KEY_CHARS = setOf('\u200B', '\u200C', '\u200D', '\u2060', '\uFEFF')

/** Trims a pasted key and strips zero-width/invisible characters that break auth. */
internal fun sanitizeKey(value: String): String =
    value.filterNot { it in INVISIBLE_KEY_CHARS }.trim()

/**
 * Encrypted per-provider API key storage — the Android equivalent of iOS Keychain.
 * Backed by EncryptedSharedPreferences (AES-256).
 */
class KeyStore(context: Context, prefsOverride: SharedPreferences? = null) {
    private val prefs: SharedPreferences = prefsOverride ?: openOrRecover(context)

    fun save(key: String, value: String) {
        prefs.edit().putString(key, sanitizeKey(value)).apply()
    }

    fun load(key: String): String? = prefs.getString(key, null)?.let(::sanitizeKey)?.takeIf { it.isNotEmpty() }

    fun delete(key: String) {
        prefs.edit().remove(key).apply()
    }

    // AI providers
    fun apiKey(provider: AIProvider): String? = load(AI_PREFIX + provider.name)
    fun setApiKey(provider: AIProvider, key: String?) {
        val storageKey = AI_PREFIX + provider.name
        if (key.isNullOrEmpty()) delete(storageKey) else save(storageKey, key)
    }

    /** Fallback-slot API key, stored under its own prefix: a fallback that reuses the
     *  primary provider (e.g. a second OpenAI-compatible endpoint) must not share the
     *  primary's key — otherwise the last key entered wins for both slots. */
    fun fallbackApiKey(provider: AIProvider): String? = load(AI_FALLBACK_PREFIX + provider.name)
    fun setFallbackApiKey(provider: AIProvider, key: String?) {
        val storageKey = AI_FALLBACK_PREFIX + provider.name
        if (key.isNullOrEmpty()) delete(storageKey) else save(storageKey, key)
    }

    // AI profiles: each named profile owns its key, keyed by profile UUID, so
    // switching profiles never shares or clobbers another profile's credential.
    fun profileApiKey(id: UUID): String? = load(PROFILE_AI_PREFIX + id)
    fun setProfileApiKey(id: UUID, key: String?) {
        val storageKey = PROFILE_AI_PREFIX + id
        if (key.isNullOrEmpty()) delete(storageKey) else save(storageKey, key)
    }

    /**
     * Removes every legacy per-provider AI keychain entry (primary
     * `apikey_<P>` and fallback `apikey_fallback_<P>` slots) after
     * [ensureAiProfilesMigratedImpl] copied them into per-profile entries.
     * Per-profile keys (`apikey_profile_…`) are NOT legacy and stay; speech /
     * WebDAV / mealie keys are untouched.
     */
    fun clearLegacyAiKeys() {
        val doomed = prefs.all.keys.filter {
            it.startsWith(AI_PREFIX) && !it.startsWith(PROFILE_AI_PREFIX)
        }
        if (doomed.isEmpty()) return
        prefs.edit().apply { doomed.forEach(::remove) }.apply()
    }

    /**
     * Deletes `apikey_profile_*` entries whose id is not in [liveIds], including
     * malformed suffixes. Speech, WebDAV, Mealie, and legacy `apikey_` /
     * `apikey_fallback_` keys are left for [clearLegacyAiKeys].
     */
    fun retainProfileKeys(liveIds: Set<UUID>) {
        val doomed = prefs.all.keys.filter { key ->
            if (!key.startsWith(PROFILE_AI_PREFIX)) return@filter false
            val id = runCatching { UUID.fromString(key.removePrefix(PROFILE_AI_PREFIX)) }.getOrNull()
            id == null || id !in liveIds
        }
        if (doomed.isEmpty()) return
        prefs.edit().apply { doomed.forEach(::remove) }.apply()
    }

    // Speech providers
    fun speechApiKey(provider: SpeechProvider): String? = load(STT_PREFIX + provider.name)
    fun setSpeechApiKey(provider: SpeechProvider, key: String?) {
        val storageKey = STT_PREFIX + provider.name
        if (key.isNullOrEmpty()) delete(storageKey) else save(storageKey, key)
    }

    fun webDavPassword(): String? = load(WEBDAV_PASSWORD_KEY)
    fun setWebDavPassword(password: String?) {
        if (password.isNullOrEmpty()) delete(WEBDAV_PASSWORD_KEY) else save(WEBDAV_PASSWORD_KEY, password)
    }

    fun mealieToken(): String? = load(MEALIE_TOKEN_KEY)
    fun setMealieToken(token: String?) {
        if (token.isNullOrEmpty()) delete(MEALIE_TOKEN_KEY) else save(MEALIE_TOKEN_KEY, token)
    }

    fun tandoorToken(): String? = load(TANDOOR_TOKEN_KEY)
    fun setTandoorToken(token: String?) {
        if (token.isNullOrEmpty()) delete(TANDOOR_TOKEN_KEY) else save(TANDOOR_TOKEN_KEY, token)
    }

    fun clearAll() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val TAG = "FudAIKeyStore"
        private const val FILE_NAME = "fudai_keychain"
        private const val AI_PREFIX = "apikey_"
        private const val AI_FALLBACK_PREFIX = "apikey_fallback_"
        private const val PROFILE_AI_PREFIX = "apikey_profile_"
        private const val STT_PREFIX = "speechApiKey_"
        private const val WEBDAV_PASSWORD_KEY = "webdav_password"
        private const val MEALIE_TOKEN_KEY = "mealie_token"
        private const val TANDOOR_TOKEN_KEY = "tandoor_token"

        /**
         * Open EncryptedSharedPreferences. On Android 14/15 (and occasionally
         * older), the AndroidKeystore master-key alias survives `pm uninstall`
         * but the encrypted prefs file does not — so a reinstall (debug build,
         * Play Store update from a deleted install, etc.) hits an
         * `AEADBadTagException` on the first read because the surviving alias
         * can't decrypt a freshly-generated keyset header.
         *
         * Recovery path: a transient open failure (I/O error, disk full) gets
         * one retry first — no data loss. Only when the retry also fails do we
         * wipe both the prefs file AND the AndroidKeystore alias, then rebuild.
         * The documented reinstall `AEADBadTagException` fails both attempts
         * deterministically and still takes the wipe path. The user only loses
         * cached API keys, which they'd re-enter on first run anyway. Without
         * this, the app crashes on Application.onCreate before showing any UI.
         */
        private fun openOrRecover(context: Context): SharedPreferences {
            return try {
                build(context)
            } catch (first: Exception) {
                Log.w(TAG, "EncryptedSharedPreferences open failed; retrying before wipe", first)
                try {
                    build(context)
                } catch (second: Exception) {
                    Log.w(TAG, "EncryptedSharedPreferences open failed twice; wiping keychain", second)
                    runCatching { context.deleteSharedPreferences(FILE_NAME) }
                    runCatching {
                        val ks = java.security.KeyStore.getInstance("AndroidKeyStore")
                        ks.load(null)
                        ks.deleteEntry(MasterKey.DEFAULT_MASTER_KEY_ALIAS)
                    }
                    build(context)
                }
            }
        }

        private fun build(context: Context): SharedPreferences {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            return EncryptedSharedPreferences.create(
                context,
                FILE_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }
    }
}
