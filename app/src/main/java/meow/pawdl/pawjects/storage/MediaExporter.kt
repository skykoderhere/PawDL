package meow.pawdl.pawjects.storage

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import meow.pawdl.pawjects.data.local.FileCategory
import java.io.File
import java.io.IOException

data class ExportedMedia(
    val uri: Uri,
    val displayName: String,
    val mimeType: String
)

/**
 * Handles strict Scoped Storage staging and export for yt-dlp / ffmpeg outputs
 * and direct HTTP downloads.
 *
 * Staging always happens inside app-owned [getTaskTempDir].
 * Completed exports route to:
 * - IMAGE -> Pictures/PawDL (MediaStore.Images on API 29+)
 * - VIDEO / AUDIO / APK / FILE -> Downloads/PawDL/{Videos,Audio,APKs,Files}
 *   (or flat Downloads/PawDL when subfolder sorting is off)
 * API 24-28 writes to matching public directories and triggers MediaScannerConnection.
 */
class MediaExporter(private val context: Context) {

    fun getTaskTempDir(taskId: String): File {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        val dir = File(base, "$STAGING_ROOT/$taskId")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun getDirectFileStagingFile(taskId: String, desiredName: String): File {
        return File(getTaskTempDir(taskId), sanitizeFileName(desiredName))
    }

    fun cleanupTaskTempDir(taskId: String) {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        val dir = File(base, "$STAGING_ROOT/$taskId")
        if (dir.exists()) {
            runCatching { dir.deleteRecursively() }
        }
    }

    fun findPrimaryOutputFile(taskDir: File): File? {
        if (!taskDir.exists()) return null
        return taskDir.walkTopDown()
            .filter { file ->
                file.isFile &&
                    !file.name.endsWith(".part") &&
                    !file.name.endsWith(".ytdl") &&
                    !file.name.endsWith(".temp") &&
                    !file.name.endsWith(".aria2")
            }
            .maxByOrNull { it.length() }
    }

    suspend fun exportToDownloads(
        sourceFile: File,
        isAudio: Boolean = false,
        splitSubfolders: Boolean = false
    ): ExportedMedia {
        val resolvedMime = resolveMimeType(sourceFile.name)
        val category = when {
            isAudio || resolvedMime.startsWith("audio/") -> FileCategory.AUDIO
            resolvedMime.startsWith("image/") -> FileCategory.IMAGE
            else -> FileCategory.VIDEO
        }
        return exportCategorized(
            sourceFile = sourceFile,
            category = category,
            mimeTypeOverride = resolvedMime,
            sortSubfolders = splitSubfolders
        )
    }

    suspend fun exportCategorized(
        sourceFile: File,
        category: FileCategory,
        displayNameOverride: String? = null,
        mimeTypeOverride: String? = null,
        sortSubfolders: Boolean = true
    ): ExportedMedia = withContext(Dispatchers.IO) {
        if (!sourceFile.exists() || sourceFile.length() == 0L) {
            throw IOException("Output file missing or empty: ${sourceFile.name}")
        }
        val cleanName = sanitizeFileName(displayNameOverride?.takeIf { it.isNotBlank() } ?: sourceFile.name)
        val mimeType = mimeTypeOverride?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
            ?: resolveMimeType(cleanName)

        if (category == FileCategory.IMAGE) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                exportImageViaMediaStore(sourceFile, cleanName, mimeType)
            } else {
                exportViaLegacyDirectory(
                    sourceFile = sourceFile,
                    displayName = cleanName,
                    mimeType = mimeType,
                    baseDirType = Environment.DIRECTORY_PICTURES,
                    subfolder = PUBLIC_SUBFOLDER
                )
            }
        } else {
            val subfolder = if (sortSubfolders) {
                "$PUBLIC_SUBFOLDER/${category.subfolder}"
            } else {
                PUBLIC_SUBFOLDER
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                exportDownloadViaMediaStore(sourceFile, cleanName, mimeType, subfolder)
            } else {
                exportViaLegacyDirectory(
                    sourceFile = sourceFile,
                    displayName = cleanName,
                    mimeType = mimeType,
                    baseDirType = Environment.DIRECTORY_DOWNLOADS,
                    subfolder = subfolder
                )
            }
        }
    }

    private fun exportImageViaMediaStore(
        sourceFile: File,
        displayName: String,
        mimeType: String
    ): ExportedMedia {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, mimeType)
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$PUBLIC_SUBFOLDER")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val itemUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("MediaStore failed to allocate image entry for $displayName")

        try {
            resolver.openOutputStream(itemUri)?.use { out ->
                sourceFile.inputStream().use { input ->
                    input.copyTo(out, bufferSize = COPY_BUFFER_BYTES)
                }
            } ?: throw IOException("Unable to open MediaStore image output stream")

            val publishValues = ContentValues().apply {
                put(MediaStore.Images.Media.IS_PENDING, 0)
            }
            resolver.update(itemUri, publishValues, null, null)
            return ExportedMedia(uri = itemUri, displayName = displayName, mimeType = mimeType)
        } catch (t: Throwable) {
            runCatching { resolver.delete(itemUri, null, null) }
            throw t
        }
    }

    private fun exportDownloadViaMediaStore(
        sourceFile: File,
        displayName: String,
        mimeType: String,
        subfolder: String
    ): ExportedMedia {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, displayName)
            put(MediaStore.Downloads.MIME_TYPE, mimeType)
            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$subfolder")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }

        val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("MediaStore failed to allocate entry for $displayName")

        try {
            resolver.openOutputStream(itemUri)?.use { out ->
                sourceFile.inputStream().use { input ->
                    input.copyTo(out, bufferSize = COPY_BUFFER_BYTES)
                }
            } ?: throw IOException("Unable to open MediaStore output stream")

            val publishValues = ContentValues().apply {
                put(MediaStore.Downloads.IS_PENDING, 0)
            }
            resolver.update(itemUri, publishValues, null, null)
            return ExportedMedia(uri = itemUri, displayName = displayName, mimeType = mimeType)
        } catch (t: Throwable) {
            runCatching { resolver.delete(itemUri, null, null) }
            throw t
        }
    }

    @Suppress("DEPRECATION")
    private fun exportViaLegacyDirectory(
        sourceFile: File,
        displayName: String,
        mimeType: String,
        baseDirType: String,
        subfolder: String
    ): ExportedMedia {
        val baseDir = Environment.getExternalStoragePublicDirectory(baseDirType)
        val targetDir = File(baseDir, subfolder)
        if (!targetDir.exists() && !targetDir.mkdirs()) {
            throw IOException("Cannot create $baseDirType/$subfolder directory")
        }

        val destFile = resolveUniqueFile(targetDir, displayName)
        sourceFile.inputStream().use { input ->
            destFile.outputStream().use { out ->
                input.copyTo(out, bufferSize = COPY_BUFFER_BYTES)
            }
        }

        MediaScannerConnection.scanFile(
            context,
            arrayOf(destFile.absolutePath),
            arrayOf(mimeType),
            null
        )

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            destFile
        )
        return ExportedMedia(uri = uri, displayName = destFile.name, mimeType = mimeType)
    }

    suspend fun deleteExportedUri(uriString: String?): Boolean = withContext(Dispatchers.IO) {
        if (uriString.isNullOrBlank()) return@withContext false
        runCatching {
            val uri = Uri.parse(uriString)
            context.contentResolver.delete(uri, null, null) > 0
        }.getOrDefault(false)
    }

    private fun resolveUniqueFile(dir: File, desiredName: String): File {
        val candidate = File(dir, desiredName)
        if (!candidate.exists()) return candidate
        val dot = desiredName.lastIndexOf('.')
        val stem = if (dot > 0) desiredName.substring(0, dot) else desiredName
        val ext = if (dot > 0) desiredName.substring(dot) else ""
        var index = 1
        while (true) {
            val next = File(dir, "$stem ($index)$ext")
            if (!next.exists()) return next
            index++
        }
    }

    private fun sanitizeFileName(raw: String): String {
        val cleaned = raw.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trim()
        return cleaned.ifBlank { "pawdl_${System.currentTimeMillis()}.bin" }
    }

    private fun resolveMimeType(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: when (ext) {
                "apk" -> "application/vnd.android.package-archive"
                "mkv" -> "video/x-matroska"
                "webm" -> "video/webm"
                "mp4" -> "video/mp4"
                "m4a" -> "audio/mp4"
                "mp3" -> "audio/mpeg"
                "opus" -> "audio/ogg"
                "webp" -> "image/webp"
                "avif" -> "image/avif"
                else -> "application/octet-stream"
            }
    }

    companion object {
        const val STAGING_ROOT = "pawdl_tmp"
        const val PUBLIC_SUBFOLDER = "PawDL"
        private const val COPY_BUFFER_BYTES = 64 * 1024
    }
}
