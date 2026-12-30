package meow.pawdl.pawjects.ui.screens

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import meow.pawdl.pawjects.BuildConfig
import meow.pawdl.pawjects.EngineInitState
import meow.pawdl.pawjects.R
import meow.pawdl.pawjects.data.preferences.CookieDomain
import meow.pawdl.pawjects.data.preferences.EngineUpdateChannel
import meow.pawdl.pawjects.data.preferences.FilenameTemplates
import meow.pawdl.pawjects.data.preferences.JsRuntimeType
import meow.pawdl.pawjects.data.preferences.PawDLSettings
import meow.pawdl.pawjects.data.preferences.ThemeMode
import meow.pawdl.pawjects.engine.CookieFileStatus
import meow.pawdl.pawjects.ui.AppReleaseCheckUiState
import meow.pawdl.pawjects.ui.EngineUpdateUiState
import meow.pawdl.pawjects.ui.components.BrandMarkHeader
import meow.pawdl.pawjects.ui.components.ExpressiveButton
import meow.pawdl.pawjects.ui.components.ExpressiveSegmentedRow
import meow.pawdl.pawjects.ui.components.ExpressiveTonalButton
import meow.pawdl.pawjects.ui.components.GroupedSurfaceItem
import meow.pawdl.pawjects.ui.components.SectionHeader
import meow.pawdl.pawjects.ui.components.StatusPill
import meow.pawdl.pawjects.ui.components.TonalPanel
import meow.pawdl.pawjects.ui.theme.PawDLMotion
import meow.pawdl.pawjects.ui.theme.StatusError
import meow.pawdl.pawjects.ui.theme.StatusSuccess
import meow.pawdl.pawjects.ui.theme.StatusWarning

