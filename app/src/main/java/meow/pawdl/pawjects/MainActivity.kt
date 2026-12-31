package meow.pawdl.pawjects

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import meow.pawdl.pawjects.service.DownloadNotifications
import meow.pawdl.pawjects.ui.PawDLViewModel
import meow.pawdl.pawjects.ui.components.ShareDownloadSheet
import meow.pawdl.pawjects.ui.screens.BrowserScreen
import meow.pawdl.pawjects.ui.screens.HomeScreen
import meow.pawdl.pawjects.ui.screens.QueueScreen
import meow.pawdl.pawjects.ui.screens.SettingsScreen
import meow.pawdl.pawjects.ui.theme.PawDLIcons
import meow.pawdl.pawjects.ui.theme.PawDLMotion
import meow.pawdl.pawjects.ui.theme.PawDLTheme

object PawDLRoutes {
    const val HOME = "home"
    const val BROWSER = "browser"
    const val QUEUE = "queue"
    const val SETTINGS = "settings"
}

private data class NavTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val NAV_TABS = listOf(
    NavTab(PawDLRoutes.HOME, R.string.nav_home, PawDLIcons.HomeSelected, PawDLIcons.HomeUnselected),
    NavTab(PawDLRoutes.BROWSER, R.string.nav_browser, PawDLIcons.BrowserSelected, PawDLIcons.BrowserUnselected),
    NavTab(PawDLRoutes.QUEUE, R.string.nav_queue, PawDLIcons.QueueSelected, PawDLIcons.QueueUnselected),
    NavTab(PawDLRoutes.SETTINGS, R.string.nav_settings, PawDLIcons.SettingsSelected, PawDLIcons.SettingsUnselected)
)

class MainActivity : ComponentActivity() {
    private val viewModel: PawDLViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        handleIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            PawDLTheme(
                themeMode = settings.themeMode,
                amoledBlack = settings.amoledBlack,
                dynamicColor = settings.dynamicColor
            ) {
                PawDLAppRoot(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshClipboardHint()
    }

    private fun handleIntent(intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_SEND -> {
                if (intent.type?.startsWith("text/") == true) {
                    val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
                    viewModel.handleIncomingSharedText(sharedText)
                }
            }
            Intent.ACTION_VIEW -> {
                val url = intent.dataString
                if (url != null && (url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true))) {
                    viewModel.handleIncomingViewIntent(url, intent.type)
                }
            }
        }
    }
}

