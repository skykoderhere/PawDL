package meow.pawdl.pawjects.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import meow.pawdl.pawjects.BuildConfig
import meow.pawdl.pawjects.EngineInitState
import meow.pawdl.pawjects.data.preferences.BrowserSearchEngine
import meow.pawdl.pawjects.data.preferences.CookieDomain
import meow.pawdl.pawjects.data.preferences.EngineUpdateChannel
import meow.pawdl.pawjects.data.preferences.JsRuntimeType
import meow.pawdl.pawjects.data.preferences.PawDLSettings
import meow.pawdl.pawjects.data.preferences.ThemeMode
import meow.pawdl.pawjects.engine.CookieFileStatus
import meow.pawdl.pawjects.engine.FormatPreset
import meow.pawdl.pawjects.engine.YoutubeDlEngine
import meow.pawdl.pawjects.ui.AppReleaseCheckUiState
import meow.pawdl.pawjects.ui.BlocklistUpdateUiState
import meow.pawdl.pawjects.ui.EngineUpdateUiState
import meow.pawdl.pawjects.ui.theme.PawDLIcons
import meow.pawdl.pawjects.ui.theme.PawDLMotion

enum class SettingsPage(val title: String) {
    HUB("Settings"),
    GENERAL("General"),
    DIRECTORY("Download directory"),
    FORMAT("Format"),
    NETWORK("Network"),
    BROWSER("Browser & ad block"),
    CUSTOM_COMMAND("Custom command"),
    APPEARANCE("Look & feel"),
    INTERFACE("Interface & interaction"),
    ABOUT("About")
}

