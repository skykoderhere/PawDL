package meow.pawdl.pawjects.engine

enum class FormatPreset(
    val id: String,
    val label: String,
    val shortLabel: String,
    val isAudioOnly: Boolean = false
) {
    BEST_VIDEO("best_video", "Best Video", "Best"),
    VIDEO_1080P("video_1080p", "1080p", "1080p"),
    VIDEO_720P("video_720p", "720p", "720p"),
    AUDIO_M4A("audio_m4a", "Audio M4A", "M4A", isAudioOnly = true),
    AUDIO_MP3("audio_mp3", "Audio MP3", "MP3", isAudioOnly = true);

    companion object {
        fun fromId(id: String?): FormatPreset {
            return entries.firstOrNull { it.id == id } ?: BEST_VIDEO
        }
    }
}

data class MediaPreviewInfo(
    val url: String,
    val title: String,
    val uploader: String?,
    val durationSeconds: Long?,
    val thumbnailUrl: String?,
    val platformLabel: String,
    val availableHeights: List<Int> = emptyList(),
    val formatCount: Int = 0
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