@Composable
private fun PawDLAppRoot(viewModel: PawDLViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val homeState by viewModel.homeState.collectAsStateWithLifecycle()
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val engineInitState by viewModel.engineInitState.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val appReleaseState by viewModel.appReleaseState.collectAsStateWithLifecycle()
    val cookieStatuses by viewModel.cookieStatuses.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val shareFileState by viewModel.shareFileState.collectAsStateWithLifecycle()
    val shareCacheSizeBytes by viewModel.shareCacheSizeBytes.collectAsStateWithLifecycle()
    val pendingShareIntent by viewModel.pendingShareIntent.collectAsStateWithLifecycle()
    val previewPauseSignal by viewModel.previewPauseSignal.collectAsStateWithLifecycle()
    val pendingBrowserUrl by viewModel.pendingBrowserUrl.collectAsStateWithLifecycle()
    val adBlockRuleCount by viewModel.adBlockRuleCount.collectAsStateWithLifecycle()
    val blocklistUpdateState by viewModel.blocklistUpdateState.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val adBlocker = remember(context) {
        (context.applicationContext as PawDLApplication).container.adBlocker
    }

    val activeCount = remember(tasks) { tasks.count { it.parsedStatus.isActive } }
    var currentRoute by rememberSaveable { mutableStateOf(PawDLRoutes.HOME) }
    var isSettingsSubPage by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Gracefully continue; downloads work even if notification permission is denied. */ }

    fun ensureNotificationPermissionAndDownload(block: () -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        block()
    }

    fun selectTab(route: String) {
        if (route != currentRoute) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            if (route != PawDLRoutes.SETTINGS) {
                isSettingsSubPage = false
            }
            currentRoute = route
        }
    }

    // Back press on secondary tabs returns smoothly to Home (unless inside a Settings sub-page)
    BackHandler(enabled = currentRoute != PawDLRoutes.HOME && !(currentRoute == PawDLRoutes.SETTINGS && isSettingsSubPage)) {
        selectTab(PawDLRoutes.HOME)
    }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeSnackbar()
    }

    LaunchedEffect(pendingShareIntent) {
        val chooser = pendingShareIntent ?: return@LaunchedEffect
        runCatching { context.startActivity(chooser) }
            .onFailure { viewModel.showMessage("No app available to share this file") }
        viewModel.consumePendingShareIntent()
    }

    LaunchedEffect(pendingBrowserUrl) {
        if (pendingBrowserUrl != null) {
            selectTab(PawDLRoutes.BROWSER)
        }
    }

    LaunchedEffect(currentRoute) {
        if (currentRoute == PawDLRoutes.SETTINGS) {
            viewModel.refreshShareCacheSize()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshClipboardHint()
        val activity = context as? ComponentActivity
        if (activity?.intent?.getStringExtra(DownloadNotifications.EXTRA_OPEN_TAB) == "queue") {
            currentRoute = PawDLRoutes.QUEUE
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    AnimatedVisibility(
                        visible = !(currentRoute == PawDLRoutes.SETTINGS && isSettingsSubPage),
                        enter = expandVertically(PawDLMotion.spatialDefault()) + fadeIn(PawDLMotion.effectsDefault()),
                        exit = shrinkVertically(PawDLMotion.spatialDefault()) + fadeOut(PawDLMotion.effectsFast())
                    ) {
                        ExpressiveBottomBar(
                            currentRoute = currentRoute,
                            activeCount = activeCount,
                            onSelectTab = ::selectTab
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        NAV_TABS.forEach { tab ->
                            val selected = currentRoute == tab.route
                            val label = stringResource(tab.labelRes)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { selectTab(tab.route) },
                                alwaysShowLabel = false,
                                modifier = Modifier.testTag("nav_rail_${tab.route}"),
                                icon = {
                                    TabIconWithBadge(
                                        icon = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = label,
                                        badgeCount = if (tab.route == PawDLRoutes.QUEUE) activeCount else 0,
                                        selected = selected
                                    )
                                }
                            )
                        }
                    }
                }

                // Expressive directional fade + slide screen transitions
                AnimatedContent(
                    targetState = currentRoute,
                    modifier = Modifier.weight(1f),
                    transitionSpec = {
                        val initialIndex = NAV_TABS.indexOfFirst { it.route == initialState }
                        val targetIndex = NAV_TABS.indexOfFirst { it.route == targetState }
                        val direction = if (targetIndex >= initialIndex) 1 else -1
                        (fadeIn(PawDLMotion.effectsDefault()) +
                            slideInHorizontally(PawDLMotion.spatialDefault()) { fullWidth ->
                                direction * (fullWidth / 16)
                            }) togetherWith
                            (fadeOut(PawDLMotion.effectsFast()) +
                                slideOutHorizontally(PawDLMotion.spatialDefault()) { fullWidth ->
                                    -direction * (fullWidth / 16)
                                })
                    },
                    label = "tab_content"
                ) { route ->
                    when (route) {
                        PawDLRoutes.HOME -> HomeScreen(
                            state = homeState,
                            engineInitState = engineInitState,
                            shareFileState = shareFileState,
                            expertMode = settings.expertMode,
                            autoPlayPastedLinks = settings.autoPlayPastedLinks,
                            autoFetchOnPaste = settings.autoFetchOnPaste,
                            startPreviewMuted = settings.startPreviewMuted,
                            isActiveScreen = currentRoute == PawDLRoutes.HOME,
                            previewPauseSignal = previewPauseSignal,
                            onUrlChange = viewModel::onUrlInputChange,
                            onPaste = viewModel::pasteIntoInput,
                            onClearUrl = viewModel::clearUrlInput,
                            onUseClipboardUrl = viewModel::useClipboardUrl,
                            onDismissClipboardHint = viewModel::dismissClipboardHint,
                            onFetchInfo = { viewModel.fetchInfo() },
                            onSelectPreset = viewModel::selectPreset,
                            onSelectCustomFormat = viewModel::selectCustomFormat,
                            onDownload = {
                                ensureNotificationPermissionAndDownload {
                                    viewModel.startDownloadFromHome()
                                }
                            },
                            onShareFile = viewModel::shareFileFromHome,
                            onCancelShareFile = viewModel::cancelShareFile,
                            onSendToBot = viewModel::sendToBot,
                            onShareToTelegram = viewModel::shareToTelegram,
                            onOpenInBrowser = viewModel::openInBrowser,
                            onExpectedSha256Change = viewModel::onExpectedSha256Change,
                            onRetryEngineInit = viewModel::retryEngineInit,
                            onCopyEngineLog = viewModel::copyDiagnosticLog
                        )

                        PawDLRoutes.BROWSER -> BrowserScreen(
                            adBlocker = adBlocker,
                            settings = settings,
                            pendingUrl = pendingBrowserUrl,
                            onConsumePendingUrl = viewModel::consumePendingBrowserUrl,
                            onDirectDownload = { url, contentDisposition, mimeType, contentLength, headers ->
                                ensureNotificationPermissionAndDownload {
                                    viewModel.handleBrowserDirectDownload(
                                        url = url,
                                        contentDisposition = contentDisposition,
                                        mimeType = mimeType,
                                        contentLength = contentLength,
                                        headers = headers
                                    )
                                    selectTab(PawDLRoutes.QUEUE)
                                }
                            },
                            onDownloadDetectedMedia = { item ->
                                ensureNotificationPermissionAndDownload {
                                    viewModel.downloadDetectedMedia(item)
                                }
                            },
                            onDownloadDetectedBatch = { items ->
                                ensureNotificationPermissionAndDownload {
                                    viewModel.downloadDetectedBatch(items)
                                    selectTab(PawDLRoutes.QUEUE)
                                }
                            },
                            onSendPageToHome = { url ->
                                viewModel.sendBrowserPageToHome(url)
                                selectTab(PawDLRoutes.HOME)
                            },
                            onToggleSiteAllowlist = viewModel::setHostAllowlisted
                        )

                        PawDLRoutes.QUEUE -> QueueScreen(
                            tasks = tasks,
                            expertMode = settings.expertMode,
                            onCancel = viewModel::cancelTask,
                            onPause = viewModel::pauseTask,
                            onResume = { taskId ->
                                ensureNotificationPermissionAndDownload {
                                    viewModel.resumeTask(taskId)
                                }
                            },
                            onRetry = { task ->
                                ensureNotificationPermissionAndDownload {
                                    viewModel.retryTask(task)
                                }
                            },
                            onOpen = viewModel::openTask,
                            onShare = viewModel::shareTask,
                            onDelete = viewModel::deleteTask,
                            onClearHistory = viewModel::clearHistory,
                            onCopyError = viewModel::copyErrorLog,
                            onSendToBot = viewModel::sendToBot
                        )

                        else -> SettingsScreen(
                            settings = settings,
                            engineInitState = engineInitState,
                            updateState = updateState,
                            appReleaseState = appReleaseState,
                            cookieStatuses = cookieStatuses,
                            shareCacheSizeBytes = shareCacheSizeBytes,
                            adBlockRuleCount = adBlockRuleCount,
                            blocklistUpdateState = blocklistUpdateState,
                            onExpertModeChange = viewModel::setExpertMode,
                            onThemeModeChange = viewModel::setThemeMode,
                            onAmoledChange = viewModel::setAmoledBlack,
                            onDynamicColorChange = viewModel::setDynamicColor,
                            onUpdateChannelChange = viewModel::setUpdateChannel,
                            onUpdateEngine = viewModel::triggerEngineUpdate,
                            onCheckAppUpdate = viewModel::checkAppUpdate,
                            onRetryEngineInit = viewModel::retryEngineInit,
                            onCopyEngineLog = viewModel::copyDiagnosticLog,
                            onAria2cChange = viewModel::setAria2cEnabled,
                            onWifiOnlyDownloadsChange = viewModel::setWifiOnlyDownloads,
                            onMaxParallelDownloadsChange = viewModel::setMaxParallelDownloads,
                            onSpeedLimitKbpsChange = viewModel::setSpeedLimitKbps,
                            onAutoRetryChange = viewModel::setAutoRetryEnabled,
                            onFilenameTemplateChange = viewModel::setFilenameTemplate,
                            onSplitSubfoldersChange = viewModel::setSplitAudioVideoSubfolders,
                            onSortFilesIntoSubfoldersChange = viewModel::setSortFilesIntoSubfolders,
                            onClearShareCache = viewModel::clearShareCache,
                            onDefaultPresetChange = viewModel::setDefaultFormatPreset,
                            onEmbedMetadataChange = viewModel::setEmbedMetadataAndThumbnail,
                            onSubtitlesEnabledChange = viewModel::setSubtitlesEnabled,
                            onSubtitleLanguageChange = viewModel::setSubtitleLanguage,
                            onAdBlockEnabledChange = viewModel::setAdBlockEnabled,
                            onMediaDetectorEnabledChange = viewModel::setMediaDetectorEnabled,
                            onBlockPopupsChange = viewModel::setBlockPopups,
                            onBrowserSearchEngineChange = viewModel::setBrowserSearchEngine,
                            onRemoveAllowlistedHost = { host -> viewModel.setHostAllowlisted(host, false) },
                            onClearAllowlist = viewModel::clearAdBlockAllowlist,
                            onDesktopSiteDefaultChange = viewModel::setDesktopSiteDefault,
                            onCustomBlocklistUrlChange = viewModel::setCustomBlocklistUrl,
                            onUpdateCustomBlocklist = viewModel::updateCustomBlocklist,
                            onClearCustomBlocklist = viewModel::clearCustomBlocklist,
                            onClipboardAutoDetectChange = viewModel::setClipboardAutoDetect,
                            onAutoFetchOnPasteChange = viewModel::setAutoFetchOnPaste,
                            onAutoPlayPastedLinksChange = viewModel::setAutoPlayPastedLinks,
                            onStartPreviewMutedChange = viewModel::setStartPreviewMuted,
                            onCustomCommandFlagsChange = viewModel::setCustomCommandFlags,
                            onJsRuntimeEnabledChange = viewModel::setJsRuntimeEnabled,
                            onJsRuntimeTypeChange = viewModel::setJsRuntimeType,
                            onJsRuntimePathChange = viewModel::setJsRuntimePath,
                            onStripTrackingChange = viewModel::setStripTrackingParams,
                            onDefaultBotFallbackChange = viewModel::setDefaultBotFallback,
                            onCookiesEnabledChange = viewModel::setCookiesEnabled,
                            onCookieDomainToggle = viewModel::setCookieDomainEnabled,
                            onImportCookieFile = viewModel::importCookieFile,
                            onClearCookieFile = viewModel::clearCookieFile,
                            onOpenLink = viewModel::openExternalLink,
                            onSubPageChanged = { inSubPage -> isSettingsSubPage = inSubPage }
                        )
                    }
                }
            }
        }
    }

    homeState.sharedUrlForSheet?.let { sharedUrl ->
        ShareDownloadSheet(
            url = sharedUrl,
            expertMode = settings.expertMode,
            selectedPreset = homeState.shareSheetPreset,
            selectedCustomFormat = homeState.shareSheetCustomFormat,
            infoState = homeState.shareSheetInfoState,
            onSelectPreset = viewModel::selectShareSheetPreset,
            onSelectCustomFormat = viewModel::selectShareSheetCustomFormat,
            onDownload = {
                ensureNotificationPermissionAndDownload {
                    viewModel.startDownloadFromShareSheet()
                    selectTab(PawDLRoutes.QUEUE)
                }
            },
            onSendToBot = viewModel::sendToBot,
            onShareToTelegram = viewModel::shareToTelegram,
            onDismiss = viewModel::dismissShareSheet
        )
    }
}

