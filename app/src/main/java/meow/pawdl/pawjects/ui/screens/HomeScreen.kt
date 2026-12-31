package meow.pawdl.pawjects.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import meow.pawdl.pawjects.EngineInitState
import meow.pawdl.pawjects.R
import meow.pawdl.pawjects.data.local.FileCategory
import meow.pawdl.pawjects.engine.FormatPreset
import meow.pawdl.pawjects.engine.HttpRangeDownloader
import meow.pawdl.pawjects.engine.MediaPreviewInfo
import meow.pawdl.pawjects.engine.ParsedMediaFormat
import meow.pawdl.pawjects.ui.DirectFilePreviewState
import meow.pawdl.pawjects.ui.HomeUiState
import meow.pawdl.pawjects.ui.InfoFetchState
import meow.pawdl.pawjects.ui.ShareFileUiState
import meow.pawdl.pawjects.ui.components.AdvancedFormatsPicker
import meow.pawdl.pawjects.ui.components.BotHandoffChip
import meow.pawdl.pawjects.ui.components.BrandMarkHeader
import meow.pawdl.pawjects.ui.components.ExpressiveButton
import meow.pawdl.pawjects.ui.components.ExpressiveTonalButton
import meow.pawdl.pawjects.ui.components.FormatChipRow
import meow.pawdl.pawjects.ui.components.InlinePreviewPlayer
import meow.pawdl.pawjects.ui.components.PlatformTag
import meow.pawdl.pawjects.ui.components.PreviewFallbackBanner
import meow.pawdl.pawjects.ui.components.SectionHeader
import meow.pawdl.pawjects.ui.components.StatusPill
import meow.pawdl.pawjects.ui.components.TonalPanel
import meow.pawdl.pawjects.ui.theme.PawDLIcons
import meow.pawdl.pawjects.ui.theme.PawDLMotion
import meow.pawdl.pawjects.ui.theme.StatusError
import meow.pawdl.pawjects.ui.theme.StatusSuccess
import meow.pawdl.pawjects.ui.theme.StatusWarning
import meow.pawdl.pawjects.util.UrlUtils

