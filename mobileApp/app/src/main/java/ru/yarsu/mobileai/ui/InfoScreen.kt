package ru.yarsu.mobileai.ui

import android.content.Context
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.OfflineBolt
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ru.yarsu.mobileai.ml.ModelCatalog
import ru.yarsu.mobileai.ml.ModelFamily
import ru.yarsu.mobileai.ml.ModelStorage
import ru.yarsu.mobileai.ui.theme.AccentEmerald
import ru.yarsu.mobileai.ui.theme.MonoMediumStyle
import ru.yarsu.mobileai.ui.theme.MonoSmallStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InfoScreen() {
    val context = LocalContext.current
    val sizes = remember {
        ModelCatalog.allSpecs().associateWith { spec ->
            ModelStorage.downloadedSizeBytes(context, spec)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "Система и методология",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "Аппаратная конфигурация устройства и параметры среды выполнения",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        StitchInfoCard(
            title = "Процессор и система",
            icon = Icons.Filled.DeveloperBoard,
            iconTint = MaterialTheme.colorScheme.secondary,
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                InfoRow("SoC", Build.SOC_MODEL)
            }
            InfoRow("Устройство", "${Build.MANUFACTURER} ${Build.MODEL}")
            InfoRow("Android API", "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            InfoRow("ABI", Build.SUPPORTED_ABIS.joinToString(", "), showDivider = false)
        }

        StitchInfoCard(
            title = "Архитектура TFLite / LiteRT",
            icon = Icons.Filled.OfflineBolt,
            iconTint = AccentEmerald,
        ) {
            Text(
                text = "Все модели выполняются полностью офлайн через движок LiteRT (TensorFlow Lite). " +
                    "Поддерживается аппаратное ускорение через CPU (XNNPACK), GPU и опциональный NPU, " +
                    "а также локальное дообучение весов головы классификатора.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("LiteRT 2.4.1", "Офлайн-инференс", "XNNPACK", "224×224 [-1, 1]").forEach { tag ->
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Text(
                            text = tag,
                            style = MonoSmallStyle,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }

        StitchInfoCard(
            title = "Методология бенчмарка",
            icon = Icons.Filled.Timer,
            iconTint = MaterialTheme.colorScheme.secondary,
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Text(
                    text = "5 прогревов + 30 замеров, пауза 400 мс",
                    style = MonoMediumStyle,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(12.dp),
                )
            }
            Text(
                text = "Перед серией замеров выполняются 5 холостых прогонов для прогрева кэша и компиляции графа. " +
                    "Между конфигурациями выдерживается пауза 400 мс для снижения теплового троттлинга. " +
                    "Фиксируются медиана (p50), p95, среднее время, FPS и температура батареи.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        StitchInfoCard(
            title = "Модели и размеры",
            icon = Icons.Filled.Memory,
            iconTint = MaterialTheme.colorScheme.primary,
        ) {
            ModelFamily.entries.forEachIndexed { familyIndex, family ->
                if (familyIndex > 0) {
                    Spacer(Modifier.height(4.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(4.dp))
                }
                Text(
                    text = family.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = family.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ModelCatalog.precisions.forEachIndexed { pIdx, precision ->
                    val spec = ModelCatalog.spec(family, precision)
                    val size = sizes[spec] ?: 0L
                    val expected = ModelStorage.expectedSizeBytes(spec)
                    val valueText = when {
                        size > 0 -> "${formatMb(size)} · скачана"
                        expected > 0 -> "не скачана (${formatMb(expected)})"
                        else -> "не скачана"
                    }
                    InfoRow(
                        label = spec.precision.displayName,
                        value = valueText,
                        showDivider = pIdx < ModelCatalog.precisions.lastIndex,
                    )
                }
            }
        }
    }
}

@Composable
private fun StitchInfoCard(
    title: String,
    icon: ImageVector,
    iconTint: Color,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            content()
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String, showDivider: Boolean = true) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = value,
                style = MonoSmallStyle,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.End,
            )
        }
        if (showDivider) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        }
    }
}
