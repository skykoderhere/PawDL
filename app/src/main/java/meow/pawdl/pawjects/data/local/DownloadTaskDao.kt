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
            "title = COALESCE(:title, title), speedText = NULL, etaText = NULL, " +
            "outputUri = :outputUri, outputMimeType = :outputMimeType, " +
            "outputFileName = :outputFileName, errorMessage = :errorMessage WHERE id = :id"
    )
    suspend fun updateFinalState(
        id: String,
        status: String,
        progress: Int,
        title: String?,
        outputUri: String?,
        outputMimeType: String?,
        outputFileName: String?,
        errorMessage: String?
    )

    @Query("DELETE FROM download_tasks WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM download_tasks WHERE status IN ('COMPLETED', 'FAILED', 'CANCELLED')")
    suspend fun clearHistory()
}
