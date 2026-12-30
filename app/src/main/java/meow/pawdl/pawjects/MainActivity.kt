package meow.pawdl.pawjects

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import meow.pawdl.pawjects.service.DownloadNotifications
import meow.pawdl.pawjects.ui.PawDLViewModel
import meow.pawdl.pawjects.ui.components.ShareDownloadSheet
import meow.pawdl.pawjects.ui.screens.HomeScreen
import meow.pawdl.pawjects.ui.screens.QueueScreen
import meow.pawdl.pawjects.ui.screens.SettingsScreen
import meow.pawdl.pawjects.ui.theme.PawDLTheme

object PawDLRoutes {
    const val HOME = "home"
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
    NavTab(PawDLRoutes.HOME, R.string.nav_home, Icons.Rounded.Home, Icons.Outlined.Home),
    NavTab(PawDLRoutes.QUEUE, R.string.nav_queue, Icons.Rounded.Download, Icons.Outlined.Download),
    NavTab(PawDLRoutes.SETTINGS, R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings)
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
        if (intent?.action == Intent.ACTION_SEND && intent.type?.startsWith("text/") == true) {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
            viewModel.handleIncomingSharedText(sharedText)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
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

    val activeCount = remember(tasks) { tasks.count { it.parsedStatus.isActive } }
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: PawDLRoutes.HOME
    val snackbarHostState = remember { SnackbarHostState() }
    val context = androidx.compose.ui.platform.LocalContext.current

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

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeSnackbar()
    }

    LaunchedEffect(Unit) {
        viewModel.refreshClipboardHint()
        val activity = context as? ComponentActivity
        if (activity?.intent?.getStringExtra(DownloadNotifications.EXTRA_OPEN_TAB) == "queue") {
            navController.navigate(PawDLRoutes.QUEUE) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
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
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        tonalElevation = 0.dp
                    ) {
                        NAV_TABS.forEach { tab ->
                            val selected = currentRoute == tab.route
                            val label = stringResource(tab.labelRes)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                alwaysShowLabel = false,
                                modifier = Modifier.testTag("nav_tab_${tab.route}"),
                                icon = {
                                    TooltipBox(
                                        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                                        tooltip = { PlainTooltip { Text(label) } },
                                        state = rememberTooltipState()
                                    ) {
                                        TabIconWithBadge(
                                            icon = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = label,
                                            badgeCount = if (tab.route == PawDLRoutes.QUEUE) activeCount else 0
                                        )
                                    }
                                }
                            )
                        }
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
                                onClick = { navigateToTab(tab.route) },
                                alwaysShowLabel = false,
                                modifier = Modifier.testTag("nav_rail_${tab.route}"),
                                icon = {
                                    TabIconWithBadge(
                                        icon = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = label,
                                        badgeCount = if (tab.route == PawDLRoutes.QUEUE) activeCount else 0
                                    )
                                }
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = PawDLRoutes.HOME,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(PawDLRoutes.HOME) {
                        HomeScreen(
                            state = homeState,
                            engineInitState = engineInitState,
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
                            onSendToBot = { url ->
                                if (url.isBlank()) {
                                    viewModel.openExternalLink("https://t.me/PawDownloaderRobot")
                                } else {
                                    viewModel.sendToBot(url)
                                }
                            },
                            onShareToTelegram = viewModel::shareToTelegram,
                            onRetryEngineInit = viewModel::retryEngineInit,
                            onCopyEngineLog = viewModel::copyDiagnosticLog
                        )
                    }

                    composable(PawDLRoutes.QUEUE) {
                        QueueScreen(
                            tasks = tasks,
                            onCancel = viewModel::cancelTask,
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
                    }

                    composable(PawDLRoutes.SETTINGS) {
                        SettingsScreen(
                            settings = settings,
                            engineInitState = engineInitState,
                            updateState = updateState,
                            appReleaseState = appReleaseState,
                            cookieStatuses = cookieStatuses,
                            onThemeModeChange = viewModel::setThemeMode,
                            onAmoledChange = viewModel::setAmoledBlack,
                            onDynamicColorChange = viewModel::setDynamicColor,
                            onUpdateChannelChange = viewModel::setUpdateChannel,
                            onUpdateEngine = viewModel::triggerEngineUpdate,
                            onCheckAppUpdate = viewModel::checkAppUpdate,
                            onRetryEngineInit = viewModel::retryEngineInit,
                            onCopyEngineLog = viewModel::copyDiagnosticLog,
                            onAria2cChange = viewModel::setAria2cEnabled,
                            onAutoRetryChange = viewModel::setAutoRetryEnabled,
                            onFilenameTemplateChange = viewModel::setFilenameTemplate,
                            onEmbedMetadataChange = viewModel::setEmbedMetadataAndThumbnail,
                            onSubtitlesEnabledChange = viewModel::setSubtitlesEnabled,
                            onSubtitleLanguageChange = viewModel::setSubtitleLanguage,
                            onAutoFetchOnPasteChange = viewModel::setAutoFetchOnPaste,
                            onJsRuntimeEnabledChange = viewModel::setJsRuntimeEnabled,
                            onJsRuntimeTypeChange = viewModel::setJsRuntimeType,
                            onJsRuntimePathChange = viewModel::setJsRuntimePath,
                            onStripTrackingChange = viewModel::setStripTrackingParams,
                            onDefaultBotFallbackChange = viewModel::setDefaultBotFallback,
                            onCookiesEnabledChange = viewModel::setCookiesEnabled,
                            onCookieDomainToggle = viewModel::setCookieDomainEnabled,
                            onImportCookieFile = viewModel::importCookieFile,
                            onClearCookieFile = viewModel::clearCookieFile,
                            onOpenLink = viewModel::openExternalLink
                        )
                    }
                }
            }
        }
    }

    // Compact Share Sheet flow when launched via ACTION_SEND (text/plain)
    homeState.sharedUrlForSheet?.let { sharedUrl ->
        ShareDownloadSheet(
            url = sharedUrl,
            selectedPreset = homeState.shareSheetPreset,
            selectedCustomFormat = homeState.shareSheetCustomFormat,
            infoState = homeState.shareSheetInfoState,
            onSelectPreset = viewModel::selectShareSheetPreset,
            onSelectCustomFormat = viewModel::selectShareSheetCustomFormat,
            onDownload = {
                ensureNotificationPermissionAndDownload {
                    viewModel.startDownloadFromShareSheet()
                    navigateToTab(PawDLRoutes.QUEUE)
                }
            },
            onSendToBot = viewModel::sendToBot,
            onShareToTelegram = viewModel::shareToTelegram,
            onDismiss = viewModel::dismissShareSheet
        )
    }
}

@Composable
private fun TabIconWithBadge(
    icon: ImageVector,
    contentDescription: String,
    badgeCount: Int
) {
    if (badgeCount > 0) {
        BadgedBox(
            badge = {
                Badge(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Text(badgeCount.toString())
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = contentDescription)
        }
    } else {
        Icon(imageVector = icon, contentDescription = contentDescription)
    }
}
