package meow.pawdl.pawjects.browser

import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import meow.pawdl.pawjects.util.UrlUtils

enum class DetectedMediaKind(val label: String) {
    VIDEO("Video"),
    AUDIO("Audio"),
    IMAGE("Image");

    companion object {
        fun fromRaw(raw: String?): DetectedMediaKind? {
            return when (raw?.trim()?.lowercase()) {
                "video" -> VIDEO
                "audio" -> AUDIO
                "image" -> IMAGE
                else -> null
            }
        }
    }
}

data class DetectedMediaItem(
    val canonicalUrl: String,
    val url: String,
    val kind: DetectedMediaKind,
    val title: String,
    val mimeType: String = "",
    val width: Int = 0,
    val height: Int = 0,
    val isBlob: Boolean = false,
    val isStreamingManifest: Boolean = false,
    val source: String = "network",
    val headers: Map<String, String> = emptyMap(),
    val detectedAt: Long = System.currentTimeMillis()
) {
    val resolutionLabel: String?
        get() = if (width > 0 && height > 0) "${width}×${height}" else if (width > 0) "${width}w" else null
}

/**
 * Thread-safe per-tab media detector combining WebView `shouldInterceptRequest`
 * URL sniffing + header capture with validated JS DOM/fetch/XHR detections.
 * Enforces a hard cap of 150 unique canonical URLs and filters junk/schema links.
 */
class MediaDetector {
    private val lock = Any()
    private val itemsByKey = LinkedHashMap<String, DetectedMediaItem>()
    private val _items = MutableStateFlow<List<DetectedMediaItem>>(emptyList())
    val items: StateFlow<List<DetectedMediaItem>> = _items.asStateFlow()

    @Volatile
    private var enabled: Boolean = true

    @Volatile
    private var currentPageUrl: String = ""

    fun setEnabled(isEnabled: Boolean) {
        enabled = isEnabled
    }

    fun clearForNavigation(newPageUrl: String? = null) {
        currentPageUrl = newPageUrl.orEmpty()
        synchronized(lock) {
            itemsByKey.clear()
            _items.value = emptyList()
        }
    }

    /**
     * Inspects WebView sub-resource request URLs and headers from background threads.
     */
    fun sniffRequest(
        requestUrl: String?,
        requestHeaders: Map<String, String>?,
        pageUrl: String? = null
    ) {
        if (!enabled || requestUrl.isNullOrBlank()) return
        if (!UrlUtils.isValidMediaUrl(requestUrl)) return

        val lower = requestUrl.lowercase()
        val path = runCatching { Uri.parse(requestUrl).path.orEmpty().lowercase() }.getOrDefault("")
        if (JUNK_PATH_REGEX.containsMatchIn(path) && !VIDEO_EXT_REGEX.containsMatchIn(path) && !AUDIO_EXT_REGEX.containsMatchIn(path)) {
            return
        }

        val kind = when {
            VIDEO_EXT_REGEX.containsMatchIn(path) || isStreamingManifestUrl(lower) -> DetectedMediaKind.VIDEO
            AUDIO_EXT_REGEX.containsMatchIn(path) -> DetectedMediaKind.AUDIO
            IMAGE_EXT_REGEX.containsMatchIn(path) -> DetectedMediaKind.IMAGE
            else -> return
        }

        val capturedHeaders = buildMap {
            requestHeaders?.forEach { (k, v) ->
                if (k.isNotBlank() && v.isNotBlank() && k.lowercase() in FORWARDED_HEADER_KEYS) {
                    put(k, v)
                }
            }
            val ref = pageUrl?.takeIf { it.isNotBlank() } ?: currentPageUrl
            if (ref.isNotBlank() && keys.none { it.equals("Referer", ignoreCase = true) }) {
                put("Referer", ref)
            }
        }

        addOrMerge(
            DetectedMediaItem(
                canonicalUrl = canonicalize(requestUrl),
                url = requestUrl,
                kind = kind,
                title = inferTitle(requestUrl, kind),
                mimeType = inferMime(requestUrl, kind),
                isBlob = false,
                isStreamingManifest = isStreamingManifestUrl(lower),
                source = "network",
                headers = capturedHeaders
            )
        )
    }

