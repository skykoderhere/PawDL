package meow.pawdl.pawjects.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import meow.pawdl.pawjects.EngineInitState
import meow.pawdl.pawjects.PawDLApplication
import meow.pawdl.pawjects.R
import meow.pawdl.pawjects.data.local.DownloadStatus
import meow.pawdl.pawjects.data.local.DownloadTaskEntity
import meow.pawdl.pawjects.data.preferences.CookieDomain
import meow.pawdl.pawjects.data.preferences.EngineUpdateChannel
import meow.pawdl.pawjects.data.preferences.JsRuntimeType
import meow.pawdl.pawjects.data.preferences.PawDLSettings
import meow.pawdl.pawjects.data.preferences.ThemeMode
import meow.pawdl.pawjects.engine.CookieFileStatus
import meow.pawdl.pawjects.engine.EngineUpdateOutcome
import meow.pawdl.pawjects.engine.FormatPreset
import meow.pawdl.pawjects.engine.MediaPreviewInfo
import meow.pawdl.pawjects.engine.ParsedMediaFormat
import meow.pawdl.pawjects.service.DownloadService
import meow.pawdl.pawjects.util.AppReleaseInfo
import meow.pawdl.pawjects.util.AppUpdateChecker
import meow.pawdl.pawjects.util.AppUpdateResult
import meow.pawdl.pawjects.util.BotHandoffResult
import meow.pawdl.pawjects.util.ClipboardHelper
import meow.pawdl.pawjects.util.TelegramHandoff
import meow.pawdl.pawjects.util.UrlUtils
import java.util.UUID

sealed interface InfoFetchState {
    data object Idle : InfoFetchState
    data object Loading : InfoFetchState
    data class Loaded(val info: MediaPreviewInfo) : InfoFetchState
    data class Error(val message: String, val url: String) : InfoFetchState
}

data class HomeUiState(
    val urlInput: String = "",
    val selectedPreset: FormatPreset = FormatPreset.BEST_VIDEO,
    val selectedCustomFormat: ParsedMediaFormat? = null,
    val detectedClipboardUrl: String? = null,
    val infoState: InfoFetchState = InfoFetchState.Idle,
    val sharedUrlForSheet: String? = null,
    val shareSheetPreset: FormatPreset = FormatPreset.BEST_VIDEO,
    val shareSheetCustomFormat: ParsedMediaFormat? = null,
    val shareSheetInfoState: InfoFetchState = InfoFetchState.Idle
)

data class EngineUpdateUiState(
    val isUpdating: Boolean = false,
    val lastMessage: String? = null,
    val isError: Boolean = false
)

data class AppReleaseCheckUiState(
    val isChecking: Boolean = false,
    val message: String? = null,
    val isError: Boolean = false,
    val availableRelease: AppReleaseInfo? = null
)

sealed interface ShareFileUiState {
    data object Idle : ShareFileUiState
    data class Preparing(
        val taskId: String,
        val percent: Int = -1,
        val speedText: String? = null
    ) : ShareFileUiState
    data class Error(val message: String) : ShareFileUiState
}

class PawDLViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as PawDLApplication
    private val container = app.container

    val engineInitState: StateFlow<EngineInitState> = app.engineInitState

    val settings: StateFlow<PawDLSettings> = container.settingsRepository.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = PawDLSettings()
    )

    val tasks: StateFlow<List<DownloadTaskEntity>> = container.downloadRepository.allTasks.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _homeState = MutableStateFlow(HomeUiState())
    val homeState: StateFlow<HomeUiState> = _homeState.asStateFlow()

    private val _updateState = MutableStateFlow(EngineUpdateUiState())
    val updateState: StateFlow<EngineUpdateUiState> = _updateState.asStateFlow()

    private val _appReleaseState = MutableStateFlow(AppReleaseCheckUiState())
    val appReleaseState: StateFlow<AppReleaseCheckUiState> = _appReleaseState.asStateFlow()

    private val _cookieStatuses = MutableStateFlow(container.cookieStore.getAllStatuses())
    val cookieStatuses: StateFlow<Map<CookieDomain, CookieFileStatus>> = _cookieStatuses.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _shareFileState = MutableStateFlow<ShareFileUiState>(ShareFileUiState.Idle)
    val shareFileState: StateFlow<ShareFileUiState> = _shareFileState.asStateFlow()

    private val _shareCacheSizeBytes = MutableStateFlow(0L)
    val shareCacheSizeBytes: StateFlow<Long> = _shareCacheSizeBytes.asStateFlow()

    private val _pendingShareIntent = MutableStateFlow<Intent?>(null)
    val pendingShareIntent: StateFlow<Intent?> = _pendingShareIntent.asStateFlow()

    private val _previewPauseSignal = MutableStateFlow(0)
    val previewPauseSignal: StateFlow<Int> = _previewPauseSignal.asStateFlow()

    private var shareFileJob: Job? = null
    private var activeShareProcessId: String? = null
    private var activeShareTaskId: String? = null
    private var lastDismissedClipboardUrl: String? = null

    init {
        viewModelScope.launch {
            val savedPreset = FormatPreset.fromId(
                container.settingsRepository.current().defaultFormatPresetId
            )
            _homeState.value = _homeState.value.copy(
                selectedPreset = savedPreset,
                shareSheetPreset = savedPreset
            )
            refreshShareCacheSize()
        }
    }

    fun consumePendingShareIntent() {
        _pendingShareIntent.value = null
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun refreshClipboardHint() {
        viewModelScope.launch {
            val currentSettings = container.settingsRepository.current()
            if (!currentSettings.clipboardAutoDetect) {
                _homeState.value = _homeState.value.copy(detectedClipboardUrl = null)
                return@launch
            }
            val candidate = ClipboardHelper.readFirstUrl(app, currentSettings.stripTrackingParams)
            val currentInput = _homeState.value.urlInput.trim()
            val shouldShow = candidate != null &&
                candidate != lastDismissedClipboardUrl &&
                candidate != currentInput
            _homeState.value = _homeState.value.copy(
                detectedClipboardUrl = if (shouldShow) candidate else null
            )
        }
    }

    fun dismissClipboardHint() {
        lastDismissedClipboardUrl = _homeState.value.detectedClipboardUrl
        _homeState.value = _homeState.value.copy(detectedClipboardUrl = null)
    }

    fun useClipboardUrl() {
        val url = _homeState.value.detectedClipboardUrl ?: return
        viewModelScope.launch {
            val currentSettings = container.settingsRepository.current()
            val shouldFetch = currentSettings.autoFetchOnPaste || currentSettings.autoPlayPastedLinks
            _homeState.value = _homeState.value.copy(
                urlInput = url,
                detectedClipboardUrl = null,
                selectedCustomFormat = null,
                infoState = InfoFetchState.Idle
            )
            if (shouldFetch) {
                fetchInfo(url)
            }
        }
    }

    fun onUrlInputChange(value: String) {
        _homeState.value = _homeState.value.copy(
            urlInput = value,
            selectedCustomFormat = if (value != _homeState.value.urlInput) null else _homeState.value.selectedCustomFormat,
            infoState = if (value.isBlank()) InfoFetchState.Idle else _homeState.value.infoState
        )
    }

    fun pasteIntoInput() {
        viewModelScope.launch {
            val currentSettings = container.settingsRepository.current()
            val pasted = ClipboardHelper.readFirstUrl(app, currentSettings.stripTrackingParams)
            if (pasted != null) {
                _homeState.value = _homeState.value.copy(
                    urlInput = pasted,
                    detectedClipboardUrl = null,
                    selectedCustomFormat = null,
                    infoState = InfoFetchState.Idle
                )
                if (currentSettings.autoFetchOnPaste || currentSettings.autoPlayPastedLinks) {
                    fetchInfo(pasted)
                } else {
                    showMessage(app.getString(R.string.toast_link_pasted))
                }
            } else {
                showMessage("No valid link in clipboard")
            }
        }
    }

    fun clearUrlInput() {
        _homeState.value = _homeState.value.copy(
            urlInput = "",
            selectedCustomFormat = null,
            infoState = InfoFetchState.Idle
        )
        if (_shareFileState.value is ShareFileUiState.Error) {
            _shareFileState.value = ShareFileUiState.Idle
        }
    }

    fun selectPreset(preset: FormatPreset) {
        _homeState.value = _homeState.value.copy(
            selectedPreset = preset,
            selectedCustomFormat = null
        )
    }

    fun selectCustomFormat(format: ParsedMediaFormat?) {
        _homeState.value = _homeState.value.copy(selectedCustomFormat = format)
    }

    fun selectShareSheetPreset(preset: FormatPreset) {
        _homeState.value = _homeState.value.copy(
            shareSheetPreset = preset,
            shareSheetCustomFormat = null
        )
    }

    fun selectShareSheetCustomFormat(format: ParsedMediaFormat?) {
        _homeState.value = _homeState.value.copy(shareSheetCustomFormat = format)
    }

    fun handleIncomingSharedText(rawText: String?) {
        if (rawText.isNullOrBlank()) return
        viewModelScope.launch {
            val currentSettings = container.settingsRepository.current()
            val extracted = UrlUtils.prepareUrl(rawText, currentSettings.stripTrackingParams)
                ?: return@launch
            _homeState.value = _homeState.value.copy(
                sharedUrlForSheet = extracted,
                shareSheetInfoState = InfoFetchState.Idle,
                shareSheetPreset = FormatPreset.fromId(currentSettings.defaultFormatPresetId),
                shareSheetCustomFormat = null
            )
            fetchShareSheetInfo(extracted)
        }
    }

    fun dismissShareSheet() {
        _homeState.value = _homeState.value.copy(
            sharedUrlForSheet = null,
            shareSheetCustomFormat = null,
            shareSheetInfoState = InfoFetchState.Idle
        )
    }

    fun fetchInfo(rawInput: String = _homeState.value.urlInput) {
        viewModelScope.launch {
            val currentSettings = container.settingsRepository.current()
            val cleaned = UrlUtils.prepareUrl(rawInput, currentSettings.stripTrackingParams)
            if (cleaned == null) {
                showMessage("Enter a valid http(s) URL")
                return@launch
            }
            _homeState.value = _homeState.value.copy(
                urlInput = cleaned,
                selectedCustomFormat = null,
                infoState = InfoFetchState.Loading
            )
            if (engineInitState.value !is EngineInitState.Ready) {
                val hint = if (UrlUtils.isInstagramOrPawGramUrl(cleaned)) {
                    "Couldn't start downloader. Send to @PawDownloaderRobot."
                } else {
                    "Couldn't start downloader."
                }
                _homeState.value = _homeState.value.copy(
                    infoState = InfoFetchState.Error(
                        message = hint,
                        url = cleaned
                    )
                )
                return@launch
            }

            val result = container.engine.fetchInfo(cleaned, currentSettings)
            _homeState.value = _homeState.value.copy(
                infoState = result.fold(
                    onSuccess = { InfoFetchState.Loaded(it) },
                    onFailure = {
                        InfoFetchState.Error(
                            message = it.message?.takeIf { m -> m.isNotBlank() } ?: "Could not fetch media info",
                            url = cleaned
                        )
                    }
                )
            )
        }
    }

    private fun fetchShareSheetInfo(cleanedUrl: String) {
        viewModelScope.launch {
            val currentSettings = container.settingsRepository.current()
            if (engineInitState.value !is EngineInitState.Ready) {
                val hint = if (UrlUtils.isInstagramOrPawGramUrl(cleanedUrl)) {
                    "Couldn't start downloader. Try @PawDownloaderRobot."
                } else {
                    "Couldn't start downloader."
                }
                _homeState.value = _homeState.value.copy(
                    shareSheetInfoState = InfoFetchState.Error(
                        message = hint,
                        url = cleanedUrl
                    )
                )
                return@launch
            }
            _homeState.value = _homeState.value.copy(shareSheetInfoState = InfoFetchState.Loading)
            val result = container.engine.fetchInfo(cleanedUrl, currentSettings)
            _homeState.value = _homeState.value.copy(
                shareSheetInfoState = result.fold(
                    onSuccess = { InfoFetchState.Loaded(it) },
                    onFailure = {
                        InfoFetchState.Error(
                            message = it.message?.takeIf { m -> m.isNotBlank() } ?: "Preview unavailable",
                            url = cleanedUrl
                        )
                    }
                )
            )
        }
    }

    fun startDownloadFromHome() {
        _previewPauseSignal.value = _previewPauseSignal.value + 1
        val state = _homeState.value
        enqueueDownload(
            rawUrl = state.urlInput,
            preset = state.selectedPreset,
            customFormat = state.selectedCustomFormat,
            preview = (state.infoState as? InfoFetchState.Loaded)?.info
        )
    }

    /**
     * Downloads/muxes directly into private cacheDir/pawdl_share/<taskId>/
     * without touching MediaStore, Downloads/PawDL, or MediaScannerConnection,
     * then emits a FileProvider ACTION_SEND chooser intent.
     */
    fun shareFileFromHome() {
        if (shareFileJob?.isActive == true) return
        val state = _homeState.value
        val rawUrl = state.urlInput
        val preset = state.selectedPreset
        val customFormat = state.selectedCustomFormat

        _previewPauseSignal.value = _previewPauseSignal.value + 1

        shareFileJob = viewModelScope.launch {
            val currentSettings = container.settingsRepository.current()
            val cleaned = UrlUtils.prepareUrl(rawUrl, currentSettings.stripTrackingParams)
            if (cleaned == null) {
                showMessage("Enter a valid http(s) URL")
                return@launch
            }
            if (engineInitState.value !is EngineInitState.Ready) {
                _shareFileState.value = ShareFileUiState.Error("Couldn't start downloader.")
                showMessage("Couldn't start downloader.")
                return@launch
            }

            container.shareCacheManager.cleanupStaleFiles()
            val taskId = "share_${UUID.randomUUID()}"
            val processId = "pawdl_$taskId"
            activeShareTaskId = taskId
            activeShareProcessId = processId
            val targetDir = container.shareCacheManager.getTaskCacheDir(taskId)
            _shareFileState.value = ShareFileUiState.Preparing(taskId = taskId, percent = -1)

            try {
                val result = container.engine.downloadToStagingDir(
                    url = cleaned,
                    preset = preset,
                    customFormatSelector = customFormat?.selectorExpression,
                    stagingDir = targetDir,
                    settings = currentSettings,
                    processId = processId,
                    onProcessStarted = { startedId ->
                        activeShareProcessId = startedId
                    },
                    onProgress = { progress ->
                        if (activeShareTaskId == taskId) {
                            _shareFileState.value = ShareFileUiState.Preparing(
                                taskId = taskId,
                                percent = progress.percent,
                                speedText = progress.speedText
                            )
                        }
                    }
                )

                if (result.isFailure) {
                    container.shareCacheManager.cleanupTaskDir(taskId)
                    val msg = result.exceptionOrNull()?.message?.takeIf { it.isNotBlank() }
                        ?: "Failed to prepare file"
                    _shareFileState.value = ShareFileUiState.Error(msg)
                    showMessage(if (currentSettings.expertMode) msg else "Couldn't prepare video to share")
                    return@launch
                }

                val outputFile = container.shareCacheManager.findPrimaryOutputFile(targetDir)
                if (outputFile == null) {
                    container.shareCacheManager.cleanupTaskDir(taskId)
                    _shareFileState.value = ShareFileUiState.Error("No output file produced")
                    showMessage("Couldn't prepare video to share")
                    return@launch
                }

                // Do NOT delete outputFile immediately so WhatsApp/Telegram can read the URI
                val shareIntent = container.shareCacheManager.buildShareIntent(outputFile)
                _shareFileState.value = ShareFileUiState.Idle
                refreshShareCacheSize()
                _pendingShareIntent.value = shareIntent
            } catch (t: Throwable) {
                container.shareCacheManager.cleanupTaskDir(taskId)
                if (t !is kotlinx.coroutines.CancellationException) {
                    _shareFileState.value = ShareFileUiState.Error(t.message ?: "Share failed")
                    showMessage("Couldn't prepare video to share")
                } else {
                    _shareFileState.value = ShareFileUiState.Idle
                }
            } finally {
                if (activeShareTaskId == taskId) {
                    activeShareTaskId = null
                    activeShareProcessId = null
                }
                refreshShareCacheSize()
            }
        }
    }

    fun cancelShareFile() {
        val processId = activeShareProcessId
        val taskId = activeShareTaskId
        shareFileJob?.cancel()
        shareFileJob = null
        if (!processId.isNullOrBlank()) {
            container.engine.cancelProcess(processId)
        }
        if (!taskId.isNullOrBlank()) {
            viewModelScope.launch {
                container.shareCacheManager.cleanupTaskDir(taskId)
                refreshShareCacheSize()
            }
        }
        activeShareProcessId = null
        activeShareTaskId = null
        _shareFileState.value = ShareFileUiState.Idle
    }

    fun refreshShareCacheSize() {
        viewModelScope.launch {
            _shareCacheSizeBytes.value = container.shareCacheManager.getCacheSizeBytes()
        }
    }

    fun clearShareCache() {
        viewModelScope.launch {
            val freed = container.shareCacheManager.clearAll()
            _shareCacheSizeBytes.value = container.shareCacheManager.getCacheSizeBytes()
            val label = ParsedMediaFormat.formatBytes(freed) ?: "0 KB"
            showMessage("Cleared share cache ($label)")
        }
    }

    fun startDownloadFromShareSheet() {
        val state = _homeState.value
        val url = state.sharedUrlForSheet ?: return
        enqueueDownload(
            rawUrl = url,
            preset = state.shareSheetPreset,
            customFormat = state.shareSheetCustomFormat,
            preview = (state.shareSheetInfoState as? InfoFetchState.Loaded)?.info
        )
        dismissShareSheet()
    }

    private fun enqueueDownload(
        rawUrl: String,
        preset: FormatPreset,
        customFormat: ParsedMediaFormat?,
        preview: MediaPreviewInfo?
    ) {
        viewModelScope.launch {
            val currentSettings = container.settingsRepository.current()
            val cleaned = UrlUtils.prepareUrl(rawUrl, currentSettings.stripTrackingParams)
            if (cleaned == null) {
                showMessage("Enter a valid http(s) URL")
                return@launch
            }

            if (currentSettings.defaultBotFallback &&
                engineInitState.value is EngineInitState.Failed &&
                UrlUtils.isInstagramOrPawGramUrl(cleaned)
            ) {
                sendToBot(cleaned)
                return@launch
            }

            val taskId = UUID.randomUUID().toString()
            val formatLabel = customFormat?.displayTitle ?: preset.label
            val task = DownloadTaskEntity(
                id = taskId,
                url = cleaned,
                title = preview?.title ?: cleaned,
                platform = preview?.platformLabel ?: UrlUtils.detectPlatform(cleaned).label,
                formatLabel = formatLabel,
                formatPresetId = preset.id,
                customFormatSelector = customFormat?.selectorExpression,
                thumbnailUrl = preview?.thumbnailUrl,
                status = DownloadStatus.QUEUED.name
            )
            container.downloadRepository.enqueue(task)
            DownloadService.startQueue(app)
            showMessage(app.getString(R.string.toast_queued))
        }
    }

    fun cancelTask(taskId: String) {
        DownloadService.cancelTask(app, taskId)
    }

    fun retryTask(task: DownloadTaskEntity) {
        viewModelScope.launch {
            container.downloadRepository.resetForRetry(task.id)
            DownloadService.startQueue(app)
            showMessage(app.getString(R.string.toast_queued))
        }
    }

    fun deleteTask(task: DownloadTaskEntity, deleteExportedFile: Boolean) {
        viewModelScope.launch {
            if (deleteExportedFile) {
                container.mediaExporter.deleteExportedUri(task.outputUri)
            }
            container.downloadRepository.deleteById(task.id)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            container.downloadRepository.clearHistory()
        }
    }

    fun openTask(task: DownloadTaskEntity) {
        val uriString = task.outputUri ?: return
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(uriString), task.outputMimeType ?: "*/*")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { app.startActivity(intent) }
            .onFailure { showMessage("No app available to open this file") }
    }

    fun shareTask(task: DownloadTaskEntity) {
        val uriString = task.outputUri ?: return
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = task.outputMimeType ?: "*/*"
            putExtra(Intent.EXTRA_STREAM, Uri.parse(uriString))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, app.getString(R.string.action_share)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { app.startActivity(chooser) }
            .onFailure { showMessage("Unable to share file") }
    }

    fun copyErrorLog(task: DownloadTaskEntity) {
        val report = buildString {
            appendLine("PawDL Error Report")
            appendLine("Platform: ${task.platform}")
            appendLine("Format: ${task.formatLabel}")
            appendLine("URL: ${task.url}")
            appendLine("Error: ${task.errorMessage ?: "Unknown error"}")
        }
        ClipboardHelper.copyText(app, "PawDL Error", report)
        showMessage(app.getString(R.string.toast_error_copied))
    }

    fun copyDiagnosticLog(summary: String, stackTrace: String, abiList: String) {
        val report = buildString {
            appendLine("PawDL Engine Init Diagnostics")
            appendLine("Device ABIs: $abiList")
            appendLine("Summary: $summary")
            if (stackTrace.isNotBlank()) {
                appendLine()
                appendLine(stackTrace)
            }
        }
        ClipboardHelper.copyText(app, "PawDL Engine Log", report)
        showMessage("Engine log copied to clipboard")
    }

    fun sendToBot(url: String) {
        when (TelegramHandoff.sendToBot(app, url, showToast = false)) {
            BotHandoffResult.OpenedWithoutLink -> {
                showMessage(app.getString(R.string.toast_bot_opened))
            }
            BotHandoffResult.CopiedAndOpened -> {
                Toast.makeText(app, R.string.toast_bot_link_copied, Toast.LENGTH_SHORT).show()
                showMessage(app.getString(R.string.toast_bot_link_copied))
            }
            BotHandoffResult.UnsupportedPlatform -> {
                showMessage(app.getString(R.string.toast_bot_unsupported))
            }
        }
    }

    fun shareToTelegram(url: String) {
        TelegramHandoff.shareToTelegram(app, url)
    }

    fun openExternalLink(url: String) {
        TelegramHandoff.openExternalUrl(app, url)
    }

    // --- Settings mutators ---

    fun setExpertMode(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setExpertMode(enabled) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { container.settingsRepository.setThemeMode(mode) }
    }

    fun setAmoledBlack(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setAmoledBlack(enabled) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setDynamicColor(enabled) }
    }

    fun setUpdateChannel(channel: EngineUpdateChannel) {
        viewModelScope.launch { container.settingsRepository.setUpdateChannel(channel) }
    }

    fun setAria2cEnabled(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setAria2cEnabled(enabled) }
    }

    fun setAutoRetryEnabled(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setAutoRetryEnabled(enabled) }
    }

    fun setFilenameTemplate(template: String) {
        viewModelScope.launch { container.settingsRepository.setFilenameTemplate(template) }
    }

    fun setEmbedMetadataAndThumbnail(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setEmbedMetadataAndThumbnail(enabled) }
    }

    fun setSubtitlesEnabled(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setSubtitlesEnabled(enabled) }
    }

    fun setSubtitleLanguage(lang: String) {
        viewModelScope.launch { container.settingsRepository.setSubtitleLanguage(lang) }
    }

    fun setAutoFetchOnPaste(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setAutoFetchOnPaste(enabled) }
    }

    fun checkAppUpdate() {
        if (_appReleaseState.value.isChecking) return
        viewModelScope.launch {
            _appReleaseState.value = AppReleaseCheckUiState(isChecking = true, message = "Checking GitHub Releases…")
            when (val res = AppUpdateChecker.checkForUpdate()) {
                is AppUpdateResult.UpdateAvailable -> {
                    _appReleaseState.value = AppReleaseCheckUiState(
                        isChecking = false,
                        message = "Update available: ${res.release.tagName}",
                        availableRelease = res.release
                    )
                }
                is AppUpdateResult.UpToDate -> {
                    _appReleaseState.value = AppReleaseCheckUiState(
                        isChecking = false,
                        message = "Up to date (v${res.currentVersion})"
                    )
                }
                is AppUpdateResult.Failed -> {
                    _appReleaseState.value = AppReleaseCheckUiState(
                        isChecking = false,
                        message = res.message,
                        isError = true
                    )
                }
            }
        }
    }

    fun triggerEngineUpdate() {
        if (_updateState.value.isUpdating) return
        viewModelScope.launch {
            val channel = container.settingsRepository.current().updateChannel
            _updateState.value = EngineUpdateUiState(isUpdating = true, lastMessage = "Checking ${channel.label}…")
            when (val outcome = container.engine.updateEngine(channel)) {
                is EngineUpdateOutcome.Updated -> {
                    outcome.version?.let { container.settingsRepository.setLastEngineVersion(it) }
                    _updateState.value = EngineUpdateUiState(
                        isUpdating = false,
                        lastMessage = "Updated to ${outcome.version ?: channel.label}"
                    )
                }
                is EngineUpdateOutcome.AlreadyUpToDate -> {
                    outcome.version?.let { container.settingsRepository.setLastEngineVersion(it) }
                    _updateState.value = EngineUpdateUiState(
                        isUpdating = false,
                        lastMessage = "Up to date (${outcome.version ?: "bundled"})"
                    )
                }
                is EngineUpdateOutcome.Failed -> {
                    _updateState.value = EngineUpdateUiState(
                        isUpdating = false,
                        lastMessage = outcome.message,
                        isError = true
                    )
                }
            }
        }
    }

    fun retryEngineInit() {
        app.initializeMediaEngine()
    }

    fun setJsRuntimeEnabled(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setJsRuntimeEnabled(enabled) }
    }

    fun setJsRuntimeType(type: JsRuntimeType) {
        viewModelScope.launch { container.settingsRepository.setJsRuntimeType(type) }
    }

    fun setJsRuntimePath(path: String) {
        viewModelScope.launch { container.settingsRepository.setJsRuntimePath(path) }
    }

    fun setStripTrackingParams(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setStripTrackingParams(enabled) }
    }

    fun setDefaultBotFallback(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setDefaultBotFallback(enabled) }
    }

    fun setCookiesEnabled(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setCookiesEnabled(enabled) }
    }

    fun setCookieDomainEnabled(domain: CookieDomain, enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setCookieDomainEnabled(domain.domainKey, enabled) }
    }

    fun importCookieFile(domain: CookieDomain, uri: Uri) {
        viewModelScope.launch {
            val result = container.cookieStore.importFromUri(domain, uri)
            _cookieStatuses.value = container.cookieStore.getAllStatuses()
            result.fold(
                onSuccess = {
                    container.settingsRepository.setCookieDomainEnabled(domain.domainKey, true)
                    showMessage("Imported ${domain.label} cookies")
                },
                onFailure = {
                    showMessage(it.message ?: "Cookie import failed")
                }
            )
        }
    }

    fun clearCookieFile(domain: CookieDomain) {
        viewModelScope.launch {
            container.cookieStore.clearDomain(domain)
            container.settingsRepository.setCookieDomainEnabled(domain.domainKey, false)
            _cookieStatuses.value = container.cookieStore.getAllStatuses()
            showMessage("Cleared ${domain.label} cookies")
        }
    }

    fun setDefaultFormatPreset(preset: FormatPreset) {
        viewModelScope.launch {
            container.settingsRepository.setDefaultFormatPresetId(preset.id)
            _homeState.value = _homeState.value.copy(
                selectedPreset = preset,
                shareSheetPreset = preset
            )
        }
    }

    fun setSplitAudioVideoSubfolders(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setSplitAudioVideoSubfolders(enabled) }
    }

    fun setClipboardAutoDetect(enabled: Boolean) {
        viewModelScope.launch {
            container.settingsRepository.setClipboardAutoDetect(enabled)
            if (!enabled) {
                _homeState.value = _homeState.value.copy(detectedClipboardUrl = null)
            } else {
                refreshClipboardHint()
            }
        }
    }

    fun setCustomCommandFlags(flags: String) {
        viewModelScope.launch { container.settingsRepository.setCustomCommandFlags(flags) }
    }

    fun setAutoPlayPastedLinks(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setAutoPlayPastedLinks(enabled) }
    }

    fun setStartPreviewMuted(enabled: Boolean) {
        viewModelScope.launch { container.settingsRepository.setStartPreviewMuted(enabled) }
    }
}
