package ru.yarsu.mobileai.ui.models

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ru.yarsu.mobileai.ml.ModelSpec
import ru.yarsu.mobileai.ui.LocalAppLanguage
import ru.yarsu.mobileai.ui.formatMb
import ru.yarsu.mobileai.ui.theme.MonoSmallStyle
import ru.yarsu.mobileai.ui.tr

@Composable
internal fun DownloadModelDialog(
    spec: ModelSpec,
    expectedBytes: Long,
    isDownloading: Boolean,
    downloadedBytes: Long,
    totalBytes: Long,
    errorMessage: String?,
    onConfirmDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sizeSuffix = if (expectedBytes > 0L) " (~${formatMb(expectedBytes)})" else ""
    val lang = LocalAppLanguage.current

    AlertDialog(
        onDismissRequest = { if (!isDownloading) onDismiss() },
        title = {
            Text(
                if (isDownloading) tr("Загрузка модели", "Downloading model")
                else tr("Скачать модель?", "Download model?"),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${spec.displayName}$sizeSuffix",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                if (!isDownloading) {
                    Text(
                        text = tr(
                            "Эта квантизация не установлена на устройстве. Загрузить файл из удалённого хранилища?",
                            "This quantization is not installed on the device. Download from remote storage?",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    val progress = if (totalBytes > 0L) {
                        (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    if (totalBytes > 0L) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = "${formatMb(downloadedBytes)} / ${formatMb(totalBytes)} (${(progress * 100).toInt()}%)",
                            style = MonoSmallStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(
                            text = lang.tr("Скачано: ${formatMb(downloadedBytes)}", "Downloaded: ${formatMb(downloadedBytes)}"),
                            style = MonoSmallStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                errorMessage?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            if (!isDownloading) {
                TextButton(onClick = onConfirmDownload) {
                    Text(tr("Скачать", "Download"))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { if (isDownloading) onCancelDownload() else onDismiss() }) {
                Text(if (isDownloading) tr("Отменить", "Cancel") else tr("Закрыть", "Close"))
            }
        },
    )
}

@Composable
internal fun ManageModelDialog(
    spec: ModelSpec,
    sizeBytes: Long,
    onRetrain: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(spec.displayName) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (sizeBytes > 0L) {
                        tr(
                            "Занимает на устройстве: ${formatMb(sizeBytes)}",
                            "Size on device: ${formatMb(sizeBytes)}",
                        )
                    } else {
                        tr("Модель установлена на устройстве.", "Model is installed on device.")
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = if (spec.family.supportsOnDeviceTraining) {
                        tr(
                            "Вы можете переобучить модель на своих данных или удалить её файл с устройства.",
                            "You can retrain this model on your data or delete its file from the device.",
                        )
                    } else {
                        tr(
                            "Для этой архитектуры дообучение на устройстве отключено. Вы можете удалить файл с устройства.",
                            "On-device training is disabled for this architecture. You can delete its file from the device.",
                        )
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (spec.family.supportsOnDeviceTraining) {
                    TextButton(onClick = onRetrain) {
                        Text(tr("Переобучить", "Retrain"))
                    }
                }
                TextButton(
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    onClick = onDelete,
                ) {
                    Text(tr("Удалить", "Delete"))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("Отмена", "Cancel"))
            }
        },
    )
}
