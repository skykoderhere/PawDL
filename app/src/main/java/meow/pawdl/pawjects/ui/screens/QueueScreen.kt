package meow.pawdl.pawjects.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import meow.pawdl.pawjects.R
import meow.pawdl.pawjects.data.local.DownloadStatus
import meow.pawdl.pawjects.data.local.DownloadTaskEntity
import meow.pawdl.pawjects.ui.components.BrandMarkHeader
import meow.pawdl.pawjects.ui.components.PlatformTag
import meow.pawdl.pawjects.ui.components.SectionHeader
import meow.pawdl.pawjects.ui.components.StatusPill
import meow.pawdl.pawjects.ui.components.TonalPanel
import meow.pawdl.pawjects.ui.theme.StatusError
import meow.pawdl.pawjects.ui.theme.StatusSuccess
import meow.pawdl.pawjects.ui.theme.StatusWarning

private enum class StatusFilter(val label: String) {
    ALL("All"),
    COMPLETED("Done"),
    FAILED("Failed"),
    CANCELLED("Cancelled")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueScreen(
    tasks: List<DownloadTaskEntity>,
    onCancel: (String) -> Unit,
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
    var statusFilter by remember { mutableStateOf(StatusFilter.ALL) }
    var platformFilter by remember { mutableStateOf<String?>(null) }
    var pendingDeleteTask by remember { mutableStateOf<DownloadTaskEntity?>(null) }
    var alsoDeleteFile by remember { mutableStateOf(false) }

    val availablePlatforms = remember(tasks) {
        tasks.map { it.platform }.distinct().sorted()
    }

    val activeTasks = remember(tasks) { tasks.filter { it.parsedStatus.isActive } }
    val filteredHistory = remember(tasks, searchQuery, statusFilter, platformFilter) {
        val q = searchQuery.trim().lowercase()
        tasks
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

    val totalHistoryCount = remember(tasks) { tasks.count { it.parsedStatus.isTerminal } }

    pendingDeleteTask?.let { task ->
        AlertDialog(
            onDismissRequest = {
                pendingDeleteTask = null
                alsoDeleteFile = false
            },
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
            item {
                BrandMarkHeader(
                    subtitle = "${tasks.size} items",
                    trailing = {
                        if (totalHistoryCount > 0) {
                            TextButton(
                                onClick = onClearHistory,
                                modifier = Modifier.testTag("clear_history_button")
                            ) {
                                Text("Clear history", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                )
            }

            if (tasks.isEmpty()) {
                item {
                    TonalPanel(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 36.dp, horizontal = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Inbox,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(32.dp)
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
            } else {
                if (activeTasks.isNotEmpty()) {
                    item {
                        SectionHeader(title = "${stringResource(R.string.queue_active_header)} (${activeTasks.size})")
                    }
                    items(activeTasks, key = { it.id }) { task ->
                        ActiveTaskCard(
                            task = task,
                            onCancel = { onCancel(task.id) }
                        )
                    }
                }

                if (totalHistoryCount > 0) {
                    item {
                        SectionHeader(title = "${stringResource(R.string.queue_history_header)} (${filteredHistory.size})")
                    }

                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("queue_search_field"),
                                singleLine = true,
                                placeholder = {
                                    Text(
                                        text = "Search title, URL, or platform…",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Search,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                trailingIcon = {
                                    if (searchQuery.isNotBlank()) {
                                        IconButton(onClick = { searchQuery = "" }) {
                                            Icon(
                                                imageVector = Icons.Outlined.Close,
                                                contentDescription = "Clear search",
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
                                )
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                StatusFilter.entries.forEach { filter ->
                                    FilterChip(
                                        selected = statusFilter == filter,
                                        onClick = { statusFilter = filter },
                                        label = { Text(filter.label, style = MaterialTheme.typography.labelMedium) },
                                        modifier = Modifier.testTag("queue_status_${filter.name.lowercase()}")
                                    )
                                }
                                if (availablePlatforms.size > 1) {
                                    availablePlatforms.forEach { platform ->
                                        val selected = platformFilter == platform
                                        FilterChip(
                                            selected = selected,
                                            onClick = { platformFilter = if (selected) null else platform },
                                            label = { Text(platform, style = MaterialTheme.typography.labelMedium) },
                                            modifier = Modifier.testTag("queue_platform_${platform.lowercase()}")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (filteredHistory.isEmpty()) {
                        item {
                            TonalPanel(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "No matching history items",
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
                                        Text("Reset filters")
                                    }
                                }
                            }
                        }
                    } else {
                        items(filteredHistory, key = { it.id }) { task ->
                            SwipeableHistoryTaskCard(
                                task = task,
                                onOpen = { onOpen(task) },
                                onShare = { onShare(task) },
                                onRetry = { onRetry(task) },
                                onCopyError = { onCopyError(task) },
                                onSendToBot = { onSendToBot(task.url) },
                                onDeleteRequest = {
                                    alsoDeleteFile = false
                                    pendingDeleteTask = task
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableHistoryTaskCard(
    task: DownloadTaskEntity,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onRetry: () -> Unit,
    onCopyError: () -> Unit,
    onSendToBot: () -> Unit,
    onDeleteRequest: () -> Unit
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
        backgroundContent = {
            val direction = dismissState.dismissDirection
            val bgColor by animateColorAsState(
                targetValue = when (direction) {
                    SwipeToDismissBoxValue.EndToStart -> StatusError.copy(alpha = 0.22f)
                    SwipeToDismissBoxValue.StartToEnd -> MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                    SwipeToDismissBoxValue.Settled -> Color.Transparent
                },
                label = "swipe_bg"
            )
            val alignment = when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> Alignment.CenterStart
                else -> Alignment.CenterEnd
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(14.dp))
                    .background(bgColor)
                    .padding(horizontal = 20.dp),
                contentAlignment = alignment
            ) {
                when (direction) {
                    SwipeToDismissBoxValue.EndToStart -> Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(R.string.action_delete),
                        tint = StatusError
                    )
                    SwipeToDismissBoxValue.StartToEnd -> Icon(
                        imageVector = if (isCompleted) Icons.Outlined.Share else Icons.Outlined.Refresh,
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
    onCancel: () -> Unit
) {
    TonalPanel(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PlatformTag(label = task.platform)
                        Text(
                            text = task.formatLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        StatusPill(
                            text = if (task.parsedStatus == DownloadStatus.QUEUED) "Queued" else "Running",
                            color = if (task.parsedStatus == DownloadStatus.QUEUED) {
                                StatusWarning
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        )
                    }
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onCancel,
                    modifier = Modifier.testTag("cancel_task_${task.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.action_cancel),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (task.progress >= 0) {
                LinearProgressIndicator(
                    progress = { (task.progress / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
            }

            val meta = buildList {
                if (task.progress >= 0) add("${task.progress}%") else add("Preparing…")
                if (!task.speedText.isNullOrBlank()) add(task.speedText)
                if (!task.etaText.isNullOrBlank()) add("ETA ${task.etaText}")
            }.joinToString(" · ")

            Text(
                text = meta,
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun HistoryTaskCard(
    task: DownloadTaskEntity,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onRetry: () -> Unit,
    onCopyError: () -> Unit,
    onSendToBot: () -> Unit,
    onDeleteRequest: () -> Unit
) {
    val status = task.parsedStatus
    val statusColor = when (status) {
        DownloadStatus.COMPLETED -> StatusSuccess
        DownloadStatus.FAILED -> StatusError
        DownloadStatus.CANCELLED -> StatusWarning
        else -> MaterialTheme.colorScheme.primary
    }

    TonalPanel(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!task.thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = task.thumbnailUrl,
                        contentDescription = task.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(8.dp))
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
                        PlatformTag(label = task.platform)
                        Text(
                            text = task.formatLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        StatusPill(
                            text = status.name.lowercase().replaceFirstChar { it.uppercase() },
                            color = statusColor
                        )
                    }
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!task.outputFileName.isNullOrBlank() && status == DownloadStatus.COMPLETED) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.DownloadDone,
                                contentDescription = null,
                                tint = StatusSuccess,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Downloads/PawDL/${task.outputFileName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (status == DownloadStatus.FAILED && !task.errorMessage.isNullOrBlank()) {
                Text(
                    text = task.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusError,
                    maxLines = 3,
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
                                imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                contentDescription = stringResource(R.string.action_open),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = onShare,
                            modifier = Modifier.testTag("share_task_${task.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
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
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = stringResource(R.string.action_retry),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = onSendToBot,
                            modifier = Modifier.testTag("bot_task_${task.id}")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Send,
                                contentDescription = stringResource(R.string.action_send_bot),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        if (status == DownloadStatus.FAILED) {
                            IconButton(
                                onClick = onCopyError,
                                modifier = Modifier.testTag("copy_error_${task.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ContentCopy,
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
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(R.string.action_delete),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
