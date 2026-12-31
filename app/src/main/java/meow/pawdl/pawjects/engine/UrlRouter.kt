package meow.pawdl.pawjects.engine

import android.net.Uri
import android.webkit.MimeTypeMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import meow.pawdl.pawjects.data.local.FileCategory
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.net.URLDecoder

sealed interface RouteResult {
    data class SocialMedia(
        val url: String,
        val platform: String
    ) : RouteResult

    data class DirectFile(
        val url: String,
        val fileName: String,
        val mimeType: String,
        val contentLength: Long,
        val acceptsRanges: Boolean,
        val mediaKind: FileCategory,
        val etag: String? = null,
        val lastModified: String? = null,
        val headers: Map<String, String> = emptyMap()
    ) : RouteResult

    data class WebPage(
        val url: String
    ) : RouteResult
}

/**
 * Classifies an HTTP/HTTPS URL into a social-media extractor link,
 * a direct downloadable file (via HEAD with Range GET fallback), or a web page.
 */
class UrlRouter(private val httpClient: OkHttpClient) {

    suspend fun route(
        rawUrl: String,
        headers: Map<String, String> = emptyMap()
    ): RouteResult = withContext(Dispatchers.IO) {
        val url = rawUrl.trim()
        val parsed = runCatching { Uri.parse(url) }.getOrNull()
        val scheme = parsed?.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") {
            return@withContext RouteResult.WebPage(url)
        }

        val host = parsed.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.").orEmpty()
        matchSocialPlatform(host)?.let { platform ->
            // Direct CDN media files hosted on social domains (e.g. .mp4 / .jpg) still route as DirectFile.
            val pathExt = extractExtensionFromPath(parsed.path)
            if (pathExt !in DIRECT_MEDIA_EXTENSIONS) {
                return@withContext RouteResult.SocialMedia(url = url, platform = platform)
            }
        }

        val probeResponse = executeHeadOrRangeGet(url, headers)
        if (probeResponse != null) {
            val contentType = probeResponse.mimeType
            val contentDisposition = probeResponse.contentDisposition
            val isAttachment = contentDisposition?.contains("attachment", ignoreCase = true) == true

            if (!isAttachment && (contentType.startsWith("text/html") || contentType.startsWith("application/xhtml"))) {
                return@withContext RouteResult.WebPage(probeResponse.finalUrl)
            }

            val fileName = resolveFileName(
                url = probeResponse.finalUrl,
                contentDisposition = contentDisposition,
                mimeType = contentType
            )
            val category = classifyCategory(mimeType = contentType, fileName = fileName)

            val isLikelyFile = isAttachment ||
                category != FileCategory.FILE ||
                !contentType.startsWith("text/") ||
                extractExtensionFromPath(Uri.parse(probeResponse.finalUrl).path) in KNOWN_FILE_EXTENSIONS

            if (isLikelyFile) {
                return@withContext RouteResult.DirectFile(
                    url = probeResponse.finalUrl,
                    fileName = fileName,
                    mimeType = contentType.ifBlank { resolveMimeFromName(fileName) },
                    contentLength = probeResponse.totalBytes,
                    acceptsRanges = probeResponse.acceptsRanges,
                    mediaKind = category,
                    etag = probeResponse.etag,
                    lastModified = probeResponse.lastModified,
                    headers = headers
                )
            }
        }

        // Offline/blocked HEAD fallback: rely on clear URL path extension.
        val fallbackExt = extractExtensionFromPath(parsed.path)
        if (fallbackExt in KNOWN_FILE_EXTENSIONS) {
            val fileName = resolveFileName(url = url, contentDisposition = null, mimeType = "")
            val mimeType = resolveMimeFromName(fileName)
            return@withContext RouteResult.DirectFile(
                url = url,
                fileName = fileName,
                mimeType = mimeType,
                contentLength = -1L,
                acceptsRanges = false,
                mediaKind = classifyCategory(mimeType, fileName),
                headers = headers
            )
        }

