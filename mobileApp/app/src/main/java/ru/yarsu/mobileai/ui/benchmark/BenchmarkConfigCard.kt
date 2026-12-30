package ru.yarsu.mobileai.ui.benchmark

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ru.yarsu.mobileai.ml.ModelFamily
import ru.yarsu.mobileai.ml.Precision
import ru.yarsu.mobileai.ui.theme.MonoSmallStyle
import ru.yarsu.mobileai.vm.BenchmarkUiState
import ru.yarsu.mobileai.vm.BenchmarkViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BenchmarkConfigurationCard(
    state: BenchmarkUiState,
    viewModel: BenchmarkViewModel,
) {
    val enabled = !state.running
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FilterSection("Модели") {
                ModelFamily.entries.forEach { family ->
                    FilterPill(
                        label = family.displayName,
                        selected = family in state.families,
                        enabled = enabled,
                        mono = false,
                        onClick = { viewModel.toggleFamily(family) },
                    )
                }
            }
            FilterSection("Квантизация") {
                Precision.entries.forEach { precision ->
                    FilterPill(
                        label = precision.displayName,
                        selected = precision in state.precisions,
                        enabled = enabled,
                        mono = true,
                        onClick = { viewModel.togglePrecision(precision) },
                    )
                }
            }
            FilterSection("Ускорители") {
                FilterPill("CPU", state.useCpu, enabled, mono = true) { viewModel.setCpu(!state.useCpu) }
                FilterPill("GPU", state.useGpu, enabled, mono = true) { viewModel.setGpu(!state.useGpu) }
                FilterPill("NPU", state.useNpu, enabled, mono = true) { viewModel.setNpu(!state.useNpu) }
            }
            if (state.useCpu) {
                FilterSection("Потоки CPU") {
                    listOf(1, 2, 4, 8).forEach { threads ->
                        FilterPill(
                            label = threads.toString(),
                            selected = threads in state.threads,
                            enabled = enabled,
                            mono = true,
                            onClick = { viewModel.toggleThreads(threads) },
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            NumberStepper(
                label = "Прогрев",
                value = state.warmups,
                range = 0..50,
                enabled = enabled,
                onChange = viewModel::setWarmups,
            )
            NumberStepper(
                label = "Измеряемых запусков",
                value = state.runs,
                range = 5..200,
                enabled = enabled,
                onChange = viewModel::setRuns,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            content()
        }
    }
}

@Composable
private fun FilterPill(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    mono: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = CircleShape,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
        },
        border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.clickable(enabled = enabled, onClick = onClick),
    ) {
        Text(
            text = label,
            style = if (mono) MonoSmallStyle else MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun NumberStepper(
    label: String,
    value: Int,
    range: IntRange,
    enabled: Boolean = true,
    onChange: (Int) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        OutlinedButton(
            onClick = { onChange(value - 1) },
            enabled = enabled && value > range.first,
            modifier = Modifier.size(34.dp),
            shape = CircleShape,
            contentPadding = PaddingValues(0.dp),
        ) {
            Text("−")
        }
        Text(
            text = value.toString(),
            modifier = Modifier.width(44.dp),
            textAlign = TextAlign.Center,
            style = MonoSmallStyle,
        )
        OutlinedButton(
            onClick = { onChange(value + 1) },
            enabled = enabled && value < range.last,
            modifier = Modifier.size(34.dp),
            shape = CircleShape,
            contentPadding = PaddingValues(0.dp),
        ) {
            Text("+")
        }
    }
}
