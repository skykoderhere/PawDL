package meow.pawdl.pawjects.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

data class HttpDownloadRequest(
    val taskId: String,
    val url: String,
    val destinationFile: File,
    val bytesAlreadyDownloaded: Long = 0L,
    val expectedTotalBytes: Long = -1L,
    val etag: String? = null,
    val lastModified: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val speedLimitKbps: Int = 0,
    val expectedSha256: String? = null
)

data class HttpDownloadProgress(
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val percent: Int,
    val speedBytesPerSec: Long,
    val speedText: String?,
    val etaText: String?
)

data class HttpDownloadMetadata(
    val fileName: String,
    val mimeType: String,
    val totalBytes: Long,
    val etag: String?,
    val lastModified: String?,
    val acceptsRanges: Boolean
)

sealed interface HttpDownloadOutcome {
    data class Completed(
        val file: File,
        val fileName: String,
        val mimeType: String,
        val totalBytes: Long,
        val actualSha256: String?
    ) : HttpDownloadOutcome

    data class Paused(
        val bytesDownloaded: Long,
        val totalBytes: Long,
        val percent: Int,
        val etag: String?,
        val lastModified: String?,
        val acceptsRanges: Boolean
    ) : HttpDownloadOutcome

    data object Cancelled : HttpDownloadOutcome

    data class Failed(
        val error: Throwable,
        val bytesDownloaded: Long,
        val totalBytes: Long
    ) : HttpDownloadOutcome
}

/**
 * Pure Kotlin + OkHttp HTTP downloader with Range + If-Range resume,
 * token-bucket speed capping, cooperative pause/cancel, throttled progress,
 * and streaming SHA-256 verification.
 */
class HttpRangeDownloader(private val httpClient: OkHttpClient) {

    private class ActiveControl {
        val paused = AtomicBoolean(false)
        val cancelled = AtomicBoolean(false)
        @Volatile
        var call: Call? = null
    }

    private val controls = ConcurrentHashMap<String, ActiveControl>()

    fun pause(taskId: String) {
        controls[taskId]?.let { ctrl ->
            ctrl.paused.set(true)
            ctrl.call?.cancel()
        }
    }

    fun cancel(taskId: String) {
        controls[taskId]?.let { ctrl ->
            ctrl.cancelled.set(true)
            ctrl.call?.cancel()
        }
    }

