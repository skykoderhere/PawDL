package meow.pawdl.pawjects.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadTaskDao {
    @Query("SELECT * FROM download_tasks ORDER BY createdAt DESC")
    fun observeAllTasks(): Flow<List<DownloadTaskEntity>>

    @Query("SELECT * FROM download_tasks WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DownloadTaskEntity?

    @Query("SELECT * FROM download_tasks WHERE status IN ('QUEUED', 'RUNNING') ORDER BY createdAt ASC")
    suspend fun getPendingTasks(): List<DownloadTaskEntity>

    @Query("SELECT * FROM download_tasks WHERE status = 'QUEUED' ORDER BY createdAt ASC")
    suspend fun getQueuedTasks(): List<DownloadTaskEntity>

    @Query("SELECT * FROM download_tasks WHERE status = 'RUNNING'")
    suspend fun getRunningTasks(): List<DownloadTaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(task: DownloadTaskEntity)

    @Query(
        "UPDATE download_tasks SET status = :status, progress = :progress, " +
            "speedText = :speedText, etaText = :etaText WHERE id = :id"
    )
    suspend fun updateProgress(
        id: String,
        status: String,
        progress: Int,
        speedText: String?,
        etaText: String?
    )

    @Query(
        "UPDATE download_tasks SET status = :status, progress = :progress, " +
            "bytesDownloaded = :bytesDownloaded, totalBytes = :totalBytes, " +
            "speedText = :speedText, etaText = :etaText WHERE id = :id"
    )
    suspend fun updateHttpProgress(
        id: String,
        status: String,
        progress: Int,
        bytesDownloaded: Long,
        totalBytes: Long,
        speedText: String?,
        etaText: String?
    )

    @Query(
        "UPDATE download_tasks SET mimeType = COALESCE(:mimeType, mimeType), " +
            "totalBytes = CASE WHEN :totalBytes > 0 THEN :totalBytes ELSE totalBytes END, " +
            "etag = COALESCE(:etag, etag), " +
            "lastModified = COALESCE(:lastModified, lastModified), " +
            "acceptsRanges = :acceptsRanges, " +
            "tempFilePath = COALESCE(:tempFilePath, tempFilePath), " +
            "outputFileName = COALESCE(:fileName, outputFileName) " +
            "WHERE id = :id"
    )
    suspend fun updateHttpMetadata(
        id: String,
        mimeType: String?,
        totalBytes: Long,
        etag: String?,
        lastModified: String?,
        acceptsRanges: Boolean,
        tempFilePath: String?,
        fileName: String?
    )

    @Query(
        "UPDATE download_tasks SET status = :status, progress = :progress, " +
            "bytesDownloaded = :bytesDownloaded, totalBytes = CASE WHEN :totalBytes > 0 THEN :totalBytes ELSE totalBytes END, " +
            "speedText = NULL, etaText = NULL, errorMessage = :reason WHERE id = :id"
    )
    suspend fun updatePausedState(
        id: String,
        status: String,
        progress: Int,
        bytesDownloaded: Long,
        totalBytes: Long,
        reason: String?
    )

    @Query(
        "UPDATE download_tasks SET status = :status, progress = :progress, " +
            "title = COALESCE(:title, title), speedText = NULL, etaText = NULL, " +
            "outputUri = :outputUri, outputMimeType = :outputMimeType, " +
            "outputFileName = :outputFileName, errorMessage = :errorMessage, " +
            "actualSha256 = :actualSha256 WHERE id = :id"
    )
    suspend fun updateFinalState(
        id: String,
        status: String,
        progress: Int,
        title: String?,
        outputUri: String?,
        outputMimeType: String?,
        outputFileName: String?,
        errorMessage: String?,
        actualSha256: String? = null
    )

    @Query(
        "UPDATE download_tasks SET status = 'QUEUED', speedText = NULL, etaText = NULL, " +
            "errorMessage = NULL WHERE id = :id"
    )
    suspend fun markQueuedForResume(id: String)

    @Query(
        "UPDATE download_tasks SET status = 'PAUSED', speedText = NULL, etaText = NULL, " +
            "errorMessage = :reason WHERE status = 'RUNNING' AND taskKind = 'FILE'"
    )
    suspend fun pauseAllRunningDirectFiles(reason: String)

    @Query("DELETE FROM download_tasks WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM download_tasks WHERE status IN ('COMPLETED', 'FAILED', 'CANCELLED')")
    suspend fun clearHistory()
}
