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
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ru.yarsu.mobileai.ml.ModelSpec
import ru.yarsu.mobileai.ml.ModelStorage
import ru.yarsu.mobileai.ml.PersonalModel
import ru.yarsu.mobileai.ui.training.DatasetPickerDialog
import ru.yarsu.mobileai.ui.training.EpochsSelector
import ru.yarsu.mobileai.ui.training.FineTuneModePickerDialog
import ru.yarsu.mobileai.ui.training.PersonalModelsListSection
import ru.yarsu.mobileai.ui.training.TrainingModelPickerDialog
import ru.yarsu.mobileai.ui.training.TrainingProgressCard
import ru.yarsu.mobileai.ui.training.TrainingSelectorCard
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
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()

    var showDatasetPicker by remember { mutableStateOf(false) }
    var showModelPicker by remember { mutableStateOf(false) }
    var showModePicker by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { viewModel.refresh() }
    LaunchedEffect(state.personalModels) { onPersonalModelsChanged() }
    LaunchedEffect(currentModel, currentPersonalModel) {
        viewModel.syncInitialSelection(currentModel, currentPersonalModel)
    }

    val isSelectedBaseDownloaded = remember(state.selectedModel, state.selectedPersonalModel, showModelPicker) {
        state.selectedPersonalModel != null || ModelStorage.isDownloaded(context, state.selectedModel)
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
                text = tr("Дообучение на устройстве", "On-device training"),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = tr(
                    "Локальный Transfer Learning без отправки данных в облако",
                    "Local Transfer Learning without sending data to the cloud",
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val dataset = state.selectedDataset
            TrainingSelectorCard(
                title = tr("1. Датасет", "1. Dataset"),
                value = dataset?.name ?: tr("Не выбран", "Not selected"),
                subtitle = if (dataset != null) {
                    tr(
                        "${dataset.exampleCount} фото · ${dataset.labelsRu.size} классов",
                        "${dataset.exampleCount} photos · ${dataset.labelsRu.size} classes",
                    )
                } else {
                    tr("Нажмите, чтобы выбрать датасет", "Tap to choose a dataset")
                },
                icon = Icons.Filled.PhotoLibrary,
                isWarning = dataset == null || dataset.exampleCount == 0,
                enabled = !state.training,
                onClick = { showDatasetPicker = true },
            )

            val personal = state.selectedPersonalModel
            TrainingSelectorCard(
                title = tr("2. Модель", "2. Model"),
                value = personal?.displayName ?: state.selectedModel.displayName,
                subtitle = when {
                    personal != null -> tr(
                        "Личная модель · ${personal.sourceModel.displayName}",
                        "Personal model · ${personal.sourceModel.displayName}",
                    )
                    isSelectedBaseDownloaded -> tr("Скачана на устройство", "Downloaded on device")
                    else -> tr(
                        "Не скачана — нажмите, чтобы скачать или выбрать другую",
                        "Not downloaded — tap to download or choose another",
                    )
                },
                icon = Icons.Filled.Memory,
                isWarning = !isSelectedBaseDownloaded,
                enabled = !state.training,
                onClick = { showModelPicker = true },
            )

            TrainingSelectorCard(
                title = tr("3. Режим создания модели", "3. Model creation mode"),
                value = state.fineTuneMode.titleRu,
                subtitle = tr("Нажмите, чтобы изменить режим", "Tap to change mode"),
                icon = Icons.Filled.Tune,
                enabled = !state.training,
                onClick = { showModePicker = true },
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = tr("Имя новой модели", "New model name"),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = state.newModelName,
                onValueChange = viewModel::setNewModelName,
                placeholder = { Text(tr("Например: Растения_офиса_v3", "e.g. Office_plants_v3")) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
        }

        EpochsSelector(
            epochs = state.epochs,
            maxEpochs = TrainingViewModel.MAX_EPOCHS,
            enabled = !state.training,
            onSelectEpochs = viewModel::setEpochs,
        )

        Button(
            onClick = {
                viewModel.train()
                onPersonalModelsChanged()
            },
            enabled = !state.training &&
                isSelectedBaseDownloaded &&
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
                text = if (state.training) tr("Обучение…", "Training…") else tr("Запустить обучение", "Start training"),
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

    if (showDatasetPicker) {
        DatasetPickerDialog(
            datasets = state.datasets,
            selectedDataset = state.selectedDataset,
            onSelect = viewModel::setDataset,
            onDismiss = { showDatasetPicker = false },
        )
    }

    if (showModelPicker) {
        TrainingModelPickerDialog(
            selectedModel = state.selectedModel,
            selectedPersonalModel = state.selectedPersonalModel,
            personalModels = state.personalModels,
            onSelectBaseModel = viewModel::setSelectedModel,
            onSelectPersonalModel = { model -> viewModel.selectPersonalModel(model) },
            onDismiss = { showModelPicker = false },
        )
    }

    if (showModePicker) {
        FineTuneModePickerDialog(
            selectedMode = state.fineTuneMode,
            onSelect = viewModel::setFineTuneMode,
            onDismiss = { showModePicker = false },
        )
    }
}