        RouteResult.WebPage(url)
    }

    private data class ProbeInfo(
        val finalUrl: String,
        val mimeType: String,
        val contentDisposition: String?,
        val totalBytes: Long,
        val acceptsRanges: Boolean,
        val etag: String?,
        val lastModified: String?
    )

    private fun executeHeadOrRangeGet(url: String, headers: Map<String, String>): ProbeInfo? {
        val headInfo = runCatching {
            val req = buildRequest(url, headers).head().build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val info = resp.toProbeInfo(url)
                    // Some servers return 200 on HEAD with no useful headers; verify with Range GET.
                    val hasSignal = info.mimeType.isNotBlank() || info.totalBytes > 0 || info.contentDisposition != null
                    if (hasSignal) info else null
                } else if (resp.code == 405 || resp.code == 403 || resp.code == 400 || resp.code == 501) {
                    null
                } else {
                    null
                }
            }
        }.getOrNull()

        if (headInfo != null) return headInfo

        return runCatching {
            val req = buildRequest(url, headers)
                .header("Range", "bytes=0-0")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful || resp.code == 206) {
                    resp.toProbeInfo(url)
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    private fun buildRequest(url: String, headers: Map<String, String>): Request.Builder {
        val builder = Request.Builder().url(url)
        var hasUserAgent = false
        headers.forEach { (key, value) ->
            if (key.isNotBlank() && value.isNotBlank()) {
                if (key.equals("User-Agent", ignoreCase = true)) hasUserAgent = true
                if (!key.equals("Range", ignoreCase = true)) {
                    builder.header(key, value)
                }
            }
        }
        if (!hasUserAgent) {
            builder.header("User-Agent", DEFAULT_USER_AGENT)
        }
        return builder
    }

    private fun Response.toProbeInfo(fallbackUrl: String): ProbeInfo {
        val rawType = header("Content-Type").orEmpty()
        val mime = rawType.substringBefore(';').trim().lowercase()
        val contentRange = header("Content-Range")
        val contentLength = when {
            code == 206 && !contentRange.isNullOrBlank() -> parseTotalFromContentRange(contentRange)
            else -> header("Content-Length")?.trim()?.toLongOrNull() ?: -1L
        }
        val acceptsRanges = code == 206 ||
            header("Accept-Ranges")?.equals("bytes", ignoreCase = true) == true
        return ProbeInfo(
            finalUrl = request.url.toString().ifBlank { fallbackUrl },
            mimeType = mime,
            contentDisposition = header("Content-Disposition"),
            totalBytes = contentLength,
            acceptsRanges = acceptsRanges,
            etag = header("ETag")?.takeIf { it.isNotBlank() },
            lastModified = header("Last-Modified")?.takeIf { it.isNotBlank() }
        )
    }

    private fun parseTotalFromContentRange(header: String): Long {
        // Format: bytes 0-0/12345 or bytes 0-0/*
        val totalPart = header.substringAfter('/', "").trim()
        return totalPart.toLongOrNull() ?: -1L
    }

    companion object {
        private const val DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

        private val SOCIAL_DOMAINS: List<Pair<String, List<String>>> = listOf(
            "YouTube" to listOf("youtube.com", "youtu.be", "youtube-nocookie.com"),
            "Instagram" to listOf("instagram.com", "instagr.am"),
            "PawGram" to listOf("pawgram.net", "pawgram.app"),
            "X" to listOf("x.com", "twitter.com", "fxtwitter.com", "vxtwitter.com"),
            "Reddit" to listOf("reddit.com", "redd.it"),
            "TikTok" to listOf("tiktok.com", "vm.tiktok.com", "vt.tiktok.com"),
            "Facebook" to listOf("facebook.com", "fb.watch", "fb.com"),
            "Threads" to listOf("threads.net", "threads.com"),
            "Vimeo" to listOf("vimeo.com"),
            "Twitch" to listOf("twitch.tv", "clips.twitch.tv"),
            "Dailymotion" to listOf("dailymotion.com", "dai.ly"),
            "SoundCloud" to listOf("soundcloud.com", "on.soundcloud.com"),
            "Bilibili" to listOf("bilibili.com", "b23.tv"),
            "Streamable" to listOf("streamable.com"),
            "Pinterest" to listOf("pinterest.com", "pin.it")
        )

        private val DIRECT_MEDIA_EXTENSIONS = setOf(
            "mp4", "mkv", "webm", "mov", "m4v", "avi", "flv", "ts",
            "mp3", "m4a", "aac", "ogg", "opus", "flac", "wav",
            "jpg", "jpeg", "png", "webp", "gif", "avif", "bmp", "svg", "heic"
        )

        private val KNOWN_FILE_EXTENSIONS = DIRECT_MEDIA_EXTENSIONS + setOf(
            "apk", "apks", "xapk", "aab",
            "zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz", "iso", "img",
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "csv", "epub", "json", "xml", "txt",
            "bin", "dmg", "exe", "msi", "deb", "rpm"
        )

        private val FILENAME_STAR_REGEX = Regex("filename\\*\\s*=\\s*([^;]+)", RegexOption.IGNORE_CASE)
        private val FILENAME_REGEX = Regex("filename\\s*=\\s*\"?([^\";]+)\"?", RegexOption.IGNORE_CASE)

        fun matchSocialPlatform(host: String): String? {
            if (host.isBlank()) return null
            val normalized = host.lowercase().removePrefix("www.").removePrefix("m.")
            return SOCIAL_DOMAINS.firstOrNull { (_, suffixes) ->
                suffixes.any { suffix -> normalized == suffix || normalized.endsWith(".$suffix") }
            }?.first
        }

        fun classifyCategory(mimeType: String, fileName: String): FileCategory {
            val mime = mimeType.substringBefore(';').trim().lowercase()
            val ext = fileName.substringAfterLast('.', "").lowercase()
            return when {
                mime == "application/vnd.android.package-archive" || ext in setOf("apk", "apks", "xapk") ->
                    FileCategory.APK
                mime.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "gif", "avif", "bmp", "heic") ->
                    FileCategory.IMAGE
                mime.startsWith("video/") || ext in setOf("mp4", "mkv", "webm", "mov", "m4v", "avi", "flv", "3gp") ->
                    FileCategory.VIDEO
                mime.startsWith("audio/") || ext in setOf("mp3", "m4a", "aac", "ogg", "opus", "flac", "wav") ->
                    FileCategory.AUDIO
                else -> FileCategory.FILE
            }
        }

        fun resolveFileName(url: String, contentDisposition: String?, mimeType: String): String {
            parseContentDispositionFileName(contentDisposition)?.let { parsed ->
                return sanitizeFileName(parsed)
            }

            val pathSegment = runCatching {
                Uri.parse(url).lastPathSegment
                    ?.let { URLDecoder.decode(it, "UTF-8") }
            }.getOrNull().orEmpty()

            if (pathSegment.isNotBlank() && pathSegment != "/") {
                val cleaned = sanitizeFileName(pathSegment)
                if (cleaned.contains('.')) return cleaned
                val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType.substringBefore(';').trim().lowercase())
                return if (!ext.isNullOrBlank()) "$cleaned.$ext" else cleaned
            }

            val fallbackExt = MimeTypeMap.getSingleton()
                .getExtensionFromMimeType(mimeType.substringBefore(';').trim().lowercase())
                ?: "bin"
            return "pawdl_${System.currentTimeMillis()}.$fallbackExt"
        }

        fun parseContentDispositionFileName(header: String?): String? {
            if (header.isNullOrBlank()) return null
            // RFC 5987: filename*=UTF-8''encoded%20name.ext
            FILENAME_STAR_REGEX.find(header)?.groupValues?.getOrNull(1)?.trim()?.let { starVal ->
                val stripped = starVal.trim('"')
                val encoded = stripped.substringAfter("''", missingDelimiterValue = stripped)
                val decoded = runCatching { URLDecoder.decode(encoded, "UTF-8") }.getOrDefault(encoded)
                if (decoded.isNotBlank()) return decoded
            }
            FILENAME_REGEX.find(header)?.groupValues?.getOrNull(1)?.trim()?.let { rawVal ->
                val decoded = runCatching { URLDecoder.decode(rawVal, "UTF-8") }.getOrDefault(rawVal)
                if (decoded.isNotBlank()) return decoded
            }
            return null
        }

        fun extractExtensionFromPath(path: String?): String {
            if (path.isNullOrBlank()) return ""
            val segment = path.substringAfterLast('/')
            return if (segment.contains('.')) segment.substringAfterLast('.').lowercase() else ""
        }

        fun resolveMimeFromName(fileName: String): String {
            val ext = fileName.substringAfterLast('.', "").lowercase()
            return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                ?: when (ext) {
                    "apk" -> "application/vnd.android.package-archive"
                    "mkv" -> "video/x-matroska"
                    "webm" -> "video/webm"
                    "mp4" -> "video/mp4"
                    "m4a" -> "audio/mp4"
                    "mp3" -> "audio/mpeg"
                    "opus" -> "audio/ogg"
                    "avif" -> "image/avif"
                    "webp" -> "image/webp"
                    else -> "application/octet-stream"
                }
        }

        fun sanitizeFileName(raw: String): String {
            val cleaned = raw.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trim().trim('.')
            return cleaned.ifBlank { "pawdl_${System.currentTimeMillis()}.bin" }
        }
    }
}
