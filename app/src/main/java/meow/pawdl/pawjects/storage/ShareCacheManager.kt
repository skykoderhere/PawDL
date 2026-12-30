package meow.pawdl.pawjects.storage

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Private cache pipeline for sharing video/audio files without saving to the gallery.
 *
 * All outputs stay strictly inside `context.cacheDir/pawdl_share/<taskId>/` with a
 * `.nomedia` marker. Never touches MediaStore, Downloads/PawDL, or MediaScannerConnection.
 */
class ShareCacheManager(private val context: Context) {

    private val rootDir: File
        get() = File(context.cacheDir, SHARE_CACHE_DIR).apply {
            if (!exists()) mkdirs()
            val noMedia = File(this, ".nomedia")
            if (!noMedia.exists()) {
                runCatching { noMedia.createNewFile() }
            }
        }

    fun getTaskCacheDir(taskId: String): File {
        return File(rootDir, taskId).apply {
            if (!exists()) mkdirs()
        }
    }

    fun cleanupTaskDir(taskId: String) {
        val dir = File(rootDir, taskId)
        if (dir.exists()) {
            runCatching { dir.deleteRecursively() }
        }
    }

    fun findPrimaryOutputFile(taskDir: File): File? {
        if (!taskDir.exists()) return null
        return taskDir.walkTopDown()
            .filter { file ->
                file.isFile &&
                    file.name != ".nomedia" &&
                    !file.name.endsWith(".part") &&
                    !file.name.endsWith(".ytdl") &&
                    !file.name.endsWith(".temp") &&
                    !file.name.endsWith(".aria2")
            }
            .maxByOrNull { it.length() }
    }

    /**
     * Deletes share cache entries older than [maxAgeMillis] (default 24 hours).
     * Never deletes freshly created files so receiving apps (WhatsApp, Telegram)
     * can finish reading them from the FileProvider URI.
     */
    suspend fun cleanupStaleFiles(maxAgeMillis: Long = DEFAULT_MAX_AGE_MILLIS) =
        withContext(Dispatchers.IO) {
            val cutoff = System.currentTimeMillis() - maxAgeMillis
            val dir = rootDir
            dir.listFiles()?.forEach { entry ->
                if (entry.name == ".nomedia") return@forEach
                val newestMillis = if (entry.isDirectory) {
                    entry.walkTopDown()
                        .filter { it.isFile }
                        .maxOfOrNull { it.lastModified() }
                        ?: entry.lastModified()
                } else {
                    entry.lastModified()
                }
                if (newestMillis < cutoff) {
                    runCatching { entry.deleteRecursively() }
                }
            }

            // Cap excessive stale cache growth while always keeping the newest item
            val remaining = dir.listFiles()
                ?.filter { it.name != ".nomedia" }
                ?.sortedBy { it.lastModified() }
                ?: return@withContext
            var total = remaining.sumOf { directorySize(it) }
            val candidatesToTrim = remaining.dropLast(1)
            for (old in candidatesToTrim) {
                if (total <= MAX_CACHE_BYTES) break
                val size = directorySize(old)
                if (runCatching { old.deleteRecursively() }.getOrDefault(false)) {
                    total -= size
                }
            }
        }

    suspend fun getCacheSizeBytes(): Long = withContext(Dispatchers.IO) {
        directorySize(rootDir)
    }

    suspend fun clearAll(): Long = withContext(Dispatchers.IO) {
        val dir = rootDir
        val before = directorySize(dir)
        dir.listFiles()?.forEach { entry ->
            if (entry.name != ".nomedia") {
                runCatching { entry.deleteRecursively() }
            }
        }
        before
    }

    fun buildShareIntent(outputFile: File): Intent {
        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outputFile
        )
        val mimeType = resolveMimeType(outputFile.name)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, contentUri)
            clipData = ClipData.newRawUri(outputFile.name, contentUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(shareIntent, "Share media").apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun directorySize(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return if (file.name == ".nomedia") 0L else file.length()
        return file.walkTopDown()
            .filter { it.isFile && it.name != ".nomedia" }
            .sumOf { it.length() }
    }

    private fun resolveMimeType(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: when (ext) {
                "mkv" -> "video/x-matroska"
                "webm" -> "video/webm"
                "mp4" -> "video/mp4"
                "m4a" -> "audio/mp4"
                "mp3" -> "audio/mpeg"
                "opus" -> "audio/ogg"
                else -> "*/*"
            }
    }

    companion object {
        const val SHARE_CACHE_DIR = "pawdl_share"
        const val DEFAULT_MAX_AGE_MILLIS = 24L * 60L * 60L * 1000L
        private const val MAX_CACHE_BYTES = 512L * 1024L * 1024L
    }
}
