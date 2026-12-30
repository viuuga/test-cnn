package ru.yarsu.mobileai.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ru.yarsu.mobileai.ml.ModelSpec
import ru.yarsu.mobileai.ml.PersonalModel
import ru.yarsu.mobileai.ui.training.ActiveSelectionCard
import ru.yarsu.mobileai.ui.training.EpochsSelector
import ru.yarsu.mobileai.ui.training.PersonalModelsListSection
import ru.yarsu.mobileai.ui.training.TrainingModeChoiceDialog
import ru.yarsu.mobileai.ui.training.TrainingModeSelector
import ru.yarsu.mobileai.ui.training.TrainingProgressCard
import ru.yarsu.mobileai.vm.TrainingViewModel

@Composable
fun TrainingScreen(
    viewModel: TrainingViewModel = viewModel(),
    currentModel: ModelSpec? = null,
    currentPersonalModel: PersonalModel? = null,
    personalModels: List<PersonalModel> = emptyList(),
    onPersonalModelsChanged: () -> Unit = {},
    onUsePersonalModel: (PersonalModel) -> Unit = {},
    onDeletePersonalModel: (PersonalModel) -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { viewModel.refresh() }
    LaunchedEffect(state.personalModels) { onPersonalModelsChanged() }
    LaunchedEffect(currentModel, currentPersonalModel) {
        viewModel.openTrainingMode(currentModel, currentPersonalModel)
    }

    val hasProgress = state.training ||
        state.progress.isNotEmpty() ||
        state.lastLoss != null ||
        state.checkpointPath != null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "Дообучение на устройстве",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "Локальный Transfer Learning без отправки данных в облако",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        OutlinedButton(
            onClick = { viewModel.openTrainingMode(currentModel, currentPersonalModel) },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Выбрать датасет, модель и режим дообучения")
        }

        if (state.selectedDataset != null || state.activePersonalModel != null) {
            ActiveSelectionCard(
                dataset = state.selectedDataset,
                activeModel = state.activePersonalModel,
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Имя новой модели",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = state.newModelName,
                onValueChange = viewModel::setNewModelName,
                placeholder = { Text("Например: Растения_офиса_v3") },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
        }

        TrainingModeSelector(
            selectedMode = state.trainingMode,
            activeModel = state.activePersonalModel,
            enabled = !state.training,
            onSelectMode = viewModel::setTrainingMode,
        )

        EpochsSelector(
            epochs = state.epochs,
            enabled = !state.training,
            onSelectEpochs = viewModel::setEpochs,
        )

        Button(
            onClick = {
                viewModel.train()
                onPersonalModelsChanged()
            },
            enabled = !state.training &&
                state.activePersonalModel != null &&
                (state.selectedDataset?.exampleCount ?: 0) > 0,
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            contentPadding = PaddingValues(vertical = 14.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (state.training) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
                Spacer(Modifier.width(8.dp))
            } else {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = if (state.training) "Обучение…" else "Запустить обучение",
                style = MaterialTheme.typography.labelLarge,
            )
        }

        if (hasProgress) {
            TrainingProgressCard(state = state)
        }

        state.message?.let {
            Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
        }
        state.error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        if (state.canUsePersonalModel) {
            Button(
                onClick = { viewModel.personalModelForUse()?.let(onUsePersonalModel) },
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Использовать отдельную модель сразу")
            }
        }

        if (state.personalModels.isNotEmpty()) {
            PersonalModelsListSection(
                models = state.personalModels,
                onUse = onUsePersonalModel,
                onDelete = { model ->
                    viewModel.deletePersonalModel(model)
                    onDeletePersonalModel(model)
                    onPersonalModelsChanged()
                },
            )
        }
    }

    if (state.awaitingChoice) {
        TrainingModeChoiceDialog(
            state = state,
            onClose = viewModel::closeChoice,
            onSelectModel = viewModel::setSelectedModel,
            onSelectPersonalModel = viewModel::selectPersonalModel,
            onSelectDataset = viewModel::setDataset,
            onNameChange = viewModel::setNewModelName,
            onChooseMode = { mode -> viewModel.chooseFineTuneMode(mode, onPersonalModelsChanged) },
        )
    }
}