    /**
     * Ingests validated media candidates reported by [MediaDetectorBridge].
     */
    fun reportFromBridge(candidates: List<DetectedMediaItem>) {
        if (!enabled || candidates.isEmpty()) return
        synchronized(lock) {
            var changed = false
            for (item in candidates) {
                if (item.isBlob) {
                    // Track blob detections as flagged hints so the UI can offer yt-dlp page fallback.
                    if (!itemsByKey.containsKey(item.canonicalUrl) && itemsByKey.size < MAX_ITEMS) {
                        itemsByKey[item.canonicalUrl] = item
                        changed = true
                    }
                    continue
                }
                if (!UrlUtils.isValidMediaUrl(item.url)) continue
                val existing = itemsByKey[item.canonicalUrl]
                if (existing == null) {
                    if (itemsByKey.size >= MAX_ITEMS) continue
                    itemsByKey[item.canonicalUrl] = item
                    changed = true
                } else {
                    val merged = existing.copy(
                        title = existing.title.ifBlank { item.title },
                        mimeType = existing.mimeType.ifBlank { item.mimeType },
                        width = maxOf(existing.width, item.width),
                        height = maxOf(existing.height, item.height),
                        headers = if (existing.headers.isNotEmpty()) existing.headers else item.headers,
                        isStreamingManifest = existing.isStreamingManifest || item.isStreamingManifest
                    )
                    if (merged != existing) {
                        itemsByKey[item.canonicalUrl] = merged
                        changed = true
                    }
                }
            }
            if (changed) {
                _items.value = itemsByKey.values.toList()
            }
        }
    }

    private fun addOrMerge(item: DetectedMediaItem) {
        synchronized(lock) {
            val existing = itemsByKey[item.canonicalUrl]
            if (existing == null) {
                if (itemsByKey.size >= MAX_ITEMS) return
                itemsByKey[item.canonicalUrl] = item
                _items.value = itemsByKey.values.toList()
            } else if (existing.headers.isEmpty() && item.headers.isNotEmpty()) {
                itemsByKey[item.canonicalUrl] = existing.copy(headers = item.headers)
                _items.value = itemsByKey.values.toList()
            }
        }
    }

    companion object {
        const val MAX_ITEMS = 150

        private val VIDEO_EXT_REGEX = Regex("\\.(mp4|m4v|webm|mov|mkv|avi|flv)(?:$|[?#])", RegexOption.IGNORE_CASE)
        private val AUDIO_EXT_REGEX = Regex("\\.(mp3|m4a|aac|ogg|opus|flac|wav)(?:$|[?#])", RegexOption.IGNORE_CASE)
        private val IMAGE_EXT_REGEX = Regex("\\.(jpg|jpeg|png|webp|gif|avif|heic)(?:$|[?#])", RegexOption.IGNORE_CASE)
        private val JUNK_PATH_REGEX = Regex("(?:pixel|spacer|blank|1x1|favicon|sprite|tracking|beacon)", RegexOption.IGNORE_CASE)

        private val FORWARDED_HEADER_KEYS = setOf("referer", "user-agent", "cookie", "origin")

        fun canonicalize(url: String): String {
            return UrlUtils.stripTrackingParameters(url.trim().substringBefore('#'))
        }

        fun isStreamingManifestUrl(lowerUrl: String): Boolean {
            return lowerUrl.contains(".m3u8") || lowerUrl.contains(".mpd")
        }

        private fun inferTitle(url: String, kind: DetectedMediaKind): String {
            val segment = runCatching { Uri.parse(url).lastPathSegment }.getOrNull().orEmpty()
            return segment.takeIf { it.isNotBlank() && it != "/" }?.take(120) ?: kind.label
        }

        private fun inferMime(url: String, kind: DetectedMediaKind): String {
            val lower = url.lowercase()
            return when {
                lower.contains(".m3u8") -> "application/vnd.apple.mpegurl"
                lower.contains(".mpd") -> "application/dash+xml"
                lower.contains(".mp4") -> "video/mp4"
                lower.contains(".webm") -> if (kind == DetectedMediaKind.AUDIO) "audio/webm" else "video/webm"
                lower.contains(".mp3") -> "audio/mpeg"
                lower.contains(".m4a") -> "audio/mp4"
                lower.contains(".webp") -> "image/webp"
                lower.contains(".png") -> "image/png"
                lower.contains(".gif") -> "image/gif"
                lower.contains(".jpg") || lower.contains(".jpeg") -> "image/jpeg"
                else -> when (kind) {
                    DetectedMediaKind.VIDEO -> "video/*"
                    DetectedMediaKind.AUDIO -> "audio/*"
                    DetectedMediaKind.IMAGE -> "image/*"
                }
            }
        }
    }
}
