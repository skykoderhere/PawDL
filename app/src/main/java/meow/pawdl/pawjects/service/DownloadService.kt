package meow.pawdl.pawjects.service

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import meow.pawdl.pawjects.PawDLApplication
import meow.pawdl.pawjects.R
import meow.pawdl.pawjects.data.local.DownloadTaskEntity
import meow.pawdl.pawjects.engine.FormatPreset
import meow.pawdl.pawjects.engine.HttpDownloadOutcome
import meow.pawdl.pawjects.engine.HttpDownloadRequest
import meow.pawdl.pawjects.engine.HttpRangeDownloader
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Foreground dataSync service executing both social-media (yt-dlp) and direct HTTP
 * file downloads with configurable concurrency (1-4), Wi-Fi-only gating, pause/resume,
 * speed limiting, SHA-256 verification, category MediaStore export, and API 35+
 * dataSync timeout handling.
 */
class DownloadService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var dispatcherJob: Job? = null
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val activeProcessIds = ConcurrentHashMap<String, String>()
    private val activeTitles = ConcurrentHashMap<String, String>()
    private val activeIsDirectFile = ConcurrentHashMap<String, Boolean>()
    private val cancelledTaskIds = ConcurrentHashMap.newKeySet<String>()
    private val pausedTaskIds = ConcurrentHashMap.newKeySet<String>()
    private val isForegroundStarted = AtomicBoolean(false)

    private val app get() = application as PawDLApplication
    private val repository get() = app.container.downloadRepository
    private val settingsRepository get() = app.container.settingsRepository
    private val engine get() = app.container.engine
    private val httpDownloader get() = app.container.httpRangeDownloader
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
            ACTION_PAUSE_TASK -> {
                val taskId = intent.getStringExtra(EXTRA_TASK_ID)
                if (!taskId.isNullOrBlank()) {
                    handlePauseTask(taskId)
                }
            }
            ACTION_RESUME_TASK -> {
                val taskId = intent.getStringExtra(EXTRA_TASK_ID)
                if (!taskId.isNullOrBlank()) {
                    handleResumeTask(taskId)
                }
            }
            ACTION_START_QUEUE, null -> {
                ensureForeground("Starting download queue…")
                startDispatcherIfNeeded()
            }
        }
        return START_NOT_STICKY
    }

    /**
     * API 35+ enforces a 6-hour limit on dataSync foreground services.
     * Flush/pause active direct-file tasks cleanly so users can resume without losing bytes.
     */
    override fun onTimeout(startId: Int, fgsType: Int) {
        val pausedTitle = activeTitles.values.firstOrNull() ?: getString(R.string.app_name)
        val pausedTaskId = activeIsDirectFile.entries.firstOrNull { it.value }?.key

        activeIsDirectFile.entries.filter { it.value }.forEach { (taskId, _) ->
            pausedTaskIds.add(taskId)
            httpDownloader.pause(taskId)
        }
        activeProcessIds.values.forEach { engine.cancelProcess(it) }
        activeProcessIds.clear()

        runBlocking(Dispatchers.IO) {
            repository.pauseAllRunningDirectFiles("Paused — tap to resume")
        }

        val manager = getSystemService(NotificationManager::class.java)
        manager?.notify(
            DownloadNotifications.PAUSED_NOTIFICATION_ID,
            DownloadNotifications.buildPausedNotification(
                context = this,
                taskId = pausedTaskId,
                title = pausedTitle,
                detailText = getString(R.string.notification_paused_text)
            )
        )

        isForegroundStarted.set(false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf(startId)
    }

    override fun onDestroy() {
        activeProcessIds.values.forEach { engine.cancelProcess(it) }
        activeProcessIds.clear()
        activeIsDirectFile.entries.filter { it.value }.forEach { (taskId, _) ->
            httpDownloader.pause(taskId)
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun ensureForeground(title: String) {
        val primaryId = activeTitles.keys.firstOrNull() ?: "queue"
        val notification = DownloadNotifications.buildProgressNotification(
            context = this,
            taskId = primaryId,
            title = title,
            percent = -1,
            speedText = null,
            etaText = null,
            activeCount = activeJobs.size.coerceAtLeast(1),
            showPauseAction = activeIsDirectFile[primaryId] == true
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
        eta: String?,
        showPauseAction: Boolean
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
                etaText = eta,
                activeCount = activeJobs.size.coerceAtLeast(1),
                showPauseAction = showPauseAction
            )
        )
    }

    private fun showPausedNotification(taskId: String, title: String, percent: Int, detail: String?) {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(
            DownloadNotifications.PAUSED_NOTIFICATION_ID,
            DownloadNotifications.buildPausedNotification(
                context = this,
                taskId = taskId,
                title = title,
                percent = percent,
                detailText = detail
            )
        )
    }

    private fun handleCancelTask(taskId: String) {
        cancelledTaskIds.add(taskId)
        pausedTaskIds.remove(taskId)
        httpDownloader.cancel(taskId)
        activeProcessIds.remove(taskId)?.let { processId ->
            engine.cancelProcess(processId)
        }
        serviceScope.launch {
            repository.markCancelled(taskId)
            exporter.cleanupTaskTempDir(taskId)
        }
    }

    private fun handlePauseTask(taskId: String) {
        pausedTaskIds.add(taskId)
        httpDownloader.pause(taskId)
        activeProcessIds.remove(taskId)?.let { processId ->
            engine.cancelProcess(processId)
        }
        serviceScope.launch {
            val existing = repository.getById(taskId)
            if (existing != null) {
                repository.markPaused(
                    id = taskId,
                    progress = existing.progress,
                    bytesDownloaded = existing.bytesDownloaded,
                    totalBytes = existing.totalBytes,
                    reason = "Paused — tap to resume"
                )
                showPausedNotification(taskId, existing.title, existing.progress, "Paused — tap to resume")
            }
        }
    }

    private fun handleResumeTask(taskId: String) {
        pausedTaskIds.remove(taskId)
        cancelledTaskIds.remove(taskId)
        ensureForeground("Resuming download…")
        serviceScope.launch {
            val existing = repository.getById(taskId) ?: return@launch
            repository.markQueuedForResume(taskId)
            val manager = getSystemService(NotificationManager::class.java)
            manager?.cancel(DownloadNotifications.PAUSED_NOTIFICATION_ID)
            startDispatcherIfNeeded()
        }
    }

    private fun startDispatcherIfNeeded() {
        if (dispatcherJob?.isActive == true) return
        dispatcherJob = serviceScope.launch {
            try {
                while (true) {
                    val settings = settingsRepository.current()
                    val maxParallel = settings.maxParallelDownloads.coerceIn(1, 4)

                    // Gate new starts if Wi-Fi-only is enabled and we're on a metered network.
                    if (settings.wifiOnlyDownloads && !isOnUnmeteredNetwork()) {
                        val waitingTasks = repository.getQueuedTasks()
                        waitingTasks.forEach { task ->
                            repository.markPaused(
                                id = task.id,
                                progress = task.progress,
                                bytesDownloaded = task.bytesDownloaded,
                                totalBytes = task.totalBytes,
                                reason = "Waiting for Wi-Fi"
                            )
                        }
                        if (waitingTasks.isNotEmpty() && activeJobs.isEmpty()) {
                            val first = waitingTasks.first()
                            showPausedNotification(first.id, first.title, first.progress, "Waiting for Wi-Fi")
                        }
                        if (activeJobs.isEmpty()) break
                        delay(DISPATCH_POLL_MS)
                        continue
                    }

                    val availableSlots = maxParallel - activeJobs.size
                    if (availableSlots > 0) {
                        val candidates = repository.getPendingTasks()
                            .filter { !activeJobs.containsKey(it.id) && it.id !in cancelledTaskIds && it.id !in pausedTaskIds }
                            .take(availableSlots)

                        candidates.forEach { task ->
                            launchTask(task)
                        }
                    }

                    if (activeJobs.isEmpty()) {
                        val remaining = repository.getPendingTasks()
                            .filter { it.id !in cancelledTaskIds && it.id !in pausedTaskIds }
                        if (remaining.isEmpty()) break
                    }

                    delay(DISPATCH_POLL_MS)
                }
            } finally {
                // Wait for any in-flight tasks before tearing down the foreground notification.
                activeJobs.values.toList().forEach { runCatching { it.join() } }
                isForegroundStarted.set(false)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private fun launchTask(task: DownloadTaskEntity) {
        val taskId = task.id
        activeTitles[taskId] = task.title
        activeIsDirectFile[taskId] = task.isDirectFile

        val job = serviceScope.launch {
            try {
                if (task.isDirectFile) {
                    processDirectFileTask(task)
                } else {
                    processSocialMediaTask(task)
                }
            } finally {
                activeJobs.remove(taskId)
                activeTitles.remove(taskId)
                activeIsDirectFile.remove(taskId)
                activeProcessIds.remove(taskId)
                cancelledTaskIds.remove(taskId)
            }
        }
        activeJobs[taskId] = job
    }

    private suspend fun processDirectFileTask(task: DownloadTaskEntity) {
        val taskId = task.id
        if (taskId in cancelledTaskIds) {
            repository.markCancelled(taskId)
            exporter.cleanupTaskTempDir(taskId)
            return
        }
        if (taskId in pausedTaskIds) {
            return
        }

        val settings = settingsRepository.current()
        val maxAttempts = if (settings.autoRetryEnabled) 3 else 1
        val initialFileName = task.outputFileName?.takeIf { it.isNotBlank() } ?: task.title
        val destFile = task.tempFilePath
            ?.takeIf { it.isNotBlank() }
            ?.let { File(it) }
            ?: exporter.getDirectFileStagingFile(taskId, initialFileName)

        var resumeBytes = task.bytesDownloaded.coerceAtLeast(
            if (destFile.exists()) destFile.length() else 0L
        )
        var knownTotal = task.totalBytes
        var currentEtag = task.etag
        var currentLastModified = task.lastModified
        val headers = HttpRangeDownloader.deserializeHeaders(task.headersJson)
        var keepTempForResume = false

        try {
            var attempt = 1
            var finalError: Throwable? = null
            var completedOutcome: HttpDownloadOutcome.Completed? = null

            while (attempt <= maxAttempts && completedOutcome == null) {
                if (taskId in cancelledTaskIds) {
                    repository.markCancelled(taskId)
                    return
                }
                if (taskId in pausedTaskIds) {
                    keepTempForResume = true
                    return
                }

                val retryLabel = if (attempt > 1) "Retry ${attempt - 1}/${maxAttempts - 1}" else null
                repository.updateHttpProgress(
                    id = taskId,
                    progress = if (knownTotal > 0L) ((resumeBytes * 100L) / knownTotal).toInt().coerceIn(0, 100) else -1,
                    bytesDownloaded = resumeBytes,
                    totalBytes = knownTotal,
                    speed = retryLabel,
                    eta = null
                )
                updateNotification(
                    taskId = taskId,
                    title = task.title,
                    percent = if (knownTotal > 0L) ((resumeBytes * 100L) / knownTotal).toInt().coerceIn(0, 100) else -1,
                    speed = retryLabel,
                    eta = null,
                    showPauseAction = true
                )

                val outcome = httpDownloader.download(
                    req = HttpDownloadRequest(
                        taskId = taskId,
                        url = task.url,
                        destinationFile = destFile,
                        bytesAlreadyDownloaded = resumeBytes,
                        expectedTotalBytes = knownTotal,
                        etag = currentEtag,
                        lastModified = currentLastModified,
                        headers = headers,
                        speedLimitKbps = settings.speedLimitKbps,
                        expectedSha256 = task.expectedSha256
                    ),
                    onMetadata = { meta ->
                        knownTotal = meta.totalBytes
                        currentEtag = meta.etag
                        currentLastModified = meta.lastModified
                        repository.updateHttpMetadata(
                            id = taskId,
                            mimeType = meta.mimeType,
                            totalBytes = meta.totalBytes,
                            etag = meta.etag,
                            lastModified = meta.lastModified,
                            acceptsRanges = meta.acceptsRanges,
                            tempFilePath = destFile.absolutePath,
                            fileName = meta.fileName
                        )
                    },
                    onProgress = { progress ->
                        resumeBytes = progress.bytesDownloaded
                        knownTotal = progress.totalBytes
                        updateNotification(
                            taskId = taskId,
                            title = task.title,
                            percent = progress.percent,
                            speed = progress.speedText ?: retryLabel,
                            eta = progress.etaText,
                            showPauseAction = true
                        )
                        if (taskId !in cancelledTaskIds && taskId !in pausedTaskIds) {
                            repository.updateHttpProgress(
                                id = taskId,
                                progress = progress.percent,
                                bytesDownloaded = progress.bytesDownloaded,
                                totalBytes = progress.totalBytes,
                                speed = progress.speedText ?: retryLabel,
                                eta = progress.etaText
                            )
                        }
                    }
                )

                when (outcome) {
                    is HttpDownloadOutcome.Completed -> {
                        completedOutcome = outcome
                    }
                    is HttpDownloadOutcome.Paused -> {
                        keepTempForResume = true
                        repository.markPaused(
                            id = taskId,
                            progress = outcome.percent,
                            bytesDownloaded = outcome.bytesDownloaded,
                            totalBytes = outcome.totalBytes,
                            reason = "Paused — tap to resume"
                        )
                        showPausedNotification(taskId, task.title, outcome.percent, "Paused — tap to resume")
                        return
                    }
                    HttpDownloadOutcome.Cancelled -> {
                        repository.markCancelled(taskId)
                        return
                    }
                    is HttpDownloadOutcome.Failed -> {
                        resumeBytes = outcome.bytesDownloaded
                        knownTotal = outcome.totalBytes
                        finalError = outcome.error
                        val canRetry = attempt < maxAttempts && isTransientNetworkError(outcome.error.message)
                        if (canRetry) {
                            val backoffMs = attempt * 2_000L
                            val waitText = "Retrying in ${backoffMs / 1000}s…"
                            repository.updateHttpProgress(
                                id = taskId,
                                progress = if (knownTotal > 0L) ((resumeBytes * 100L) / knownTotal).toInt().coerceIn(0, 100) else -1,
                                bytesDownloaded = resumeBytes,
                                totalBytes = knownTotal,
                                speed = waitText,
                                eta = null
                            )
                            updateNotification(taskId, task.title, -1, waitText, null, showPauseAction = true)
                            delay(backoffMs)
                            attempt++
                        } else {
                            break
                        }
                    }
                }
            }

            if (completedOutcome == null) {
                keepTempForResume = destFile.exists() && destFile.length() > 0L
                repository.markFailed(
                    id = taskId,
                    errorMessage = finalError?.message?.takeIf { it.isNotBlank() } ?: "Download failed"
                )
                return
            }

            val exported = exporter.exportCategorized(
                sourceFile = completedOutcome.file,
                category = task.parsedCategory,
                displayNameOverride = task.outputFileName?.takeIf { it.isNotBlank() } ?: completedOutcome.fileName,
                mimeTypeOverride = completedOutcome.mimeType,
                sortSubfolders = settings.sortFilesIntoSubfolders
            )
            val resolvedTitle = task.title.takeUnless { it.startsWith("http") }
                ?: exported.displayName

            repository.markCompleted(
                id = taskId,
                title = resolvedTitle,
                outputUri = exported.uri.toString(),
                mimeType = exported.mimeType,
                fileName = exported.displayName,
                actualSha256 = completedOutcome.actualSha256
            )
        } catch (ce: CancellationException) {
            keepTempForResume = taskId in pausedTaskIds
            if (taskId in pausedTaskIds) {
                repository.markPaused(taskId, -1, resumeBytes, knownTotal, "Paused — tap to resume")
            } else {
                repository.markCancelled(taskId)
            }
            throw ce
        } catch (t: Throwable) {
            if (taskId in cancelledTaskIds) {
                repository.markCancelled(taskId)
            } else if (taskId in pausedTaskIds) {
                keepTempForResume = true
                repository.markPaused(taskId, -1, resumeBytes, knownTotal, "Paused — tap to resume")
            } else {
                repository.markFailed(
                    id = taskId,
                    errorMessage = t.message?.takeIf { it.isNotBlank() } ?: t::class.java.simpleName
                )
            }
        } finally {
            pausedTaskIds.remove(taskId)
            if (!keepTempForResume) {
                exporter.cleanupTaskTempDir(taskId)
            }
        }
    }

    private suspend fun processSocialMediaTask(task: DownloadTaskEntity) {
        val taskId = task.id
        if (taskId in cancelledTaskIds) {
            repository.markCancelled(taskId)
            return
        }

        val stagingDir = exporter.getTaskTempDir(taskId)
        val settings = settingsRepository.current()
        val preset = FormatPreset.fromId(task.formatPresetId)
        val maxAttempts = if (settings.autoRetryEnabled) 3 else 1
        var lastEmitMillis = 0L

        try {
            var attempt = 1
            var finalError: Throwable? = null
            var succeeded = false

            while (attempt <= maxAttempts && !succeeded) {
                if (taskId in cancelledTaskIds) {
                    repository.markCancelled(taskId)
                    return
                }

                val processId = "pawdl_${taskId}_$attempt"
                activeProcessIds[taskId] = processId

                val retryLabel = if (attempt > 1) "Retry ${attempt - 1}/${maxAttempts - 1}" else null
                repository.markRunning(taskId, progress = -1, speed = retryLabel, eta = null)
                updateNotification(taskId, task.title, -1, retryLabel, null, showPauseAction = false)

                val downloadResult = engine.downloadToStagingDir(
                    url = task.url,
                    preset = preset,
                    customFormatSelector = task.customFormatSelector,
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
                                speed = progress.speedText ?: retryLabel,
                                eta = progress.etaText,
                                showPauseAction = false
                            )
                            serviceScope.launch {
                                if (taskId !in cancelledTaskIds) {
                                    repository.markRunning(
                                        id = taskId,
                                        progress = progress.percent,
                                        speed = progress.speedText ?: retryLabel,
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

                if (downloadResult.isSuccess) {
                    succeeded = true
                } else {
                    val err = downloadResult.exceptionOrNull()
                    if (err is CancellationException) {
                        repository.markCancelled(taskId)
                        return
                    }
                    finalError = err
                    val canRetry = attempt < maxAttempts && isTransientNetworkError(err?.message)
                    if (canRetry) {
                        val backoffMs = attempt * 2_000L
                        val waitText = "Retrying in ${backoffMs / 1000}s…"
                        repository.markRunning(taskId, progress = -1, speed = waitText, eta = null)
                        updateNotification(taskId, task.title, -1, waitText, null, showPauseAction = false)
                        delay(backoffMs)
                        attempt++
                    } else {
                        break
                    }
                }
            }

            if (!succeeded) {
                repository.markFailed(
                    id = taskId,
                    errorMessage = finalError?.message?.takeIf { it.isNotBlank() } ?: "Download failed"
                )
                return
            }

            val outputFile = exporter.findPrimaryOutputFile(stagingDir)
                ?: throw IllegalStateException("Download finished but no output file was found.")

            val isAudioOutput = preset.isAudioOnly ||
                outputFile.extension.lowercase() in setOf("m4a", "mp3", "opus", "ogg", "flac", "wav", "aac")
            val exported = exporter.exportToDownloads(
                sourceFile = outputFile,
                isAudio = isAudioOutput,
                splitSubfolders = settings.splitAudioVideoSubfolders || settings.sortFilesIntoSubfolders
            )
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
            exporter.cleanupTaskTempDir(taskId)
        }
    }

    private fun isOnUnmeteredNetwork(): Boolean {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    private fun isTransientNetworkError(message: String?): Boolean {
        if (message.isNullOrBlank()) return false
        val lower = message.lowercase()
        return TRANSIENT_ERROR_HINTS.any { lower.contains(it) }
    }

    companion object {
        const val ACTION_START_QUEUE = "meow.pawdl.pawjects.action.START_QUEUE"
        const val ACTION_CANCEL_TASK = "meow.pawdl.pawjects.action.CANCEL_TASK"
        const val ACTION_PAUSE_TASK = "meow.pawdl.pawjects.action.PAUSE_TASK"
        const val ACTION_RESUME_TASK = "meow.pawdl.pawjects.action.RESUME_TASK"
        const val EXTRA_TASK_ID = "extra_task_id"
        private const val PROGRESS_THROTTLE_MS = 350L
        private const val DISPATCH_POLL_MS = 300L
        private val TRANSIENT_ERROR_HINTS = listOf(
            "timed out",
            "timeout",
            "connection reset",
            "connection aborted",
            "temporary failure",
            "unable to resolve host",
            "network is unreachable",
            "http error 429",
            "http error 502",
            "http error 503",
            "http error 504",
            "http 429",
            "http 502",
            "http 503",
            "http 504",
            "ssl",
            "broken pipe",
            "eof"
        )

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

        fun pauseTask(context: Context, taskId: String) {
            val intent = Intent(context, DownloadService::class.java).apply {
                action = ACTION_PAUSE_TASK
                putExtra(EXTRA_TASK_ID, taskId)
            }
            context.startService(intent)
        }

        fun resumeTask(context: Context, taskId: String) {
            val intent = Intent(context, DownloadService::class.java).apply {
                action = ACTION_RESUME_TASK
                putExtra(EXTRA_TASK_ID, taskId)
            }
            ContextCompat.startForegroundService(context, intent)
        }
    }
}
