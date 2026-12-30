package ru.yarsu.mobileai.ui.benchmark

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Error
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ru.yarsu.mobileai.bench.BenchmarkResult
import ru.yarsu.mobileai.ml.AcceleratorKind
import ru.yarsu.mobileai.ui.formatFps
import ru.yarsu.mobileai.ui.formatMb
import ru.yarsu.mobileai.ui.formatMs
import ru.yarsu.mobileai.ui.theme.AccentEmerald
import ru.yarsu.mobileai.ui.theme.MonoLargeStyle
import ru.yarsu.mobileai.ui.theme.MonoSmallStyle
import java.util.Locale

@Composable
internal fun BenchmarkResultCard(result: BenchmarkResult) {
    val isError = result.error != null
    val accelLabel = if (result.config.accelerator == AcceleratorKind.CPU) {
        "CPU · ${result.config.threads} пот."
    } else {
        result.config.accelerator.displayName
    }
    val subtitle = if (result.modelSizeBytes > 0L) {
        "$accelLabel · ${formatMb(result.modelSizeBytes)}"
    } else {
        accelLabel
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (isError) {
                MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "${result.config.family.displayName} · ${result.config.precision.displayName}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = subtitle,
                        style = MonoSmallStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (isError) {
                    ErrorBadge()
                } else {
                    Text(
                        text = formatFps(result.fps),
                        style = MonoLargeStyle,
                        color = if (result.fps >= 60.0) AccentEmerald else MaterialTheme.colorScheme.secondary,
                    )
                }
            }

            if (isError) {
                Text(
                    text = result.error.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    MetricCol(
                        label = "p50 / p95",
                        value = "${formatNumMs(result.p50Ms)} / ${formatNumMs(result.p95Ms)} мс",
                        align = TextAlign.Start,
                        modifier = Modifier.weight(1.2f),
                    )
                    MetricCol(
                        label = "Среднее",
                        value = formatMs(result.meanMs),
                        align = TextAlign.Start,
                        modifier = Modifier.weight(1f),
                    )
                    MetricCol(
                        label = "Батарея",
                        value = result.batteryTempC?.let { String.format(Locale.US, "%.1f °C", it) } ?: "—",
                        align = TextAlign.End,
                        valueColor = AccentEmerald,
                        modifier = Modifier.weight(0.8f),
                    )
                }
            }
        }
    }
}

@Composable
private fun ErrorBadge() {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.errorContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                Icons.Filled.Error,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = "Ошибка",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
        }
    }
}

@Composable
private fun MetricCol(
    label: String,
    value: String,
    align: TextAlign,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = align,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = value,
            style = MonoSmallStyle,
            color = valueColor,
            textAlign = align,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun formatNumMs(value: Double): String = when {
    value <= 0.0 -> "—"
    value < 10.0 -> String.format(Locale.US, "%.2f", value)
    else -> String.format(Locale.US, "%.1f", value)
}
