package meow.pawdl.pawjects.engine

import android.content.Context
import com.farimarwat.commons.UpdateChannel
import com.farimarwat.commons.UpdateStatus
import com.farimarwat.commons.VideoFormat
import com.farimarwat.commons.VideoInfo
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
                    val resolvedStream = resolveStreamSource(info, url, settings)
                    val previewWidth = resolvedStream?.width?.takeIf { it > 0 } ?: info.width.coerceAtLeast(0)
                    val previewHeight = resolvedStream?.height?.takeIf { it > 0 } ?: info.height.coerceAtLeast(0)
                    val preview = MediaPreviewInfo(
                        url = url,
                        title = info.title?.takeIf { it.isNotBlank() } ?: url,
                        uploader = info.uploader?.takeIf { it.isNotBlank() },
                        durationSeconds = info.duration.toLong().takeIf { it > 0L },
                        thumbnailUrl = info.thumbnail?.takeIf { it.isNotBlank() },
                        platformLabel = UrlUtils.detectPlatform(url).label,
                        availableHeights = heights,
                        formatCount = parsedFormats.size,
                        formats = parsedFormats,
                        streamSource = resolvedStream,
                        width = previewWidth,
                        height = previewHeight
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

    /**
     * Resolves the fastest playable stream for the inline preview player without downloading:
     * 1. Progressive muxed stream (<= 720p, mp4 preferred)
     * 2. Adaptive video-only (<= 720p, mp4/avc1) + audio-only (m4a/mp4a) pair
     * 3. HLS (.m3u8) manifest
     * 4. DASH (.mpd) manifest
     * Falls back to audio-only progressive stream when no video track exists.
     */
    private fun resolveStreamSource(
        info: VideoInfo,
        pageUrl: String,
        settings: PawDLSettings
    ): StreamSource? {
        val rawFormats = info.formats.orEmpty().filter { f ->
            val ext = f.ext?.lowercase().orEmpty()
            val note = f.formatNote?.lowercase().orEmpty()
            ext != "mhtml" && ext != "none" && !note.contains("storyboard")
        }

        val infoHeaders = info.httpHeaders

        // Priority 1: Muxed progressive stream (<= 720p, mp4 preferred)
        val muxedCandidates = rawFormats.filter { f ->
            val url = f.url
            hasVideoCodec(f) && hasAudioCodec(f) && isPlayableDirectHttp(url)
        }
        val bestMuxed = muxedCandidates
            .sortedWith(
                compareByDescending<VideoFormat> { it.ext.equals("mp4", ignoreCase = true) }
                    .thenByDescending { it.height in 1..720 }
                    .thenByDescending { if (it.height in 1..720) it.height else -it.height }
                    .thenByDescending { it.tbr }
            )
            .firstOrNull()
        if (bestMuxed != null && !bestMuxed.url.isNullOrBlank()) {
            return StreamSource.Progressive(
                videoUrl = bestMuxed.url!!,
                headers = buildPreviewHeaders(bestMuxed.httpHeaders, infoHeaders, pageUrl, settings),
                isAudioOnly = false,
                width = bestMuxed.width.takeIf { it > 0 } ?: info.width.coerceAtLeast(0),
                height = bestMuxed.height.takeIf { it > 0 } ?: info.height.coerceAtLeast(0)
            )
        }

        // Priority 2: Adaptive video-only (<= 720p, mp4/avc1) + audio-only (m4a/mp4a)
        val videoCandidates = rawFormats.filter { f ->
            hasVideoCodec(f) && !hasAudioCodec(f) && isPlayableDirectHttp(f.url)
        }
        val audioCandidates = rawFormats.filter { f ->
            !hasVideoCodec(f) && hasAudioCodec(f) && isPlayableDirectHttp(f.url)
        }
        val bestVideo = videoCandidates
            .sortedWith(
                compareByDescending<VideoFormat> { f ->
                    val vc = f.vcodec?.lowercase().orEmpty()
                    f.ext.equals("mp4", ignoreCase = true) && (vc.startsWith("avc") || vc.startsWith("h264"))
                }
                    .thenByDescending { it.ext.equals("mp4", ignoreCase = true) }
                    .thenByDescending { it.height in 1..720 }
                    .thenByDescending { if (it.height in 1..720) it.height else -it.height }
                    .thenByDescending { it.tbr }
            )
            .firstOrNull()
        val bestAudio = audioCandidates
            .sortedWith(
                compareByDescending<VideoFormat> { f ->
                    val ac = f.acodec?.lowercase().orEmpty()
                    f.ext.equals("m4a", ignoreCase = true) || ac.startsWith("mp4a")
                }
                    .thenByDescending { it.abr }
                    .thenByDescending { it.tbr }
            )
            .firstOrNull()

        if (bestVideo != null && !bestVideo.url.isNullOrBlank() &&
            bestAudio != null && !bestAudio.url.isNullOrBlank()
        ) {
            return StreamSource.AdaptivePair(
                videoUrl = bestVideo.url!!,
                audioUrl = bestAudio.url!!,
                headers = buildPreviewHeaders(
                    primary = bestVideo.httpHeaders ?: bestAudio.httpHeaders,
                    fallback = infoHeaders,
                    pageUrl = pageUrl,
                    settings = settings
                ),
                width = bestVideo.width.takeIf { it > 0 } ?: info.width.coerceAtLeast(0),
                height = bestVideo.height.takeIf { it > 0 } ?: info.height.coerceAtLeast(0)
            )
        }

        // Priority 3: HLS (.m3u8) manifest
        val hlsFormat = rawFormats.firstOrNull { f ->
            isHlsUrl(f.manifestUrl) || isHlsUrl(f.url)
        }
        val hlsUrl = hlsFormat?.manifestUrl?.takeIf { isHlsUrl(it) }
            ?: hlsFormat?.url?.takeIf { isHlsUrl(it) }
            ?: info.manifestUrl?.takeIf { isHlsUrl(it) }
            ?: info.url?.takeIf { isHlsUrl(it) }
        if (!hlsUrl.isNullOrBlank()) {
            return StreamSource.Hls(
                manifestUrl = hlsUrl,
                headers = buildPreviewHeaders(hlsFormat?.httpHeaders, infoHeaders, pageUrl, settings),
                width = hlsFormat?.width?.takeIf { it > 0 } ?: info.width.coerceAtLeast(0),
                height = hlsFormat?.height?.takeIf { it > 0 } ?: info.height.coerceAtLeast(0)
            )
        }

        // Priority 4: DASH (.mpd) manifest
        val dashFormat = rawFormats.firstOrNull { f ->
            isDashUrl(f.manifestUrl) || isDashUrl(f.url)
        }
        val dashUrl = dashFormat?.manifestUrl?.takeIf { isDashUrl(it) }
            ?: dashFormat?.url?.takeIf { isDashUrl(it) }
            ?: info.manifestUrl?.takeIf { isDashUrl(it) }
            ?: info.url?.takeIf { isDashUrl(it) }
        if (!dashUrl.isNullOrBlank()) {
            return StreamSource.Dash(
                manifestUrl = dashUrl,
                headers = buildPreviewHeaders(dashFormat?.httpHeaders, infoHeaders, pageUrl, settings),
                width = dashFormat?.width?.takeIf { it > 0 } ?: info.width.coerceAtLeast(0),
                height = dashFormat?.height?.takeIf { it > 0 } ?: info.height.coerceAtLeast(0)
            )
        }

        // Audio-only progressive fallback (e.g., music tracks)
        if (bestAudio != null && !bestAudio.url.isNullOrBlank()) {
            return StreamSource.Progressive(
                videoUrl = bestAudio.url!!,
                headers = buildPreviewHeaders(bestAudio.httpHeaders, infoHeaders, pageUrl, settings),
                isAudioOnly = true,
                width = 0,
                height = 0
            )
        }

        // Direct top-level stream URL fallback
        val directUrl = info.url
        if (isPlayableDirectHttp(directUrl)) {
            val ext = info.ext?.lowercase().orEmpty()
            return StreamSource.Progressive(
                videoUrl = directUrl!!,
                headers = buildPreviewHeaders(infoHeaders, null, pageUrl, settings),
                isAudioOnly = ext in AUDIO_EXTENSIONS,
                width = info.width.coerceAtLeast(0),
                height = info.height.coerceAtLeast(0)
            )
        }

        return null
    }

    private fun hasVideoCodec(format: VideoFormat): Boolean {
        val vc = format.vcodec
        return !vc.isNullOrBlank() && !vc.equals("none", ignoreCase = true)
    }

    private fun hasAudioCodec(format: VideoFormat): Boolean {
        val ac = format.acodec
        return !ac.isNullOrBlank() && !ac.equals("none", ignoreCase = true)
    }

    private fun isHlsUrl(url: String?): Boolean {
        if (url.isNullOrBlank() || !url.startsWith("http", ignoreCase = true)) return false
        val lower = url.lowercase()
        return lower.contains(".m3u8") || lower.contains("m3u8_native") || lower.contains("/hls/")
    }

    private fun isDashUrl(url: String?): Boolean {
        if (url.isNullOrBlank() || !url.startsWith("http", ignoreCase = true)) return false
        val lower = url.lowercase()
        return lower.contains(".mpd") || lower.contains("format=mpd")
    }

    private fun isPlayableDirectHttp(url: String?): Boolean {
        if (url.isNullOrBlank() || !url.startsWith("http", ignoreCase = true)) return false
        if (isHlsUrl(url) || isDashUrl(url)) return false
        val path = url.substringBefore('?').lowercase()
        return !path.endsWith(".jpg") &&
            !path.endsWith(".jpeg") &&
            !path.endsWith(".png") &&
            !path.endsWith(".webp") &&
            !path.endsWith(".vtt") &&
            !path.endsWith(".srv3") &&
            !path.endsWith(".json")
    }

    private fun buildPreviewHeaders(
        primary: Map<String, String>?,
        fallback: Map<String, String>?,
        pageUrl: String,
        settings: PawDLSettings
    ): Map<String, String> {
        val merged = linkedMapOf<String, String>()
        fallback?.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank()) merged[k] = v
        }
        primary?.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank()) merged[k] = v
        }

        if (merged.keys.none { it.equals("User-Agent", ignoreCase = true) }) {
            merged["User-Agent"] = DEFAULT_PREVIEW_USER_AGENT
        }
        if (merged.keys.none { it.equals("Referer", ignoreCase = true) }) {
            merged["Referer"] = pageUrl
        }
        if (settings.expertMode &&
            settings.cookiesEnabled &&
            merged.keys.none { it.equals("Cookie", ignoreCase = true) }
        ) {
            cookieStore.buildCookieHeaderForUrl(pageUrl, settings)?.let { cookieHeader ->
                merged["Cookie"] = cookieHeader
            }
        }
        return merged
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
        private const val DEFAULT_PREVIEW_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        private val AUDIO_EXTENSIONS = setOf("m4a", "mp3", "opus", "ogg", "flac", "wav", "aac")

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
