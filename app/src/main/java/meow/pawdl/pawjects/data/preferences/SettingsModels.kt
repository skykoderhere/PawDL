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

data class PawDLSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val amoledBlack: Boolean = true,
    val dynamicColor: Boolean = false,
    val updateChannel: EngineUpdateChannel = EngineUpdateChannel.STABLE,
    val lastEngineVersion: String = "",
    val jsRuntimeEnabled: Boolean = false,
    val jsRuntimeType: JsRuntimeType = JsRuntimeType.DENO,
    val jsRuntimePath: String = "",
    val stripTrackingParams: Boolean = true,
    val defaultBotFallback: Boolean = false,
    val cookiesEnabled: Boolean = false,
    val enabledCookieDomains: Set<String> = emptySet()
)
