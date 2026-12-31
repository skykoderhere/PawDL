package meow.pawdl.pawjects.browser

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/**
 * Thread-safe host-based WebView ad & tracker blocker.
 *
 * Uses an atomic immutable host set with parent-domain suffix matching,
 * per-site allowlist support, a bundled starter list, and optional custom
 * blocklist updates stored in `filesDir/adblock/custom_hosts.txt`.
 */
class AdBlocker(
    private val context: Context,
    private val httpClient: OkHttpClient
) {
    @Volatile
    private var blockedHosts: Set<String> = emptySet()

    @Volatile
    private var allowlistHosts: Set<String> = emptySet()

    @Volatile
    private var currentPageHost: String = ""

    @Volatile
    private var isEnabled: Boolean = true

    private val pageBlockedCounter = AtomicInteger(0)
    private val _blockedCountOnPage = MutableStateFlow(0)
    val blockedCountOnPage: StateFlow<Int> = _blockedCountOnPage.asStateFlow()

    private val _loadedRuleCount = MutableStateFlow(0)
    val loadedRuleCount: StateFlow<Int> = _loadedRuleCount.asStateFlow()

    private val customListFile: File
        get() = File(File(context.filesDir, CUSTOM_DIR), CUSTOM_FILE)

    suspend fun initialize() = withContext(Dispatchers.IO) {
        val merged = LinkedHashSet<String>()
        runCatching {
            context.assets.open(BUNDLED_ASSET_PATH).bufferedReader().useLines { lines ->
                lines.forEach { parseHostLine(it)?.let(merged::add) }
            }
        }
        val custom = customListFile
        if (custom.exists() && custom.length() > 0L) {
            runCatching {
                custom.bufferedReader().useLines { lines ->
                    lines.forEach { parseHostLine(it)?.let(merged::add) }
                }
            }
        }
        val snapshot = merged.toSet()
        blockedHosts = snapshot
        _loadedRuleCount.value = snapshot.size
    }

    fun setEnabled(enabled: Boolean) {
        isEnabled = enabled
    }

    fun setAllowlist(hosts: Set<String>) {
        allowlistHosts = hosts
            .mapNotNull { normalizeHost(it) }
            .toSet()
    }

    fun onTopLevelNavigation(url: String?) {
        currentPageHost = url?.let { extractHost(it) }.orEmpty()
        pageBlockedCounter.set(0)
        _blockedCountOnPage.value = 0
    }

    fun isCurrentSiteAllowlisted(): Boolean {
        val host = currentPageHost
        if (host.isEmpty()) return false
        return matchesDomainSet(host, allowlistHosts)
    }

    fun shouldBlock(requestUrl: String?): Boolean {
        if (!isEnabled || requestUrl.isNullOrBlank()) return false
        if (isCurrentSiteAllowlisted()) return false
        val targetHost = extractHost(requestUrl) ?: return false
        // Never block first-party top-level site resources by exact host match.
        val pageHost = currentPageHost
        if (pageHost.isNotEmpty() && (targetHost == pageHost || targetHost.endsWith(".$pageHost"))) {
            return false
        }
        return matchesDomainSet(targetHost, blockedHosts)
    }

    fun maybeCreateBlockedResponse(requestUrl: String?): WebResourceResponse? {
        if (!shouldBlock(requestUrl)) return null
        _blockedCountOnPage.value = pageBlockedCounter.incrementAndGet()
        return WebResourceResponse(
            "text/plain",
            "UTF-8",
            204,
            "No Content",
            emptyMap(),
            ByteArrayInputStream(EMPTY_BYTES)
        )
    }

    fun cosmeticHideCss(): String {
        if (!isEnabled || isCurrentSiteAllowlisted()) return ""
        return COSMETIC_CSS
    }

    suspend fun updateCustomBlocklistFromUrl(rawUrl: String): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = rawUrl.trim()
            val parsed = Uri.parse(trimmed)
            val scheme = parsed.scheme?.lowercase()
            require(scheme == "https") { "Blocklist URL must use https://" }

            val request = Request.Builder().url(trimmed).build()
            val bodyText = httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code} fetching blocklist")
                val len = resp.body.contentLength()
                if (len > MAX_CUSTOM_BYTES) error("Blocklist exceeds 8 MB safety limit")
                val text = resp.body.string()
                if (text.length > MAX_CUSTOM_BYTES) error("Blocklist exceeds 8 MB safety limit")
                text
            }

            val parsedHosts = LinkedHashSet<String>()
            bodyText.lineSequence().forEach { line ->
                if (parsedHosts.size < MAX_CUSTOM_RULES) {
                    parseHostLine(line)?.let(parsedHosts::add)
                }
            }
            require(parsedHosts.isNotEmpty()) { "No valid domains found in blocklist" }

            val file = customListFile
            file.parentFile?.let { if (!it.exists()) it.mkdirs() }
            file.writeText(parsedHosts.joinToString("\n"))

            initialize()
            parsedHosts.size
        }
    }

    suspend fun clearCustomBlocklist() = withContext(Dispatchers.IO) {
        val file = customListFile
        if (file.exists()) runCatching { file.delete() }
        initialize()
    }

    fun hasCustomBlocklist(): Boolean {
        val file = customListFile
        return file.exists() && file.length() > 0L
    }

    private fun matchesDomainSet(host: String, domainSet: Set<String>): Boolean {
        if (domainSet.isEmpty()) return false
        var candidate = host
        while (candidate.isNotEmpty()) {
            if (candidate in domainSet) return true
            val dot = candidate.indexOf('.')
            if (dot == -1 || dot == candidate.lastIndex) break
            candidate = candidate.substring(dot + 1)
        }
        return false
    }

    private fun extractHost(url: String): String? {
        val parsed = runCatching { Uri.parse(url) }.getOrNull() ?: return null
        val scheme = parsed.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") return null
        return normalizeHost(parsed.host)
    }

    private fun normalizeHost(raw: String?): String? {
        val cleaned = raw?.trim()?.lowercase()?.trimEnd('.')?.removePrefix("www.") ?: return null
        return cleaned.takeIf { it.isNotEmpty() && it.contains('.') }
    }

    private fun parseHostLine(rawLine: String): String? {
        var line = rawLine.substringBefore('#').trim().lowercase()
        if (line.isEmpty()) return null
        // Support hosts-file syntax ("0.0.0.0 ad.example.com" / "127.0.0.1 ad.example.com")
        if (line.startsWith("0.0.0.0") || line.startsWith("127.0.0.1")) {
            line = line.split(Regex("\\s+")).getOrNull(1).orEmpty()
        }
        // Support minimal Adblock Plus domain rule syntax ("||example.com^")
        if (line.startsWith("||")) {
            line = line.removePrefix("||").substringBefore('^').substringBefore('/')
        }
        // Skip unsupported filter syntax lines
        if (line.contains(' ') || line.contains('/') || line.contains('*') || line.startsWith("!")) {
            return null
        }
        return normalizeHost(line)
    }

    companion object {
        private const val BUNDLED_ASSET_PATH = "adblock/hosts_basic.txt"
        private const val CUSTOM_DIR = "adblock"
        private const val CUSTOM_FILE = "custom_hosts.txt"
        private const val MAX_CUSTOM_BYTES = 8 * 1024 * 1024
        private const val MAX_CUSTOM_RULES = 200_000
        private val EMPTY_BYTES = ByteArray(0)

        private const val COSMETIC_CSS =
            "ins.adsbygoogle,[id^='google_ads_'],[class*='ad-slot'],[class*='ad_banner']," +
                "[class*='sponsored-post'],div[data-ad-unit],iframe[src*='doubleclick.net']," +
                "iframe[src*='googlesyndication.com']{display:none!important;visibility:hidden!important;height:0!important;min-height:0!important;}"
    }
}
