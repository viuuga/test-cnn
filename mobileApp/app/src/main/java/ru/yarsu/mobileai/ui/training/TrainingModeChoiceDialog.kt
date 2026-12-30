package ru.yarsu.mobileai.ui.training

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ru.yarsu.mobileai.ml.Dataset
import ru.yarsu.mobileai.ml.ModelSpec
import ru.yarsu.mobileai.ml.PersonalFineTuneMode
import ru.yarsu.mobileai.ml.PersonalModel
import ru.yarsu.mobileai.vm.TrainingUiState

@Composable
internal fun TrainingModeChoiceDialog(
    state: TrainingUiState,
    onClose: () -> Unit,
    onSelectModel: (ModelSpec) -> Unit,
    onSelectPersonalModel: (PersonalModel?) -> Unit,
    onSelectDataset: (Dataset) -> Unit,
    onNameChange: (String) -> Unit,
    onChooseMode: (PersonalFineTuneMode) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Режим дообучения на телефоне") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("1. Выберите датасет", fontWeight = FontWeight.SemiBold)
                if (state.datasets.isEmpty()) {
                    Text(
                        "Нет датасетов. Создайте на вкладке «Датасеты».",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                state.datasets.forEach { dataset ->
                    val prefix = if (state.selectedDataset?.id == dataset.id) "✓ " else ""
                    OutlinedButton(
                        onClick = { onSelectDataset(dataset) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("$prefix${dataset.name} · фото ${dataset.exampleCount} · классов ${dataset.labelsRu.size}")
                    }
                }

                Text("2. Выберите модель для дообучения", fontWeight = FontWeight.SemiBold)
                state.availableModels.forEach { model ->
                    val selected = state.selectedPersonalModel == null && state.selectedModel == model
                    OutlinedButton(
                        onClick = {
                            onSelectPersonalModel(null)
                            onSelectModel(model)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text((if (selected) "✓ " else "") + model.displayName)
                    }
                }

                if (state.personalModels.isNotEmpty()) {
                    Text("Отдельные личные модели", style = MaterialTheme.typography.labelSmall)
                    state.personalModels.forEach { model ->
                        val prefix = if (state.selectedPersonalModel?.id == model.id) "✓ " else ""
                        OutlinedButton(
                            onClick = { onSelectPersonalModel(model) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("$prefix${model.displayName}")
                        }
                    }
                }

                Text("3. Введите имя новой модели", fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = state.newModelName,
                    onValueChange = onNameChange,
                    label = { Text("Имя дообученной модели") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )

                Text("4. Выберите режим", fontWeight = FontWeight.SemiBold)
                Button(
                    onClick = { onChooseMode(PersonalFineTuneMode.FINE_TUNE_THIS_MODEL) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(PersonalFineTuneMode.FINE_TUNE_THIS_MODEL.titleRu)
                }
                Button(
                    onClick = { onChooseMode(PersonalFineTuneMode.MAKE_COPY_AND_FINE_TUNE) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(PersonalFineTuneMode.MAKE_COPY_AND_FINE_TUNE.titleRu)
                }
                Text(
                    "Исходная модель не изменяется. Создаётся отдельная локальная модель; после обучения она появится в списке моделей.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Закрыть") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Отмена") } },
    )
}
