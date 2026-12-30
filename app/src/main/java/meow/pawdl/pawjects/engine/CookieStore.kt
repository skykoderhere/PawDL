package meow.pawdl.pawjects.engine

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import meow.pawdl.pawjects.data.preferences.CookieDomain
import meow.pawdl.pawjects.data.preferences.PawDLSettings
import meow.pawdl.pawjects.util.UrlUtils
import java.io.File
import java.io.IOException

data class CookieFileStatus(
    val domain: CookieDomain,
    val exists: Boolean,
    val sizeBytes: Long = 0L,
    val updatedAtMillis: Long = 0L
)

/**
 * Private per-domain Netscape cookies.txt storage inside filesDir/cookies/.
 * Cookies are strictly opt-in and off by default.
 */
class CookieStore(private val context: Context) {
    private val cookiesDir: File
        get() = File(context.filesDir, COOKIES_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }

    fun fileFor(domain: CookieDomain): File {
        return File(cookiesDir, "${domain.domainKey}.txt")
    }

    fun getStatus(domain: CookieDomain): CookieFileStatus {
        val file = fileFor(domain)
        return if (file.exists() && file.length() > 0L) {
            CookieFileStatus(
                domain = domain,
                exists = true,
                sizeBytes = file.length(),
                updatedAtMillis = file.lastModified()
            )
        } else {
            CookieFileStatus(domain = domain, exists = false)
        }
    }

    fun getAllStatuses(): Map<CookieDomain, CookieFileStatus> {
        return CookieDomain.entries.associateWith { getStatus(it) }
    }

    suspend fun importFromUri(domain: CookieDomain, uri: Uri): Result<CookieFileStatus> =
        withContext(Dispatchers.IO) {
            runCatching {
                val input = context.contentResolver.openInputStream(uri)
                    ?: throw IOException("Unable to read selected cookies file.")
                val content = input.bufferedReader().use { it.readText() }
                if (content.isBlank()) {
                    throw IOException("Selected cookies file is empty.")
                }
                val looksValid = content.contains("Netscape HTTP Cookie File", ignoreCase = true) ||
                    content.lineSequence().any { line ->
                        val trimmed = line.trim()
                        trimmed.isNotEmpty() && !trimmed.startsWith("#") && trimmed.split('\t').size >= 6
                    }
                if (!looksValid) {
                    throw IOException("File does not appear to be Netscape cookies.txt format.")
                }

                val target = fileFor(domain)
                target.writeText(content)
                getStatus(domain)
            }
        }

    suspend fun clearDomain(domain: CookieDomain) = withContext(Dispatchers.IO) {
        val file = fileFor(domain)
        if (file.exists()) file.delete()
    }

    /**
     * Returns the private cookies.txt file to pass via --cookies if and only if
     * global cookies are enabled, the URL's host matches a configured domain,
     * that domain is toggled ON, and its imported file exists.
     */
    fun resolveCookieFileForUrl(url: String, settings: PawDLSettings): File? {
        if (!settings.cookiesEnabled) return null
        val host = UrlUtils.extractHost(url) ?: return null
        val domain = CookieDomain.matchHost(host) ?: return null
        if (domain.domainKey !in settings.enabledCookieDomains) return null
        val file = fileFor(domain)
        return file.takeIf { it.exists() && it.length() > 0L }
    }

    /**
     * Builds an HTTP Cookie header string from the active Netscape cookies.txt
     * file ONLY when Expert mode and per-domain cookies are enabled.
     */
    fun buildCookieHeaderForUrl(url: String, settings: PawDLSettings): String? {
        if (!settings.expertMode) return null
        val file = resolveCookieFileForUrl(url, settings) ?: return null
        val targetHost = UrlUtils.extractHost(url) ?: return null
        val nowSeconds = System.currentTimeMillis() / 1000L

        return runCatching {
            val pairs = mutableListOf<String>()
            file.forEachLine { rawLine ->
                val line = rawLine.trim()
                if (line.isEmpty() || (line.startsWith("#") && !line.startsWith("#HttpOnly_"))) return@forEachLine
                val clean = line.removePrefix("#HttpOnly_")
                val parts = clean.split('\t')
                if (parts.size < 7) return@forEachLine
                val cookieDomain = parts[0].trim().lowercase().removePrefix(".")
                val expires = parts[4].trim().toLongOrNull() ?: 0L
                val name = parts[5].trim()
                val value = parts[6].trim()
                if (name.isEmpty()) return@forEachLine
                if (expires in 1..nowSeconds) return@forEachLine
                if (targetHost == cookieDomain || targetHost.endsWith(".$cookieDomain")) {
                    pairs.add("$name=$value")
                }
            }
            pairs.joinToString("; ").takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    companion object {
        private const val COOKIES_DIR_NAME = "cookies"
    }
}