@Composable
fun SettingsScreen(
    settings: PawDLSettings,
    engineInitState: EngineInitState,
    updateState: EngineUpdateUiState,
    appReleaseState: AppReleaseCheckUiState,
    cookieStatuses: Map<CookieDomain, CookieFileStatus>,
    shareCacheSizeBytes: Long,
    adBlockRuleCount: Int,
    blocklistUpdateState: BlocklistUpdateUiState,
    onExpertModeChange: (Boolean) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onAmoledChange: (Boolean) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onUpdateChannelChange: (EngineUpdateChannel) -> Unit,
    onUpdateEngine: () -> Unit,
    onCheckAppUpdate: () -> Unit,
    onRetryEngineInit: () -> Unit,
    onCopyEngineLog: (summary: String, stackTrace: String, abiList: String) -> Unit,
    onAria2cChange: (Boolean) -> Unit,
    onWifiOnlyDownloadsChange: (Boolean) -> Unit,
    onMaxParallelDownloadsChange: (Int) -> Unit,
    onSpeedLimitKbpsChange: (Int) -> Unit,
    onAutoRetryChange: (Boolean) -> Unit,
    onFilenameTemplateChange: (String) -> Unit,
    onSplitSubfoldersChange: (Boolean) -> Unit,
    onSortFilesIntoSubfoldersChange: (Boolean) -> Unit,
    onClearShareCache: () -> Unit,
    onDefaultPresetChange: (FormatPreset) -> Unit,
    onEmbedMetadataChange: (Boolean) -> Unit,
    onSubtitlesEnabledChange: (Boolean) -> Unit,
    onSubtitleLanguageChange: (String) -> Unit,
    onAdBlockEnabledChange: (Boolean) -> Unit,
    onMediaDetectorEnabledChange: (Boolean) -> Unit,
    onBlockPopupsChange: (Boolean) -> Unit,
    onBrowserSearchEngineChange: (BrowserSearchEngine) -> Unit,
    onRemoveAllowlistedHost: (String) -> Unit,
    onClearAllowlist: () -> Unit,
    onDesktopSiteDefaultChange: (Boolean) -> Unit,
    onCustomBlocklistUrlChange: (String) -> Unit,
    onUpdateCustomBlocklist: (String) -> Unit,
    onClearCustomBlocklist: () -> Unit,
    onClipboardAutoDetectChange: (Boolean) -> Unit,
    onAutoFetchOnPasteChange: (Boolean) -> Unit,
    onAutoPlayPastedLinksChange: (Boolean) -> Unit,
    onStartPreviewMutedChange: (Boolean) -> Unit,
    onCustomCommandFlagsChange: (String) -> Unit,
    onJsRuntimeEnabledChange: (Boolean) -> Unit,
    onJsRuntimeTypeChange: (JsRuntimeType) -> Unit,
    onJsRuntimePathChange: (String) -> Unit,
    onStripTrackingChange: (Boolean) -> Unit,
    onDefaultBotFallbackChange: (Boolean) -> Unit,
    onCookiesEnabledChange: (Boolean) -> Unit,
    onCookieDomainToggle: (CookieDomain, Boolean) -> Unit,
    onImportCookieFile: (CookieDomain, Uri) -> Unit,
    onClearCookieFile: (CookieDomain) -> Unit,
    onOpenLink: (String) -> Unit,
    onSubPageChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = LocalHapticFeedback.current

    var currentPage by rememberSaveable { mutableStateOf(SettingsPage.HUB) }
    var isIgnoringBatteryOpt by remember {
        mutableStateOf(checkIgnoringBatteryOptimizations(context))
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isIgnoringBatteryOpt = checkIgnoringBatteryOptimizations(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(currentPage) {
        onSubPageChanged(currentPage != SettingsPage.HUB)
    }

    LaunchedEffect(settings.expertMode) {
        if (!settings.expertMode && currentPage == SettingsPage.CUSTOM_COMMAND) {
            currentPage = SettingsPage.HUB
        }
    }

    BackHandler(enabled = currentPage != SettingsPage.HUB) {
        currentPage = SettingsPage.HUB
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        AnimatedContent(
            targetState = currentPage,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp),
            transitionSpec = {
                val forward = targetState != SettingsPage.HUB
                val dir = if (forward) 1 else -1
                (fadeIn(PawDLMotion.effectsDefault()) +
                    slideInHorizontally(PawDLMotion.spatialDefault()) { width ->
                        dir * (width / 10)
                    }) togetherWith
                    (fadeOut(PawDLMotion.effectsFast()) +
                        slideOutHorizontally(PawDLMotion.spatialDefault()) { width ->
                            -dir * (width / 10)
                        })
            },
            label = "settings_page_transition"
        ) { page ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
            ) {
                if (page == SettingsPage.HUB) {
                    SettingsHubContent(
                        settings = settings,
                        showBatteryBanner = !isIgnoringBatteryOpt,
                        onBatteryBannerClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            openBatteryOptimizationSettings(context)
                        },
                        onSelectPage = { target ->
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            currentPage = target
                        }
                    )
                } else {
                    SettingsSubPageHeader(
                        title = page.title,
                        onBack = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            currentPage = SettingsPage.HUB
                        }
                    )
                    Spacer(Modifier.height(4.dp))
                    when (page) {
                        SettingsPage.GENERAL -> GeneralSettingsPage(
                            settings = settings,
                            engineInitState = engineInitState,
                            updateState = updateState,
                            onExpertModeChange = onExpertModeChange,
                            onUpdateChannelChange = onUpdateChannelChange,
                            onUpdateEngine = onUpdateEngine,
                            onRetryEngineInit = onRetryEngineInit,
                            onCopyEngineLog = onCopyEngineLog
                        )
                        SettingsPage.DIRECTORY -> DirectorySettingsPage(
                            settings = settings,
                            shareCacheSizeBytes = shareCacheSizeBytes,
                            onSplitSubfoldersChange = onSplitSubfoldersChange,
                            onSortFilesIntoSubfoldersChange = onSortFilesIntoSubfoldersChange,
                            onFilenameTemplateChange = onFilenameTemplateChange,
                            onClearShareCache = onClearShareCache
                        )
                        SettingsPage.FORMAT -> FormatSettingsPage(
                            settings = settings,
                            onDefaultPresetChange = onDefaultPresetChange,
                            onEmbedMetadataChange = onEmbedMetadataChange,
                            onSubtitlesEnabledChange = onSubtitlesEnabledChange,
                            onSubtitleLanguageChange = onSubtitleLanguageChange
                        )
                        SettingsPage.NETWORK -> NetworkSettingsPage(
                            settings = settings,
                            cookieStatuses = cookieStatuses,
                            onWifiOnlyDownloadsChange = onWifiOnlyDownloadsChange,
                            onMaxParallelDownloadsChange = onMaxParallelDownloadsChange,
                            onSpeedLimitKbpsChange = onSpeedLimitKbpsChange,
                            onAutoRetryChange = onAutoRetryChange,
                            onStripTrackingChange = onStripTrackingChange,
                            onAria2cChange = onAria2cChange,
                            onJsRuntimeEnabledChange = onJsRuntimeEnabledChange,
                            onJsRuntimeTypeChange = onJsRuntimeTypeChange,
                            onJsRuntimePathChange = onJsRuntimePathChange,
                            onCookiesEnabledChange = onCookiesEnabledChange,
                            onCookieDomainToggle = onCookieDomainToggle,
                            onImportCookieFile = onImportCookieFile,
                            onClearCookieFile = onClearCookieFile
                        )
                        SettingsPage.BROWSER -> BrowserSettingsPage(
                            settings = settings,
                            adBlockRuleCount = adBlockRuleCount,
                            blocklistUpdateState = blocklistUpdateState,
                            onAdBlockEnabledChange = onAdBlockEnabledChange,
                            onMediaDetectorEnabledChange = onMediaDetectorEnabledChange,
                            onBlockPopupsChange = onBlockPopupsChange,
                            onDesktopSiteDefaultChange = onDesktopSiteDefaultChange,
                            onBrowserSearchEngineChange = onBrowserSearchEngineChange,
                            onRemoveAllowlistedHost = onRemoveAllowlistedHost,
                            onClearAllowlist = onClearAllowlist,
                            onCustomBlocklistUrlChange = onCustomBlocklistUrlChange,
                            onUpdateCustomBlocklist = onUpdateCustomBlocklist,
                            onClearCustomBlocklist = onClearCustomBlocklist
                        )
                        SettingsPage.CUSTOM_COMMAND -> CustomCommandSettingsPage(
                            settings = settings,
                            onCustomCommandFlagsChange = onCustomCommandFlagsChange
                        )
                        SettingsPage.APPEARANCE -> AppearanceSettingsPage(
                            settings = settings,
                            onThemeModeChange = onThemeModeChange,
                            onAmoledChange = onAmoledChange,
                            onDynamicColorChange = onDynamicColorChange
                        )
                        SettingsPage.INTERFACE -> InterfaceSettingsPage(
                            settings = settings,
                            onClipboardAutoDetectChange = onClipboardAutoDetectChange,
                            onAutoFetchOnPasteChange = onAutoFetchOnPasteChange,
                            onAutoPlayPastedLinksChange = onAutoPlayPastedLinksChange,
                            onStartPreviewMutedChange = onStartPreviewMutedChange,
                            onDefaultBotFallbackChange = onDefaultBotFallbackChange
                        )
                        SettingsPage.ABOUT -> AboutSettingsPage(
                            settings = settings,
                            appReleaseState = appReleaseState,
                            onCheckAppUpdate = onCheckAppUpdate,
                            onOpenLink = onOpenLink
                        )
                        SettingsPage.HUB -> Unit
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun SettingsHubContent(
    settings: PawDLSettings,
    showBatteryBanner: Boolean,
    onBatteryBannerClick: () -> Unit,
    onSelectPage: (SettingsPage) -> Unit
) {
    val expert = settings.expertMode
    val hasDynamic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val modeSummary = when {
        settings.themeMode == ThemeMode.DARK && settings.amoledBlack -> "AMOLED Dark"
        settings.themeMode == ThemeMode.SYSTEM && settings.amoledBlack -> "System (AMOLED)"
        else -> settings.themeMode.label
    }
    val colorSummary = if (hasDynamic && settings.dynamicColor) {
        "Dynamic color"
    } else {
        "Default colors"
    }
    val appearanceSummary = "$modeSummary · $colorSummary"

    val directorySummary = when {
        settings.sortFilesIntoSubfolders -> "Pictures & Downloads/PawDL"
        settings.splitAudioVideoSubfolders -> "Downloads/PawDL · Audio & Video"
        else -> "Downloads/PawDL · File name"
    }

    val networkSummary = if (expert) {
        "Queue, Wi-Fi, aria2c, cookies"
    } else {
        "Wi-Fi only, queue, retries"
    }

    val browserSummary = buildString {
        append(if (settings.adBlockEnabled) "Ad block on" else "Ad block off")
        append(" · ")
        append(settings.browserSearchEngine.label)
    }

    val customFlagCount = remember(settings.customCommandFlags) {
        YoutubeDlEngine.tokenizeCliFlags(settings.customCommandFlags).size
    }
    val customCmdSummary = if (customFlagCount == 0) {
        "Extra yt-dlp flags"
    } else {
        "$customFlagCount active flag${if (customFlagCount == 1) "" else "s"}"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp)
    ) {
        Text(
            text = "Settings",
            style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.ExtraBold),
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 14.dp)
        )

        AnimatedVisibility(
            visible = showBatteryBanner,
            enter = expandVertically(PawDLMotion.spatialDefault()) + fadeIn(PawDLMotion.effectsDefault()),
            exit = shrinkVertically(PawDLMotion.spatialDefault()) + fadeOut(PawDLMotion.effectsFast())
        ) {
            Surface(
                onClick = onBatteryBannerClick,
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                tonalElevation = 0.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .heightIn(min = 68.dp)
                    .testTag("battery_optimization_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = PawDLIcons.Battery,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Battery configuration",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Allow unrestricted background downloads",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        SettingsCategoryRow(
            icon = PawDLIcons.General,
            title = "General",
            subtitle = "Expert mode, engine updates",
            testTag = "settings_cat_general",
            onClick = { onSelectPage(SettingsPage.GENERAL) }
        )

        SettingsCategoryRow(
            icon = PawDLIcons.Directory,
            title = "Download directory",
            subtitle = directorySummary,
            testTag = "settings_cat_directory",
            onClick = { onSelectPage(SettingsPage.DIRECTORY) }
        )

        SettingsCategoryRow(
            icon = PawDLIcons.Format,
            title = "Format",
            subtitle = "Default preset, tags, subtitles",
            testTag = "settings_cat_format",
            onClick = { onSelectPage(SettingsPage.FORMAT) }
        )

        SettingsCategoryRow(
            icon = PawDLIcons.Network,
            title = "Network",
            subtitle = networkSummary,
            testTag = "settings_cat_network",
            onClick = { onSelectPage(SettingsPage.NETWORK) }
        )

        SettingsCategoryRow(
            icon = PawDLIcons.Browser,
            title = "Browser & ad block",
            subtitle = browserSummary,
            testTag = "settings_cat_browser",
            onClick = { onSelectPage(SettingsPage.BROWSER) }
        )

        AnimatedVisibility(
            visible = expert,
            enter = expandVertically(PawDLMotion.spatialDefault()) + fadeIn(PawDLMotion.effectsDefault()),
            exit = shrinkVertically(PawDLMotion.spatialDefault()) + fadeOut(PawDLMotion.effectsFast())
        ) {
            SettingsCategoryRow(
                icon = PawDLIcons.CustomCommand,
                title = "Custom command",
                subtitle = customCmdSummary,
                testTag = "settings_cat_custom_command",
                onClick = { onSelectPage(SettingsPage.CUSTOM_COMMAND) }
            )
        }

        SettingsCategoryRow(
            icon = PawDLIcons.Appearance,
            title = "Look & feel",
            subtitle = appearanceSummary,
            testTag = "settings_cat_appearance",
            onClick = { onSelectPage(SettingsPage.APPEARANCE) }
        )

        SettingsCategoryRow(
            icon = PawDLIcons.Interface,
            title = "Interface & interaction",
            subtitle = "Clipboard, paste, bot fallback",
            testTag = "settings_cat_interface",
            onClick = { onSelectPage(SettingsPage.INTERFACE) }
        )

        SettingsCategoryRow(
            icon = PawDLIcons.About,
            title = "About",
            subtitle = "v${BuildConfig.VERSION_NAME} · Updates & links",
            testTag = "settings_cat_about",
            onClick = { onSelectPage(SettingsPage.ABOUT) }
        )
    }
}

@Composable
private fun SettingsCategoryRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 64.dp)
            .padding(horizontal = 20.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun checkIgnoringBatteryOptimizations(context: Context): Boolean {
    val powerManager = context.getSystemService(PowerManager::class.java) ?: return true
    return runCatching {
        powerManager.isIgnoringBatteryOptimizations(context.packageName)
    }.getOrDefault(true)
}

@SuppressLint("BatteryLife")
private fun openBatteryOptimizationSettings(context: Context) {
    val requestIntent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
        data = Uri.parse("package:${context.packageName}")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val launched = runCatching { context.startActivity(requestIntent) }.isSuccess
    if (!launched) {
        val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(fallback) }
    }
}