@Composable
fun HomeScreen(
    state: HomeUiState,
    engineInitState: EngineInitState,
    shareFileState: ShareFileUiState,
    expertMode: Boolean,
    autoPlayPastedLinks: Boolean,
    autoFetchOnPaste: Boolean,
    startPreviewMuted: Boolean,
    isActiveScreen: Boolean,
    previewPauseSignal: Int,
    onUrlChange: (String) -> Unit,
    onPaste: () -> Unit,
    onClearUrl: () -> Unit,
    onUseClipboardUrl: () -> Unit,
    onDismissClipboardHint: () -> Unit,
    onFetchInfo: () -> Unit,
    onSelectPreset: (FormatPreset) -> Unit,
    onSelectCustomFormat: (ParsedMediaFormat?) -> Unit,
    onDownload: () -> Unit,
    onShareFile: () -> Unit,
    onCancelShareFile: () -> Unit,
    onSendToBot: (String) -> Unit,
    onShareToTelegram: (String) -> Unit,
    onOpenInBrowser: (String) -> Unit = {},
    onExpectedSha256Change: (String) -> Unit = {},
    onRetryEngineInit: () -> Unit,
    onCopyEngineLog: (summary: String, stackTrace: String, abiList: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    val haptics = LocalHapticFeedback.current
    val inputUrl = UrlUtils.extractFirstUrl(state.urlInput)
    val detectedPlatform = inputUrl?.let { UrlUtils.detectPlatform(it) }
    val hasNonBotUrl = inputUrl != null && !UrlUtils.isInstagramOrPawGramUrl(inputUrl)
    val directFileReady = state.directFileState as? DirectFilePreviewState.Ready
    val ctaFormatLabel = if (directFileReady != null) {
        directFileReady.file.mediaKind.label
    } else if (expertMode) {
        state.selectedCustomFormat?.displayTitle ?: state.selectedPreset.label
    } else {
        state.selectedPreset.label
    }
    var showErrorDetails by remember { mutableStateOf(false) }
    var previousInput by remember { mutableStateOf(state.urlInput) }
    var pendingPastedUrl by remember { mutableStateOf<String?>(null) }
    var lastAutoFetchedUrl by remember { mutableStateOf<String?>(null) }

    // Detect pasted multi-char URL jump inside the TextField (debounced 350ms, schema-filtered)
    LaunchedEffect(state.urlInput) {
        val current = state.urlInput
        val prev = previousInput
        previousInput = current
        if (current.isBlank()) {
            pendingPastedUrl = null
            lastAutoFetchedUrl = null
            return@LaunchedEffect
        }
        val lengthJump = current.length - prev.length
        if ((autoPlayPastedLinks || autoFetchOnPaste) && lengthJump >= 10) {
            val validUrl = UrlUtils.extractFirstUrl(current)
            if (validUrl != null && validUrl != lastAutoFetchedUrl) {
                pendingPastedUrl = validUrl
            }
        }
    }

    LaunchedEffect(pendingPastedUrl, state.infoState) {
        val candidate = pendingPastedUrl ?: return@LaunchedEffect
        if (state.infoState is InfoFetchState.Loading ||
            (state.infoState is InfoFetchState.Loaded && state.infoState.info.url == candidate)
        ) {
            pendingPastedUrl = null
            return@LaunchedEffect
        }
        delay(350L)
        if (UrlUtils.extractFirstUrl(state.urlInput) == candidate && candidate != lastAutoFetchedUrl) {
            lastAutoFetchedUrl = candidate
            pendingPastedUrl = null
            onFetchInfo()
        }
    }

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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header adapts cleanly to Expert mode
            BrandMarkHeader(
                title = "PawDownloader",
                subtitle = if (expertMode) "by Pawjects" else null,
                titleStyle = MaterialTheme.typography.headlineSmall.copy(
                    fontSize = 21.sp,
                    fontWeight = FontWeight.ExtraBold
                ),
                subtitleBelow = true,
                leading = {
                    Image(
                        painter = painterResource(R.drawable.pawdl_logo_mark),
                        contentDescription = "PawDL logo",
                        colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onBackground),
                        modifier = Modifier.size(28.dp)
                    )
                },
                trailing = {
                    if (expertMode) {
                        when (engineInitState) {
                            is EngineInitState.Initializing -> StatusPill("Engine init", StatusWarning)
                            is EngineInitState.Ready -> StatusPill(
                                text = engineInitState.version?.let { "yt-dlp $it" } ?: "Engine ready",
                                color = StatusSuccess
                            )
                            is EngineInitState.Failed -> StatusPill("Engine offline", StatusError)
                        }
                    } else if (engineInitState is EngineInitState.Failed) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(StatusError)
                            )
                            Text(
                                text = "Offline",
                                style = MaterialTheme.typography.labelSmall,
                                color = StatusError
                            )
                        }
                    }
                }
            )

            // Offline / diagnostic card
            AnimatedVisibility(
                visible = engineInitState is EngineInitState.Failed,
                enter = fadeIn(PawDLMotion.effectsDefault()) + expandVertically(PawDLMotion.spatialDefault()),
                exit = fadeOut(PawDLMotion.effectsFast()) + shrinkVertically(PawDLMotion.spatialDefault())
            ) {
                val failed = engineInitState as? EngineInitState.Failed ?: return@AnimatedVisibility
                TonalPanel(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (expertMode) {
                                        failed.summary
                                    } else {
                                        "Couldn't start downloader"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StatusError,
                                    maxLines = if (expertMode) 4 else 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (expertMode && failed.abiList.isNotBlank()) {
                                    Text(
                                        text = "ABIs: ${failed.abiList}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (expertMode) {
                                    IconButton(
                                        onClick = {
                                            onCopyEngineLog(failed.summary, failed.stackTrace, failed.abiList)
                                        },
                                        modifier = Modifier.testTag("copy_engine_log_home")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentCopy,
                                            contentDescription = "Copy log",
                                            tint = StatusError,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    if (failed.stackTrace.isNotBlank()) {
                                        IconButton(onClick = { showErrorDetails = !showErrorDetails }) {
                                            Icon(
                                                imageVector = if (showErrorDetails) {
                                                    Icons.Rounded.ExpandLess
                                                } else {
                                                    Icons.Rounded.ExpandMore
                                                },
                                                contentDescription = "Toggle details",
                                                tint = StatusError,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = onRetryEngineInit,
                                        modifier = Modifier.testTag("retry_engine_init_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = stringResource(R.string.action_retry),
                                            tint = StatusError
                                        )
                                    }
                                } else {
                                    TextButton(
                                        onClick = onRetryEngineInit,
                                        modifier = Modifier.testTag("retry_engine_init_button")
                                    ) {
                                        Text(
                                            text = stringResource(R.string.action_retry),
                                            color = StatusError,
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = expertMode && showErrorDetails && failed.stackTrace.isNotBlank(),
                            enter = fadeIn(PawDLMotion.effectsDefault()) + expandVertically(PawDLMotion.spatialDefault()),
                            exit = fadeOut(PawDLMotion.effectsFast()) + shrinkVertically(PawDLMotion.spatialDefault())
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 150.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.6f))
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

            // Clipboard detection hint
            AnimatedVisibility(
                visible = state.detectedClipboardUrl != null,
                enter = fadeIn(PawDLMotion.effectsDefault()) + expandVertically(PawDLMotion.spatialDefault()),
                exit = fadeOut(PawDLMotion.effectsFast()) + shrinkVertically(PawDLMotion.spatialDefault())
            ) {
                val clipUrl = state.detectedClipboardUrl.orEmpty()
                TonalPanel(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${stringResource(R.string.clipboard_detected_prefix)} ${UrlUtils.detectPlatform(clipUrl).label}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = clipUrl,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        TextButton(
                            onClick = onUseClipboardUrl,
                            modifier = Modifier.testTag("use_clipboard_button")
                        ) {
                            Text("Use", style = MaterialTheme.typography.labelLarge)
                        }
                        IconButton(
                            onClick = onDismissClipboardHint,
                            modifier = Modifier.testTag("dismiss_clipboard_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss clipboard link",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // URL Input card (pure tonal hierarchy, no 1dp border)
            TonalPanel(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TextField(
                        value = state.urlInput,
                        onValueChange = onUrlChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .testTag("url_input_field"),
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge,
                        placeholder = {
                            Text(
                                text = stringResource(R.string.home_url_placeholder),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Link,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        trailingIcon = {
                            if (state.urlInput.isNotBlank()) {
                                IconButton(
                                    onClick = onClearUrl,
                                    modifier = Modifier.testTag("clear_url_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear URL",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else {
                                IconButton(
                                    onClick = onPaste,
                                    modifier = Modifier.testTag("paste_url_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentPaste,
                                        contentDescription = stringResource(R.string.action_paste),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Search
                        ),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                focusManager.clearFocus()
                                onFetchInfo()
                            }
                        ),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            disabledIndicatorColor = Color.Transparent
                        ),
                        shape = RoundedCornerShape(16.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ExpressiveTonalButton(
                            onClick = onPaste,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("paste_action_button"),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentPaste,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.action_paste),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }

                        ExpressiveTonalButton(
                            onClick = {
                                focusManager.clearFocus()
                                onFetchInfo()
                            },
                            enabled = state.urlInput.isNotBlank() && state.infoState !is InfoFetchState.Loading,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("fetch_info_button"),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            if (state.infoState is InfoFetchState.Loading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.action_inspect),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }

                        if (expertMode && detectedPlatform != null) {
                            PlatformTag(label = detectedPlatform.label)
                        }
                    }
                }
            }

            // Direct-file preview card (APK, ZIP, PDF, direct MP4/JPG/etc.)
            AnimatedVisibility(
                visible = state.directFileState is DirectFilePreviewState.Ready,
                enter = fadeIn(PawDLMotion.effectsDefault()) + expandVertically(PawDLMotion.spatialDefault()),
                exit = fadeOut(PawDLMotion.effectsFast()) + shrinkVertically(PawDLMotion.spatialDefault())
            ) {
                val file = (state.directFileState as? DirectFilePreviewState.Ready)?.file ?: return@AnimatedVisibility
                TonalPanel(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = when (file.mediaKind) {
                                        FileCategory.APK -> PawDLIcons.FileApk
                                        FileCategory.IMAGE -> PawDLIcons.FileImage
                                        FileCategory.AUDIO -> PawDLIcons.FileAudioTrack
                                        FileCategory.VIDEO -> PawDLIcons.VideoFile
                                        FileCategory.FILE -> PawDLIcons.FileGeneric
                                    },
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = file.fileName,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildList {
                                        add(file.mediaKind.label)
                                        if (file.contentLength > 0L) add(HttpRangeDownloader.formatBytes(file.contentLength))
                                        if (expertMode) add(file.mimeType)
                                    }.joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (expertMode && file.acceptsRanges) {
                                StatusPill("Resumable", StatusSuccess)
                            }
                        }

                        if (expertMode) {
                            TextField(
                                value = state.expectedSha256Input,
                                onValueChange = onExpectedSha256Change,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .testTag("home_sha256_input"),
                                singleLine = true,
                                label = { Text("Expected SHA-256 (optional)") },
                                textStyle = MaterialTheme.typography.bodySmall,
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

            // Metadata preview & Expert format picker
            AnimatedVisibility(
                visible = state.infoState is InfoFetchState.Loaded || state.infoState is InfoFetchState.Error,
                enter = fadeIn(PawDLMotion.effectsDefault()) + expandVertically(PawDLMotion.spatialDefault()),
                exit = fadeOut(PawDLMotion.effectsFast()) + shrinkVertically(PawDLMotion.spatialDefault())
            ) {
                when (val infoState = state.infoState) {
                    is InfoFetchState.Loaded -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        MediaPreviewCard(
                            info = infoState.info,
                            expertMode = expertMode,
                            autoPlay = autoPlayPastedLinks,
                            startMuted = startPreviewMuted,
                            isActiveScreen = isActiveScreen,
                            pauseSignal = previewPauseSignal
                        )
                        AnimatedVisibility(
                            visible = expertMode,
                            enter = fadeIn(PawDLMotion.effectsDefault()) + expandVertically(PawDLMotion.spatialDefault()),
                            exit = fadeOut(PawDLMotion.effectsFast()) + shrinkVertically(PawDLMotion.spatialDefault())
                        ) {
                            AdvancedFormatsPicker(
                                formats = infoState.info.formats,
                                selectedFormat = state.selectedCustomFormat,
                                onSelectFormat = onSelectCustomFormat
                            )
                        }
                    }
                    is InfoFetchState.Error -> TonalPanel(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.Top) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = StatusError,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = if (expertMode) {
                                        infoState.message
                                    } else if (UrlUtils.isInstagramOrPawGramUrl(infoState.url)) {
                                        "Couldn't load details. Download directly or try @PawDownloaderRobot."
                                    } else {
                                        "Couldn't load details. You can still try downloading."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StatusError,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (UrlUtils.isInstagramOrPawGramUrl(infoState.url)) {
                                BotHandoffChip(
                                    onClick = { onSendToBot(infoState.url) },
                                    label = stringResource(R.string.action_send_bot)
                                )
                            }
                        }
                    }
                    else -> Unit
                }
            }

            // Format section (shown for social media links)
            AnimatedVisibility(
                visible = directFileReady == null,
                enter = fadeIn(PawDLMotion.effectsDefault()) + expandVertically(PawDLMotion.spatialDefault()),
                exit = fadeOut(PawDLMotion.effectsFast()) + shrinkVertically(PawDLMotion.spatialDefault())
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader(
                        title = if (expertMode && state.selectedCustomFormat != null) {
                            "FORMAT (CUSTOM)"
                        } else {
                            "FORMAT"
                        },
                        trailing = if (expertMode && state.selectedCustomFormat != null) {
                            {
                                TextButton(onClick = { onSelectCustomFormat(null) }) {
                                    Text("Reset", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        } else {
                            null
                        }
                    )
                    FormatChipRow(
                        selectedPreset = state.selectedPreset,
                        onSelect = onSelectPreset,
                        expertMode = expertMode
                    )
                }
            }

            // Primary Download + Share file (cache-only) row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExpressiveButton(
                    onClick = {
                        focusManager.clearFocus()
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onDownload()
                    },
                    enabled = state.urlInput.isNotBlank(),
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .testTag("download_primary_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${stringResource(R.string.action_download)} · $ctaFormatLabel",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                when (shareFileState) {
                    is ShareFileUiState.Preparing -> ExpressiveTonalButton(
                        onClick = onCancelShareFile,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier
                            .height(54.dp)
                            .testTag("cancel_share_file_button"),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        if (shareFileState.percent >= 0) {
                            CircularProgressIndicator(
                                progress = { shareFileState.percent / 100f },
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        val label = if (shareFileState.percent >= 0) {
                            "${shareFileState.percent}% · Cancel"
                        } else {
                            "Cancel"
                        }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFeatureSettings = "tnum"
                            ),
                            maxLines = 1
                        )
                    }
                    else -> ExpressiveTonalButton(
                        onClick = {
                            focusManager.clearFocus()
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onShareFile()
                        },
                        enabled = state.urlInput.isNotBlank(),
                        modifier = Modifier
                            .height(54.dp)
                            .testTag("share_file_button"),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Share file",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1
                        )
                    }
                }
            }

            // Telegram Bot handoff row (Instagram & PawGram only; never reads clipboard)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BotHandoffChip(
                        onClick = { onSendToBot(inputUrl.orEmpty()) },
                        label = stringResource(R.string.action_send_bot),
                        deemphasized = hasNonBotUrl
                    )
                    if (inputUrl != null) {
                        ExpressiveTonalButton(
                            onClick = { onOpenInBrowser(inputUrl) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("open_in_browser_button"),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = PawDLIcons.BrowserSelected,
                                contentDescription = "Open in Browser",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Browser", style = MaterialTheme.typography.labelMedium)
                        }
                        ExpressiveTonalButton(
                            onClick = { onShareToTelegram(inputUrl) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("share_to_telegram_button"),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = stringResource(R.string.action_share_telegram),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Share", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                Text(
                    text = stringResource(R.string.bot_scope_helper),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                    modifier = Modifier.padding(start = 6.dp)
                )
            }

            // Subtle supported sites line
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                listOf("YouTube", "Instagram", "X", "Reddit", "TikTok").forEach { site ->
                    Text(
                        text = site,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                    )
                }
            }
        }
    }
}

@Composable
fun MediaPreviewCard(
    info: MediaPreviewInfo,
    expertMode: Boolean,
    autoPlay: Boolean = true,
    startMuted: Boolean = false,
    isActiveScreen: Boolean = true,
    pauseSignal: Int = 0,
    modifier: Modifier = Modifier
) {
    TonalPanel(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            val stream = info.streamSource
            if (stream != null) {
                InlinePreviewPlayer(
                    streamSource = stream,
                    thumbnailUrl = info.thumbnailUrl,
                    title = info.title,
                    initialWidth = info.width,
                    initialHeight = info.height,
                    autoPlay = autoPlay,
                    startMuted = startMuted,
                    isActiveScreen = isActiveScreen,
                    pauseSignal = pauseSignal
                )
            } else {
                PreviewFallbackBanner(
                    thumbnailUrl = info.thumbnailUrl,
                    title = info.title
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (expertMode) {
                        PlatformTag(label = info.platformLabel)
                    }
                    UrlUtils.formatDuration(info.durationSeconds)?.let { dur ->
                        Text(
                            text = dur,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (expertMode && info.formatCount > 0) {
                        Text(
                            text = "${info.formatCount} formats",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    text = info.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (!info.uploader.isNullOrBlank()) {
                    Text(
                        text = info.uploader,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
