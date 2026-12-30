package meow.pawdl.pawjects.engine

import android.content.Context
import com.farimarwat.commons.UpdateChannel
import com.farimarwat.commons.UpdateStatus
import com.farimarwat.commons.YoutubeDLRequest
import com.farimarwat.library.YoutubeDL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import meow.pawdl.pawjects.data.preferences.EngineUpdateChannel
import meow.pawdl.pawjects.data.preferences.PawDLSettings
import meow.pawdl.pawjects.util.UrlUtils
import java.io.File
import kotlin.coroutines.resume

/**
 * Clean wrapper around io.github.farimarwat:youtubedl-boom:1.0.24
 * (packages: com.farimarwat.library.* and com.farimarwat.commons.*).
 * Supports external JS runtime hook (--js-runtimes), optional per-domain cookies,
 * progress reporting, process cancellation by ID, and STABLE/NIGHTLY updates.
 */
class YoutubeDlEngine(
    private val context: Context,
    private val cookieStore: CookieStore
) {

    fun getInstalledVersion(): String? {
        return runCatching { YoutubeDL.version(context) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
    }

    suspend fun fetchInfo(
        url: String,
        settings: PawDLSettings
    ): Result<MediaPreviewInfo> = withContext(Dispatchers.IO) {
        suspendCancellableCoroutine { continuation ->
            val request = YoutubeDLRequest(url).apply {
                addOption("--no-playlist")
                applyCommonOptions(url, settings)
            }
            YoutubeDL.getInfo(
                request,
                onSuccess = { info ->
                    if (!continuation.isActive) return@getInfo
                    val heights = info.formats
                        ?.mapNotNull { it.height }
                        ?.filter { it > 0 }
                        ?.distinct()
                        ?.sortedDescending()
                        .orEmpty()
                    val preview = MediaPreviewInfo(
                        url = url,
                        title = info.title?.takeIf { it.isNotBlank() } ?: url,
                        uploader = info.uploader?.takeIf { it.isNotBlank() },
                        durationSeconds = info.duration.toLong().takeIf { it > 0L },
                        thumbnailUrl = info.thumbnail?.takeIf { it.isNotBlank() },
                        platformLabel = UrlUtils.detectPlatform(url).label,
                        availableHeights = heights,
                        formatCount = info.formats?.size ?: 0
                    )
                    continuation.resume(Result.success(preview))
                },
                onError = { error ->
                    if (!continuation.isActive) return@getInfo
                    continuation.resume(Result.failure(error))
                }
            )
        }
    }

    suspend fun downloadToStagingDir(
        url: String,
        preset: FormatPreset,
        stagingDir: File,
        settings: PawDLSettings,
        processId: String,
        onProcessStarted: (String) -> Unit,
        onProgress: (DownloadProgressUpdate) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        suspendCancellableCoroutine { continuation ->
            val request = YoutubeDLRequest(url).apply {
                addOption("--no-playlist")
                addOption("--no-mtime")
                addOption("--newline")
                addOption("-o", File(stagingDir, "%(title).80B [%(id)s].%(ext)s").absolutePath)
                applyFormatPreset(preset)
                applyCommonOptions(url, settings)
            }

            val job = YoutubeDL.download(
                request,
                processId,
                { percent, etaSeconds, line ->
                    val clampedPercent = if (percent >= 0f) percent.toInt().coerceIn(0, 100) else -1
                    onProgress(
                        DownloadProgressUpdate(
                            percent = clampedPercent,
                            speedText = UrlUtils.extractSpeed(line),
                            etaText = UrlUtils.formatEta(etaSeconds),
                            rawLine = line
                        )
                    )
                },
                { startedId ->
                    onProcessStarted(startedId)
                },
                { response ->
                    if (!continuation.isActive) return@download
                    if (response.exitCode == 0) {
                        continuation.resume(Result.success(Unit))
                    } else {
                        val msg = response.err.ifBlank { response.out }
                            .ifBlank { "Process exited with code ${response.exitCode}" }
                        continuation.resume(Result.failure(RuntimeException(msg.trim())))
                    }
                },
                { error ->
                    if (!continuation.isActive) return@download
                    continuation.resume(Result.failure(error))
                }
            )

            continuation.invokeOnCancellation {
                runCatching { YoutubeDL.destroyProcessById(processId) }
                runCatching { job.cancel() }
            }
        }
    }

    fun cancelProcess(processId: String) {
        runCatching { YoutubeDL.destroyProcessById(processId) }
    }

    suspend fun updateEngine(channel: EngineUpdateChannel): EngineUpdateOutcome =
        withContext(Dispatchers.IO) {
            val targetChannel = when (channel) {
                EngineUpdateChannel.STABLE -> UpdateChannel.STABLE
                EngineUpdateChannel.NIGHTLY -> UpdateChannel.NIGHTLY
            }
            var result: EngineUpdateOutcome? = null
            val job = launch {
                YoutubeDL.updateYoutubeDL(
                    context,
                    targetChannel,
                    onSuccess = { status ->
                        val version = getInstalledVersion()
                        result = when (status) {
                            UpdateStatus.DONE -> EngineUpdateOutcome.Updated(version)
                            UpdateStatus.ALREADY_UP_TO_DATE -> EngineUpdateOutcome.AlreadyUpToDate(version)
                        }
                    },
                    onError = { error ->
                        result = EngineUpdateOutcome.Failed(
                            error.message?.takeIf { it.isNotBlank() } ?: "Update failed"
                        )
                    }
                )
            }
            job.join()
            result ?: EngineUpdateOutcome.Failed("Update did not return a status")
        }

    private fun YoutubeDLRequest.applyFormatPreset(preset: FormatPreset) {
        when (preset) {
            FormatPreset.BEST_VIDEO -> {
                addOption("-f", "bv*+ba/b")
                addOption("--merge-output-format", "mp4/mkv")
            }
            FormatPreset.VIDEO_1080P -> {
                addOption("-f", "bv*[height<=1080]+ba/b[height<=1080]/bv*+ba/b")
                addOption("--merge-output-format", "mp4/mkv")
            }
            FormatPreset.VIDEO_720P -> {
                addOption("-f", "bv*[height<=720]+ba/b[height<=720]/bv*+ba/b")
                addOption("--merge-output-format", "mp4/mkv")
            }
            FormatPreset.AUDIO_M4A -> {
                addOption("-f", "ba[ext=m4a]/ba")
                addOption("-x")
                addOption("--audio-format", "m4a")
            }
            FormatPreset.AUDIO_MP3 -> {
                addOption("-x")
                addOption("--audio-format", "mp3")
                addOption("--audio-quality", "0")
            }
        }
    }

    private fun YoutubeDLRequest.applyCommonOptions(url: String, settings: PawDLSettings) {
        // External JS runtime hook for YouTube yt-dlp-ejs compatibility (modular, off by default)
        if (settings.jsRuntimeEnabled && settings.jsRuntimePath.isNotBlank()) {
            val runtimeArg = "${settings.jsRuntimeType.flagName}:${settings.jsRuntimePath}"
            addOption("--js-runtimes", runtimeArg)
        }
        // Optional per-domain Netscape cookies.txt (off by default)
        val cookieFile = cookieStore.resolveCookieFileForUrl(url, settings)
        if (cookieFile != null) {
            addOption("--cookies", cookieFile.absolutePath)
        }
    }
}
