package meow.pawdl.pawjects.engine

import android.content.Context
import com.farimarwat.commons.UpdateChannel
import com.farimarwat.commons.UpdateStatus
import com.farimarwat.commons.VideoFormat
import com.farimarwat.commons.YoutubeDLRequest
import com.farimarwat.library.YoutubeDL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import meow.pawdl.pawjects.data.preferences.EngineUpdateChannel
import meow.pawdl.pawjects.data.preferences.FilenameTemplates
import meow.pawdl.pawjects.data.preferences.PawDLSettings
import meow.pawdl.pawjects.util.UrlUtils
import java.io.File
import kotlin.coroutines.resume

/**
 * Clean wrapper around io.github.farimarwat:youtubedl-boom-lite:1.0.24
 * (packages: com.farimarwat.library.* and com.farimarwat.commons.*).
 * Supports real parsed format selection, bundled aria2c acceleration,
 * custom filename templates, metadata/thumbnail/subtitle embedding,
 * external JS runtime hook, optional per-domain cookies, custom flags,
 * and STABLE/NIGHTLY updates.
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
                    val parsedFormats = parseFormats(info.formats)
                    val heights = parsedFormats
                        .mapNotNull { it.height.takeIf { h -> h > 0 } }
                        .distinct()
                        .sortedDescending()
                    val preview = MediaPreviewInfo(
                        url = url,
                        title = info.title?.takeIf { it.isNotBlank() } ?: url,
                        uploader = info.uploader?.takeIf { it.isNotBlank() },
                        durationSeconds = info.duration.toLong().takeIf { it > 0L },
                        thumbnailUrl = info.thumbnail?.takeIf { it.isNotBlank() },
                        platformLabel = UrlUtils.detectPlatform(url).label,
                        availableHeights = heights,
                        formatCount = parsedFormats.size,
                        formats = parsedFormats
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
        customFormatSelector: String?,
        stagingDir: File,
        settings: PawDLSettings,
        processId: String,
        onProcessStarted: (String) -> Unit,
        onProgress: (DownloadProgressUpdate) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        suspendCancellableCoroutine { continuation ->
            val template = settings.filenameTemplate.trim().ifBlank { FilenameTemplates.DEFAULT }
            val request = YoutubeDLRequest(url).apply {
                addOption("--no-playlist")
                addOption("--no-mtime")
                addOption("--newline")
                addOption("-o", File(stagingDir, template).absolutePath)

                if (!customFormatSelector.isNullOrBlank()) {
                    addOption("-f", customFormatSelector)
                    addOption("--merge-output-format", "mp4/mkv")
                } else {
                    applyFormatPreset(preset)
                }

                // Bundled aria2c multi-connection acceleration (optional toggle in Settings)
                if (settings.aria2cEnabled) {
                    addOption("--downloader", "libaria2c.so")
                    addOption("--external-downloader-args", "aria2c:-x 8 -s 8 -k 1M")
                }

                // Metadata & thumbnail embedding (optional toggle in Settings)
                if (settings.embedMetadataAndThumbnail) {
                    addOption("--embed-metadata")
                    addOption("--embed-thumbnail")
                }

                // Optional subtitle download & embed (skipped for audio-only presets unless custom)
                val isAudioOnlyPreset = customFormatSelector.isNullOrBlank() && preset.isAudioOnly
                if (settings.subtitlesEnabled && !isAudioOnlyPreset) {
                    val lang = settings.subtitleLanguage.trim().ifBlank { "en" }
                    addOption("--write-subs")
                    addOption("--write-auto-subs")
                    addOption("--sub-langs", lang)
                    addOption("--embed-subs")
                }

                applyCommonOptions(url, settings)

                // Expert-only custom yt-dlp CLI flags
                if (settings.expertMode && settings.customCommandFlags.isNotBlank()) {
                    tokenizeCliFlags(settings.customCommandFlags).forEach { token ->
                        addOption(token)
                    }
                }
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

    private fun parseFormats(rawFormats: List<VideoFormat>?): List<ParsedMediaFormat> {
        if (rawFormats.isNullOrEmpty()) return emptyList()
        return rawFormats
            .filter { f ->
                val id = f.formatId
                val ext = f.ext?.lowercase().orEmpty()
                !id.isNullOrBlank() && ext != "mhtml" && ext != "none"
            }
            .map { f ->
                val hasVideo = !f.vcodec.isNullOrBlank() && !f.vcodec.equals("none", ignoreCase = true)
                val hasAudio = !f.acodec.isNullOrBlank() && !f.acodec.equals("none", ignoreCase = true)
                val kind = when {
                    hasVideo && hasAudio -> FormatKind.MUXED
                    hasVideo -> FormatKind.VIDEO_ONLY
                    hasAudio -> FormatKind.AUDIO_ONLY
                    f.height > 0 -> FormatKind.VIDEO_ONLY
                    else -> FormatKind.AUDIO_ONLY
                }
                val size = if (f.fileSize > 0L) f.fileSize else f.fileSizeApproximate
                ParsedMediaFormat(
                    formatId = f.formatId.orEmpty(),
                    ext = f.ext?.takeIf { it.isNotBlank() } ?: "bin",
                    height = f.height,
                    width = f.width,
                    fps = f.fps,
                    vcodec = f.vcodec?.takeIf { it.isNotBlank() && !it.equals("none", ignoreCase = true) },
                    acodec = f.acodec?.takeIf { it.isNotBlank() && !it.equals("none", ignoreCase = true) },
                    tbrKbps = f.tbr,
                    abrKbps = f.abr,
                    fileSizeBytes = size,
                    formatNote = f.formatNote?.takeIf { it.isNotBlank() },
                    kind = kind
                )
            }
            .sortedWith(
                compareBy<ParsedMediaFormat> {
                    when (it.kind) {
                        FormatKind.MUXED -> 0
                        FormatKind.VIDEO_ONLY -> 1
                        FormatKind.AUDIO_ONLY -> 2
                    }
                }
                    .thenByDescending { it.height }
                    .thenByDescending { it.fps }
                    .thenByDescending { it.abrKbps }
                    .thenByDescending { it.tbrKbps }
            )
            .distinctBy { "${it.kind}_${it.height}_${it.fps}_${it.ext}_${it.vcodec}_${it.abrKbps}" }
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

    companion object {
        /**
         * Quote-aware whitespace tokenizer for optional yt-dlp flags.
         * Supports single quotes, double quotes, and backslash escapes.
         */
        fun tokenizeCliFlags(raw: String): List<String> {
            val tokens = mutableListOf<String>()
            val current = StringBuilder()
            var inSingle = false
            var inDouble = false
            var escaped = false

            for (ch in raw.trim()) {
                when {
                    escaped -> {
                        current.append(ch)
                        escaped = false
                    }
                    ch == '\\' && !inSingle -> {
                        escaped = true
                    }
                    ch == '\'' && !inDouble -> {
                        inSingle = !inSingle
                    }
                    ch == '"' && !inSingle -> {
                        inDouble = !inDouble
                    }
                    ch.isWhitespace() && !inSingle && !inDouble -> {
                        if (current.isNotEmpty()) {
                            tokens.add(current.toString())
                            current.clear()
                        }
                    }
                    else -> {
                        current.append(ch)
                    }
                }
            }
            if (current.isNotEmpty()) {
                tokens.add(current.toString())
            }
            return tokens
        }
    }
}
