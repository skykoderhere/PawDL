package meow.pawdl.pawjects.ui.screens

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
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
import meow.pawdl.pawjects.ui.components.SectionHeader
import meow.pawdl.pawjects.ui.components.StatusPill
import meow.pawdl.pawjects.ui.components.TonalPanel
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BrandMarkHeader(subtitle = "v${BuildConfig.VERSION_NAME}")

            // --- ENGINE ---
            SectionHeader(title = stringResource(R.string.settings_engine_section))
            TonalPanel(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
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

                    if (engineInitState is EngineInitState.Failed && showEngineStack && engineInitState.stackTrace.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 140.dp)
                                .verticalScroll(rememberScrollState())
                                .horizontalScroll(rememberScrollState())
                        ) {
                            Text(
                                text = engineInitState.stackTrace,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        EngineUpdateChannel.entries.forEachIndexed { index, channel ->
                            SegmentedButton(
                                selected = settings.updateChannel == channel,
                                onClick = { onUpdateChannelChange(channel) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = EngineUpdateChannel.entries.size
                                ),
                                modifier = Modifier.testTag("channel_${channel.name.lowercase()}")
                            ) {
                                Text(channel.label)
                            }
                        }
                    }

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
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = onUpdateEngine,
                            enabled = !updateState.isUpdating && engineInitState is EngineInitState.Ready,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("update_engine_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        ) {
                            if (updateState.isUpdating) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Text(stringResource(R.string.action_update_engine))
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    SwitchRow(
                        title = "Enable aria2c acceleration",
                        subtitle = "Multi-connection downloads using bundled aria2c",
                        checked = settings.aria2cEnabled,
                        onCheckedChange = onAria2cChange,
                        testTag = "toggle_aria2c"
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    SwitchRow(
                        title = "Auto-retry on network drops",
                        subtitle = "Up to 2 retries with backoff for transient errors",
                        checked = settings.autoRetryEnabled,
                        onCheckedChange = onAutoRetryChange,
                        testTag = "toggle_auto_retry"
                    )
                }
            }

            // --- DOWNLOADS & POST-PROCESSING ---
            SectionHeader(title = "Downloads & Post-Processing")
            TonalPanel(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SwitchRow(
                        title = "Embed metadata & cover thumbnail",
                        subtitle = "Tag title/artist and embed thumbnail via FFmpeg",
                        checked = settings.embedMetadataAndThumbnail,
                        onCheckedChange = onEmbedMetadataChange,
                        testTag = "toggle_embed_metadata"
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    SwitchRow(
                        title = "Download & embed subtitles",
                        subtitle = "Include manual or auto-generated captions on videos",
                        checked = settings.subtitlesEnabled,
                        onCheckedChange = onSubtitlesEnabledChange,
                        testTag = "toggle_subtitles"
                    )

                    AnimatedVisibility(visible = settings.subtitlesEnabled) {
                        OutlinedTextField(
                            value = subLangDraft,
                            onValueChange = {
                                subLangDraft = it
                                onSubtitleLanguageChange(it)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("subtitle_language_input"),
                            singleLine = true,
                            label = { Text("Subtitle language code") },
                            placeholder = { Text("en, en.*, or all") },
                            shape = RoundedCornerShape(10.dp)
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Filename template", style = MaterialTheme.typography.bodyLarge)
                            if (filenameDraft != FilenameTemplates.DEFAULT) {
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
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilenameTemplates.PRESETS.forEach { (label, template) ->
                                FilterChip(
                                    selected = filenameDraft == template,
                                    onClick = {
                                        filenameDraft = template
                                        onFilenameTemplateChange(template)
                                    },
                                    label = { Text(label, style = MaterialTheme.typography.labelMedium) }
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                        }
                        OutlinedTextField(
                            value = filenameDraft,
                            onValueChange = {
                                filenameDraft = it
                                onFilenameTemplateChange(it)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("filename_template_input"),
                            singleLine = true,
                            label = { Text("yt-dlp output template") },
                            shape = RoundedCornerShape(10.dp)
                        )
                    }
                }
            }

            // --- APPEARANCE ---
            SectionHeader(title = stringResource(R.string.settings_appearance_section))
            TonalPanel(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        ThemeMode.entries.forEachIndexed { index, mode ->
                            SegmentedButton(
                                selected = settings.themeMode == mode,
                                onClick = { onThemeModeChange(mode) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = ThemeMode.entries.size
                                ),
                                modifier = Modifier.testTag("theme_${mode.name.lowercase()}")
                            ) {
                                Text(mode.label)
                            }
                        }
                    }

                    SwitchRow(
                        title = "AMOLED true-black",
                        subtitle = "Pure #000000 background in dark mode",
                        checked = settings.amoledBlack,
                        onCheckedChange = onAmoledChange,
                        testTag = "toggle_amoled"
                    )

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SwitchRow(
                            title = "Material You dynamic color",
                            subtitle = "Use wallpaper Monet palette (ice-cyan when off)",
                            checked = settings.dynamicColor,
                            onCheckedChange = onDynamicColorChange,
                            testTag = "toggle_dynamic_color"
                        )
                    }
                }
            }

            // --- LINKS & FALLBACK ---
            SectionHeader(title = stringResource(R.string.settings_privacy_section))
            TonalPanel(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SwitchRow(
                        title = "Auto-fetch info on Paste",
                        subtitle = "Run Fetch Info immediately after tapping Paste",
                        checked = settings.autoFetchOnPaste,
                        onCheckedChange = onAutoFetchOnPasteChange,
                        testTag = "toggle_auto_fetch_paste"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SwitchRow(
                        title = "Strip tracking parameters",
                        subtitle = "Remove igsh, si, utm_*, fbclid from links",
                        checked = settings.stripTrackingParams,
                        onCheckedChange = onStripTrackingChange,
                        testTag = "toggle_strip_tracking"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SwitchRow(
                        title = "Default @PawDownloaderRobot fallback",
                        subtitle = "Redirect to Telegram bot if local engine is offline",
                        checked = settings.defaultBotFallback,
                        onCheckedChange = onDefaultBotFallbackChange,
                        testTag = "toggle_bot_fallback"
                    )
                }
            }

            // --- EXTERNAL JS RUNTIME ---
            SectionHeader(title = stringResource(R.string.settings_js_runtime_section))
            TonalPanel(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SwitchRow(
                        title = "Enable --js-runtimes hook",
                        subtitle = "Optional binary path for YouTube yt-dlp-ejs support",
                        checked = settings.jsRuntimeEnabled,
                        onCheckedChange = onJsRuntimeEnabledChange,
                        testTag = "toggle_js_runtime"
                    )

                    AnimatedVisibility(visible = settings.jsRuntimeEnabled) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                JsRuntimeType.entries.forEach { runtime ->
                                    FilterChip(
                                        selected = settings.jsRuntimeType == runtime,
                                        onClick = { onJsRuntimeTypeChange(runtime) },
                                        label = { Text(runtime.label) }
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = jsPathDraft,
                                onValueChange = {
                                    jsPathDraft = it
                                    onJsRuntimePathChange(it)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("js_runtime_path_input"),
                                singleLine = true,
                                label = { Text("Runtime binary path") },
                                placeholder = { Text("/data/data/.../deno") },
                                shape = RoundedCornerShape(10.dp)
                            )
                        }
                    }
                }
            }

            // --- PER-DOMAIN COOKIES ---
            SectionHeader(title = stringResource(R.string.settings_cookies_section))
            TonalPanel(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TonalPanel(
                        borderColor = StatusWarning.copy(alpha = 0.4f),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = StatusWarning,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.settings_cookies_warning),
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusWarning
                            )
                        }
                    }

                    SwitchRow(
                        title = "Enable session cookies",
                        subtitle = "Off by default · stored privately in app files",
                        checked = settings.cookiesEnabled,
                        onCheckedChange = onCookiesEnabledChange,
                        testTag = "toggle_cookies_enabled"
                    )

                    AnimatedVisibility(visible = settings.cookiesEnabled) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            CookieDomain.entries.forEach { domain ->
                                val status = cookieStatuses[domain]
                                val hasFile = status?.exists == true
                                val domainEnabled = domain.domainKey in settings.enabledCookieDomains
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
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
                                            Text(domain.label, style = MaterialTheme.typography.bodyMedium)
                                            Text(
                                                text = if (hasFile) {
                                                    "${status.sizeBytes} B imported"
                                                } else {
                                                    "No cookies.txt"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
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

            // --- ABOUT & APP UPDATES ---
            SectionHeader(title = stringResource(R.string.settings_about_section))
            TonalPanel(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.about_org_line),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = appReleaseState.message ?: "Installed: v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (appReleaseState.isError) {
                                    StatusError
                                } else if (appReleaseState.availableRelease != null) {
                                    StatusSuccess
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = onCheckAppUpdate,
                            enabled = !appReleaseState.isChecking,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("check_app_update_button")
                        ) {
                            if (appReleaseState.isChecking) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Text("Check APK")
                            }
                        }
                    }

                    appReleaseState.availableRelease?.let { release ->
                        TonalPanel(
                            borderColor = StatusSuccess.copy(alpha = 0.45f),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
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
                                    Button(
                                        onClick = { onOpenLink(release.preferredApkUrl ?: release.htmlUrl) },
                                        modifier = Modifier.height(48.dp),
                                        shape = RoundedCornerShape(10.dp)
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

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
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
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        text = stringResource(R.string.about_license_notice),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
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
