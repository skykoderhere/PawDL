package meow.pawdl.pawjects.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class DownloadStatus {
    QUEUED,
    RUNNING,
    COMPLETED,
    FAILED,
    CANCELLED;

    val isActive: Boolean get() = this == QUEUED || this == RUNNING
    val isTerminal: Boolean get() = !isActive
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
    val createdAt: Long = System.currentTimeMillis()
) {
    val parsedStatus: DownloadStatus
        get() = runCatching { DownloadStatus.valueOf(status) }.getOrDefault(DownloadStatus.FAILED)
}
