package meow.pawdl.pawjects.ui.components

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import meow.pawdl.pawjects.browser.DetectedMediaItem
import meow.pawdl.pawjects.browser.DetectedMediaKind
import meow.pawdl.pawjects.ui.theme.PawDLIcons
import meow.pawdl.pawjects.ui.theme.PawDLMotion
import meow.pawdl.pawjects.ui.theme.StatusWarning

private enum class MediaKindFilter(val label: String) {
    ALL("All"),
    VIDEO("Videos"),
    AUDIO("Audio"),
    IMAGE("Images")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetectedMediaSheet(
    items: List<DetectedMediaItem>,
    pageUrl: String,
    expertMode: Boolean,
    onDownloadItem: (DetectedMediaItem) -> Unit,
    onDownloadBatch: (List<DetectedMediaItem>) -> Unit,
    onSendPageToDownloader: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var filter by remember { mutableStateOf(MediaKindFilter.ALL) }
    val selectedKeys = remember { mutableStateListOf<String>() }

    val videoCount = remember(items) { items.count { it.kind == DetectedMediaKind.VIDEO } }
    val audioCount = remember(items) { items.count { it.kind == DetectedMediaKind.AUDIO } }
    val imageCount = remember(items) { items.count { it.kind == DetectedMediaKind.IMAGE } }

    val filteredItems = remember(items, filter) {
        when (filter) {
            MediaKindFilter.ALL -> items
            MediaKindFilter.VIDEO -> items.filter { it.kind == DetectedMediaKind.VIDEO }
            MediaKindFilter.AUDIO -> items.filter { it.kind == DetectedMediaKind.AUDIO }
            MediaKindFilter.IMAGE -> items.filter { it.kind == DetectedMediaKind.IMAGE }
        }
    }

    val downloadableFiltered = remember(filteredItems) {
        filteredItems.filter { !it.isBlob && !it.isStreamingManifest }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Detected media",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold)
                    )
                    Text(
                        text = "${items.size} found on this page",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (downloadableFiltered.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            if (selectedKeys.size == downloadableFiltered.size) {
                                selectedKeys.clear()
                            } else {
                                selectedKeys.clear()
                                selectedKeys.addAll(downloadableFiltered.map { it.canonicalUrl })
                            }
                        },
                        modifier = Modifier.testTag("detected_select_all")
                    ) {
                        Text(
                            if (selectedKeys.size == downloadableFiltered.size) "None" else "Select all",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            // Kind filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val tabs = listOf(
                    MediaKindFilter.ALL to items.size,
                    MediaKindFilter.VIDEO to videoCount,
                    MediaKindFilter.AUDIO to audioCount,
                    MediaKindFilter.IMAGE to imageCount
                )
                tabs.forEach { (kindFilter, count) ->
                    val selected = filter == kindFilter
                    val bg by animateColorAsState(
                        targetValue = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        animationSpec = PawDLMotion.effectsFast(),
                        label = "media_filter_bg"
                    )
                    val fg by animateColorAsState(
                        targetValue = if (selected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        animationSpec = PawDLMotion.effectsFast(),
                        label = "media_filter_fg"
                    )
                    Surface(
                        onClick = { filter = kindFilter },
                        shape = RoundedCornerShape(if (selected) 20.dp else 12.dp),
                        color = bg,
                        contentColor = fg,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("detected_filter_${kindFilter.name.lowercase()}")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = "${kindFilter.label} ($count)",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                )
                            )
                        }
                    }
                }
            }

            if (filteredItems.isEmpty()) {
                TonalPanel(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = PawDLIcons.Inbox,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(30.dp)
                        )
                        Text(
                            text = "No matching media yet",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Play a video or scroll the page to detect streams and images.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (pageUrl.startsWith("http")) {
                            Spacer(Modifier.height(4.dp))
                            ExpressiveTonalButton(
                                onClick = {
                                    onSendPageToDownloader(pageUrl)
                                    onDismiss()
                                },
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Try page link on Home")
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(filteredItems, key = { it.canonicalUrl }) { item ->
                        val isSelected = item.canonicalUrl in selectedKeys
                        val needsExtractor = item.isBlob || item.isStreamingManifest
                        DetectedMediaRow(
                            item = item,
                            expertMode = expertMode,
                            selected = isSelected,
                            needsExtractor = needsExtractor,
                            onToggleSelect = {
                                if (!needsExtractor) {
                                    if (isSelected) selectedKeys.remove(item.canonicalUrl)
                                    else selectedKeys.add(item.canonicalUrl)
                                }
                            },
                            onDownload = {
                                if (needsExtractor) {
                                    onSendPageToDownloader(pageUrl.ifBlank { item.url })
                                } else {
                                    onDownloadItem(item)
                                }
                                onDismiss()
                            }
                        )
                    }
                }

                if (selectedKeys.isNotEmpty()) {
                    val chosen = items.filter { it.canonicalUrl in selectedKeys }
                    ExpressiveButton(
                        onClick = {
                            onDownloadBatch(chosen)
                            selectedKeys.clear()
                            onDismiss()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("detected_batch_download_button")
                    ) {
                        Icon(
                            imageVector = PawDLIcons.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Download ${chosen.size} selected",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetectedMediaRow(
    item: DetectedMediaItem,
    expertMode: Boolean,
    selected: Boolean,
    needsExtractor: Boolean,
    onToggleSelect: () -> Unit,
    onDownload: () -> Unit
) {
    TonalPanel(
        modifier = Modifier.fillMaxWidth(),
        containerColor = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        shape = RoundedCornerShape(18.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!needsExtractor) {
                Checkbox(
                    checked = selected,
                    onCheckedChange = { onToggleSelect() }
                )
            } else {
                Spacer(Modifier.width(8.dp))
            }

            if (item.kind == DetectedMediaKind.IMAGE && !item.isBlob) {
                AsyncImage(
                    model = item.url,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when (item.kind) {
                            DetectedMediaKind.VIDEO -> PawDLIcons.VideoFile
                            DetectedMediaKind.AUDIO -> PawDLIcons.FileAudioTrack
                            DetectedMediaKind.IMAGE -> PawDLIcons.FileImage
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = buildList {
                            add(item.kind.label)
                            item.resolutionLabel?.let { add(it) }
                            if (expertMode && item.mimeType.isNotBlank()) add(item.mimeType)
                        }.joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (needsExtractor) {
                        StatusPill(
                            text = if (item.isBlob) "Stream" else "HLS/DASH",
                            color = StatusWarning
                        )
                    }
                }
            }

            IconButton(
                onClick = onDownload,
                modifier = Modifier.testTag("detected_download_${item.canonicalUrl.hashCode()}")
            ) {
                Icon(
                    imageVector = if (needsExtractor) PawDLIcons.OpenInNew else PawDLIcons.Download,
                    contentDescription = if (needsExtractor) "Open in downloader" else "Download",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
