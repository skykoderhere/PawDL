package meow.pawdl.pawjects.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import meow.pawdl.pawjects.R
import meow.pawdl.pawjects.engine.FormatPreset
import meow.pawdl.pawjects.engine.ParsedMediaFormat
import meow.pawdl.pawjects.ui.InfoFetchState
import meow.pawdl.pawjects.ui.screens.MediaPreviewCard
import meow.pawdl.pawjects.ui.theme.StatusError
import meow.pawdl.pawjects.util.UrlUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareDownloadSheet(
    url: String,
    selectedPreset: FormatPreset,
    selectedCustomFormat: ParsedMediaFormat?,
    infoState: InfoFetchState,
    onSelectPreset: (FormatPreset) -> Unit,
    onSelectCustomFormat: (ParsedMediaFormat?) -> Unit,
    onDownload: () -> Unit,
    onSendToBot: (String) -> Unit,
    onShareToTelegram: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val ctaFormatLabel = selectedCustomFormat?.displayTitle ?: selectedPreset.label

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.share_sheet_title),
                    style = MaterialTheme.typography.titleMedium
                )
                PlatformTag(label = UrlUtils.detectPlatform(url).label)
            }

            Text(
                text = url,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            when (infoState) {
                is InfoFetchState.Loading -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                is InfoFetchState.Loaded -> {
                    MediaPreviewCard(info = infoState.info)
                    AdvancedFormatsPicker(
                        formats = infoState.info.formats,
                        selectedFormat = selectedCustomFormat,
                        onSelectFormat = onSelectCustomFormat
                    )
                }
                is InfoFetchState.Error -> Text(
                    text = infoState.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusError
                )
                InfoFetchState.Idle -> Unit
            }

            FormatChipRow(selectedPreset = selectedPreset, onSelect = onSelectPreset)

            Button(
                onClick = onDownload,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("share_sheet_download_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Download,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text("${stringResource(R.string.action_download)} · $ctaFormatLabel")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BotHandoffChip(
                    onClick = {
                        onSendToBot(url)
                        onDismiss()
                    },
                    label = stringResource(R.string.action_send_bot)
                )
                TextButton(
                    onClick = {
                        onShareToTelegram(url)
                        onDismiss()
                    }
                ) {
                    Text(stringResource(R.string.action_share_telegram))
                }
            }
        }
    }
}
