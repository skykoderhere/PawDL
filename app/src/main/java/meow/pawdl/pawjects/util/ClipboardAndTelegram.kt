package meow.pawdl.pawjects.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import meow.pawdl.pawjects.R

sealed interface BotHandoffResult {
    data object OpenedWithoutLink : BotHandoffResult
    data object CopiedAndOpened : BotHandoffResult
    data object UnsupportedPlatform : BotHandoffResult
}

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
     * Open @PawDownloaderRobot directly without reading or overwriting the clipboard.
     */
    fun openBot(context: Context) {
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
     * Safe @PawDownloaderRobot handoff (Instagram & PawGram only).
     * Never falls back to reading the device clipboard and never copies schema or non-IG URLs.
     */
    fun sendToBot(context: Context, rawUrl: String?, showToast: Boolean = true): BotHandoffResult {
        val trimmed = rawUrl?.trim().orEmpty()
        if (trimmed.isEmpty()) {
            openBot(context)
            return BotHandoffResult.OpenedWithoutLink
        }

        val validUrl = UrlUtils.extractFirstUrl(trimmed)
        if (validUrl == null) {
            openBot(context)
            return BotHandoffResult.OpenedWithoutLink
        }

        if (!UrlUtils.isInstagramOrPawGramUrl(validUrl)) {
            return BotHandoffResult.UnsupportedPlatform
        }

        ClipboardHelper.copyText(context, "PawDL URL", validUrl)
        if (showToast) {
            Toast.makeText(
                context,
                context.getString(R.string.toast_bot_link_copied),
                Toast.LENGTH_SHORT
            ).show()
        }
        openBot(context)
        return BotHandoffResult.CopiedAndOpened
    }

    /**
     * Secondary option using ACTION_SEND so users can forward a validated URL into a Telegram chat.
     */
    fun shareToTelegram(context: Context, url: String) {
        val validUrl = UrlUtils.extractFirstUrl(url) ?: return
        val installedPkg = findInstalledTelegramPackage(context)
        val baseIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, validUrl)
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
                    putExtra(Intent.EXTRA_TEXT, validUrl)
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
