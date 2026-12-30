package meow.pawdl.pawjects.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import meow.pawdl.pawjects.R

object ClipboardHelper {
    fun copyText(context: Context, label: String, text: String) {
        val cm = context.getSystemService(ClipboardManager::class.java) ?: return
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    fun readFirstUrl(context: Context, stripTracking: Boolean): String? {
        val cm = context.getSystemService(ClipboardManager::class.java) ?: return null
        val clip = cm.primaryClip ?: return null
        if (clip.itemCount == 0) return null
        val text = clip.getItemAt(0).coerceToText(context)?.toString() ?: return null
        return UrlUtils.prepareUrl(text, stripTracking = stripTracking)
    }
}

object TelegramHandoff {
    const val BOT_USERNAME = "PawDownloaderRobot"
    const val BOT_URL = "https://t.me/$BOT_USERNAME"

    private val TELEGRAM_PACKAGES = listOf(
        "org.telegram.messenger",
        "org.telegram.messenger.web",
        "org.thunderdog.challegram",
        "tw.nekomimi.nekogram"
    )

    /**
     * Safe @PawDownloaderRobot handoff:
     * Telegram's ?start= parameter only accepts 1-64 chars of [A-Za-z0-9_-], so raw URLs break it.
     * Instead, copy the URL to clipboard, show a brief confirmation message, and open the bot chat
     * preferring an installed Telegram client before falling back to the browser/chooser.
     */
    fun sendToBot(context: Context, url: String, showToast: Boolean = true) {
        ClipboardHelper.copyText(context, "PawDL URL", url)
        if (showToast) {
            Toast.makeText(
                context,
                context.getString(R.string.toast_bot_link_copied),
                Toast.LENGTH_SHORT
            ).show()
        }

        val botUri = Uri.parse(BOT_URL)
        val installedPkg = findInstalledTelegramPackage(context)
        val intent = Intent(Intent.ACTION_VIEW, botUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (installedPkg != null) {
                setPackage(installedPkg)
            }
        }

        runCatching {
            context.startActivity(intent)
        }.onFailure {
            val fallback = Intent.createChooser(
                Intent(Intent.ACTION_VIEW, botUri),
                "@$BOT_USERNAME"
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(fallback) }
        }
    }

    /**
     * Secondary option using ACTION_SEND so users can forward the URL directly into a Telegram chat.
     */
    fun shareToTelegram(context: Context, url: String) {
        val installedPkg = findInstalledTelegramPackage(context)
        val baseIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, url)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (installedPkg != null) {
                setPackage(installedPkg)
            }
        }

        runCatching {
            if (installedPkg != null) {
                context.startActivity(baseIntent)
            } else {
                val chooser = Intent.createChooser(baseIntent, context.getString(R.string.action_share_telegram))
                    .apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                context.startActivity(chooser)
            }
        }.onFailure {
            val chooser = Intent.createChooser(
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, url)
                },
                context.getString(R.string.action_share_telegram)
            ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            runCatching { context.startActivity(chooser) }
        }
    }

    fun openExternalUrl(context: Context, url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    private fun findInstalledTelegramPackage(context: Context): String? {
        val pm = context.packageManager
        return TELEGRAM_PACKAGES.firstOrNull { pkg ->
            runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess
        }
    }
}
