package meow.pawdl.pawjects.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import meow.pawdl.pawjects.R
import meow.pawdl.pawjects.data.local.DownloadStatus
import meow.pawdl.pawjects.data.local.DownloadTaskEntity
import meow.pawdl.pawjects.data.local.FileCategory
import meow.pawdl.pawjects.engine.HttpRangeDownloader
import meow.pawdl.pawjects.ui.components.BrandMarkHeader
import meow.pawdl.pawjects.ui.components.PlatformTag
import meow.pawdl.pawjects.ui.components.SectionHeader
import meow.pawdl.pawjects.ui.components.StatusPill
import meow.pawdl.pawjects.ui.components.TonalPanel
import meow.pawdl.pawjects.ui.theme.PawDLIcons
import meow.pawdl.pawjects.ui.theme.PawDLMotion
import meow.pawdl.pawjects.ui.theme.StatusError
import meow.pawdl.pawjects.ui.theme.StatusSuccess
import meow.pawdl.pawjects.ui.theme.StatusWarning
import meow.pawdl.pawjects.util.UrlUtils

private enum class KindFilter(val label: String) {
    ALL("All"),
    MEDIA("Media"),
    FILES("Files")
}

private enum class StatusFilter(val label: String) {
    ALL("All"),
    COMPLETED("Saved"),
    FAILED("Failed"),
    CANCELLED("Cancelled")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueScreen(
    tasks: List<DownloadTaskEntity>,
    expertMode: Boolean,
    onCancel: (String) -> Unit,
    onPause: (String) -> Unit = {},
    onResume: (String) -> Unit = {},
    onRetry: (DownloadTaskEntity) -> Unit,
    onOpen: (DownloadTaskEntity) -> Unit,
    onShare: (DownloadTaskEntity) -> Unit,
    onDelete: (DownloadTaskEntity, Boolean) -> Unit,
    onClearHistory: () -> Unit,
    onCopyError: (DownloadTaskEntity) -> Unit,
    onSendToBot: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var kindFilter by remember { mutableStateOf(KindFilter.ALL) }
    var statusFilter by remember { mutableStateOf(StatusFilter.ALL) }
    var platformFilter by remember { mutableStateOf<String?>(null) }
    var pendingDeleteTask by remember { mutableStateOf<DownloadTaskEntity?>(null) }
    var alsoDeleteFile by remember { mutableStateOf(false) }

    val kindFilteredTasks = remember(tasks, kindFilter) {
        when (kindFilter) {
            KindFilter.ALL -> tasks
            KindFilter.MEDIA -> tasks.filter { !it.isDirectFile }
            KindFilter.FILES -> tasks.filter { it.isDirectFile }
        }
    }

    val availablePlatforms = remember(kindFilteredTasks) {
        kindFilteredTasks.map { it.platform }.distinct().sorted()
    }

    val activeTasks = remember(kindFilteredTasks) {
        kindFilteredTasks.filter { it.parsedStatus.isActive || it.parsedStatus.isPaused }
    }
    val filteredHistory = remember(kindFilteredTasks, searchQuery, statusFilter, platformFilter) {
        val q = searchQuery.trim().lowercase()
        kindFilteredTasks
            .filter { it.parsedStatus.isTerminal }
            .filter { task ->
                when (statusFilter) {
                    StatusFilter.ALL -> true
                    StatusFilter.COMPLETED -> task.parsedStatus == DownloadStatus.COMPLETED
                    StatusFilter.FAILED -> task.parsedStatus == DownloadStatus.FAILED
                    StatusFilter.CANCELLED -> task.parsedStatus == DownloadStatus.CANCELLED
                }
            }
            .filter { task -> platformFilter == null || task.platform == platformFilter }
            .filter { task ->
                q.isEmpty() ||
                    task.title.lowercase().contains(q) ||
                    task.url.lowercase().contains(q) ||
                    task.platform.lowercase().contains(q) ||
                    task.formatLabel.lowercase().contains(q)
            }
    }

    val totalHistoryCount = remember(kindFilteredTasks) { kindFilteredTasks.count { it.parsedStatus.isTerminal } }

    pendingDeleteTask?.let { task ->
        AlertDialog(
            onDismissRequest = {
                pendingDeleteTask = null
                alsoDeleteFile = false
            },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text(stringResource(R.string.delete_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.delete_dialog_message),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (!task.outputUri.isNullOrBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = alsoDeleteFile,
                                onCheckedChange = { alsoDeleteFile = it }
                            )
                            Text(
                                text = stringResource(R.string.delete_dialog_also_file),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDelete(task, alsoDeleteFile)
                        pendingDeleteTask = null
                        alsoDeleteFile = false
                    },
                    modifier = Modifier.testTag("confirm_delete_button")
                ) {
                    Text(stringResource(R.string.action_delete), color = StatusError)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingDeleteTask = null
                        alsoDeleteFile = false
                    }
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "header") {
                BrandMarkHeader(
                    title = "Queue",
                    subtitle = if (expertMode) "${tasks.size} items" else null,
                    trailing = {
                        if (totalHistoryCount > 0) {
                            TextButton(
                                onClick = onClearHistory,
                                modifier = Modifier.testTag("clear_history_button")
                            ) {
                                Text("Clear", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                )
            }

            if (tasks.isEmpty()) {
                item(key = "empty") {
                    AnimatedVisibility(
                        visible = true,
                        enter = fadeIn(PawDLMotion.effectsDefault()) + expandVertically(PawDLMotion.spatialDefault())
                    ) {
                        TonalPanel(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 44.dp, horizontal = 20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Inbox,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f),
                                    modifier = Modifier.size(36.dp)
                                )
                                Text(
                                    text = stringResource(R.string.queue_empty_title),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = stringResource(R.string.queue_empty_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            } else {
                item(key = "kind_filters") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        KindFilter.entries.forEach { kf ->
                            TonalFilterPill(
                                label = kf.label,
                                selected = kindFilter == kf,
                                onClick = { kindFilter = kf },
                                testTag = "queue_kind_${kf.name.lowercase()}"
                            )
                        }
                    }
                }

                if (activeTasks.isNotEmpty()) {
                    item(key = "active_header") {
                        SectionHeader(title = "${stringResource(R.string.queue_active_header)} (${activeTasks.size})")
                    }
                    items(activeTasks, key = { it.id }) { task ->
                        ActiveTaskCard(
                            task = task,
                            expertMode = expertMode,
                            onCancel = { onCancel(task.id) },
                            onPause = { onPause(task.id) },
                            onResume = { onResume(task.id) },
                            modifier = Modifier.animateItem(
                                fadeInSpec = PawDLMotion.effectsDefault(),
                                placementSpec = PawDLMotion.spatialDefault(),
                                fadeOutSpec = PawDLMotion.effectsFast()
                            )
                        )
                    }
                }

                if (totalHistoryCount > 0) {
                    item(key = "history_header") {
                        SectionHeader(title = "${stringResource(R.string.queue_history_header)} (${filteredHistory.size})")
                    }

                    item(key = "filters") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .testTag("queue_search_field"),
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium,
                                placeholder = {
                                    Text(
                                        text = "Search downloads…",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                trailingIcon = {
                                    if (searchQuery.isNotBlank()) {
                                        IconButton(onClick = { searchQuery = "" }) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Clear search",
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(16.dp),
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent
                                )
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StatusFilter.entries.forEach { filter ->
                                    TonalFilterPill(
                                        label = filter.label,
                                        selected = statusFilter == filter,
                                        onClick = { statusFilter = filter },
                                        testTag = "queue_status_${filter.name.lowercase()}"
                                    )
                                }
                                if (availablePlatforms.size > 1) {
                                    availablePlatforms.forEach { platform ->
                                        val selected = platformFilter == platform
                                        TonalFilterPill(
                                            label = platform,
                                            selected = selected,
                                            onClick = { platformFilter = if (selected) null else platform },
                                            testTag = "queue_platform_${platform.lowercase()}"
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (filteredHistory.isEmpty()) {
                        item(key = "no_matches") {
                            TonalPanel(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "No matching downloads",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    TextButton(
                                        onClick = {
                                            searchQuery = ""
                                            statusFilter = StatusFilter.ALL
                                            platformFilter = null
                                        }
                                    ) {
                                        Text("Reset")
                                    }
                                }
                            }
                        }
                    } else {
                        items(filteredHistory, key = { it.id }) { task ->
                            SwipeableHistoryTaskCard(
                                task = task,
                                expertMode = expertMode,
                                onOpen = { onOpen(task) },
                                onShare = { onShare(task) },
                                onRetry = { onRetry(task) },
                                onCopyError = { onCopyError(task) },
                                onSendToBot = { onSendToBot(task.url) },
                                onDeleteRequest = {
                                    alsoDeleteFile = false
                                    pendingDeleteTask = task
                                },
                                modifier = Modifier.animateItem(
                                    fadeInSpec = PawDLMotion.effectsDefault(),
                                    placementSpec = PawDLMotion.spatialDefault(),
                                    fadeOutSpec = PawDLMotion.effectsFast()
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
private fun TonalFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = PawDLMotion.effectsFast(),
        label = "filter_bg"
    )
    val fgColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = PawDLMotion.effectsFast(),
        label = "filter_fg"
    )

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(if (selected) 20.dp else 12.dp),
        color = bgColor,
        contentColor = fgColor,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
                ),
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableHistoryTaskCard(
    task: DownloadTaskEntity,
    expertMode: Boolean,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onRetry: () -> Unit,
    onCopyError: () -> Unit,
    onSendToBot: () -> Unit,
    onDeleteRequest: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isCompleted = task.parsedStatus == DownloadStatus.COMPLETED
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.EndToStart -> {
                    onDeleteRequest()
                    false
                }
                SwipeToDismissBoxValue.StartToEnd -> {
                    if (isCompleted) onShare() else onRetry()
                    false
                }
                SwipeToDismissBoxValue.Settled -> false
            }
        }
    )

    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier,
        backgroundContent = {
            val direction = dismissState.dismissDirection
            val bgColor by animateColorAsState(
                targetValue = when (direction) {
                    SwipeToDismissBoxValue.EndToStart -> StatusError.copy(alpha = 0.24f)
                    SwipeToDismissBoxValue.StartToEnd -> MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
                    SwipeToDismissBoxValue.Settled -> Color.Transparent
                },
                animationSpec = PawDLMotion.effectsFast(),
                label = "swipe_bg"
            )
            val alignment = when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> Alignment.CenterStart
                else -> Alignment.CenterEnd
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(24.dp))
                    .background(bgColor)
                    .padding(horizontal = 20.dp),
                contentAlignment = alignment
            ) {
                when (direction) {
                    SwipeToDismissBoxValue.EndToStart -> Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.action_delete),
                        tint = StatusError
                    )
                    SwipeToDismissBoxValue.StartToEnd -> Icon(
                        imageVector = if (isCompleted) Icons.Rounded.Share else Icons.Rounded.Refresh,
                        contentDescription = if (isCompleted) {
                            stringResource(R.string.action_share)
                        } else {
                            stringResource(R.string.action_retry)
                        },
                        tint = MaterialTheme.colorScheme.primary
                    )
                    SwipeToDismissBoxValue.Settled -> Unit
                }
            }
        },
        content = {
            HistoryTaskCard(
                task = task,
                expertMode = expertMode,
                onOpen = onOpen,
                onShare = onShare,
                onRetry = onRetry,
                onCopyError = onCopyError,
                onSendToBot = onSendToBot,
                onDeleteRequest = onDeleteRequest
            )
        }
    )
}

@Composable
private fun ActiveTaskCard(
    task: DownloadTaskEntity,
    expertMode: Boolean,
    onCancel: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isPaused = task.parsedStatus.isPaused
    val targetProgress = (task.progress / 100f).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = PawDLMotion.spatialDefault(),
        label = "task_progress"
    )
    val stateLabel = when (task.parsedStatus) {
        DownloadStatus.QUEUED -> "Queued"
        DownloadStatus.PAUSED -> "Paused"
        else -> "Downloading"
    }
    val stateColor = when (task.parsedStatus) {
        DownloadStatus.QUEUED, DownloadStatus.PAUSED -> StatusWarning
        else -> MaterialTheme.colorScheme.primary
    }

    TonalPanel(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(PawDLMotion.spatialDefault()),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(text = stateLabel, color = stateColor)
                        if (task.isDirectFile) {
                            PlatformTag(label = task.parsedCategory.label)
                        } else if (expertMode) {
                            PlatformTag(label = task.platform)
                        }
                        if (expertMode && !task.isDirectFile) {
                            Text(
                                text = task.customFormatSelector ?: task.formatLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (task.isDirectFile) {
                    if (isPaused) {
                        IconButton(
                            onClick = onResume,
                            modifier = Modifier.testTag("resume_task_${task.id}")
                        ) {
                            Icon(
                                imageVector = PawDLIcons.PlayArrow,
                                contentDescription = "Resume",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    } else {
                        IconButton(
                            onClick = onPause,
                            modifier = Modifier.testTag("pause_task_${task.id}")
                        ) {
                            Icon(
                                imageVector = PawDLIcons.Pause,
                                contentDescription = "Pause",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onCancel,
                    modifier = Modifier.testTag("cancel_task_${task.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_cancel),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (task.progress >= 0) {
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = if (isPaused) StatusWarning else MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    strokeCap = StrokeCap.Round
                )
            } else if (!isPaused) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    strokeCap = StrokeCap.Round
                )
            }

            val meta = buildList {
                if (isPaused) {
                    add(task.errorMessage?.takeIf { it.isNotBlank() } ?: "Paused")
                }
                if (task.progress >= 0) add("${task.progress}%") else if (!isPaused) add("Preparing…")
                if (task.isDirectFile && task.bytesDownloaded > 0L) {
                    val got = HttpRangeDownloader.formatBytes(task.bytesDownloaded)
                    val total = if (task.totalBytes > 0L) {
                        " / ${HttpRangeDownloader.formatBytes(task.totalBytes)}"
                    } else ""
                    add("$got$total")
                }
                if (expertMode && !isPaused) {
                    if (!task.speedText.isNullOrBlank()) add(task.speedText)
                    if (!task.etaText.isNullOrBlank()) add("ETA ${task.etaText}")
                }
            }.joinToString(" · ")

            Text(
                text = meta,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun HistoryTaskCard(
    task: DownloadTaskEntity,
    expertMode: Boolean,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onRetry: () -> Unit,
    onCopyError: () -> Unit,
    onSendToBot: () -> Unit,
    onDeleteRequest: () -> Unit
) {
    val status = task.parsedStatus
    val statusLabel = when (status) {
        DownloadStatus.COMPLETED -> "Saved"
        DownloadStatus.FAILED -> "Failed"
        DownloadStatus.CANCELLED -> "Cancelled"
        DownloadStatus.PAUSED -> "Paused"
        DownloadStatus.QUEUED -> "Queued"
        DownloadStatus.RUNNING -> "Downloading"
    }
    val statusColor = when (status) {
        DownloadStatus.COMPLETED -> StatusSuccess
        DownloadStatus.FAILED -> StatusError
        DownloadStatus.CANCELLED, DownloadStatus.PAUSED -> StatusWarning
        else -> MaterialTheme.colorScheme.primary
    }

    TonalPanel(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!task.thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = task.thumbnailUrl,
                        contentDescription = task.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(14.dp))
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(text = statusLabel, color = statusColor)
                        if (task.isSha256Verified == true) {
                            StatusPill(text = "SHA-256 OK", color = StatusSuccess)
                        } else if (task.isSha256Verified == false) {
                            StatusPill(text = "Hash mismatch", color = StatusError)
                        }
                        if (expertMode) {
                            PlatformTag(label = task.platform)
                            Text(
                                text = task.customFormatSelector ?: task.formatLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    AnimatedVisibility(
                        visible = status == DownloadStatus.COMPLETED && !task.outputFileName.isNullOrBlank(),
                        enter = fadeIn(PawDLMotion.effectsDefault()),
                        exit = fadeOut(PawDLMotion.effectsFast())
                    ) {
                        val displayPath = if (expertMode && !task.outputUri.isNullOrBlank()) {
                            task.outputUri
                        } else if (task.parsedCategory == FileCategory.IMAGE) {
                            "Pictures/PawDL/${task.outputFileName.orEmpty()}"
                        } else {
                            "Downloads/PawDL/${task.parsedCategory.subfolder}/${task.outputFileName.orEmpty()}"
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (task.isSha256Verified == true) PawDLIcons.VerifiedUser else Icons.Rounded.DownloadDone,
                                contentDescription = null,
                                tint = StatusSuccess,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = displayPath,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            val canSendToBot = UrlUtils.isInstagramOrPawGramUrl(task.url)
            if (status == DownloadStatus.FAILED && !task.errorMessage.isNullOrBlank()) {
                Text(
                    text = if (expertMode) {
                        task.errorMessage
                    } else if (canSendToBot) {
                        "Failed. Retry or send to @PawDownloaderRobot."
                    } else {
                        "Failed. Tap retry to try again."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusError,
                    maxLines = if (expertMode) 4 else 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                when (status) {
                    DownloadStatus.COMPLETED -> {
                        IconButton(
                            onClick = onOpen,
                            modifier = Modifier.testTag("open_task_${task.id}")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = stringResource(R.string.action_open),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = onShare,
                            modifier = Modifier.testTag("share_task_${task.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = stringResource(R.string.action_share),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    DownloadStatus.FAILED, DownloadStatus.CANCELLED -> {
                        IconButton(
                            onClick = onRetry,
                            modifier = Modifier.testTag("retry_task_${task.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.action_retry),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        if (canSendToBot) {
                            IconButton(
                                onClick = onSendToBot,
                                modifier = Modifier.testTag("bot_task_${task.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = stringResource(R.string.action_send_bot),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        if (expertMode && status == DownloadStatus.FAILED) {
                            IconButton(
                                onClick = onCopyError,
                                modifier = Modifier.testTag("copy_error_${task.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = stringResource(R.string.action_copy_error),
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                    else -> Unit
                }
                IconButton(
                    onClick = onDeleteRequest,
                    modifier = Modifier.testTag("delete_task_${task.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.action_delete),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
