package meow.pawdl.pawjects.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.pawdlDataStore: DataStore<Preferences> by preferencesDataStore(name = "pawdl_settings")

class SettingsRepository(private val context: Context) {
    private object Keys {
        val EXPERT_MODE = booleanPreferencesKey("expert_mode")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val AMOLED_BLACK = booleanPreferencesKey("amoled_black")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val UPDATE_CHANNEL = stringPreferencesKey("update_channel")
        val LAST_ENGINE_VERSION = stringPreferencesKey("last_engine_version")
        val ARIA2C_ENABLED = booleanPreferencesKey("aria2c_enabled")
        val AUTO_RETRY_ENABLED = booleanPreferencesKey("auto_retry_enabled")
        val FILENAME_TEMPLATE = stringPreferencesKey("filename_template")
        val EMBED_METADATA_THUMB = booleanPreferencesKey("embed_metadata_thumb")
        val SUBTITLES_ENABLED = booleanPreferencesKey("subtitles_enabled")
        val SUBTITLE_LANGUAGE = stringPreferencesKey("subtitle_language")
        val AUTO_FETCH_ON_PASTE = booleanPreferencesKey("auto_fetch_on_paste")
        val JS_RUNTIME_ENABLED = booleanPreferencesKey("js_runtime_enabled")
        val JS_RUNTIME_TYPE = stringPreferencesKey("js_runtime_type")
        val JS_RUNTIME_PATH = stringPreferencesKey("js_runtime_path")
        val STRIP_TRACKING_PARAMS = booleanPreferencesKey("strip_tracking_params")
        val DEFAULT_BOT_FALLBACK = booleanPreferencesKey("default_bot_fallback")
        val COOKIES_ENABLED = booleanPreferencesKey("cookies_enabled")
        val ENABLED_COOKIE_DOMAINS = stringSetPreferencesKey("enabled_cookie_domains")
        val DEFAULT_FORMAT_PRESET_ID = stringPreferencesKey("default_format_preset_id")
        val SPLIT_AUDIO_VIDEO_SUBFOLDERS = booleanPreferencesKey("split_audio_video_subfolders")
        val CLIPBOARD_AUTO_DETECT = booleanPreferencesKey("clipboard_auto_detect")
        val CUSTOM_COMMAND_FLAGS = stringPreferencesKey("custom_command_flags")
        val AUTO_PLAY_PASTED_LINKS = booleanPreferencesKey("auto_play_pasted_links")
        val START_PREVIEW_MUTED = booleanPreferencesKey("start_preview_muted")
    }

    val settings: Flow<PawDLSettings> = context.pawdlDataStore.data
        .catch { ex ->
            if (ex is IOException) emit(emptyPreferences()) else throw ex
        }
        .map { prefs ->
            PawDLSettings(
                expertMode = prefs[Keys.EXPERT_MODE] ?: false,
                themeMode = prefs[Keys.THEME_MODE]
                    ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                    ?: ThemeMode.DARK,
                amoledBlack = prefs[Keys.AMOLED_BLACK] ?: true,
                dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
                updateChannel = prefs[Keys.UPDATE_CHANNEL]
                    ?.let { runCatching { EngineUpdateChannel.valueOf(it) }.getOrNull() }
                    ?: EngineUpdateChannel.STABLE,
                lastEngineVersion = prefs[Keys.LAST_ENGINE_VERSION].orEmpty(),
                aria2cEnabled = prefs[Keys.ARIA2C_ENABLED] ?: false,
                autoRetryEnabled = prefs[Keys.AUTO_RETRY_ENABLED] ?: true,
                filenameTemplate = prefs[Keys.FILENAME_TEMPLATE]
                    ?.takeIf { it.isNotBlank() }
                    ?: FilenameTemplates.DEFAULT,
                embedMetadataAndThumbnail = prefs[Keys.EMBED_METADATA_THUMB] ?: true,
                subtitlesEnabled = prefs[Keys.SUBTITLES_ENABLED] ?: false,
                subtitleLanguage = prefs[Keys.SUBTITLE_LANGUAGE]
                    ?.takeIf { it.isNotBlank() }
                    ?: "en",
                autoFetchOnPaste = prefs[Keys.AUTO_FETCH_ON_PASTE] ?: true,
                jsRuntimeEnabled = prefs[Keys.JS_RUNTIME_ENABLED] ?: false,
                jsRuntimeType = prefs[Keys.JS_RUNTIME_TYPE]
                    ?.let { runCatching { JsRuntimeType.valueOf(it) }.getOrNull() }
                    ?: JsRuntimeType.DENO,
                jsRuntimePath = prefs[Keys.JS_RUNTIME_PATH].orEmpty(),
                stripTrackingParams = prefs[Keys.STRIP_TRACKING_PARAMS] ?: true,
                defaultBotFallback = prefs[Keys.DEFAULT_BOT_FALLBACK] ?: false,
                cookiesEnabled = prefs[Keys.COOKIES_ENABLED] ?: false,
                enabledCookieDomains = prefs[Keys.ENABLED_COOKIE_DOMAINS] ?: emptySet(),
                defaultFormatPresetId = prefs[Keys.DEFAULT_FORMAT_PRESET_ID]
                    ?.takeIf { it.isNotBlank() }
                    ?: "best_video",
                splitAudioVideoSubfolders = prefs[Keys.SPLIT_AUDIO_VIDEO_SUBFOLDERS] ?: false,
                clipboardAutoDetect = prefs[Keys.CLIPBOARD_AUTO_DETECT] ?: true,
                customCommandFlags = prefs[Keys.CUSTOM_COMMAND_FLAGS].orEmpty(),
                autoPlayPastedLinks = prefs[Keys.AUTO_PLAY_PASTED_LINKS] ?: true,
                startPreviewMuted = prefs[Keys.START_PREVIEW_MUTED] ?: false
            )
        }

