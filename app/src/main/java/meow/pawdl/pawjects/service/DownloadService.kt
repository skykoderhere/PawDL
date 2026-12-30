package meow.pawdl.pawjects.service

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import meow.pawdl.pawjects.PawDLApplication
import meow.pawdl.pawjects.data.local.DownloadStatus
import meow.pawdl.pawjects.data.local.DownloadTaskEntity
import meow.pawdl.pawjects.engine.FormatPreset
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Foreground dataSync service executing queued media downloads sequentially.
 * Guarantees staging inside app-owned pawdl_tmp/<taskId>/, MediaStore export
 * to Downloads/PawDL on completion, and cleanup in finally blocks.
 */
class DownloadService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var workerJob: Job? = null
    private val cancelledTaskIds = ConcurrentHashMap.newKeySet<String>()
    private val activeProcessIds = ConcurrentHashMap<String, String>()
    private val isForegroundStarted = AtomicBoolean(false)

    private val app get() = application as PawDLApplication
    private val repository get() = app.container.downloadRepository
    private val settingsRepository get() = app.container.settingsRepository
    private val engine get() = app.container.engine
    private val exporter get() = app.container.mediaExporter

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL_TASK -> {
                val taskId = intent.getStringExtra(EXTRA_TASK_ID)
                if (!taskId.isNullOrBlank()) {
                    handleCancelTask(taskId)
                }
            }
            ACTION_START_QUEUE, null -> {
                ensureForeground("Starting download queue…")
                startWorkerIfNeeded()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        activeProcessIds.values.forEach { engine.cancelProcess(it) }
        activeProcessIds.clear()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun ensureForeground(title: String) {
        val notification = DownloadNotifications.buildProgressNotification(
            context = this,
            taskId = activeProcessIds.keys.firstOrNull() ?: "queue",
            title = title,
            percent = -1,
            speedText = null,
            etaText = null
        )
        if (isForegroundStarted.compareAndSet(false, true)) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    DownloadNotifications.FOREGROUND_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(DownloadNotifications.FOREGROUND_ID, notification)
            }
        } else {
            val manager = getSystemService(NotificationManager::class.java)
            manager?.notify(DownloadNotifications.FOREGROUND_ID, notification)
        }
    }

    private fun updateNotification(
        taskId: String,
        title: String,
        percent: Int,
        speed: String?,
        eta: String?
    ) {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(
            DownloadNotifications.FOREGROUND_ID,
            DownloadNotifications.buildProgressNotification(
                context = this,
                taskId = taskId,
                title = title,
                percent = percent,
                speedText = speed,
                etaText = eta
            )
        )
    }

    private fun handleCancelTask(taskId: String) {
        cancelledTaskIds.add(taskId)
        activeProcessIds.remove(taskId)?.let { processId ->
            engine.cancelProcess(processId)
        }
        serviceScope.launch {
            repository.markCancelled(taskId)
            exporter.cleanupTaskTempDir(taskId)
        }
    }

    private fun startWorkerIfNeeded() {
        if (workerJob?.isActive == true) return
        workerJob = serviceScope.launch {
            try {
                while (true) {
                    val nextTask = repository.getPendingTasks()
                        .firstOrNull { it.id !in cancelledTaskIds }
                        ?: break
                    processTask(nextTask)
                }
            } finally {
                isForegroundStarted.set(false)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private suspend fun processTask(task: DownloadTaskEntity) {
        val taskId = task.id
        if (taskId in cancelledTaskIds) {
            repository.markCancelled(taskId)
            return
        }

        val processId = "pawdl_$taskId"
        val stagingDir = exporter.getTaskTempDir(taskId)
        val settings = settingsRepository.current()
        val preset = FormatPreset.fromId(task.formatPresetId)
        var lastEmitMillis = 0L

        try {
            activeProcessIds[taskId] = processId
            repository.markRunning(taskId, progress = -1, speed = null, eta = null)
            updateNotification(taskId, task.title, -1, null, null)

            val downloadResult = engine.downloadToStagingDir(
                url = task.url,
                preset = preset,
                stagingDir = stagingDir,
                settings = settings,
                processId = processId,
                onProcessStarted = { startedId ->
                    activeProcessIds[taskId] = startedId
                },
                onProgress = { progress ->
                    val now = System.currentTimeMillis()
                    if (now - lastEmitMillis >= PROGRESS_THROTTLE_MS || progress.percent == 100) {
                        lastEmitMillis = now
                        updateNotification(
                            taskId = taskId,
                            title = task.title,
                            percent = progress.percent,
                            speed = progress.speedText,
                            eta = progress.etaText
                        )
                        serviceScope.launch {
                            if (taskId !in cancelledTaskIds) {
                                repository.markRunning(
                                    id = taskId,
                                    progress = progress.percent,
                                    speed = progress.speedText,
                                    eta = progress.etaText
                                )
                            }
                        }
                    }
                }
            )

            if (taskId in cancelledTaskIds) {
                repository.markCancelled(taskId)
                return
            }

            if (downloadResult.isFailure) {
                val err = downloadResult.exceptionOrNull()
                if (err is CancellationException || taskId in cancelledTaskIds) {
                    repository.markCancelled(taskId)
                } else {
                    repository.markFailed(
                        id = taskId,
                        errorMessage = err?.message?.takeIf { it.isNotBlank() } ?: "Download failed"
                    )
                }
                return
            }

            val outputFile = exporter.findPrimaryOutputFile(stagingDir)
                ?: throw IllegalStateException("Download finished but no output file was found.")

            val exported = exporter.exportToDownloads(outputFile)
            val resolvedTitle = task.title.takeUnless { it.startsWith("http") }
                ?: exported.displayName.substringBeforeLast('.')

            repository.markCompleted(
                id = taskId,
                title = resolvedTitle,
                outputUri = exported.uri.toString(),
                mimeType = exported.mimeType,
                fileName = exported.displayName
            )
        } catch (ce: CancellationException) {
            repository.markCancelled(taskId)
            throw ce
        } catch (t: Throwable) {
            if (taskId in cancelledTaskIds) {
                repository.markCancelled(taskId)
            } else {
                repository.markFailed(
                    id = taskId,
                    errorMessage = t.message?.takeIf { it.isNotBlank() } ?: t::class.java.simpleName
                )
            }
        } finally {
            activeProcessIds.remove(taskId)
            cancelledTaskIds.remove(taskId)
            // Always clean up app-owned staging directory (success, failure, or cancellation).
            exporter.cleanupTaskTempDir(taskId)
        }
    }

    companion object {
        const val ACTION_START_QUEUE = "meow.pawdl.pawjects.action.START_QUEUE"
        const val ACTION_CANCEL_TASK = "meow.pawdl.pawjects.action.CANCEL_TASK"
        const val EXTRA_TASK_ID = "extra_task_id"
        private const val PROGRESS_THROTTLE_MS = 350L

        fun startQueue(context: Context) {
            val intent = Intent(context, DownloadService::class.java).apply {
                action = ACTION_START_QUEUE
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun cancelTask(context: Context, taskId: String) {
            val intent = Intent(context, DownloadService::class.java).apply {
                action = ACTION_CANCEL_TASK
                putExtra(EXTRA_TASK_ID, taskId)
            }
            context.startService(intent)
        }
    }
}
