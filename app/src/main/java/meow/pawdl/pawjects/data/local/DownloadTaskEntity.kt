package meow.pawdl.pawjects.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class DownloadStatus {
    QUEUED,
    RUNNING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED;

    val isActive: Boolean get() = this == QUEUED || this == RUNNING
    val isPaused: Boolean get() = this == PAUSED
    val isTerminal: Boolean get() = this == COMPLETED || this == FAILED || this == CANCELLED
}

enum class TaskKind {
    MEDIA,
    FILE
}

enum class FileCategory(val subfolder: String, val label: String) {
    VIDEO("Videos", "Video"),
    AUDIO("Audio", "Audio"),
    IMAGE("PawDL", "Image"),
    APK("APKs", "APK"),
    FILE("Files", "File");

    companion object {
        fun fromName(raw: String?): FileCategory {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: FILE
        }
    }
}

@Entity(tableName = "download_tasks")
data class DownloadTaskEntity(
    @PrimaryKey val id: String,
    val url: String,
    val title: String,
    val platform: String,
    val formatLabel: String,
    val formatPresetId: String,
    val customFormatSelector: String? = null,
    val thumbnailUrl: String? = null,
    val status: String = DownloadStatus.QUEUED.name,
    val progress: Int = -1,
    val speedText: String? = null,
    val etaText: String? = null,
    val outputUri: String? = null,
    val outputMimeType: String? = null,
    val outputFileName: String? = null,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    // v3 direct-file / pause-resume columns
    val taskKind: String = TaskKind.MEDIA.name,
    val fileCategory: String = FileCategory.VIDEO.name,
    val mimeType: String? = null,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = -1L,
    val etag: String? = null,
    val lastModified: String? = null,
    val acceptsRanges: Boolean = false,
    val tempFilePath: String? = null,
    val headersJson: String? = null,
    val expectedSha256: String? = null,
    val actualSha256: String? = null
) {
    val parsedStatus: DownloadStatus
        get() = runCatching { DownloadStatus.valueOf(status) }.getOrDefault(DownloadStatus.FAILED)

    val parsedKind: TaskKind
        get() = runCatching { TaskKind.valueOf(taskKind) }.getOrDefault(TaskKind.MEDIA)

    val parsedCategory: FileCategory
        get() = FileCategory.fromName(fileCategory)

    val isDirectFile: Boolean
        get() = parsedKind == TaskKind.FILE

    val isSha256Verified: Boolean?
        get() = if (expectedSha256.isNullOrBlank() || actualSha256.isNullOrBlank()) {
            null
        } else {
            expectedSha256.trim().equals(actualSha256.trim(), ignoreCase = true)
        }
}