/**
 * Compact docked tonal M3 Expressive bottom bar with icon-only tabs,
 * sliding spring indicator pill (spatialDefault), and active icon pop (spatialFast).
 */
@Composable
private fun ExpressiveBottomBar(
    currentRoute: String,
    activeCount: Int,
    onSelectTab: (String) -> Unit
) {
    val selectedIndex = NAV_TABS.indexOfFirst { it.route == currentRoute }.coerceAtLeast(0)

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .height(64.dp)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            val slotWidth = maxWidth / NAV_TABS.size
            val pillWidth = 64.dp
            val targetOffset = slotWidth * selectedIndex + (slotWidth - pillWidth) / 2
            val animatedOffset by animateDpAsState(
                targetValue = targetOffset,
                animationSpec = PawDLMotion.spatialDefault(),
                label = "nav_pill_offset"
            )

            // Sliding active indicator pill
            Box(
                modifier = Modifier
                    .offset(x = animatedOffset)
                    .width(pillWidth)
                    .height(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                NAV_TABS.forEach { tab ->
                    val isSelected = currentRoute == tab.route
                    val label = stringResource(tab.labelRes)
                    val tint by animateColorAsState(
                        targetValue = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        animationSpec = PawDLMotion.effectsFast(),
                        label = "nav_icon_tint"
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .semantics {
                                contentDescription = label
                                selected = isSelected
                            }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Tab,
                                onClick = { onSelectTab(tab.route) }
                            )
                            .testTag("nav_tab_${tab.route}"),
                        contentAlignment = Alignment.Center
                    ) {
                        TabIconWithBadge(
                            icon = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                            contentDescription = label,
                            badgeCount = if (tab.route == PawDLRoutes.QUEUE) activeCount else 0,
                            selected = isSelected,
                            tint = tint
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TabIconWithBadge(
    icon: ImageVector,
    contentDescription: String,
    badgeCount: Int,
    selected: Boolean,
    tint: androidx.compose.ui.graphics.Color = androidx.compose.material3.LocalContentColor.current
) {
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.0f else 0.9f,
        animationSpec = PawDLMotion.spatialFast(),
        label = "nav_icon_scale"
    )
    val iconModifier = Modifier.graphicsLayer {
        scaleX = iconScale
        scaleY = iconScale
    }

    if (badgeCount > 0) {
        BadgedBox(
            badge = {
                Badge(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Text(
                        text = badgeCount.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
                    )
                }
            }
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = iconModifier
            )
        }
    } else {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = iconModifier
        )
    }
}
