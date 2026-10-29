package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.NovaThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.novaDataStore by preferencesDataStore(name = "nova_settings_store")

data class NovaSettingsState(
    val themeMode: NovaThemeMode = NovaThemeMode.AMOLED,
    val reducedMotion: Boolean = false,
    val activeProviderId: String = "firebase_gemini_flash",
    val fallbackProviderId: String = "firebase_gemini_lite",
    val customProvidersJson: String = "[]",
    val termuxWorkdir: String = "/data/data/com.termux/files/home",
    val termuxBackgroundMode: Boolean = true,
    val termuxTimeoutSec: Int = 30,
    val termuxLastVerifiedInfo: String = "",
    val requireApprovalForPackages: Boolean = true,
    val requireApprovalForFileOverwrite: Boolean = true,
    val requireApprovalForAllShell: Boolean = false,
    val keepFileBackups: Boolean = true,
    val browserHomeUrl: String = "https://developer.android.com",
    val browserEnableJs: Boolean = true,
    val notificationsEnabled: Boolean = true
) {
    fun getAllProviders(): List<AiProviderProfile> {
        val customList = try {
            val arr = JSONArray(customProvidersJson)
            (0 until arr.length()).map { AiProviderProfile.fromJson(arr.getJSONObject(it)) }
        } catch (_: Exception) {
            emptyList()
        }
        val merged = AiProviderProfile.defaultProfiles.toMutableList()
        for (custom in customList) {
            val existingIdx = merged.indexOfFirst { it.id == custom.id }
            if (existingIdx >= 0) {
                merged[existingIdx] = custom
            } else {
                merged.add(custom)
            }
        }
        return merged
    }

    fun getActiveProvider(): AiProviderProfile {
        val all = getAllProviders()
        return all.find { it.id == activeProviderId } ?: AiProviderProfile.defaultProfiles.first()
    }
}

