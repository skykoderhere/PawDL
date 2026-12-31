package meow.pawdl.pawjects.ui.screens

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import meow.pawdl.pawjects.BuildConfig
import meow.pawdl.pawjects.EngineInitState
import meow.pawdl.pawjects.R
import meow.pawdl.pawjects.data.preferences.BrowserSearchEngine
import meow.pawdl.pawjects.data.preferences.CookieDomain
import meow.pawdl.pawjects.data.preferences.EngineUpdateChannel
import meow.pawdl.pawjects.data.preferences.FilenameTemplates
import meow.pawdl.pawjects.data.preferences.JsRuntimeType
import meow.pawdl.pawjects.data.preferences.PawDLSettings
import meow.pawdl.pawjects.data.preferences.ThemeMode
import meow.pawdl.pawjects.engine.CookieFileStatus
import meow.pawdl.pawjects.engine.FormatPreset
import meow.pawdl.pawjects.engine.ParsedMediaFormat
import meow.pawdl.pawjects.engine.YoutubeDlEngine
import meow.pawdl.pawjects.ui.AppReleaseCheckUiState
import meow.pawdl.pawjects.ui.BlocklistUpdateUiState
import meow.pawdl.pawjects.ui.EngineUpdateUiState
import meow.pawdl.pawjects.ui.components.ExpressiveButton
import meow.pawdl.pawjects.ui.components.ExpressiveSegmentedRow
import meow.pawdl.pawjects.ui.components.ExpressiveTonalButton
import meow.pawdl.pawjects.ui.components.FormatChipRow
import meow.pawdl.pawjects.ui.components.GroupedSurfaceItem
import meow.pawdl.pawjects.ui.components.SectionHeader
import meow.pawdl.pawjects.ui.components.StatusPill
import meow.pawdl.pawjects.ui.components.TonalPanel
import meow.pawdl.pawjects.ui.theme.PawDLIcons
import meow.pawdl.pawjects.ui.theme.PawDLMotion
import meow.pawdl.pawjects.ui.theme.StatusError
import meow.pawdl.pawjects.ui.theme.StatusSuccess
import meow.pawdl.pawjects.ui.theme.StatusWarning

