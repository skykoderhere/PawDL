package meow.pawdl.pawjects.data.preferences

enum class ThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System")
}

enum class EngineUpdateChannel(val label: String) {
    STABLE("Stable"),
    NIGHTLY("Nightly")
}

enum class JsRuntimeType(val flagName: String, val label: String) {
    DENO("deno", "Deno"),
    NODE("node", "Node.js"),
    QUICKJS("quickjs", "QuickJS"),
    QUICKJS_NG("quickjs-ng", "QuickJS-NG")
}

enum class CookieDomain(val domainKey: String, val label: String, val hostSuffixes: List<String>) {
    YOUTUBE("youtube.com", "YouTube", listOf("youtube.com", "youtu.be")),
    INSTAGRAM("instagram.com", "Instagram", listOf("instagram.com")),
    X("x.com", "X / Twitter", listOf("x.com", "twitter.com")),
    REDDIT("reddit.com", "Reddit", listOf("reddit.com", "redd.it")),
    TIKTOK("tiktok.com", "TikTok", listOf("tiktok.com"));

    companion object {
        fun matchHost(host: String?): CookieDomain? {
            val normalized = host?.lowercase()?.removePrefix("www.") ?: return null
            return entries.firstOrNull { domain ->
                domain.hostSuffixes.any { suffix ->
                    normalized == suffix || normalized.endsWith(".$suffix")
                }
            }
        }
    }
}

object FilenameTemplates {
    const val DEFAULT = "%(title).80B [%(id)s].%(ext)s"
    const val TITLE_ONLY = "%(title).100B.%(ext)s"
    const val CREATOR_TITLE = "%(uploader).30B - %(title).70B.%(ext)s"
    const val DATE_TITLE = "%(upload_date)s - %(title).70B.%(ext)s"

    val SIMPLE_PRESETS = listOf(
        "Title only" to TITLE_ONLY,
        "Creator - Title" to CREATOR_TITLE,
        "Date - Title" to DATE_TITLE
    )

    val PRESETS = listOf(
        "Title + ID" to DEFAULT,
        "Title only" to TITLE_ONLY,
        "Creator - Title" to CREATOR_TITLE,
        "Date - Title" to DATE_TITLE
    )
}

enum class BrowserSearchEngine(val label: String, val searchUrlTemplate: String) {
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q=%s"),
    GOOGLE("Google", "https://www.google.com/search?q=%s");

    companion object {
        fun fromName(raw: String?): BrowserSearchEngine {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DUCKDUCKGO
        }
    }
}

data class PawDLSettings(
    val expertMode: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val amoledBlack: Boolean = true,
    val dynamicColor: Boolean = false,
    val updateChannel: EngineUpdateChannel = EngineUpdateChannel.STABLE,
    val lastEngineVersion: String = "",
    val aria2cEnabled: Boolean = false,
    val autoRetryEnabled: Boolean = true,
    val filenameTemplate: String = FilenameTemplates.DEFAULT,
    val embedMetadataAndThumbnail: Boolean = true,
    val subtitlesEnabled: Boolean = false,
    val subtitleLanguage: String = "en",
    val autoFetchOnPaste: Boolean = true,
    val jsRuntimeEnabled: Boolean = false,
    val jsRuntimeType: JsRuntimeType = JsRuntimeType.DENO,
    val jsRuntimePath: String = "",
    val stripTrackingParams: Boolean = true,
    val defaultBotFallback: Boolean = false,
    val cookiesEnabled: Boolean = false,
    val enabledCookieDomains: Set<String> = emptySet(),
    val defaultFormatPresetId: String = "best_video",
    val splitAudioVideoSubfolders: Boolean = false,
    val clipboardAutoDetect: Boolean = true,
    val customCommandFlags: String = "",
    val autoPlayPastedLinks: Boolean = true,
    val startPreviewMuted: Boolean = false,
    // Direct-file manager, network & browser/adblock preferences
    val sortFilesIntoSubfolders: Boolean = true,
    val wifiOnlyDownloads: Boolean = false,
    val maxParallelDownloads: Int = 2,
    val speedLimitKbps: Int = 0,
    val adBlockEnabled: Boolean = true,
    val mediaDetectorEnabled: Boolean = true,
    val blockPopups: Boolean = true,
    val browserSearchEngine: BrowserSearchEngine = BrowserSearchEngine.DUCKDUCKGO,
    val adBlockAllowlist: Set<String> = emptySet(),
    val desktopSiteDefault: Boolean = false,
    val customBlocklistUrl: String = ""
)
