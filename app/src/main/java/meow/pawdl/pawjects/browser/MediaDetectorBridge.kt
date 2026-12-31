package meow.pawdl.pawjects.browser

import android.webkit.JavascriptInterface
import meow.pawdl.pawjects.util.UrlUtils
import org.json.JSONArray

/**
 * Minimal, strictly validated WebView JS bridge exposing only `reportMedia(json)`.
 */
class MediaDetectorBridge(
    private val detector: MediaDetector,
    private val cookieHeaderProvider: (String) -> String? = { null },
    private val userAgentProvider: () -> String = { "" }
) {
    @JavascriptInterface
    fun reportMedia(json: String?) {
        if (json.isNullOrBlank() || json.length > MAX_PAYLOAD_CHARS) return
        val parsed = runCatching { JSONArray(json) }.getOrNull() ?: return
        val count = parsed.length().coerceAtMost(MAX_ITEMS_PER_CALL)
        if (count == 0) return

        val items = ArrayList<DetectedMediaItem>(count)
        for (i in 0 until count) {
            val obj = parsed.optJSONObject(i) ?: continue
            val rawUrl = obj.optString("url", "").trim()
            if (rawUrl.isEmpty() || rawUrl.length > MAX_URL_LENGTH) continue

            val isBlob = obj.optBoolean("isBlob", false) || rawUrl.startsWith("blob:", ignoreCase = true)
            if (!isBlob && !UrlUtils.isValidMediaUrl(rawUrl)) continue

            val kind = DetectedMediaKind.fromRaw(obj.optString("kind")) ?: continue
            val title = obj.optString("title", "").trim().take(120).ifBlank { kind.label }
            val mime = obj.optString("mime", "").trim().take(80)
            val width = obj.optInt("width", 0).coerceIn(0, 16_384)
            val height = obj.optInt("height", 0).coerceIn(0, 16_384)
            val source = obj.optString("source", "dom").trim().take(24)
            val referrer = obj.optString("referrer", "").trim()

            val headers = buildMap {
                if (referrer.startsWith("http://") || referrer.startsWith("https://")) {
                    put("Referer", referrer)
                }
                val ua = userAgentProvider()
                if (ua.isNotBlank()) put("User-Agent", ua)
                if (!isBlob) {
                    val cookie = cookieHeaderProvider(rawUrl)
                    if (!cookie.isNullOrBlank()) put("Cookie", cookie)
                }
            }

            items.add(
                DetectedMediaItem(
                    canonicalUrl = if (isBlob) rawUrl else MediaDetector.canonicalize(rawUrl),
                    url = rawUrl,
                    kind = kind,
                    title = title,
                    mimeType = mime,
                    width = width,
                    height = height,
                    isBlob = isBlob,
                    isStreamingManifest = MediaDetector.isStreamingManifestUrl(rawUrl.lowercase()),
                    source = source,
                    headers = headers
                )
            )
        }

        if (items.isNotEmpty()) {
            detector.reportFromBridge(items)
        }
    }

    companion object {
        const val BRIDGE_NAME = "PawDLBridge"
        private const val MAX_PAYLOAD_CHARS = 256 * 1024
        private const val MAX_ITEMS_PER_CALL = 60
        private const val MAX_URL_LENGTH = 4_096
    }
}