@Composable
internal fun SettingsSubPageHeader(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 20.dp, top = 8.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .size(48.dp)
                .testTag("settings_back_button")
        ) {
            Icon(
                imageVector = PawDLIcons.ArrowBack,
                contentDescription = "Back to Settings",
                tint = MaterialTheme.colorScheme.onBackground
            )
        }
        Spacer(Modifier.width(4.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun GeneralSettingsPage(
    settings: PawDLSettings,
    engineInitState: EngineInitState,
    updateState: EngineUpdateUiState,
    onExpertModeChange: (Boolean) -> Unit,
    onUpdateChannelChange: (EngineUpdateChannel) -> Unit,
    onUpdateEngine: () -> Unit,
    onRetryEngineInit: () -> Unit,
    onCopyEngineLog: (summary: String, stackTrace: String, abiList: String) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val expert = settings.expertMode
    var showEngineStack by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        GroupedSurfaceItem(index = 0, count = 1) {
            SettingsSwitchRow(
                title = "Expert mode",
                subtitle = "Extra options and logs",
                checked = expert,
                onCheckedChange = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onExpertModeChange(it)
                },
                testTag = "toggle_expert_mode",
                showThumbIcon = true
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            SectionHeader(title = stringResource(R.string.settings_engine_section))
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
                                text = when {
                                    updateState.lastMessage != null && !updateState.isError -> updateState.lastMessage
                                    updateState.isError -> "Couldn't update right now"
                                    else -> "Refresh site support"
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text("YoutubeDl-Boom-Lite 1.0.24", style = MaterialTheme.typography.titleSmall)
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
                                            imageVector = PawDLIcons.ContentCopy,
                                            contentDescription = "Copy engine error log",
                                            tint = StatusError,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    if (engineInitState.stackTrace.isNotBlank()) {
                                        IconButton(onClick = { showEngineStack = !showEngineStack }) {
                                            Icon(
                                                imageVector = if (showEngineStack) PawDLIcons.ExpandLess else PawDLIcons.ExpandMore,
                                                contentDescription = "Toggle error stack trace",
                                                tint = StatusError,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    IconButton(onClick = onRetryEngineInit) {
                                        Icon(
                                            imageVector = PawDLIcons.Refresh,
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

                GroupedSurfaceItem(index = 1, count = 2) {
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
            }
        }
    }
}

@Composable
internal fun DirectorySettingsPage(
    settings: PawDLSettings,
    shareCacheSizeBytes: Long,
    onSplitSubfoldersChange: (Boolean) -> Unit,
    onSortFilesIntoSubfoldersChange: (Boolean) -> Unit,
    onFilenameTemplateChange: (String) -> Unit,
    onClearShareCache: () -> Unit
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val expert = settings.expertMode
    var filenameDraft by remember(settings.filenameTemplate) { mutableStateOf(settings.filenameTemplate) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        GroupedSurfaceItem(index = 0, count = 4) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Save folder", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = when {
                            settings.sortFilesIntoSubfolders -> "Pictures/PawDL & Downloads/PawDL/…"
                            settings.splitAudioVideoSubfolders -> "Downloads/PawDL/Audio & Video"
                            else -> "Downloads/PawDL"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                ExpressiveTonalButton(
                    onClick = { openDownloadsFolder(context) },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("open_downloads_button"),
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = PawDLIcons.DirectoryOpen,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Open", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        GroupedSurfaceItem(index = 1, count = 4) {
            SettingsSwitchRow(
                title = "Sort files into category folders",
                subtitle = "Pictures/PawDL for images; Videos, Audio, APKs & Files in Downloads/PawDL",
                checked = settings.sortFilesIntoSubfolders,
                onCheckedChange = onSortFilesIntoSubfoldersChange,
                testTag = "toggle_sort_files_subfolders"
            )
        }

        GroupedSurfaceItem(index = 2, count = 4) {
            SettingsSwitchRow(
                title = "Sort into Audio & Video folders",
                subtitle = "Keep audio files in PawDL/Audio and videos in PawDL/Video",
                checked = settings.splitAudioVideoSubfolders,
                onCheckedChange = onSplitSubfoldersChange,
                testTag = "toggle_split_subfolders"
            )
        }

        GroupedSurfaceItem(index = 3, count = 4) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Share cache", style = MaterialTheme.typography.titleSmall)
                    val formatted = ParsedMediaFormat.formatBytes(shareCacheSizeBytes) ?: "0 KB"
                    Text(
                        text = "$formatted temporary files (auto-cleared after 24h)",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                ExpressiveTonalButton(
                    onClick = onClearShareCache,
                    enabled = shareCacheSizeBytes > 0L,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("clear_share_cache_button"),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = PawDLIcons.CleaningServices,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Clear", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        GroupedSurfaceItem(index = 0, count = 1) {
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
                        text = if (expert) "Output template" else "File name",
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
}

@Composable
internal fun FormatSettingsPage(
    settings: PawDLSettings,
    onDefaultPresetChange: (FormatPreset) -> Unit,
    onEmbedMetadataChange: (Boolean) -> Unit,
    onSubtitlesEnabledChange: (Boolean) -> Unit,
    onSubtitleLanguageChange: (String) -> Unit
) {
    val expert = settings.expertMode
    var subLangDraft by remember(settings.subtitleLanguage) { mutableStateOf(settings.subtitleLanguage) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        GroupedSurfaceItem(index = 0, count = 1) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Default format", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "Pre-selected when opening Home or sharing a link",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FormatChipRow(
                    selectedPreset = FormatPreset.fromId(settings.defaultFormatPresetId),
                    onSelect = onDefaultPresetChange,
                    expertMode = expert
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            SectionHeader(title = "Post-processing")
            GroupedSurfaceItem(index = 0, count = 2) {
                SettingsSwitchRow(
                    title = if (expert) "Embed metadata & thumbnail" else "Embed tags & cover",
                    subtitle = if (expert) "FFmpeg metadata and cover art" else "Add title and artwork",
                    checked = settings.embedMetadataAndThumbnail,
                    onCheckedChange = onEmbedMetadataChange,
                    testTag = "toggle_embed_metadata"
                )
            }

            GroupedSurfaceItem(index = 1, count = 2) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsSwitchRow(
                        title = if (expert) "Download & embed subtitles" else "Include subtitles",
                        subtitle = if (expert) {
                            "Manual and auto captions via FFmpeg"
                        } else {
                            "Save captions when available"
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
        }
    }
}

@Composable
internal fun NetworkSettingsPage(
    settings: PawDLSettings,
    cookieStatuses: Map<CookieDomain, CookieFileStatus>,
    onWifiOnlyDownloadsChange: (Boolean) -> Unit,
    onMaxParallelDownloadsChange: (Int) -> Unit,
    onSpeedLimitKbpsChange: (Int) -> Unit,
    onAutoRetryChange: (Boolean) -> Unit,
    onStripTrackingChange: (Boolean) -> Unit,
    onAria2cChange: (Boolean) -> Unit,
    onJsRuntimeEnabledChange: (Boolean) -> Unit,
    onJsRuntimeTypeChange: (JsRuntimeType) -> Unit,
    onJsRuntimePathChange: (String) -> Unit,
    onCookiesEnabledChange: (Boolean) -> Unit,
    onCookieDomainToggle: (CookieDomain, Boolean) -> Unit,
    onImportCookieFile: (CookieDomain, Uri) -> Unit,
    onClearCookieFile: (CookieDomain) -> Unit
) {
    val expert = settings.expertMode
    val haptics = LocalHapticFeedback.current
    var jsPathDraft by remember(settings.jsRuntimePath) { mutableStateOf(settings.jsRuntimePath) }
    var customSpeedDraft by remember(settings.speedLimitKbps) {
        mutableStateOf(if (settings.speedLimitKbps > 0) settings.speedLimitKbps.toString() else "")
    }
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

    val speedPresets = remember {
        listOf(
            "Unlimited" to 0,
            "512 KB/s" to 512,
            "1 MB/s" to 1024,
            "2 MB/s" to 2048,
            "5 MB/s" to 5120
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val baseCount = if (expert) 4 else 3
            GroupedSurfaceItem(index = 0, count = baseCount) {
                SettingsSwitchRow(
                    title = "Wi-Fi only downloads",
                    subtitle = "Pause queue on metered mobile data",
                    checked = settings.wifiOnlyDownloads,
                    onCheckedChange = onWifiOnlyDownloadsChange,
                    testTag = "toggle_wifi_only"
                )
            }
            GroupedSurfaceItem(index = 1, count = baseCount) {
                SettingsSwitchRow(
                    title = "Auto-retry",
                    subtitle = "Retry twice on dropped connections",
                    checked = settings.autoRetryEnabled,
                    onCheckedChange = onAutoRetryChange,
                    testTag = "toggle_auto_retry"
                )
            }
            GroupedSurfaceItem(index = 2, count = baseCount) {
                SettingsSwitchRow(
                    title = "Clean link tags",
                    subtitle = if (expert) "Strip igsh, si, utm_*, fbclid" else "Remove tracking tags",
                    checked = settings.stripTrackingParams,
                    onCheckedChange = onStripTrackingChange,
                    testTag = "toggle_strip_tracking"
                )
            }
            if (expert) {
                GroupedSurfaceItem(index = 3, count = baseCount) {
                    SettingsSwitchRow(
                        title = "aria2c",
                        subtitle = "Multi-connection downloads",
                        checked = settings.aria2cEnabled,
                        onCheckedChange = onAria2cChange,
                        testTag = "toggle_aria2c"
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            SectionHeader(title = "Queue & speed")
            GroupedSurfaceItem(index = 0, count = 2) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Simultaneous downloads", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "How many items can run at the same time",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    ExpressiveSegmentedRow(
                        items = listOf(1, 2, 3, 4),
                        selectedItem = settings.maxParallelDownloads.coerceIn(1, 4),
                        labelFor = { it.toString() },
                        onSelect = onMaxParallelDownloadsChange,
                        testTagPrefix = "max_parallel"
                    )
                }
            }
            GroupedSurfaceItem(index = 1, count = 2) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Speed limit", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = if (settings.speedLimitKbps <= 0) {
                            "No cap on direct file downloads"
                        } else {
                            "Capped at ${settings.speedLimitKbps} KB/s for direct files"
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        speedPresets.forEach { (label, kbps) ->
                            val selected = settings.speedLimitKbps == kbps
                            val bgColor by animateColorAsState(
                                targetValue = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                animationSpec = PawDLMotion.effectsFast(),
                                label = "speed_bg"
                            )
                            val fgColor by animateColorAsState(
                                targetValue = if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                animationSpec = PawDLMotion.effectsFast(),
                                label = "speed_fg"
                            )
                            Surface(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    customSpeedDraft = if (kbps > 0) kbps.toString() else ""
                                    onSpeedLimitKbpsChange(kbps)
                                },
                                shape = RoundedCornerShape(if (selected) 20.dp else 12.dp),
                                color = bgColor,
                                contentColor = fgColor,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("speed_preset_$kbps")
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
                            value = customSpeedDraft,
                            onValueChange = { raw ->
                                val digits = raw.filter { it.isDigit() }.take(7)
                                customSpeedDraft = digits
                                onSpeedLimitKbpsChange(digits.toIntOrNull() ?: 0)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .testTag("custom_speed_limit_input"),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            label = { Text("Custom limit (KB/s, 0 = unlimited)") },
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

        AnimatedVisibility(
            visible = expert,
            enter = expandVertically(PawDLMotion.spatialDefault()) + fadeIn(PawDLMotion.effectsDefault()),
            exit = shrinkVertically(PawDLMotion.spatialDefault()) + fadeOut(PawDLMotion.effectsFast())
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SectionHeader(title = "External JS Runtime")
                    GroupedSurfaceItem(index = 0, count = 1) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            SettingsSwitchRow(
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
                                imageVector = PawDLIcons.WarningAmber,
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
                            SettingsSwitchRow(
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
                                                    imageVector = PawDLIcons.Cookie,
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
                                                    imageVector = PawDLIcons.UploadFile,
                                                    contentDescription = "Import ${domain.label} cookies"
                                                )
                                            }
                                            if (hasFile) {
                                                IconButton(
                                                    onClick = { onClearCookieFile(domain) },
                                                    modifier = Modifier.testTag("clear_cookie_${domain.domainKey}")
                                                ) {
                                                    Icon(
                                                        imageVector = PawDLIcons.DeleteOutline,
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
        }
    }
}

@Composable
internal fun BrowserSettingsPage(
    settings: PawDLSettings,
    adBlockRuleCount: Int,
    blocklistUpdateState: BlocklistUpdateUiState,
    onAdBlockEnabledChange: (Boolean) -> Unit,
    onMediaDetectorEnabledChange: (Boolean) -> Unit,
    onBlockPopupsChange: (Boolean) -> Unit,
    onDesktopSiteDefaultChange: (Boolean) -> Unit,
    onBrowserSearchEngineChange: (BrowserSearchEngine) -> Unit,
    onRemoveAllowlistedHost: (String) -> Unit,
    onClearAllowlist: () -> Unit,
    onCustomBlocklistUrlChange: (String) -> Unit,
    onUpdateCustomBlocklist: (String) -> Unit,
    onClearCustomBlocklist: () -> Unit
) {
    val expert = settings.expertMode
    var blocklistUrlDraft by remember(settings.customBlocklistUrl) {
        mutableStateOf(settings.customBlocklistUrl)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            GroupedSurfaceItem(index = 0, count = 4) {
                SettingsSwitchRow(
                    title = "Ad blocker",
                    subtitle = if (expert && adBlockRuleCount > 0) {
                        "$adBlockRuleCount blocked hosts active"
                    } else {
                        "Block ads, trackers & analytics"
                    },
                    checked = settings.adBlockEnabled,
                    onCheckedChange = onAdBlockEnabledChange,
                    testTag = "toggle_adblock"
                )
            }
            GroupedSurfaceItem(index = 1, count = 4) {
                SettingsSwitchRow(
                    title = "Live media detector",
                    subtitle = "Find videos, audio & images while browsing",
                    checked = settings.mediaDetectorEnabled,
                    onCheckedChange = onMediaDetectorEnabledChange,
                    testTag = "toggle_media_detector"
                )
            }
            GroupedSurfaceItem(index = 2, count = 4) {
                SettingsSwitchRow(
                    title = "Block popups",
                    subtitle = "Prevent sites from opening new windows",
                    checked = settings.blockPopups,
                    onCheckedChange = onBlockPopupsChange,
                    testTag = "toggle_block_popups"
                )
            }
            GroupedSurfaceItem(index = 3, count = 4) {
                SettingsSwitchRow(
                    title = "Desktop site by default",
                    subtitle = "Request desktop pages in the browser",
                    checked = settings.desktopSiteDefault,
                    onCheckedChange = onDesktopSiteDefaultChange,
                    testTag = "toggle_desktop_site_default"
                )
            }
        }

        GroupedSurfaceItem(index = 0, count = 1) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Search engine", style = MaterialTheme.typography.titleSmall)
                ExpressiveSegmentedRow(
                    items = BrowserSearchEngine.entries,
                    selectedItem = settings.browserSearchEngine,
                    labelFor = { it.label },
                    onSelect = onBrowserSearchEngineChange,
                    testTagPrefix = "search_engine"
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            SectionHeader(title = "Allowlisted sites")
            val allowlist = remember(settings.adBlockAllowlist) {
                settings.adBlockAllowlist.sorted()
            }
            GroupedSurfaceItem(index = 0, count = 1) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (allowlist.isEmpty()) {
                        Text(
                            text = "No paused sites yet. Tap the shield icon in the browser to pause ad blocking for a site.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        allowlist.forEach { host ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = host,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { onRemoveAllowlistedHost(host) },
                                    modifier = Modifier.testTag("remove_allowlist_$host")
                                ) {
                                    Icon(
                                        imageVector = PawDLIcons.Close,
                                        contentDescription = "Resume ad block for $host",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = onClearAllowlist,
                                modifier = Modifier.testTag("clear_allowlist_button")
                            ) {
                                Text("Clear all")
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = expert,
            enter = expandVertically(PawDLMotion.spatialDefault()) + fadeIn(PawDLMotion.effectsDefault()),
            exit = shrinkVertically(PawDLMotion.spatialDefault()) + fadeOut(PawDLMotion.effectsFast())
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SectionHeader(title = "Custom blocklist")
                GroupedSurfaceItem(index = 0, count = 1) {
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
                            Text("Hosts file URL", style = MaterialTheme.typography.titleSmall)
                            StatusPill("$adBlockRuleCount rules", MaterialTheme.colorScheme.primary)
                        }
                        TextField(
                            value = blocklistUrlDraft,
                            onValueChange = {
                                blocklistUrlDraft = it
                                onCustomBlocklistUrlChange(it)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .testTag("custom_blocklist_url_input"),
                            singleLine = true,
                            label = { Text("HTTPS blocklist URL") },
                            placeholder = { Text("https://example.com/hosts.txt") },
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent
                            )
                        )
                        if (blocklistUpdateState.message != null) {
                            Text(
                                text = blocklistUpdateState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (blocklistUpdateState.isError) {
                                    StatusError
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = {
                                    blocklistUrlDraft = ""
                                    onCustomBlocklistUrlChange("")
                                    onClearCustomBlocklist()
                                },
                                enabled = !blocklistUpdateState.isUpdating,
                                modifier = Modifier.testTag("reset_blocklist_button")
                            ) {
                                Text("Reset")
                            }
                            ExpressiveTonalButton(
                                onClick = { onUpdateCustomBlocklist(blocklistUrlDraft.trim()) },
                                enabled = !blocklistUpdateState.isUpdating && blocklistUrlDraft.isNotBlank(),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("update_blocklist_button"),
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                if (blocklistUpdateState.isUpdating) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Text("Update", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun CustomCommandSettingsPage(
    settings: PawDLSettings,
    onCustomCommandFlagsChange: (String) -> Unit
) {
    var draft by remember(settings.customCommandFlags) { mutableStateOf(settings.customCommandFlags) }
    val parsedTokens = remember(draft) { YoutubeDlEngine.tokenizeCliFlags(draft) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        GroupedSurfaceItem(index = 0, count = 2) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = PawDLIcons.WarningAmber,
                    contentDescription = null,
                    tint = StatusWarning,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Flags are passed directly to yt-dlp after PawDL's built-in options. Conflicting flags can break downloads.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusWarning
                )
            }
        }

        GroupedSurfaceItem(index = 1, count = 2) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Extra yt-dlp flags", style = MaterialTheme.typography.titleSmall)
                TextField(
                    value = draft,
                    onValueChange = {
                        draft = it
                        onCustomCommandFlagsChange(it)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .testTag("custom_command_flags_input"),
                    minLines = 3,
                    maxLines = 6,
                    placeholder = { Text("--limit-rate 2M --sleep-interval 1") },
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (parsedTokens.isEmpty()) {
                            "0 arguments parsed"
                        } else {
                            "${parsedTokens.size} argument${if (parsedTokens.size == 1) "" else "s"} parsed"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (draft.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                draft = ""
                                onCustomCommandFlagsChange("")
                            },
                            modifier = Modifier.testTag("clear_custom_flags_button")
                        ) {
                            Text(stringResource(R.string.action_clear))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AppearanceSettingsPage(
    settings: PawDLSettings,
    onThemeModeChange: (ThemeMode) -> Unit,
    onAmoledChange: (Boolean) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit
) {
    val hasDynamic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val count = if (hasDynamic) 3 else 2

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        GroupedSurfaceItem(index = 0, count = count) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Theme", style = MaterialTheme.typography.titleSmall)
                ExpressiveSegmentedRow(
                    items = listOf(ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK),
                    selectedItem = settings.themeMode,
                    labelFor = { it.label },
                    onSelect = onThemeModeChange,
                    testTagPrefix = "theme"
                )
            }
        }
        GroupedSurfaceItem(index = 1, count = count) {
            SettingsSwitchRow(
                title = "AMOLED black",
                subtitle = "True #000000 in dark mode",
                checked = settings.amoledBlack,
                onCheckedChange = onAmoledChange,
                testTag = "toggle_amoled"
            )
        }
        if (hasDynamic) {
            GroupedSurfaceItem(index = 2, count = count) {
                SettingsSwitchRow(
                    title = "Material You colors",
                    subtitle = "Match wallpaper palette",
                    checked = settings.dynamicColor,
                    onCheckedChange = onDynamicColorChange,
                    testTag = "toggle_dynamic_color"
                )
            }
        }
    }
}

@Composable
internal fun InterfaceSettingsPage(
    settings: PawDLSettings,
    onClipboardAutoDetectChange: (Boolean) -> Unit,
    onAutoFetchOnPasteChange: (Boolean) -> Unit,
    onAutoPlayPastedLinksChange: (Boolean) -> Unit,
    onStartPreviewMutedChange: (Boolean) -> Unit,
    onDefaultBotFallbackChange: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        GroupedSurfaceItem(index = 0, count = 5) {
            SettingsSwitchRow(
                title = "Detect copied links",
                subtitle = "Suggest clipboard URLs on Home",
                checked = settings.clipboardAutoDetect,
                onCheckedChange = onClipboardAutoDetectChange,
                testTag = "toggle_clipboard_detect"
            )
        }
        GroupedSurfaceItem(index = 1, count = 5) {
            SettingsSwitchRow(
                title = "Auto-fetch on paste",
                subtitle = "Load info right after pasting",
                checked = settings.autoFetchOnPaste,
                onCheckedChange = onAutoFetchOnPasteChange,
                testTag = "toggle_auto_fetch_paste"
            )
        }
        GroupedSurfaceItem(index = 2, count = 5) {
            SettingsSwitchRow(
                title = "Auto-play pasted links",
                subtitle = "Start inline preview when pasting a video URL",
                checked = settings.autoPlayPastedLinks,
                onCheckedChange = onAutoPlayPastedLinksChange,
                testTag = "toggle_autoplay_pasted"
            )
        }
        GroupedSurfaceItem(index = 3, count = 5) {
            SettingsSwitchRow(
                title = "Start preview muted",
                subtitle = "Keep inline previews silent until unmuted",
                checked = settings.startPreviewMuted,
                onCheckedChange = onStartPreviewMutedChange,
                testTag = "toggle_start_preview_muted"
            )
        }
        GroupedSurfaceItem(index = 4, count = 5) {
            SettingsSwitchRow(
                title = "Bot fallback",
                subtitle = "Instagram & PawGram only",
                checked = settings.defaultBotFallback,
                onCheckedChange = onDefaultBotFallbackChange,
                testTag = "toggle_bot_fallback"
            )
        }
    }
}

@Composable
internal fun AboutSettingsPage(
    settings: PawDLSettings,
    appReleaseState: AppReleaseCheckUiState,
    onCheckAppUpdate: () -> Unit,
    onOpenLink: (String) -> Unit
) {
    val expert = settings.expertMode

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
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
                                text = stringResource(R.string.about_org_line),
                                style = MaterialTheme.typography.titleMedium
                            )
                            val releaseStatusText = when {
                                appReleaseState.isError && !expert -> "Couldn't check for updates"
                                appReleaseState.message != null -> appReleaseState.message
                                expert -> "v${BuildConfig.VERSION_NAME} · skykoderhere/PawDL"
                                else -> "v${BuildConfig.VERSION_NAME}"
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
                                text = "Check updates",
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
                    text = stringResource(R.string.about_scope_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.about_license_notice),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun SettingsSwitchRow(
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
                            imageVector = if (isOn) PawDLIcons.Check else PawDLIcons.Close,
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
                imageVector = PawDLIcons.OpenInNew,
                contentDescription = null,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

private fun openDownloadsFolder(context: Context) {
    val downloadIntent = Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val started = runCatching { context.startActivity(downloadIntent) }.isSuccess
    if (!started) {
        Toast.makeText(context, "Open your Files app at Downloads/PawDL", Toast.LENGTH_SHORT).show()
    }
}
