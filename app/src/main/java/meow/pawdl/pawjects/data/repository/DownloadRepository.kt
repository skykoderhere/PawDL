package meow.pawdl.pawjects.data.repository

import kotlinx.coroutines.flow.Flow
import meow.pawdl.pawjects.data.local.DownloadStatus
import meow.pawdl.pawjects.data.local.DownloadTaskDao
import meow.pawdl.pawjects.data.local.DownloadTaskEntity

class DownloadRepository(private val dao: DownloadTaskDao) {
    val allTasks: Flow<List<DownloadTaskEntity>> = dao.observeAllTasks()

    suspend fun getById(id: String): DownloadTaskEntity? = dao.getById(id)

    suspend fun getPendingTasks(): List<DownloadTaskEntity> = dao.getPendingTasks()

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

    suspend fun markCompleted(
        id: String,
        title: String?,
        outputUri: String,
        mimeType: String?,
        fileName: String?
    ) {
        dao.updateFinalState(
            id = id,
            status = DownloadStatus.COMPLETED.name,
            progress = 100,
            title = title,
            outputUri = outputUri,
            outputMimeType = mimeType,
            outputFileName = fileName,
            errorMessage = null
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
            errorMessage = errorMessage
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
            errorMessage = null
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
            errorMessage = null
        )
    }

    suspend fun deleteById(id: String) = dao.deleteById(id)

    suspend fun clearHistory() = dao.clearHistory()
}
