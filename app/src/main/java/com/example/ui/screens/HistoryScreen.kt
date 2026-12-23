package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.SynthesisHistoryEntity
import com.example.ui.theme.MonoReadoutStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    items: List<SynthesisHistoryEntity>,
    query: String,
    onQueryChange: (String) -> Unit,
    onPlay: (SynthesisHistoryEntity) -> Unit,
    onShare: (SynthesisHistoryEntity) -> Unit,
    onLoadToEditor: (SynthesisHistoryEntity) -> Unit,
    onDelete: (SynthesisHistoryEntity, Boolean) -> Unit,
    onClearAll: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var confirmClear by remember { mutableStateOf(false) }
    var deleteFilesOnClear by remember { mutableStateOf(false) }
    var pendingDeleteItem by remember { mutableStateOf<SynthesisHistoryEntity?>(null) }
    var deleteFileForSingleItem by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 720.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.history_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (items.isNotEmpty()) {
                TextButton(
                    onClick = {
                        deleteFilesOnClear = false
                        confirmClear = true
                    },
                    modifier = Modifier.testTag("history_clear_all_button"),
                ) {
                    Text(
                        text = stringResource(R.string.history_clear_all),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = { Text(stringResource(R.string.history_search_hint)) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("history_search_input"),
        )

        if (items.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(24.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(68.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(34.dp),
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.history_empty_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.history_empty_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(items, key = { it.id }) { item ->
                    HistoryItemCard(
                        item = item,
                        onPlay = { onPlay(item) },
                        onShare = { onShare(item) },
                        onLoadToEditor = { onLoadToEditor(item) },
                        onDelete = {
                            if (!item.savedFileUri.isNullOrBlank()) {
                                deleteFileForSingleItem = false
                                pendingDeleteItem = item
                            } else {
                                onDelete(item, false)
                            }
                        },
                    )
                }
            }
        }
    }

    if (confirmClear) {
        ClearHistoryDialog(
            title = "پاک کردن تاریخچه",
            defaultOptionText = "فقط پاک کردن تاریخچه و حفظ فایل‌های صوتی",
            deleteOptionText = "پاک کردن تاریخچه به همراه تمام فایل‌های صوتی مرتبط",
            warningText = "هشدار: در صورت فعال کردن این گزینه، تمام فایل‌های صوتی WAV ذخیره‌شدهٔ مرتبط برای همیشه حذف می‌شوند و قابل بازیابی نیستند.",
            confirmLabel = if (deleteFilesOnClear) "حذف تاریخچه و فایل‌ها" else "پاک کردن تاریخچه",
            deleteAudioChecked = deleteFilesOnClear,
            onCheckedChange = { deleteFilesOnClear = it },
            onConfirm = {
                val shouldDeleteFiles = deleteFilesOnClear
                confirmClear = false
                deleteFilesOnClear = false
                onClearAll(shouldDeleteFiles)
            },
            onDismiss = {
                confirmClear = false
                deleteFilesOnClear = false
            },
        )
    }

    pendingDeleteItem?.let { item ->
        ClearHistoryDialog(
            title = "حذف مورد از تاریخچه",
            defaultOptionText = "فقط حذف از تاریخچه و حفظ فایل صوتی",
            deleteOptionText = "حذف مورد به همراه فایل صوتی مرتبط",
            warningText = "هشدار: در صورت فعال کردن این گزینه، فایل «${item.savedFileName.orEmpty()}» برای همیشه حذف می‌شود.",
            confirmLabel = if (deleteFileForSingleItem) "حذف مورد و فایل" else "حذف از تاریخچه",
            deleteAudioChecked = deleteFileForSingleItem,
            onCheckedChange = { deleteFileForSingleItem = it },
            onConfirm = {
                val shouldDeleteFile = deleteFileForSingleItem
                pendingDeleteItem = null
                deleteFileForSingleItem = false
                onDelete(item, shouldDeleteFile)
            },
            onDismiss = {
                pendingDeleteItem = null
                deleteFileForSingleItem = false
            },
        )
    }
}

@Composable
private fun ClearHistoryDialog(
    title: String,
    defaultOptionText: String,
    deleteOptionText: String,
    warningText: String,
    confirmLabel: String,
    deleteAudioChecked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = defaultOptionText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (deleteAudioChecked) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    border = BorderStroke(
                        1.dp,
                        if (deleteAudioChecked) {
                            MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onCheckedChange(!deleteAudioChecked) }
                        .testTag("history_delete_audio_checkbox_row"),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Checkbox(
                                checked = deleteAudioChecked,
                                onCheckedChange = onCheckedChange,
                                colors = CheckboxDefaults.colors(
                                    checkedColor = MaterialTheme.colorScheme.error,
                                    checkmarkColor = MaterialTheme.colorScheme.onError,
                                ),
                                modifier = Modifier.testTag("history_delete_audio_checkbox"),
                            )
                            Text(
                                text = deleteOptionText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (deleteAudioChecked) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = if (deleteAudioChecked) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(16.dp),
                            )
                            Text(
                                text = warningText,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (deleteAudioChecked) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = if (deleteAudioChecked) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                ),
                modifier = Modifier.testTag("history_confirm_clear_button"),
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("انصراف") }
        },
    )
}

@Composable
private fun HistoryItemCard(
    item: SynthesisHistoryEntity,
    onPlay: () -> Unit,
    onShare: () -> Unit,
    onLoadToEditor: () -> Unit,
    onDelete: () -> Unit,
) {
    val dateLabel = remember(item.createdAtMs) {
        SimpleDateFormat("yyyy/MM/dd  HH:mm", Locale.US).format(Date(item.createdAtMs))
    }
    val hasFile = !item.savedFileUri.isNullOrBlank()

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("history_item_${item.id}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (hasFile) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = if (hasFile) Icons.Rounded.AudioFile else Icons.Rounded.VolumeUp,
                            contentDescription = null,
                            tint = if (hasFile) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = if (hasFile) "فایل WAV" else "استریم",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (hasFile) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                        )
                    }
                }
                Text(
                    text = item.voiceNameFa,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = dateLabel,
                    style = MonoReadoutStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Text(
                text = item.text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )

            if (hasFile && !item.savedFileName.isNullOrBlank()) {
                val kb = (item.fileSizeBytes / 1024L).coerceAtLeast(1L)
                Text(
                    text = "${item.savedFileName} • $kb KB",
                    style = MonoReadoutStyle,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.height(2.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onPlay) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.cd_play_audio),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                IconButton(onClick = onLoadToEditor) {
                    Icon(
                        imageVector = Icons.Rounded.EditNote,
                        contentDescription = stringResource(R.string.cd_load_text),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (hasFile) {
                    IconButton(onClick = onShare) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = stringResource(R.string.cd_share_audio),
                            tint = MaterialTheme.colorScheme.secondary,
                        )
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.cd_delete_item),
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}
