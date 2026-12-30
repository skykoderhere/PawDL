package meow.pawdl.pawjects.engine

enum class FormatPreset(
    val id: String,
    val label: String,
    val shortLabel: String,
    val isAudioOnly: Boolean = false
) {
    BEST_VIDEO("best_video", "Best", "Best"),
    VIDEO_1080P("video_1080p", "1080p", "1080p"),
    VIDEO_720P("video_720p", "720p", "720p"),
    AUDIO_M4A("audio_m4a", "Audio", "Audio", isAudioOnly = true),
    AUDIO_MP3("audio_mp3", "MP3", "MP3", isAudioOnly = true);

    companion object {
        fun fromId(id: String?): FormatPreset {
            return entries.firstOrNull { it.id == id } ?: BEST_VIDEO
        }
    }
}

enum class FormatKind {
    MUXED,
    VIDEO_ONLY,
    AUDIO_ONLY
}

data class ParsedMediaFormat(
    val formatId: String,
    val ext: String,
    val height: Int,
    val width: Int,
    val fps: Int,
    val vcodec: String?,
    val acodec: String?,
    val tbrKbps: Int,
    val abrKbps: Int,
    val fileSizeBytes: Long,
    val formatNote: String?,
    val kind: FormatKind
) {
    val displayTitle: String
        get() = when (kind) {
            FormatKind.AUDIO_ONLY -> {
                val rate = if (abrKbps > 0) "${abrKbps}k" else if (tbrKbps > 0) "${tbrKbps}k" else "Audio"
                "${ext.uppercase()} · $rate"
            }
            else -> {
                val res = if (height > 0) "${height}p" else (formatNote?.takeIf { it.isNotBlank() } ?: "Video")
                val fpsTag = if (fps > 30) "${fps}fps" else ""
                listOf(res, fpsTag, ext.uppercase()).filter { it.isNotBlank() }.joinToString(" · ")
            }
        }

    val codecSummary: String
        get() = when (kind) {
            FormatKind.MUXED -> listOfNotNull(shortCodec(vcodec), shortCodec(acodec)).joinToString(" + ")
            FormatKind.VIDEO_ONLY -> "${shortCodec(vcodec) ?: "video"} (video only + best audio)"
            FormatKind.AUDIO_ONLY -> shortCodec(acodec) ?: "audio"
        }

    val selectorExpression: String
        get() = when (kind) {
            FormatKind.VIDEO_ONLY -> "$formatId+ba/$formatId"
            FormatKind.MUXED, FormatKind.AUDIO_ONLY -> formatId
        }

    val formattedSize: String?
        get() = formatBytes(fileSizeBytes)

    val chipLabel: String
        get() = if (formattedSize != null) "$displayTitle ($formattedSize)" else displayTitle

    private fun shortCodec(raw: String?): String? {
        if (raw.isNullOrBlank() || raw.equals("none", ignoreCase = true)) return null
        return raw.substringBefore('.').lowercase()
    }

    companion object {
        fun formatBytes(bytes: Long): String? {
            if (bytes <= 0L) return null
            val kb = bytes / 1024.0
            val mb = kb / 1024.0
            val gb = mb / 1024.0
            return when {
                gb >= 1.0 -> "%.2f GB".format(gb)
                mb >= 1.0 -> "%.1f MB".format(mb)
                else -> "%.0f KB".format(kb)
            }
        }
    }
}

sealed interface StreamSource {
    val headers: Map<String, String>
    val width: Int
    val height: Int

    data class Progressive(
        val videoUrl: String,
        override val headers: Map<String, String>,
        val isAudioOnly: Boolean = false,
        override val width: Int = 0,
        override val height: Int = 0
    ) : StreamSource

    data class AdaptivePair(
        val videoUrl: String,
        val audioUrl: String,
        override val headers: Map<String, String>,
        override val width: Int = 0,
        override val height: Int = 0
    ) : StreamSource

    data class Hls(
        val manifestUrl: String,
        override val headers: Map<String, String>,
        override val width: Int = 0,
        override val height: Int = 0
    ) : StreamSource

    data class Dash(
        val manifestUrl: String,
        override val headers: Map<String, String>,
        override val width: Int = 0,
        override val height: Int = 0
    ) : StreamSource
}

data class MediaPreviewInfo(
    val url: String,
    val title: String,
    val uploader: String?,
    val durationSeconds: Long?,
    val thumbnailUrl: String?,
    val platformLabel: String,
    val availableHeights: List<Int> = emptyList(),
    val formatCount: Int = 0,
    val formats: List<ParsedMediaFormat> = emptyList(),
    val streamSource: StreamSource? = null,
    val width: Int = 0,
    val height: Int = 0
)

data class DownloadProgressUpdate(
    val percent: Int,
    val speedText: String?,
    val etaText: String?,
    val rawLine: String
)

sealed interface EngineUpdateOutcome {
    data class Updated(val version: String?) : EngineUpdateOutcome
    data class AlreadyUpToDate(val version: String?) : EngineUpdateOutcome
    data class Failed(val message: String) : EngineUpdateOutcome
}
