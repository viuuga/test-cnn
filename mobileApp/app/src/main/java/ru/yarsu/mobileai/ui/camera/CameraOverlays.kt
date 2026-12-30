package ru.yarsu.mobileai.ui.camera

import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ru.yarsu.mobileai.ml.AcceleratorKind
import ru.yarsu.mobileai.ml.ModelCatalog
import ru.yarsu.mobileai.ml.ModelFamily
import ru.yarsu.mobileai.ml.Precision
import ru.yarsu.mobileai.ui.ChipRow
import ru.yarsu.mobileai.ui.SelectChip
import ru.yarsu.mobileai.ui.formatMs
import ru.yarsu.mobileai.ui.formatPercent
import ru.yarsu.mobileai.vm.ClassifiedImage
import ru.yarsu.mobileai.vm.ClassifierUiState
import ru.yarsu.mobileai.vm.ClassifierViewModel

@Composable
internal fun ClassificationCard(
    result: ClassifiedImage,
    onClose: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
        ),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    bitmap = result.bitmap.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(10.dp)),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = result.modelLabel,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "${formatMs(result.latencyMs)} · ${result.acceleratorLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.Close, contentDescription = "Закрыть")
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))

            Column(
                modifier = Modifier
                    .height(150.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                result.predictions.forEachIndexed { index, prediction ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${index + 1}.",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.width(18.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row {
                                Text(
                                    text = prediction.label,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = formatPercent(prediction.confidence),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            LinearProgressIndicator(
                                progress = { prediction.confidence },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(2.dp)),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun MessageCard(
    text: String,
    color: Color,
    onDismiss: () -> Unit,
) {
    Surface(
        color = color,
        shape = RoundedCornerShape(12.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Filled.Close, contentDescription = "Скрыть")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ModelSettingsSheet(
    state: ClassifierUiState,
    viewModel: ClassifierViewModel,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "Модель и ускорение",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )

            val personalModel = state.personalModel
            if (personalModel != null) {
                Text(personalModel.displayName, style = MaterialTheme.typography.titleMedium)
                Text(
                    "Личная модель · база: ${personalModel.sourceModel.displayName}",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    "Квантизация: ${personalModel.sourceModel.precision.displayName}",
                    style = MaterialTheme.typography.bodySmall,
                )
            } else {
                ChipRow("Семейство моделей") {
                    ModelFamily.entries.forEach { family ->
                        SelectChip(
                            label = family.displayName,
                            selected = state.family == family,
                            onClick = { viewModel.setFamily(family) },
                        )
                    }
                }

                ChipRow("Точность") {
                    ModelCatalog.precisionsFor(state.family).forEach { precision ->
                        SelectChip(
                            label = precision.displayName,
                            selected = state.precision == precision,
                            onClick = { viewModel.setPrecision(precision) },
                        )
                    }
                }
            }

            ChipRow("Ускоритель") {
                AcceleratorKind.entries.forEach { accelerator ->
                    SelectChip(
                        label = accelerator.displayName,
                        selected = state.accelerator == accelerator,
                        onClick = { viewModel.setAccelerator(accelerator) },
                    )
                }
            }

            if (state.loading) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Загрузка и прогрев модели…", style = MaterialTheme.typography.bodySmall)
                }
            }

            state.notice?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
            }
            state.error?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }

            Text(
                text = "INT8 и DRQ могут не поддерживаться GPU — приложение " +
                    "автоматически переключится на CPU и покажет это в статусе.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