    suspend fun download(
        req: HttpDownloadRequest,
        onMetadata: suspend (HttpDownloadMetadata) -> Unit = {},
        onProgress: suspend (HttpDownloadProgress) -> Unit = {}
    ): HttpDownloadOutcome = withContext(Dispatchers.IO) {
        val control = ActiveControl()
        controls[req.taskId] = control

        val destFile = req.destinationFile
        destFile.parentFile?.let { if (!it.exists()) it.mkdirs() }

        val existingLength = if (destFile.exists()) destFile.length() else 0L
        var resumeFrom = if (req.bytesAlreadyDownloaded > 0L && existingLength >= req.bytesAlreadyDownloaded) {
            req.bytesAlreadyDownloaded
        } else {
            existingLength
        }

        // If local file grew past known pointer, trim safely to match existing file length.
        if (resumeFrom > existingLength) resumeFrom = existingLength

        var knownTotal = req.expectedTotalBytes
        var currentEtag = req.etag
        var currentLastModified = req.lastModified
        var acceptsRanges = false
        var bytesWritten = resumeFrom

        try {
            val requestBuilder = Request.Builder().url(req.url)
            var hasUserAgent = false
            req.headers.forEach { (key, value) ->
                if (key.isNotBlank() && value.isNotBlank()) {
                    if (key.equals("User-Agent", ignoreCase = true)) hasUserAgent = true
                    if (!key.equals("Range", ignoreCase = true) && !key.equals("If-Range", ignoreCase = true)) {
                        requestBuilder.header(key, value)
                    }
                }
            }
            if (!hasUserAgent) {
                requestBuilder.header("User-Agent", DEFAULT_USER_AGENT)
            }

            if (resumeFrom > 0L) {
                requestBuilder.header("Range", "bytes=$resumeFrom-")
                val validator = currentEtag?.takeIf { it.isNotBlank() }
                    ?: currentLastModified?.takeIf { it.isNotBlank() }
                if (!validator.isNullOrBlank()) {
                    requestBuilder.header("If-Range", validator)
                }
            }

            val call = httpClient.newCall(requestBuilder.build())
            control.call = call

            call.execute().use { response ->
                val code = response.code

                // Handle already-complete range response (416 Range Not Satisfiable).
                if (code == 416 && resumeFrom > 0L && destFile.exists()) {
                    val contentRangeTotal = response.header("Content-Range")
                        ?.substringAfter('/', "")
                        ?.trim()
                        ?.toLongOrNull()
                    if (contentRangeTotal != null && resumeFrom >= contentRangeTotal) {
                        val sha = if (!req.expectedSha256.isNullOrBlank()) computeSha256(destFile) else null
                        if (!req.expectedSha256.isNullOrBlank() &&
                            !sha.equals(req.expectedSha256.trim(), ignoreCase = true)
                        ) {
                            return@withContext HttpDownloadOutcome.Failed(
                                error = IOException("SHA-256 mismatch (expected ${req.expectedSha256.take(12)}…, got ${sha?.take(12)}…)"),
                                bytesDownloaded = resumeFrom,
                                totalBytes = contentRangeTotal
                            )
                        }
                        return@withContext HttpDownloadOutcome.Completed(
                            file = destFile,
                            fileName = destFile.name,
                            mimeType = UrlRouter.resolveMimeFromName(destFile.name),
                            totalBytes = contentRangeTotal,
                            actualSha256 = sha
                        )
                    }
                    // Otherwise server changed size — wipe and fail so retry restarts cleanly.
                    runCatching { destFile.delete() }
                    return@withContext HttpDownloadOutcome.Failed(
                        error = IOException("Server range changed (HTTP 416). Please retry."),
                        bytesDownloaded = 0L,
                        totalBytes = -1L
                    )
                }

                if (!response.isSuccessful && code != 206) {
                    throw IOException("HTTP $code ${response.message.ifBlank { "download error" }}")
                }

                val isPartial = code == 206
                val contentLength = response.body.contentLength()
                knownTotal = when {
                    isPartial -> parseTotalFromContentRange(response.header("Content-Range"))
                        .takeIf { it > 0L }
                        ?: if (contentLength > 0L) resumeFrom + contentLength else req.expectedTotalBytes
                    contentLength > 0L -> contentLength
                    else -> -1L
                }

                currentEtag = response.header("ETag")?.takeIf { it.isNotBlank() } ?: currentEtag
                currentLastModified = response.header("Last-Modified")?.takeIf { it.isNotBlank() } ?: currentLastModified
                acceptsRanges = isPartial || response.header("Accept-Ranges")?.equals("bytes", ignoreCase = true) == true

                val mimeType = response.header("Content-Type")
                    ?.substringBefore(';')
                    ?.trim()
                    ?.lowercase()
                    ?.ifBlank { UrlRouter.resolveMimeFromName(destFile.name) }
                    ?: UrlRouter.resolveMimeFromName(destFile.name)

                val resolvedName = UrlRouter.resolveFileName(
                    url = response.request.url.toString(),
                    contentDisposition = response.header("Content-Disposition"),
                    mimeType = mimeType
                )

                onMetadata(
                    HttpDownloadMetadata(
                        fileName = resolvedName,
                        mimeType = mimeType,
                        totalBytes = knownTotal,
                        etag = currentEtag,
                        lastModified = currentLastModified,
                        acceptsRanges = acceptsRanges
                    )
                )

                val shouldAppend = isPartial && resumeFrom > 0L
                val digest = if (!req.expectedSha256.isNullOrBlank()) MessageDigest.getInstance("SHA-256") else null

                if (shouldAppend) {
                    bytesWritten = resumeFrom
                    // Pre-feed existing bytes into SHA-256 digest when resuming verified files.
                    if (digest != null) {
                        feedFileIntoDigest(destFile, resumeFrom, digest)
                    }
                } else {
                    bytesWritten = 0L
                }

                val bodyStream = response.body.byteStream()
                val buffer = ByteArray(BUFFER_BYTES)
                val limiter = if (req.speedLimitKbps > 0) TokenBucketLimiter(req.speedLimitKbps * 1024L) else null

                var lastReportMs = 0L
                var windowStartMs = System.currentTimeMillis()
                var windowBytes = 0L
                var lastSpeedBps = 0L

                val outStream = if (shouldAppend) {
                    if (destFile.length() > resumeFrom) {
                        RandomAccessFile(destFile, "rw").use { it.setLength(resumeFrom) }
                    }
                    FileOutputStream(destFile, true)
                } else {
                    FileOutputStream(destFile, false)
                }

                outStream.use { out ->
                    while (true) {
                        if (control.cancelled.get()) {
                            return@withContext HttpDownloadOutcome.Cancelled
                        }
                        if (control.paused.get()) {
                            out.flush()
                            return@withContext HttpDownloadOutcome.Paused(
                                bytesDownloaded = bytesWritten,
                                totalBytes = knownTotal,
                                percent = computePercent(bytesWritten, knownTotal),
                                etag = currentEtag,
                                lastModified = currentLastModified,
                                acceptsRanges = acceptsRanges
                            )
                        }

                        val maxRead = limiter?.availableAllowance(BUFFER_BYTES) ?: BUFFER_BYTES
                        val read = bodyStream.read(buffer, 0, maxRead)
                        if (read == -1) break
                        if (read == 0) continue

                        out.write(buffer, 0, read)
                        digest?.update(buffer, 0, read)
                        bytesWritten += read
                        windowBytes += read

                        limiter?.consume(read)

                        val now = System.currentTimeMillis()
                        if (now - lastReportMs >= PROGRESS_INTERVAL_MS || (knownTotal > 0L && bytesWritten >= knownTotal)) {
                            val elapsedMs = (now - windowStartMs).coerceAtLeast(1L)
                            if (elapsedMs >= 500L) {
                                lastSpeedBps = (windowBytes * 1000L) / elapsedMs
                                windowStartMs = now
                                windowBytes = 0L
                            } else if (lastSpeedBps == 0L) {
                                lastSpeedBps = (windowBytes * 1000L) / elapsedMs
                            }
                            lastReportMs = now
                            val percent = computePercent(bytesWritten, knownTotal)
                            val etaText = if (knownTotal > bytesWritten && lastSpeedBps > 0L) {
                                formatEta((knownTotal - bytesWritten) / lastSpeedBps)
                            } else {
                                null
                            }
                            onProgress(
                                HttpDownloadProgress(
                                    bytesDownloaded = bytesWritten,
                                    totalBytes = knownTotal,
                                    percent = percent,
                                    speedBytesPerSec = lastSpeedBps,
                                    speedText = if (lastSpeedBps > 0L) formatSpeed(lastSpeedBps) else null,
                                    etaText = etaText
                                )
                            )
                        }
                    }
                    out.flush()
                }

                if (control.cancelled.get()) return@withContext HttpDownloadOutcome.Cancelled
                if (control.paused.get()) {
                    return@withContext HttpDownloadOutcome.Paused(
                        bytesDownloaded = bytesWritten,
                        totalBytes = knownTotal,
                        percent = computePercent(bytesWritten, knownTotal),
                        etag = currentEtag,
                        lastModified = currentLastModified,
                        acceptsRanges = acceptsRanges
                    )
                }

                val actualSha = digest?.digest()?.toHexString()
                if (!req.expectedSha256.isNullOrBlank() &&
                    !actualSha.equals(req.expectedSha256.trim(), ignoreCase = true)
                ) {
                    return@withContext HttpDownloadOutcome.Failed(
                        error = IOException(
                            "SHA-256 verification failed (expected ${req.expectedSha256.trim().take(12)}…, got ${actualSha?.take(12)}…)"
                        ),
                        bytesDownloaded = bytesWritten,
                        totalBytes = if (knownTotal > 0L) knownTotal else bytesWritten
                    )
                }

                HttpDownloadOutcome.Completed(
                    file = destFile,
                    fileName = resolvedName,
                    mimeType = mimeType,
                    totalBytes = if (knownTotal > 0L) knownTotal else bytesWritten,
                    actualSha256 = actualSha
                )
            }
        } catch (t: Throwable) {
            when {
                control.cancelled.get() -> HttpDownloadOutcome.Cancelled
                control.paused.get() -> HttpDownloadOutcome.Paused(
                    bytesDownloaded = destFile.takeIf { it.exists() }?.length() ?: bytesWritten,
                    totalBytes = knownTotal,
                    percent = computePercent(
                        destFile.takeIf { it.exists() }?.length() ?: bytesWritten,
                        knownTotal
                    ),
                    etag = currentEtag,
                    lastModified = currentLastModified,
                    acceptsRanges = acceptsRanges
                )
                else -> HttpDownloadOutcome.Failed(
                    error = t,
                    bytesDownloaded = destFile.takeIf { it.exists() }?.length() ?: bytesWritten,
                    totalBytes = knownTotal
                )
            }
        } finally {
            controls.remove(req.taskId)
        }
    }