    suspend fun current(): PawDLSettings = settings.first()

    suspend fun setExpertMode(enabled: Boolean) {
        context.pawdlDataStore.edit { it[Keys.EXPERT_MODE] = enabled }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.pawdlDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAmoledBlack(enabled: Boolean) {
        context.pawdlDataStore.edit { it[Keys.AMOLED_BLACK] = enabled }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.pawdlDataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setUpdateChannel(channel: EngineUpdateChannel) {
        context.pawdlDataStore.edit { it[Keys.UPDATE_CHANNEL] = channel.name }
    }

    suspend fun setLastEngineVersion(version: String) {
        context.pawdlDataStore.edit { it[Keys.LAST_ENGINE_VERSION] = version }
    }

    suspend fun setAria2cEnabled(enabled: Boolean) {
        context.pawdlDataStore.edit { it[Keys.ARIA2C_ENABLED] = enabled }
    }

    suspend fun setAutoRetryEnabled(enabled: Boolean) {
        context.pawdlDataStore.edit { it[Keys.AUTO_RETRY_ENABLED] = enabled }
    }

    suspend fun setFilenameTemplate(template: String) {
        val cleaned = template.trim().ifBlank { FilenameTemplates.DEFAULT }
        context.pawdlDataStore.edit { it[Keys.FILENAME_TEMPLATE] = cleaned }
    }

    suspend fun setEmbedMetadataAndThumbnail(enabled: Boolean) {
        context.pawdlDataStore.edit { it[Keys.EMBED_METADATA_THUMB] = enabled }
    }

    suspend fun setSubtitlesEnabled(enabled: Boolean) {
        context.pawdlDataStore.edit { it[Keys.SUBTITLES_ENABLED] = enabled }
    }

    suspend fun setSubtitleLanguage(lang: String) {
        val cleaned = lang.trim().ifBlank { "en" }
        context.pawdlDataStore.edit { it[Keys.SUBTITLE_LANGUAGE] = cleaned }
    }

    suspend fun setAutoFetchOnPaste(enabled: Boolean) {
        context.pawdlDataStore.edit { it[Keys.AUTO_FETCH_ON_PASTE] = enabled }
    }

    suspend fun setJsRuntimeEnabled(enabled: Boolean) {
        context.pawdlDataStore.edit { it[Keys.JS_RUNTIME_ENABLED] = enabled }
    }

    suspend fun setJsRuntimeType(type: JsRuntimeType) {
        context.pawdlDataStore.edit { it[Keys.JS_RUNTIME_TYPE] = type.name }
    }

    suspend fun setJsRuntimePath(path: String) {
        context.pawdlDataStore.edit { it[Keys.JS_RUNTIME_PATH] = path.trim() }
    }

    suspend fun setStripTrackingParams(enabled: Boolean) {
        context.pawdlDataStore.edit { it[Keys.STRIP_TRACKING_PARAMS] = enabled }
    }

    suspend fun setDefaultBotFallback(enabled: Boolean) {
        context.pawdlDataStore.edit { it[Keys.DEFAULT_BOT_FALLBACK] = enabled }
    }

    suspend fun setCookiesEnabled(enabled: Boolean) {
        context.pawdlDataStore.edit { it[Keys.COOKIES_ENABLED] = enabled }
    }

    suspend fun setCookieDomainEnabled(domainKey: String, enabled: Boolean) {
        context.pawdlDataStore.edit { prefs ->
            val next = prefs[Keys.ENABLED_COOKIE_DOMAINS]?.toMutableSet() ?: mutableSetOf()
            if (enabled) next.add(domainKey) else next.remove(domainKey)
            prefs[Keys.ENABLED_COOKIE_DOMAINS] = next
        }
    }

    suspend fun setDefaultFormatPresetId(presetId: String) {
        val cleaned = presetId.trim().ifBlank { "best_video" }
        context.pawdlDataStore.edit { it[Keys.DEFAULT_FORMAT_PRESET_ID] = cleaned }
    }

    suspend fun setSplitAudioVideoSubfolders(enabled: Boolean) {
        context.pawdlDataStore.edit { it[Keys.SPLIT_AUDIO_VIDEO_SUBFOLDERS] = enabled }
    }

    suspend fun setClipboardAutoDetect(enabled: Boolean) {
        context.pawdlDataStore.edit { it[Keys.CLIPBOARD_AUTO_DETECT] = enabled }
    }

    suspend fun setCustomCommandFlags(flags: String) {
        context.pawdlDataStore.edit { it[Keys.CUSTOM_COMMAND_FLAGS] = flags.trim() }
    }

    suspend fun setAutoPlayPastedLinks(enabled: Boolean) {
        context.pawdlDataStore.edit { it[Keys.AUTO_PLAY_PASTED_LINKS] = enabled }
    }

    suspend fun setStartPreviewMuted(enabled: Boolean) {
        context.pawdlDataStore.edit { it[Keys.START_PREVIEW_MUTED] = enabled }
    }
}
