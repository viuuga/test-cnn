package ru.yarsu.mobileai.ui.training

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import ru.yarsu.mobileai.ml.Dataset
import ru.yarsu.mobileai.ml.ModelCatalog
import ru.yarsu.mobileai.ml.ModelDownloader
import ru.yarsu.mobileai.ml.ModelFamily
import ru.yarsu.mobileai.ml.ModelSpec
import ru.yarsu.mobileai.ml.ModelStorage
import ru.yarsu.mobileai.ml.PersonalFineTuneMode
import ru.yarsu.mobileai.ml.PersonalModel
import ru.yarsu.mobileai.ml.Precision
import ru.yarsu.mobileai.ui.AppLanguage
import ru.yarsu.mobileai.ui.LocalAppLanguage
import ru.yarsu.mobileai.ui.formatMb
import ru.yarsu.mobileai.ui.models.DownloadModelDialog
import ru.yarsu.mobileai.ui.models.NavigationGroupCard
import ru.yarsu.mobileai.ui.models.PersonalModelCard
import ru.yarsu.mobileai.ui.models.QuantizationOptionCard
import ru.yarsu.mobileai.ui.models.paramTag
import ru.yarsu.mobileai.ui.theme.MonoSmallStyle
import ru.yarsu.mobileai.ui.tr

@Composable
internal fun DatasetPickerDialog(
    datasets: List<Dataset>,
    selectedDataset: Dataset?,
    onSelect: (Dataset) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Выберите датасет") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (datasets.isEmpty()) {
                    Text(
                        text = "Нет датасетов. Создайте датасет на вкладке «Датасеты».",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    datasets.forEach { dataset ->
                        val isSelected = selectedDataset?.id == dataset.id
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelect(dataset)
                                    onDismiss()
                                },
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLowest
                                },
                            ),
                            border = BorderStroke(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                            ),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = dataset.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "${dataset.exampleCount} фото · ${dataset.labelsRu.size} классов",
                                        style = MonoSmallStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = "Выбрано",
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } },
    )
}

@Composable
internal fun FineTuneModePickerDialog(
    selectedMode: PersonalFineTuneMode,
    onSelect: (PersonalFineTuneMode) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Режим дообучения") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PersonalFineTuneMode.entries.forEach { mode ->
                    val isSelected = selectedMode == mode
                    val subtitle = if (mode == PersonalFineTuneMode.FINE_TUNE_THIS_MODEL) {
                        "Если выбрана личная модель — дообучает её напрямую. Для базовой — создаёт отдельную модель."
                    } else {
                        "Создаёт новую копию выбранной модели и обучает её, не затрагивая оригинал."
                    }
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelect(mode)
                                onDismiss()
                            },
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLowest
                            },
                        ),
                        border = BorderStroke(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                        ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = mode.titleRu,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = "Выбрано",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } },
    )
}