    private class TokenBucketLimiter(private val bytesPerSecond: Long) {
        private val minChunk = (bytesPerSecond / 20L).coerceIn(1024L, BUFFER_BYTES.toLong()).toInt()
        private var tokens: Double = bytesPerSecond.toDouble()
        private var lastRefillMs: Long = System.currentTimeMillis()

        fun availableAllowance(maxBuffer: Int): Int {
            return minChunk.coerceAtMost(maxBuffer)
        }

        suspend fun consume(bytes: Int) {
            val now = System.currentTimeMillis()
            val elapsedSec = ((now - lastRefillMs).coerceAtLeast(0L)) / 1000.0
            lastRefillMs = now
            tokens = (tokens + elapsedSec * bytesPerSecond).coerceAtMost(bytesPerSecond.toDouble())
            tokens -= bytes
            if (tokens < 0.0) {
                val waitMs = ((-tokens / bytesPerSecond) * 1000.0).toLong().coerceIn(1L, 1_000L)
                delay(waitMs)
                val after = System.currentTimeMillis()
                val refilled = ((after - lastRefillMs).coerceAtLeast(0L)) / 1000.0 * bytesPerSecond
                lastRefillMs = after
                tokens = (tokens + refilled).coerceAtMost(bytesPerSecond.toDouble())
            }
        }
    }

