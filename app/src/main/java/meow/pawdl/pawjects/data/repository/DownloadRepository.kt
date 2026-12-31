package meow.pawdl.pawjects.data.repository

import kotlinx.coroutines.flow.Flow
import meow.pawdl.pawjects.data.local.DownloadStatus
import meow.pawdl.pawjects.data.local.DownloadTaskDao
import meow.pawdl.pawjects.data.local.DownloadTaskEntity

class DownloadRepository(private val dao: DownloadTaskDao) {
    val allTasks: Flow<List<DownloadTaskEntity>> = dao.observeAllTasks()

    suspend fun getById(id: String): DownloadTaskEntity? = dao.getById(id)

    suspend fun getPendingTasks(): List<DownloadTaskEntity> = dao.getPendingTasks()

    suspend fun getQueuedTasks(): List<DownloadTaskEntity> = dao.getQueuedTasks()

    suspend fun getRunningTasks(): List<DownloadTaskEntity> = dao.getRunningTasks()

    suspend fun enqueue(task: DownloadTaskEntity) = dao.upsert(task)

    suspend fun markRunning(id: String, progress: Int = -1, speed: String? = null, eta: String? = null) {
        dao.updateProgress(
            id = id,
            status = DownloadStatus.RUNNING.name,
            progress = progress,
            speedText = speed,
            etaText = eta
        )
    }

    suspend fun updateHttpProgress(
        id: String,
        progress: Int,
        bytesDownloaded: Long,
        totalBytes: Long,
        speed: String?,
        eta: String?
    ) {
        dao.updateHttpProgress(
            id = id,
            status = DownloadStatus.RUNNING.name,
            progress = progress,
            bytesDownloaded = bytesDownloaded,
            totalBytes = totalBytes,
            speedText = speed,
            etaText = eta
        )
    }

    suspend fun updateHttpMetadata(
        id: String,
        mimeType: String?,
        totalBytes: Long,
        etag: String?,
        lastModified: String?,
        acceptsRanges: Boolean,
        tempFilePath: String?,
        fileName: String?
    ) {
        dao.updateHttpMetadata(
            id = id,
            mimeType = mimeType,
            totalBytes = totalBytes,
            etag = etag,
            lastModified = lastModified,
            acceptsRanges = acceptsRanges,
            tempFilePath = tempFilePath,
            fileName = fileName
        )
    }

    suspend fun markPaused(
        id: String,
        progress: Int,
        bytesDownloaded: Long,
        totalBytes: Long,
        reason: String? = null
    ) {
        dao.updatePausedState(
            id = id,
            status = DownloadStatus.PAUSED.name,
            progress = progress,
            bytesDownloaded = bytesDownloaded,
            totalBytes = totalBytes,
            reason = reason
        )
    }

    suspend fun markQueuedForResume(id: String) {
        dao.markQueuedForResume(id)
    }

    suspend fun pauseAllRunningDirectFiles(reason: String) {
        dao.pauseAllRunningDirectFiles(reason)
    }

    suspend fun markCompleted(
        id: String,
        title: String?,
        outputUri: String,
        mimeType: String?,
        fileName: String?,
        actualSha256: String? = null
    ) {
        dao.updateFinalState(
            id = id,
            status = DownloadStatus.COMPLETED.name,
            progress = 100,
            title = title,
            outputUri = outputUri,
            outputMimeType = mimeType,
            outputFileName = fileName,
            errorMessage = null,
            actualSha256 = actualSha256
        )
    }

    suspend fun markFailed(id: String, errorMessage: String) {
        dao.updateFinalState(
            id = id,
            status = DownloadStatus.FAILED.name,
            progress = -1,
            title = null,
            outputUri = null,
            outputMimeType = null,
            outputFileName = null,
            errorMessage = errorMessage,
            actualSha256 = null
        )
    }

    suspend fun markCancelled(id: String) {
        dao.updateFinalState(
            id = id,
            status = DownloadStatus.CANCELLED.name,
            progress = -1,
            title = null,
            outputUri = null,
            outputMimeType = null,
            outputFileName = null,
            errorMessage = null,
            actualSha256 = null
        )
    }

    suspend fun resetForRetry(id: String) {
        dao.updateFinalState(
            id = id,
            status = DownloadStatus.QUEUED.name,
            progress = -1,
            title = null,
            outputUri = null,
            outputMimeType = null,
            outputFileName = null,
            errorMessage = null,
            actualSha256 = null
        )
    }

    suspend fun deleteById(id: String) = dao.deleteById(id)

    suspend fun clearHistory() = dao.clearHistory()
}