@Composable
internal fun TrainingModelPickerDialog(
    selectedModel: ModelSpec,
    selectedPersonalModel: PersonalModel?,
    personalModels: List<PersonalModel>,
    onSelectBaseModel: (ModelSpec) -> Unit,
    onSelectPersonalModel: (PersonalModel) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    var selectedGroupId by remember { mutableStateOf<String?>(null) }
    var selectedVersionId by remember { mutableStateOf<String?>(null) }
    var selectedFamilyId by remember { mutableStateOf<String?>(null) }

    val selectedGroup = remember(selectedGroupId) {
        ModelCatalog.architectureGroups.firstOrNull { it.id == selectedGroupId }
    }
    val selectedVersion = remember(selectedGroup, selectedVersionId) {
        selectedGroup?.versions?.firstOrNull { it.id == selectedVersionId }
    }
    val selectedFamily = remember(selectedVersion, selectedFamilyId) {
        selectedVersion?.models?.firstOrNull { it.id == selectedFamilyId }
    }

    fun readInstalledMap(): Map<ModelSpec, Boolean> =
        ModelCatalog.allSpecs().associateWith { spec -> ModelStorage.isDownloaded(context, spec) }

    var installedMap by remember { mutableStateOf(readInstalledMap()) }
    var downloadDialogSpec by remember { mutableStateOf<ModelSpec?>(null) }
    var isDownloading by remember { mutableStateOf(false) }
    var downloadedBytes by remember { mutableLongStateOf(0L) }
    var totalBytes by remember { mutableLongStateOf(0L) }
    var downloadError by remember { mutableStateOf<String?>(null) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }

    val fp32Sizes = remember {
        ModelFamily.entries.associateWith { family ->
            ModelStorage.expectedSizeBytes(ModelCatalog.spec(family, Precision.FP32))
        }
    }

    fun isAnyInstalled(models: List<ModelFamily>): Boolean = models.any { family ->
        ModelCatalog.precisionsFor(family).any { precision ->
            installedMap[ModelCatalog.spec(family, precision)] == true
        }
    }

    fun navigateBack() {
        when {
            selectedFamily != null && (selectedVersion?.models?.size ?: 0) > 1 -> {
                selectedFamilyId = null
            }
            selectedVersion != null && (selectedGroup?.versions?.size ?: 0) > 1 -> {
                selectedFamilyId = null
                selectedVersionId = null
            }
            else -> {
                selectedFamilyId = null
                selectedVersionId = null
                selectedGroupId = null
            }
        }
    }

    LaunchedEffect(selectedGroupId, selectedVersionId, selectedFamilyId) {
        scrollState.scrollTo(0)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 660.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = when {
                            selectedGroup == null -> "Выберите модель"
                            selectedVersion == null -> selectedGroup.displayName
                            selectedFamily == null -> selectedVersion.displayName
                            else -> selectedFamily.displayName
                        },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    TextButton(onClick = onDismiss) { Text("Закрыть") }
                }

                Text(
                    text = if (selectedPersonalModel == null) {
                        "Текущая: ${selectedModel.displayName}"
                    } else {
                        "Текущая: ${selectedPersonalModel.displayName}"
                    },
                    style = MonoSmallStyle,
                    color = MaterialTheme.colorScheme.secondary,
                )

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 10.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(scrollState),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    when {
                        selectedGroup == null -> {
                            ModelCatalog.architectureGroups.forEach { group ->
                                val modelsCount = group.allModels.size
                                val badgeText = if (group.versions.size > 1) {
                                    "${group.versions.size} верс. · $modelsCount"
                                } else {
                                    "$modelsCount мод."
                                }
                                NavigationGroupCard(
                                    title = group.displayName,
                                    description = tr(group.description, group.descriptionEn),
                                    badgeText = badgeText,
                                    anyInstalled = isAnyInstalled(group.allModels),
                                    isFeatured = group.id == "convnext",
                                    onClick = {
                                        selectedGroupId = group.id
                                        if (group.versions.size == 1) {
                                            val onlyVersion = group.versions.first()
                                            selectedVersionId = onlyVersion.id
                                            selectedFamilyId = if (onlyVersion.models.size == 1) {
                                                onlyVersion.models.first().id
                                            } else {
                                                null
                                            }
                                        } else {
                                            selectedVersionId = null
                                            selectedFamilyId = null
                                        }
                                    },
                                )
                            }

                            if (personalModels.isNotEmpty()) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 4.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                )
                                Text(
                                    text = "Личные модели",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                personalModels.forEach { model ->
                                    PersonalModelCard(
                                        model = model,
                                        onSelect = {
                                            onSelectPersonalModel(model)
                                            onDismiss()
                                        },
                                        onDelete = {},
                                    )
                                }
                            }
                        }

                        selectedVersion == null -> {
                            PickerBackRow(
                                label = "Семейства моделей",
                                onClick = { navigateBack() },
                            )
                            selectedGroup.versions.forEach { version ->
                                NavigationGroupCard(
                                    title = version.displayName,
                                    description = tr(version.description, version.descriptionEn),
                                    badgeText = "${version.models.size}",
                                    anyInstalled = isAnyInstalled(version.models),
                                    onClick = {
                                        selectedVersionId = version.id
                                        selectedFamilyId = if (version.models.size == 1) {
                                            version.models.first().id
                                        } else {
                                            null
                                        }
                                    },
                                )
                            }
                        }

                        selectedFamily == null -> {
                            val backLabel = if (selectedGroup.versions.size > 1) {
                                selectedGroup.displayName
                            } else {
                                "Семейства моделей"
                            }
                            PickerBackRow(
                                label = backLabel,
                                onClick = { navigateBack() },
                            )
                            selectedVersion.models.forEach { family ->
                                val fp32Size = fp32Sizes[family] ?: 0L
                                val badgeText = if (fp32Size > 0L) {
                                    "${family.paramTag} · ${formatMb(fp32Size)}"
                                } else {
                                    family.paramTag
                                }
                                NavigationGroupCard(
                                    title = family.displayName,
                                    description = tr(family.description, family.descriptionEn),
                                    badgeText = badgeText,
                                    anyInstalled = isAnyInstalled(listOf(family)),
                                    isFeatured = family == ModelFamily.CONVNEXT_V2_LARGE,
                                    onClick = { selectedFamilyId = family.id },
                                )
                            }
                        }

                        else -> {
                            val backLabel = when {
                                selectedVersion.models.size > 1 -> selectedVersion.displayName
                                selectedGroup.versions.size > 1 -> selectedGroup.displayName
                                else -> "Семейства моделей"
                            }
                            PickerBackRow(
                                label = backLabel,
                                onClick = { navigateBack() },
                            )
                            Text(
                                text = "Нажмите на скачанную квантизацию для выбора или на красную для загрузки.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            ModelCatalog.precisionsFor(selectedFamily).forEach { precision ->
                                val spec = ModelCatalog.spec(selectedFamily, precision)
                                val isInstalled = installedMap[spec] == true
                                val sizeBytes = if (isInstalled) {
                                    ModelStorage.downloadedSizeBytes(context, spec)
                                } else {
                                    ModelStorage.expectedSizeBytes(spec)
                                }
                                QuantizationOptionCard(
                                    spec = spec,
                                    sizeBytes = sizeBytes,
                                    isInstalled = isInstalled,
                                    isHighlight = isInstalled && selectedPersonalModel == null && selectedModel == spec,
                                    onClick = {
                                        if (isInstalled) {
                                            onSelectBaseModel(spec)
                                            onDismiss()
                                        } else {
                                            downloadError = null
                                            downloadedBytes = 0L
                                            totalBytes = ModelStorage.expectedSizeBytes(spec)
                                            downloadDialogSpec = spec
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    downloadDialogSpec?.let { spec ->
        DownloadModelDialog(
            spec = spec,
            expectedBytes = ModelStorage.expectedSizeBytes(spec),
            isDownloading = isDownloading,
            downloadedBytes = downloadedBytes,
            totalBytes = totalBytes,
            errorMessage = downloadError,
            onConfirmDownload = {
                isDownloading = true
                downloadError = null
                downloadedBytes = 0L
                totalBytes = ModelStorage.expectedSizeBytes(spec)
                downloadJob = scope.launch {
                    try {
                        ModelDownloader.downloadModel(context, spec) { read, total ->
                            downloadedBytes = read
                            if (total > 0L) totalBytes = total
                        }
                        installedMap = readInstalledMap()
                        downloadDialogSpec = null
                    } catch (_: CancellationException) {
                        downloadError = "Загрузка отменена."
                    } catch (error: Exception) {
                        downloadError = error.message ?: "Не удалось скачать модель."
                    } finally {
                        isDownloading = false
                        downloadJob = null
                    }
                }
            },
            onCancelDownload = { downloadJob?.cancel() },
            onDismiss = { downloadDialogSpec = null },
        )
    }
}

@Composable
private fun PickerBackRow(
    label: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Назад",
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}