@Composable
fun SettingsScreen(
    settings: PawDLSettings,
    engineInitState: EngineInitState,
    updateState: EngineUpdateUiState,
    appReleaseState: AppReleaseCheckUiState,
    cookieStatuses: Map<CookieDomain, CookieFileStatus>,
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
    onAutoRetryChange: (Boolean) -> Unit,
    onFilenameTemplateChange: (String) -> Unit,
    onEmbedMetadataChange: (Boolean) -> Unit,
    onSubtitlesEnabledChange: (Boolean) -> Unit,
    onSubtitleLanguageChange: (String) -> Unit,
    onAutoFetchOnPasteChange: (Boolean) -> Unit,
    onJsRuntimeEnabledChange: (Boolean) -> Unit,
    onJsRuntimeTypeChange: (JsRuntimeType) -> Unit,
    onJsRuntimePathChange: (String) -> Unit,
    onStripTrackingChange: (Boolean) -> Unit,
    onDefaultBotFallbackChange: (Boolean) -> Unit,
    onCookiesEnabledChange: (Boolean) -> Unit,
    onCookieDomainToggle: (CookieDomain, Boolean) -> Unit,
    onImportCookieFile: (CookieDomain, android.net.Uri) -> Unit,
    onClearCookieFile: (CookieDomain) -> Unit,
    onOpenLink: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val expert = settings.expertMode

    var pendingCookieDomain by remember { mutableStateOf<CookieDomain?>(null) }
    val cookiePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val domain = pendingCookieDomain
        pendingCookieDomain = null
        if (uri != null && domain != null) {
            onImportCookieFile(domain, uri)
        }
    }

    var jsPathDraft by remember(settings.jsRuntimePath) { mutableStateOf(settings.jsRuntimePath) }
    var filenameDraft by remember(settings.filenameTemplate) { mutableStateOf(settings.filenameTemplate) }
    var subLangDraft by remember(settings.subtitleLanguage) { mutableStateOf(settings.subtitleLanguage) }
    var showEngineStack by remember { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            BrandMarkHeader(
                title = "Settings",
                subtitle = if (expert) "v${BuildConfig.VERSION_NAME}" else null
            )

            // --- GENERAL & APPEARANCE (connected group with Expert mode right at top) ---
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SectionHeader(title = "General")
                val hasDynamic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                val generalCount = if (hasDynamic) 4 else 3

                GroupedSurfaceItem(index = 0, count = generalCount) {
                    SwitchRow(
                        title = "Expert mode",
                        subtitle = "Show technical details, advanced engine tools & raw logs",
                        checked = expert,
                        onCheckedChange = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onExpertModeChange(it)
                        },
                        testTag = "toggle_expert_mode",
                        showThumbIcon = true
                    )
                }

                GroupedSurfaceItem(index = 1, count = generalCount) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Theme", style = MaterialTheme.typography.titleSmall)
                        ExpressiveSegmentedRow(
                            items = ThemeMode.entries,
                            selectedItem = settings.themeMode,
                            labelFor = { it.label },
                            onSelect = onThemeModeChange,
                            testTagPrefix = "theme"
                        )
                    }
                }

                GroupedSurfaceItem(index = 2, count = generalCount) {
                    SwitchRow(
                        title = "AMOLED true-black",
                        subtitle = "Pure #000000 background in dark mode",
                        checked = settings.amoledBlack,
                        onCheckedChange = onAmoledChange,
                        testTag = "toggle_amoled"
                    )
                }

                if (hasDynamic) {
                    GroupedSurfaceItem(index = 3, count = generalCount) {
                        SwitchRow(
                            title = "Material You dynamic color",
                            subtitle = "Use wallpaper accent colors (ice-cyan when off)",
                            checked = settings.dynamicColor,
                            onCheckedChange = onDynamicColorChange,
                            testTag = "toggle_dynamic_color"
                        )
                    }
                }
            }

            // --- ENGINE ---
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SectionHeader(title = if (expert) "Engine" else "Updates")
                if (!expert) {
                    GroupedSurfaceItem(index = 0, count = 1) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Update downloader", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = if (updateState.lastMessage != null && !updateState.isError) {
                                        updateState.lastMessage
                                    } else if (updateState.isError) {
                                        "Couldn't update right now. Try again later."
                                    } else {
                                        "Keep YouTube, Instagram & other sites working"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (updateState.isError) StatusError else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            ExpressiveTonalButton(
                                onClick = onUpdateEngine,
                                enabled = !updateState.isUpdating && engineInitState is EngineInitState.Ready,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("update_engine_button"),
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                if (updateState.isUpdating) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Text("Update", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                } else {
                    val engineCount = 4
                    GroupedSurfaceItem(index = 0, count = engineCount) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("YoutubeDl-Boom 1.0.24", style = MaterialTheme.typography.titleSmall)
                                    val versionText = when (engineInitState) {
                                        is EngineInitState.Ready ->
                                            "yt-dlp ${settings.lastEngineVersion.ifBlank { engineInitState.version ?: "bundled" }} · FFmpeg + aria2c"
                                        is EngineInitState.Initializing -> "Initializing runtime…"
                                        is EngineInitState.Failed -> engineInitState.summary
                                    }
                                    Text(
                                        text = versionText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (engineInitState is EngineInitState.Failed) {
                                            StatusError
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                                when (engineInitState) {
                                    is EngineInitState.Ready -> StatusPill("Ready", StatusSuccess)
                                    is EngineInitState.Initializing -> StatusPill("Init", StatusWarning)
                                    is EngineInitState.Failed -> Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = {
                                                onCopyEngineLog(
                                                    engineInitState.summary,
                                                    engineInitState.stackTrace,
                                                    engineInitState.abiList
                                                )
                                            },
                                            modifier = Modifier.testTag("copy_engine_log_settings")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ContentCopy,
                                                contentDescription = "Copy engine error log",
                                                tint = StatusError,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        if (engineInitState.stackTrace.isNotBlank()) {
                                            IconButton(onClick = { showEngineStack = !showEngineStack }) {
                                                Icon(
                                                    imageVector = if (showEngineStack) {
                                                        Icons.Rounded.ExpandLess
                                                    } else {
                                                        Icons.Rounded.ExpandMore
                                                    },
                                                    contentDescription = "Toggle error stack trace",
                                                    tint = StatusError,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                        IconButton(onClick = onRetryEngineInit) {
                                            Icon(
                                                imageVector = Icons.Rounded.Refresh,
                                                contentDescription = "Retry init",
                                                tint = StatusError
                                            )
                                        }
                                    }
                                }
                            }

                            AnimatedVisibility(
                                visible = engineInitState is EngineInitState.Failed && showEngineStack,
                                enter = expandVertically(PawDLMotion.spatialDefault()) + fadeIn(PawDLMotion.effectsDefault()),
                                exit = shrinkVertically(PawDLMotion.spatialDefault()) + fadeOut(PawDLMotion.effectsFast())
                            ) {
                                val failed = engineInitState as? EngineInitState.Failed
                                if (failed != null && failed.stackTrace.isNotBlank()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 150.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                            .verticalScroll(rememberScrollState())
                                            .horizontalScroll(rememberScrollState())
                                            .padding(10.dp)
                                    ) {
                                        Text(
                                            text = failed.stackTrace,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    GroupedSurfaceItem(index = 1, count = engineCount) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ExpressiveSegmentedRow(
                                items = EngineUpdateChannel.entries,
                                selectedItem = settings.updateChannel,
                                labelFor = { it.label },
                                onSelect = onUpdateChannelChange,
                                testTagPrefix = "channel"
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = updateState.lastMessage ?: "Channel: ${settings.updateChannel.label}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (updateState.isError) StatusError else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.width(10.dp))
                                ExpressiveTonalButton(
                                    onClick = onUpdateEngine,
                                    enabled = !updateState.isUpdating && engineInitState is EngineInitState.Ready,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("update_engine_button"),
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                                ) {
                                    if (updateState.isUpdating) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    } else {
                                        Text(stringResource(R.string.action_update_engine), style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                            }
                        }
                    }

                    GroupedSurfaceItem(index = 2, count = engineCount) {
                        SwitchRow(
                            title = "Enable aria2c acceleration",
                            subtitle = "Multi-connection downloads using bundled aria2c",
                            checked = settings.aria2cEnabled,
                            onCheckedChange = onAria2cChange,
                            testTag = "toggle_aria2c"
                        )
                    }

                    GroupedSurfaceItem(index = 3, count = engineCount) {
                        SwitchRow(
                            title = "Auto-retry on network drops",
                            subtitle = "Up to 2 retries with backoff for transient errors",
                            checked = settings.autoRetryEnabled,
                            onCheckedChange = onAutoRetryChange,
                            testTag = "toggle_auto_retry"
                        )
                    }
                }
            }

            // --- DOWNLOADS ---
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SectionHeader(title = "Downloads")
                val dlCount = 3

                GroupedSurfaceItem(index = 0, count = dlCount) {
                    SwitchRow(
                        title = if (expert) "Embed metadata & cover thumbnail" else "Save title, artist & cover",
                        subtitle = if (expert) {
                            "Tag title/artist and embed thumbnail via FFmpeg"
                        } else {
                            "Add info and artwork to saved files"
                        },
                        checked = settings.embedMetadataAndThumbnail,
                        onCheckedChange = onEmbedMetadataChange,
                        testTag = "toggle_embed_metadata"
                    )
                }

                GroupedSurfaceItem(index = 1, count = dlCount) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        SwitchRow(
                            title = if (expert) "Download & embed subtitles" else "Include subtitles",
                            subtitle = if (expert) {
                                "Embed manual or auto-generated captions via FFmpeg"
                            } else {
                                "Save captions with videos when available"
                            },
                            checked = settings.subtitlesEnabled,
                            onCheckedChange = onSubtitlesEnabledChange,
                            testTag = "toggle_subtitles"
                        )
                        AnimatedVisibility(
                            visible = settings.subtitlesEnabled,
                            enter = expandVertically(PawDLMotion.spatialDefault()) + fadeIn(PawDLMotion.effectsDefault()),
                            exit = shrinkVertically(PawDLMotion.spatialDefault()) + fadeOut(PawDLMotion.effectsFast())
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
                            ) {
                                TextField(
                                    value = subLangDraft,
                                    onValueChange = {
                                        subLangDraft = it
                                        onSubtitleLanguageChange(it)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .testTag("subtitle_language_input"),
                                    singleLine = true,
                                    label = { Text(if (expert) "Subtitle language code" else "Language") },
                                    placeholder = { Text(if (expert) "en, en.*, or all" else "en") },
                                    colors = TextFieldDefaults.colors(
                                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                        focusedIndicatorColor = Color.Transparent,
                                        unfocusedIndicatorColor = Color.Transparent
                                    )
                                )
                            }
                        }
                    }
                }

                GroupedSurfaceItem(index = 2, count = dlCount) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (expert) "Filename template" else "File naming",
                                style = MaterialTheme.typography.titleSmall
                            )
                            if (expert && filenameDraft != FilenameTemplates.DEFAULT) {
                                TextButton(
                                    onClick = {
                                        filenameDraft = FilenameTemplates.DEFAULT
                                        onFilenameTemplateChange(FilenameTemplates.DEFAULT)
                                    }
                                ) {
                                    Text("Reset", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        val presets = if (expert) FilenameTemplates.PRESETS else FilenameTemplates.SIMPLE_PRESETS
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            presets.forEach { (label, template) ->
                                val selected = filenameDraft == template
                                val bgColor by animateColorAsState(
                                    targetValue = if (selected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                    animationSpec = PawDLMotion.effectsFast(),
                                    label = "tpl_bg"
                                )
                                val fgColor by animateColorAsState(
                                    targetValue = if (selected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    animationSpec = PawDLMotion.effectsFast(),
                                    label = "tpl_fg"
                                )
                                Surface(
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        filenameDraft = template
                                        onFilenameTemplateChange(template)
                                    },
                                    shape = RoundedCornerShape(if (selected) 20.dp else 12.dp),
                                    color = bgColor,
                                    contentColor = fgColor,
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = expert,
                            enter = expandVertically(PawDLMotion.spatialDefault()) + fadeIn(PawDLMotion.effectsDefault()),
                            exit = shrinkVertically(PawDLMotion.spatialDefault()) + fadeOut(PawDLMotion.effectsFast())
                        ) {
                            TextField(
                                value = filenameDraft,
                                onValueChange = {
                                    filenameDraft = it
                                    onFilenameTemplateChange(it)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .testTag("filename_template_input"),
                                singleLine = true,
                                label = { Text("yt-dlp output template") },
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent
                                )
                            )
                        }
                    }
                }
            }

            // --- LINKS & FALLBACK ---
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SectionHeader(title = "Links & Fallback")
                GroupedSurfaceItem(index = 0, count = 3) {
                    SwitchRow(
                        title = "Auto-fetch on Paste",
                        subtitle = "Load video info right after pasting a link",
                        checked = settings.autoFetchOnPaste,
                        onCheckedChange = onAutoFetchOnPasteChange,
                        testTag = "toggle_auto_fetch_paste"
                    )
                }
                GroupedSurfaceItem(index = 1, count = 3) {
                    SwitchRow(
                        title = "Clean tracking tags",
                        subtitle = if (expert) {
                            "Remove igsh, si, utm_*, fbclid from links"
                        } else {
                            "Strip extra tracking parameters from shared links"
                        },
                        checked = settings.stripTrackingParams,
                        onCheckedChange = onStripTrackingChange,
                        testTag = "toggle_strip_tracking"
                    )
                }
                GroupedSurfaceItem(index = 2, count = 3) {
                    SwitchRow(
                        title = "Use @PawDownloaderRobot offline",
                        subtitle = "Open Telegram bot when downloads can't start locally",
                        checked = settings.defaultBotFallback,
                        onCheckedChange = onDefaultBotFallbackChange,
                        testTag = "toggle_bot_fallback"
                    )
                }
            }

            // --- EXPERT ONLY: JS RUNTIME HOOK ---
            AnimatedVisibility(
                visible = expert,
                enter = expandVertically(PawDLMotion.spatialDefault()) + fadeIn(PawDLMotion.effectsDefault()),
                exit = shrinkVertically(PawDLMotion.spatialDefault()) + fadeOut(PawDLMotion.effectsFast())
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SectionHeader(title = "External JS Runtime")
                    GroupedSurfaceItem(index = 0, count = 1) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            SwitchRow(
                                title = "Enable --js-runtimes hook",
                                subtitle = "Optional binary path for YouTube yt-dlp-ejs support",
                                checked = settings.jsRuntimeEnabled,
                                onCheckedChange = onJsRuntimeEnabledChange,
                                testTag = "toggle_js_runtime"
                            )
                            AnimatedVisibility(
                                visible = settings.jsRuntimeEnabled,
                                enter = expandVertically(PawDLMotion.spatialDefault()) + fadeIn(PawDLMotion.effectsDefault()),
                                exit = shrinkVertically(PawDLMotion.spatialDefault()) + fadeOut(PawDLMotion.effectsFast())
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        JsRuntimeType.entries.forEach { runtime ->
                                            val selected = settings.jsRuntimeType == runtime
                                            Surface(
                                                onClick = { onJsRuntimeTypeChange(runtime) },
                                                shape = RoundedCornerShape(if (selected) 20.dp else 12.dp),
                                                color = if (selected) {
                                                    MaterialTheme.colorScheme.primaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                                },
                                                contentColor = if (selected) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                                ) {
                                                    Text(runtime.label, style = MaterialTheme.typography.labelMedium)
                                                }
                                            }
                                        }
                                    }
                                    TextField(
                                        value = jsPathDraft,
                                        onValueChange = {
                                            jsPathDraft = it
                                            onJsRuntimePathChange(it)
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .testTag("js_runtime_path_input"),
                                        singleLine = true,
                                        label = { Text("Runtime binary path") },
                                        placeholder = { Text("/data/data/.../deno") },
                                        colors = TextFieldDefaults.colors(
                                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                            focusedIndicatorColor = Color.Transparent,
                                            unfocusedIndicatorColor = Color.Transparent
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // --- EXPERT ONLY: PER-DOMAIN COOKIES ---
            AnimatedVisibility(
                visible = expert,
                enter = expandVertically(PawDLMotion.spatialDefault()) + fadeIn(PawDLMotion.effectsDefault()),
                exit = shrinkVertically(PawDLMotion.spatialDefault()) + fadeOut(PawDLMotion.effectsFast())
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SectionHeader(title = "Cookies")
                    GroupedSurfaceItem(index = 0, count = 2) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = StatusWarning,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.settings_cookies_warning),
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusWarning
                            )
                        }
                    }

                    GroupedSurfaceItem(index = 1, count = 2) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            SwitchRow(
                                title = "Enable session cookies",
                                subtitle = "Off by default · stored privately in app files",
                                checked = settings.cookiesEnabled,
                                onCheckedChange = onCookiesEnabledChange,
                                testTag = "toggle_cookies_enabled"
                            )
                            AnimatedVisibility(
                                visible = settings.cookiesEnabled,
                                enter = expandVertically(PawDLMotion.spatialDefault()) + fadeIn(PawDLMotion.effectsDefault()),
                                exit = shrinkVertically(PawDLMotion.spatialDefault()) + fadeOut(PawDLMotion.effectsFast())
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    CookieDomain.entries.forEach { domain ->
                                        val status = cookieStatuses[domain]
                                        val hasFile = status?.exists == true
                                        val domainEnabled = domain.domainKey in settings.enabledCookieDomains
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                                .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                modifier = Modifier.weight(1f),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Cookie,
                                                    contentDescription = null,
                                                    tint = if (hasFile && domainEnabled) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    },
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Column {
                                                    Text(domain.label, style = MaterialTheme.typography.titleSmall)
                                                    Text(
                                                        text = if (hasFile) "${status.sizeBytes} B imported" else "No cookies.txt",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                            IconButton(
                                                onClick = {
                                                    pendingCookieDomain = domain
                                                    cookiePickerLauncher.launch(arrayOf("text/plain", "text/*", "*/*"))
                                                },
                                                modifier = Modifier.testTag("import_cookie_${domain.domainKey}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.UploadFile,
                                                    contentDescription = "Import ${domain.label} cookies"
                                                )
                                            }
                                            if (hasFile) {
                                                IconButton(
                                                    onClick = { onClearCookieFile(domain) },
                                                    modifier = Modifier.testTag("clear_cookie_${domain.domainKey}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.DeleteOutline,
                                                        contentDescription = "Clear ${domain.label} cookies",
                                                        tint = StatusError
                                                    )
                                                }
                                                Switch(
                                                    checked = domainEnabled,
                                                    onCheckedChange = { onCookieDomainToggle(domain, it) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // --- ABOUT ---
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SectionHeader(title = "About")
                GroupedSurfaceItem(index = 0, count = 2) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Image(
                                    painter = painterResource(R.drawable.pawdl_logo_mark),
                                    contentDescription = "PawDL logo",
                                    colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurface),
                                    modifier = Modifier.size(36.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "PawDL · by Pawjects",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    val releaseStatusText = when {
                                        appReleaseState.isError && !expert -> "Couldn't check for updates"
                                        appReleaseState.message != null -> appReleaseState.message
                                        expert -> "Installed: v${BuildConfig.VERSION_NAME} · skykoderhere/PawDL"
                                        else -> "Check GitHub for new releases"
                                    }
                                    Text(
                                        text = releaseStatusText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = when {
                                            appReleaseState.isError -> StatusError
                                            appReleaseState.availableRelease != null -> StatusSuccess
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                    if (expert) {
                                        Text(
                                            text = "ABIs: ${Build.SUPPORTED_ABIS.joinToString(", ")}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            ExpressiveTonalButton(
                                onClick = onCheckAppUpdate,
                                enabled = !appReleaseState.isChecking,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("check_app_update_button"),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                if (appReleaseState.isChecking) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Text(
                                        text = "Check for updates",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }

                        appReleaseState.availableRelease?.let { release ->
                            TonalPanel(
                                shape = RoundedCornerShape(16.dp),
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "${release.name}${if (release.isPrerelease) " (pre-release)" else ""}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = StatusSuccess
                                    )
                                    if (release.notesPreview.isNotBlank()) {
                                        Text(
                                            text = release.notesPreview,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 4,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        ExpressiveButton(
                                            onClick = { onOpenLink(release.preferredApkUrl ?: release.htmlUrl) },
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Text(if (release.preferredApkUrl != null) "Download APK" else "Open Release")
                                        }
                                        if (release.preferredApkUrl != null) {
                                            TextButton(onClick = { onOpenLink(release.htmlUrl) }) {
                                                Text("Release notes")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                GroupedSurfaceItem(index = 1, count = 2) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        AboutLinkRow("Website", "pawjects.github.io") {
                            onOpenLink("https://pawjects.github.io")
                        }
                        AboutLinkRow("GitHub", "github.com/pawjects") {
                            onOpenLink("https://github.com/pawjects")
                        }
                        AboutLinkRow("Telegram", "@pawjects") {
                            onOpenLink("https://t.me/pawjects")
                        }
                        AboutLinkRow("Bot", "@PawDownloaderRobot") {
                            onOpenLink("https://t.me/PawDownloaderRobot")
                        }
                        AboutLinkRow("Developer", "skykoderhere") {
                            onOpenLink("https://skye.is-a.dev")
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.about_license_notice),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
    showThumbIcon: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
            thumbContent = if (showThumbIcon) {
                {
                    AnimatedContent(
                        targetState = checked,
                        transitionSpec = {
                            fadeIn(PawDLMotion.effectsFast()) togetherWith fadeOut(PawDLMotion.effectsFast())
                        },
                        label = "switch_thumb"
                    ) { isOn ->
                        Icon(
                            imageVector = if (isOn) Icons.Rounded.Check else Icons.Rounded.Close,
                            contentDescription = null,
                            modifier = Modifier.size(SwitchDefaults.IconSize)
                        )
                    }
                }
            } else {
                null
            }
        )
    }
}

@Composable
private fun AboutLinkRow(
    label: String,
    value: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        TextButton(onClick = onClick) {
            Text(value, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = null,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}
