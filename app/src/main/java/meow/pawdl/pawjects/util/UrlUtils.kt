package meow.pawdl.pawjects.util

import android.net.Uri

enum class MediaPlatform(val label: String) {
    YOUTUBE("YouTube"),
    INSTAGRAM("Instagram"),
    X("X"),
    REDDIT("Reddit"),
    TIKTOK("TikTok"),
    GENERIC("Generic")
}

object UrlUtils {
    private val URL_REGEX = Regex("""https?://[^\s<>"{}|\\^`\[\]]+""", RegexOption.IGNORE_CASE)

    private val TRACKING_PARAM_EXACT = setOf(
        "si",
        "igsh",
        "igshid",
        "feature",
        "pp",
        "fbclid",
        "gclid",
        "dclid",
        "mc_cid",
        "mc_eid",
        "mkt_tok",
        "s",
        "t",
        "ref",
        "ref_src",
        "ref_url",
        "share_id",
        "sender_device",
        "is_from_webapp"
    )

    fun extractFirstUrl(rawText: String?): String? {
        if (rawText.isNullOrBlank()) return null
        val match = URL_REGEX.find(rawText)?.value ?: return null
        return match.trimEnd('.', ',', ';', ')', ']', '!', '?')
    }

    fun prepareUrl(rawText: String?, stripTracking: Boolean): String? {
        val extracted = extractFirstUrl(rawText) ?: return null
        return if (stripTracking) stripTrackingParameters(extracted) else extracted
    }

    fun stripTrackingParameters(urlString: String): String {
        return runCatching {
            val uri = Uri.parse(urlString)
            if (uri.scheme.isNullOrBlank() || uri.host.isNullOrBlank()) return urlString
            val paramNames = uri.queryParameterNames
            if (paramNames.isEmpty()) return urlString

            val kept = paramNames.filterNot { isTrackingParam(it) }
            if (kept.size == paramNames.size) return urlString

            val builder = uri.buildUpon().clearQuery()
            for (name in kept) {
                for (value in uri.getQueryParameters(name)) {
                    builder.appendQueryParameter(name, value)
                }
            }
            builder.build().toString()
        }.getOrDefault(urlString)
    }

    private fun isTrackingParam(name: String): Boolean {
        val lower = name.lowercase()
        return lower.startsWith("utm_") || lower in TRACKING_PARAM_EXACT
    }

    fun extractHost(urlString: String?): String? {
        if (urlString.isNullOrBlank()) return null
        return runCatching { Uri.parse(urlString).host?.lowercase()?.removePrefix("www.") }.getOrNull()
    }

    fun detectPlatform(urlString: String?): MediaPlatform {
        val host = extractHost(urlString) ?: return MediaPlatform.GENERIC
        return when {
            host == "youtu.be" || host.endsWith("youtube.com") || host.endsWith("music.youtube.com") ->
                MediaPlatform.YOUTUBE
            host.endsWith("instagram.com") || host.endsWith("instagr.am") ->
                MediaPlatform.INSTAGRAM
            host == "x.com" || host.endsWith(".x.com") || host.endsWith("twitter.com") || host == "t.co" ->
                MediaPlatform.X
            host.endsWith("reddit.com") || host == "redd.it" ->
                MediaPlatform.REDDIT
            host.endsWith("tiktok.com") ->
                MediaPlatform.TIKTOK
            else -> MediaPlatform.GENERIC
        }
    }

    fun formatDuration(seconds: Long?): String? {
        if (seconds == null || seconds <= 0L) return null
        val hrs = seconds / 3600
        val mins = (seconds % 3600) / 60
        val secs = seconds % 60
        return if (hrs > 0) {
            "%d:%02d:%02d".format(hrs, mins, secs)
        } else {
            "%d:%02d".format(mins, secs)
        }
    }

    fun formatEta(seconds: Long): String? {
        if (seconds < 0L) return null
        val mins = seconds / 60
        val secs = seconds % 60
        return if (mins > 0) "${mins}m ${secs}s" else "${secs}s"
    }

    fun extractSpeed(progressLine: String): String? {
        val match = Regex("""at\s+([0-9.]+[KMGTP]?i?B/s)""").find(progressLine)
        return match?.groupValues?.getOrNull(1)
    }
}
