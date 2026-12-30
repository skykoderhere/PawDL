package meow.pawdl.pawjects.util

import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import meow.pawdl.pawjects.BuildConfig
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

data class AppReleaseInfo(
    val tagName: String,
    val name: String,
    val htmlUrl: String,
    val preferredApkUrl: String?,
    val isPrerelease: Boolean,
    val notesPreview: String
)

sealed interface AppUpdateResult {
    data class UpdateAvailable(val release: AppReleaseInfo) : AppUpdateResult
    data class UpToDate(val currentVersion: String) : AppUpdateResult
    data class Failed(val message: String) : AppUpdateResult
}

/**
 * Checks Pawjects' GitHub Releases endpoint for newer PawDL APKs (zero extra deps).
 */
object AppUpdateChecker {
    private const val RELEASES_API_URL = "https://api.github.com/repos/pawjects/pawdl/releases?per_page=5"

    suspend fun checkForUpdate(): AppUpdateResult = withContext(Dispatchers.IO) {
        val connection = runCatching {
            (URL(RELEASES_API_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 8_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "PawDL/${BuildConfig.VERSION_NAME}")
            }
        }.getOrElse {
            return@withContext AppUpdateResult.Failed(it.message ?: "Unable to reach GitHub")
        }

        try {
            val code = connection.responseCode
            if (code !in 200..299) {
                return@withContext AppUpdateResult.Failed("GitHub returned HTTP $code")
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val array = JSONArray(body)
            if (array.length() == 0) {
                return@withContext AppUpdateResult.UpToDate(BuildConfig.VERSION_NAME)
            }

            val latest = array.getJSONObject(0)
            val tagName = latest.optString("tag_name").trim()
            val htmlUrl = latest.optString("html_url").trim()
            val name = latest.optString("name", tagName).trim()
            val isPrerelease = latest.optBoolean("prerelease", false)
            val rawNotes = latest.optString("body").trim()
            val notesPreview = rawNotes.lineSequence().take(4).joinToString("\n")

            val preferredAbi = if (Build.SUPPORTED_ABIS.any { it.contains("arm64") }) {
                "arm64-v8a"
            } else {
                "armeabi-v7a"
            }
            var preferredApkUrl: String? = null
            val assets = latest.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    val assetName = asset.optString("name")
                    val downloadUrl = asset.optString("browser_download_url")
                    if (assetName.endsWith(".apk") && assetName.contains(preferredAbi)) {
                        preferredApkUrl = downloadUrl
                        break
                    }
                }
            }

            if (isNewerVersion(tagName, BuildConfig.VERSION_NAME)) {
                AppUpdateResult.UpdateAvailable(
                    AppReleaseInfo(
                        tagName = tagName,
                        name = name,
                        htmlUrl = htmlUrl,
                        preferredApkUrl = preferredApkUrl,
                        isPrerelease = isPrerelease,
                        notesPreview = notesPreview
                    )
                )
            } else {
                AppUpdateResult.UpToDate(BuildConfig.VERSION_NAME)
            }
        } catch (t: Throwable) {
            AppUpdateResult.Failed(t.message?.takeIf { it.isNotBlank() } ?: "Update check failed")
        } finally {
            connection.disconnect()
        }
    }

    private fun isNewerVersion(remoteTag: String, localVersion: String): Boolean {
        val remoteClean = remoteTag.removePrefix("v").substringBefore('-')
        val localClean = localVersion.removePrefix("v").substringBefore('-')
        val remoteParts = remoteClean.split('.').map { it.toIntOrNull() ?: 0 }
        val localParts = localClean.split('.').map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(remoteParts.size, localParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val l = localParts.getOrElse(i) { 0 }
            if (r != l) return r > l
        }
        return remoteTag.removePrefix("v") != localVersion.removePrefix("v") &&
            remoteTag.contains("-pre.") && !localVersion.contains("-pre.")
    }
}