    private fun feedFileIntoDigest(file: File, limitBytes: Long, digest: MessageDigest) {
        val buf = ByteArray(BUFFER_BYTES)
        var remaining = limitBytes
        file.inputStream().use { input ->
            while (remaining > 0L) {
                val toRead = remaining.coerceAtMost(buf.size.toLong()).toInt()
                val read = input.read(buf, 0, toRead)
                if (read <= 0) break
                digest.update(buf, 0, read)
                remaining -= read
            }
        }
    }

    private fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(BUFFER_BYTES)
        file.inputStream().use { input ->
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().toHexString()
    }

    private fun ByteArray.toHexString(): String {
        val sb = StringBuilder(size * 2)
        for (b in this) {
            sb.append(String.format(Locale.US, "%02x", b))
        }
        return sb.toString()
    }

    private fun parseTotalFromContentRange(header: String?): Long {
        if (header.isNullOrBlank()) return -1L
        return header.substringAfter('/', "").trim().toLongOrNull() ?: -1L
    }

    private fun computePercent(downloaded: Long, total: Long): Int {
        if (total <= 0L) return -1
        return ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
    }

    companion object {
        private const val BUFFER_BYTES = 32 * 1024
        private const val PROGRESS_INTERVAL_MS = 300L
        private const val DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

        fun serializeHeaders(headers: Map<String, String>): String? {
            if (headers.isEmpty()) return null
            val obj = JSONObject()
            headers.forEach { (k, v) ->
                if (k.isNotBlank() && v.isNotBlank()) obj.put(k, v)
            }
            return if (obj.length() > 0) obj.toString() else null
        }

        fun deserializeHeaders(json: String?): Map<String, String> {
            if (json.isNullOrBlank()) return emptyMap()
            return runCatching {
                val obj = JSONObject(json)
                val out = mutableMapOf<String, String>()
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val value = obj.optString(key, "")
                    if (key.isNotBlank() && value.isNotBlank()) {
                        out[key] = value
                    }
                }
                out
            }.getOrDefault(emptyMap())
        }

        fun formatSpeed(bytesPerSec: Long): String {
            return when {
                bytesPerSec >= 1_024L * 1_024L ->
                    String.format(Locale.US, "%.1f MB/s", bytesPerSec / (1_024.0 * 1_024.0))
                bytesPerSec >= 1_024L ->
                    String.format(Locale.US, "%.0f KB/s", bytesPerSec / 1_024.0)
                else -> "$bytesPerSec B/s"
            }
        }

        fun formatBytes(bytes: Long): String {
            if (bytes < 0L) return "Unknown size"
            return when {
                bytes >= 1_024L * 1_024L * 1_024L ->
                    String.format(Locale.US, "%.2f GB", bytes / (1_024.0 * 1_024.0 * 1_024.0))
                bytes >= 1_024L * 1_024L ->
                    String.format(Locale.US, "%.1f MB", bytes / (1_024.0 * 1_024.0))
                bytes >= 1_024L ->
                    String.format(Locale.US, "%.0f KB", bytes / 1_024.0)
                else -> "$bytes B"
            }
        }

        fun formatEta(seconds: Long): String {
            val s = seconds.coerceAtLeast(0L)
            val h = s / 3600L
            val m = (s % 3600L) / 60L
            val rem = s % 60L
            return when {
                h > 0L -> String.format(Locale.US, "%dh %dm", h, m)
                m > 0L -> String.format(Locale.US, "%dm %02ds", m, rem)
                else -> "${rem}s"
            }
        }
    }
}