class NovaPreferences(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val REDUCED_MOTION = booleanPreferencesKey("reduced_motion")
        val ACTIVE_PROVIDER_ID = stringPreferencesKey("active_provider_id")
        val FALLBACK_PROVIDER_ID = stringPreferencesKey("fallback_provider_id")
        val CUSTOM_PROVIDERS_JSON = stringPreferencesKey("custom_providers_json")
        val TERMUX_WORKDIR = stringPreferencesKey("termux_workdir")
        val TERMUX_BG_MODE = booleanPreferencesKey("termux_bg_mode")
        val TERMUX_TIMEOUT_SEC = intPreferencesKey("termux_timeout_sec")
        val TERMUX_LAST_VERIFIED = stringPreferencesKey("termux_last_verified")
        val REQ_APPROVAL_PACKAGES = booleanPreferencesKey("req_approval_packages")
        val REQ_APPROVAL_OVERWRITE = booleanPreferencesKey("req_approval_overwrite")
        val REQ_APPROVAL_ALL_SHELL = booleanPreferencesKey("req_approval_all_shell")
        val KEEP_FILE_BACKUPS = booleanPreferencesKey("keep_file_backups")
        val BROWSER_HOME_URL = stringPreferencesKey("browser_home_url")
        val BROWSER_ENABLE_JS = booleanPreferencesKey("browser_enable_js")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
    }

    val settingsFlow: Flow<NovaSettingsState> = context.novaDataStore.data.map { prefs ->
        val themeStr = prefs[Keys.THEME_MODE] ?: NovaThemeMode.AMOLED.name
        val themeMode = runCatching { NovaThemeMode.valueOf(themeStr) }
            .getOrDefault(NovaThemeMode.AMOLED)

        NovaSettingsState(
            themeMode = themeMode,
            reducedMotion = prefs[Keys.REDUCED_MOTION] ?: false,
            activeProviderId = prefs[Keys.ACTIVE_PROVIDER_ID] ?: "firebase_gemini_flash",
            fallbackProviderId = prefs[Keys.FALLBACK_PROVIDER_ID] ?: "firebase_gemini_lite",
            customProvidersJson = prefs[Keys.CUSTOM_PROVIDERS_JSON] ?: "[]",
            termuxWorkdir = prefs[Keys.TERMUX_WORKDIR] ?: "/data/data/com.termux/files/home",
            termuxBackgroundMode = prefs[Keys.TERMUX_BG_MODE] ?: true,
            termuxTimeoutSec = prefs[Keys.TERMUX_TIMEOUT_SEC] ?: 30,
            termuxLastVerifiedInfo = prefs[Keys.TERMUX_LAST_VERIFIED] ?: "",
            requireApprovalForPackages = prefs[Keys.REQ_APPROVAL_PACKAGES] ?: true,
            requireApprovalForFileOverwrite = prefs[Keys.REQ_APPROVAL_OVERWRITE] ?: true,
            requireApprovalForAllShell = prefs[Keys.REQ_APPROVAL_ALL_SHELL] ?: false,
            keepFileBackups = prefs[Keys.KEEP_FILE_BACKUPS] ?: true,
            browserHomeUrl = prefs[Keys.BROWSER_HOME_URL] ?: "https://developer.android.com",
            browserEnableJs = prefs[Keys.BROWSER_ENABLE_JS] ?: true,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true
        )
    }

    suspend fun updateThemeMode(mode: NovaThemeMode) {
        context.novaDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun updateReducedMotion(enabled: Boolean) {
        context.novaDataStore.edit { it[Keys.REDUCED_MOTION] = enabled }
    }

    suspend fun updateActiveProvider(providerId: String) {
        context.novaDataStore.edit { it[Keys.ACTIVE_PROVIDER_ID] = providerId }
    }

    suspend fun updateFallbackProvider(providerId: String) {
        context.novaDataStore.edit { it[Keys.FALLBACK_PROVIDER_ID] = providerId }
    }

    suspend fun saveCustomProvider(profile: AiProviderProfile) {
        context.novaDataStore.edit { prefs ->
            val currentJson = prefs[Keys.CUSTOM_PROVIDERS_JSON] ?: "[]"
            val arr = try { JSONArray(currentJson) } catch (_: Exception) { JSONArray() }
            val updated = JSONArray()
            var replaced = false
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                if (obj.optString("id") == profile.id) {
                    updated.put(profile.toJson())
                    replaced = true
                } else {
                    updated.put(obj)
                }
            }
            if (!replaced) {
                updated.put(profile.toJson())
            }
            prefs[Keys.CUSTOM_PROVIDERS_JSON] = updated.toString()
        }
    }

    suspend fun deleteCustomProvider(providerId: String) {
        context.novaDataStore.edit { prefs ->
            val currentJson = prefs[Keys.CUSTOM_PROVIDERS_JSON] ?: "[]"
            val arr = try { JSONArray(currentJson) } catch (_: Exception) { JSONArray() }
            val updated = JSONArray()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                if (obj.optString("id") != providerId) {
                    updated.put(obj)
                }
            }
            prefs[Keys.CUSTOM_PROVIDERS_JSON] = updated.toString()
        }
    }

    suspend fun updateTermuxSettings(workdir: String, background: Boolean, timeoutSec: Int) {
        context.novaDataStore.edit { prefs ->
            prefs[Keys.TERMUX_WORKDIR] = workdir.trim().ifEmpty { "/data/data/com.termux/files/home" }
            prefs[Keys.TERMUX_BG_MODE] = background
            prefs[Keys.TERMUX_TIMEOUT_SEC] = timeoutSec.coerceIn(5, 180)
        }
    }

    suspend fun recordTermuxVerified(info: String) {
        context.novaDataStore.edit { prefs ->
            prefs[Keys.TERMUX_LAST_VERIFIED] = info
        }
    }

    suspend fun updateSecuritySettings(
        requirePackages: Boolean,
        requireOverwrite: Boolean,
        requireAllShell: Boolean,
        keepBackups: Boolean
    ) {
        context.novaDataStore.edit { prefs ->
            prefs[Keys.REQ_APPROVAL_PACKAGES] = requirePackages
            prefs[Keys.REQ_APPROVAL_OVERWRITE] = requireOverwrite
            prefs[Keys.REQ_APPROVAL_ALL_SHELL] = requireAllShell
            prefs[Keys.KEEP_FILE_BACKUPS] = keepBackups
        }
    }

    suspend fun updateBrowserSettings(homeUrl: String, enableJs: Boolean) {
        context.novaDataStore.edit { prefs ->
            prefs[Keys.BROWSER_HOME_URL] = homeUrl.trim().ifEmpty { "https://developer.android.com" }
            prefs[Keys.BROWSER_ENABLE_JS] = enableJs
        }
    }

    suspend fun updateNotifications(enabled: Boolean) {
        context.novaDataStore.edit { prefs ->
            prefs[Keys.NOTIFICATIONS_ENABLED] = enabled
        }
    }

    /**
     * Exports non-secret settings to JSON. Secret API keys are stored in Android Keystore
     * and are strictly excluded from export.
     */
    suspend fun exportSettingsJson(): String {
        val state = settingsFlow.first()
        return JSONObject().apply {
            put("app", "NOVA")
            put("exportVersion", 1)
            put("exportedAt", System.currentTimeMillis())
            put("secretsIncluded", false)
            put("themeMode", state.themeMode.name)
            put("reducedMotion", state.reducedMotion)
            put("activeProviderId", state.activeProviderId)
            put("fallbackProviderId", state.fallbackProviderId)
            put("customProviders", JSONArray(state.customProvidersJson))
            put("termuxWorkdir", state.termuxWorkdir)
            put("termuxBackgroundMode", state.termuxBackgroundMode)
            put("termuxTimeoutSec", state.termuxTimeoutSec)
            put("requireApprovalForPackages", state.requireApprovalForPackages)
            put("requireApprovalForFileOverwrite", state.requireApprovalForFileOverwrite)
            put("requireApprovalForAllShell", state.requireApprovalForAllShell)
            put("keepFileBackups", state.keepFileBackups)
            put("browserHomeUrl", state.browserHomeUrl)
            put("browserEnableJs", state.browserEnableJs)
        }.toString(2)
    }

    suspend fun importSettingsJson(jsonString: String): Result<Unit> {
        return runCatching {
            val obj = JSONObject(jsonString)
            context.novaDataStore.edit { prefs ->
                obj.optString("themeMode").takeIf { it.isNotBlank() }?.let {
                    prefs[Keys.THEME_MODE] = it
                }
                if (obj.has("reducedMotion")) prefs[Keys.REDUCED_MOTION] = obj.getBoolean("reducedMotion")
                obj.optString("activeProviderId").takeIf { it.isNotBlank() }?.let {
                    prefs[Keys.ACTIVE_PROVIDER_ID] = it
                }
                obj.optString("fallbackProviderId").takeIf { it.isNotBlank() }?.let {
                    prefs[Keys.FALLBACK_PROVIDER_ID] = it
                }
                obj.optJSONArray("customProviders")?.let {
                    prefs[Keys.CUSTOM_PROVIDERS_JSON] = it.toString()
                }
                obj.optString("termuxWorkdir").takeIf { it.isNotBlank() }?.let {
                    prefs[Keys.TERMUX_WORKDIR] = it
                }
                if (obj.has("termuxBackgroundMode")) {
                    prefs[Keys.TERMUX_BG_MODE] = obj.getBoolean("termuxBackgroundMode")
                }
                if (obj.has("termuxTimeoutSec")) {
                    prefs[Keys.TERMUX_TIMEOUT_SEC] = obj.getInt("termuxTimeoutSec").coerceIn(5, 180)
                }
                if (obj.has("requireApprovalForPackages")) {
                    prefs[Keys.REQ_APPROVAL_PACKAGES] = obj.getBoolean("requireApprovalForPackages")
                }
                if (obj.has("requireApprovalForFileOverwrite")) {
                    prefs[Keys.REQ_APPROVAL_OVERWRITE] = obj.getBoolean("requireApprovalForFileOverwrite")
                }
                if (obj.has("requireApprovalForAllShell")) {
                    prefs[Keys.REQ_APPROVAL_ALL_SHELL] = obj.getBoolean("requireApprovalForAllShell")
                }
                if (obj.has("keepFileBackups")) {
                    prefs[Keys.KEEP_FILE_BACKUPS] = obj.getBoolean("keepFileBackups")
                }
                obj.optString("browserHomeUrl").takeIf { it.isNotBlank() }?.let {
                    prefs[Keys.BROWSER_HOME_URL] = it
                }
                if (obj.has("browserEnableJs")) {
                    prefs[Keys.BROWSER_ENABLE_JS] = obj.getBoolean("browserEnableJs")
                }
            }
        }
    }

    suspend fun clearAllSettings() {
        context.novaDataStore.edit { it.clear() }
    }
}
