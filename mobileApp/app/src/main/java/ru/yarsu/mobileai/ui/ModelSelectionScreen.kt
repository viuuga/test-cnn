package ru.yarsu.mobileai.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import ru.yarsu.mobileai.ml.ModelCatalog
import ru.yarsu.mobileai.ml.ModelDownloader
import ru.yarsu.mobileai.ml.ModelFamily
import ru.yarsu.mobileai.ml.ModelSpec
import ru.yarsu.mobileai.ml.ModelStorage
import ru.yarsu.mobileai.ml.PersonalModel
import ru.yarsu.mobileai.ml.Precision
import ru.yarsu.mobileai.ui.models.DownloadModelDialog
import ru.yarsu.mobileai.ui.models.ManageModelDialog
import ru.yarsu.mobileai.ui.models.NavigationGroupCard
import ru.yarsu.mobileai.ui.models.PersonalModelCard
import ru.yarsu.mobileai.ui.models.QuantizationOptionCard
import ru.yarsu.mobileai.ui.models.paramTag
import ru.yarsu.mobileai.ui.theme.MonoSmallStyle

/**
 * Начальный экран выбора модели с иерархической навигацией:
 * 1) Семейства моделей (MobileNet, StarNet, ResNet, ConvNeXt).
 * 2) Версии семейства, если их несколько (например, MobileNet V2, V3, V4).
 * 3) Конкретные модели (Small, Large, S1–S4 и т.д.) и их квантизации.
 */
@Composable
fun ModelSelectionScreen(
    personalModels: List<PersonalModel>,
    onOriginalModelSelected: (ModelSpec) -> Unit,
    onRetrainModel: (ModelSpec) -> Unit = {},
    onPersonalModelSelected: (PersonalModel) -> Unit,
    onDeletePersonalModel: (PersonalModel) -> Unit,
) {
    val context = LocalContext.current
    val language = LocalAppLanguage.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    var selectedGroupId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedVersionId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedFamilyId by rememberSaveable { mutableStateOf<String?>(null) }

    val selectedGroup = remember(selectedGroupId) {
        ModelCatalog.architectureGroups.firstOrNull { it.id == selectedGroupId }
    }
    val selectedVersion = remember(selectedGroup, selectedVersionId) {
        selectedGroup?.versions?.firstOrNull { it.id == selectedVersionId }
    }
    val selectedFamily = remember(selectedVersion, selectedFamilyId) {
        selectedVersion?.models?.firstOrNull { it.id == selectedFamilyId }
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

    BackHandler(enabled = selectedGroup != null) {
        navigateBack()
    }

    LaunchedEffect(selectedGroupId, selectedVersionId, selectedFamilyId) {
        scrollState.scrollTo(0)
    }

    fun readInstalledMap(): Map<ModelSpec, Boolean> =
        ModelCatalog.allSpecs().associateWith { spec -> ModelStorage.isDownloaded(context, spec) }

    var installedMap by remember { mutableStateOf(readInstalledMap()) }
    var downloadDialogSpec by remember { mutableStateOf<ModelSpec?>(null) }
    var manageDialogSpec by remember { mutableStateOf<ModelSpec?>(null) }

    var isDownloading by remember { mutableStateOf(false) }
    var downloadedBytes by remember { mutableLongStateOf(0L) }
    var totalBytes by remember { mutableLongStateOf(0L) }
    var downloadError by remember { mutableStateOf<String?>(null) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }

    fun openDownloadDialog(spec: ModelSpec) {
        downloadError = null
        downloadedBytes = 0L
        totalBytes = ModelStorage.expectedSizeBytes(spec)
        downloadDialogSpec = spec
    }

    fun isAnyInstalled(models: List<ModelFamily>): Boolean = models.any { family ->
        ModelCatalog.precisionsFor(family).any { precision ->
            installedMap[ModelCatalog.spec(family, precision)] == true
        }
    }

    val fp32Sizes = remember {
        ModelFamily.entries.associateWith { family ->
            ModelStorage.expectedSizeBytes(ModelCatalog.spec(family, Precision.FP32))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        when {
            selectedGroup == null -> {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = tr("Выберите семейство", "Choose model family"),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = tr(
                            "Выберите семейство моделей, чтобы перейти к версиям и вариантам.",
                            "Select a model family to browse versions and variants.",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                SectionHeader(
                    title = tr("Семейства моделей", "Model families"),
                    countText = if (language == AppLanguage.EN) {
                        formatEnglishCount(ModelCatalog.architectureGroups.size, "family", "families")
                    } else {
                        formatRussianCount(ModelCatalog.architectureGroups.size, "семейство", "семейства", "семейств")
                    },
                )

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ModelCatalog.architectureGroups.forEach { group ->
                        val modelsCount = group.allModels.size
                        val badgeText = if (language == AppLanguage.EN) {
                            if (group.versions.size > 1) {
                                "${formatEnglishCount(group.versions.size, "version", "versions")} · $modelsCount"
                            } else {
                                formatEnglishCount(modelsCount, "model", "models")
                            }
                        } else if (group.versions.size > 1) {
                            "${formatRussianCount(group.versions.size, "версия", "версии", "версий")} · $modelsCount"
                        } else {
                            formatRussianCount(modelsCount, "модель", "модели", "моделей")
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
                }

                if (personalModels.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    SectionHeader(title = tr("Добавленные модели", "Personal models"), countText = "${personalModels.size}")
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        personalModels.forEach { model ->
                            PersonalModelCard(
                                model = model,
                                onSelect = { onPersonalModelSelected(model) },
                                onDelete = { onDeletePersonalModel(model) },
                            )
                        }
                    }
                }
            }

            selectedVersion == null -> {
                BackNavigationRow(
                    label = tr("Семейства моделей", "Model families"),
                    onClick = { navigateBack() },
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = selectedGroup.displayName,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = tr("Выберите версию семейства.", "Choose a family version."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                SectionHeader(
                    title = tr("Версии", "Versions"),
                    countText = if (language == AppLanguage.EN) {
                        formatEnglishCount(selectedGroup.versions.size, "version", "versions")
                    } else {
                        formatRussianCount(selectedGroup.versions.size, "версия", "версии", "версий")
                    },
                )

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    selectedGroup.versions.forEach { version ->
                        NavigationGroupCard(
                            title = version.displayName,
                            description = tr(version.description, version.descriptionEn),
                            badgeText = if (language == AppLanguage.EN) {
                                formatEnglishCount(version.models.size, "model", "models")
                            } else {
                                formatRussianCount(version.models.size, "модель", "модели", "моделей")
                            },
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
            }

            selectedFamily == null -> {
                val backLabel = if (selectedGroup.versions.size > 1) {
                    selectedGroup.displayName
                } else {
                    tr("Семейства моделей", "Model families")
                }
                BackNavigationRow(
                    label = backLabel,
                    onClick = { navigateBack() },
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = selectedVersion.displayName,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = tr(
                            "Выберите модель, чтобы открыть список доступных квантизаций.",
                            "Select a model to view available quantizations.",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                SectionHeader(
                    title = tr("Модели", "Models"),
                    countText = if (language == AppLanguage.EN) {
                        formatEnglishCount(selectedVersion.models.size, "model", "models")
                    } else {
                        formatRussianCount(selectedVersion.models.size, "модель", "модели", "моделей")
                    },
                )

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
            }

            else -> {
                val backLabel = when {
                    selectedVersion.models.size > 1 -> selectedVersion.displayName
                    selectedGroup.versions.size > 1 -> selectedGroup.displayName
                    else -> tr("Семейства моделей", "Model families")
                }
                BackNavigationRow(
                    label = backLabel,
                    onClick = { navigateBack() },
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = selectedFamily.displayName,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "${selectedFamily.paramTag} · ${tr(selectedFamily.description, selectedFamily.descriptionEn)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = tr(
                            "Нажмите на квантизацию, чтобы открыть или скачать. Кнопка ⋮ — для удаления или переобучения.",
                            "Tap a quantization to open or download. Use ⋮ to delete or retrain.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                val precisions = ModelCatalog.precisionsFor(selectedFamily)
                SectionHeader(
                    title = tr("Квантизации", "Quantizations"),
                    countText = if (language == AppLanguage.EN) {
                        formatEnglishCount(precisions.size, "option", "options")
                    } else {
                        formatRussianCount(precisions.size, "вариант", "варианта", "вариантов")
                    },
                )

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    precisions.forEach { precision ->
                        val spec = ModelCatalog.spec(selectedFamily, precision)
                        val isInstalled = installedMap[spec] == true
                        val sizeBytes = if (isInstalled) {
                            ModelStorage.downloadedSizeBytes(context, spec)
                        } else {
                            ModelStorage.expectedSizeBytes(spec)
                        }
                        val isHighlight = isInstalled &&
                            precision == Precision.INT8 &&
                            selectedFamily == ModelFamily.MOBILENET_V3_SMALL

                        QuantizationOptionCard(
                            spec = spec,
                            sizeBytes = sizeBytes,
                            isInstalled = isInstalled,
                            isHighlight = isHighlight,
                            onClick = {
                                if (isInstalled) onOriginalModelSelected(spec) else openDownloadDialog(spec)
                            },
                            onManageClick = if (isInstalled) {
                                { manageDialogSpec = spec }
                            } else {
                                null
                            },
                        )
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

    manageDialogSpec?.let { spec ->
        ManageModelDialog(
            spec = spec,
            sizeBytes = ModelStorage.downloadedSizeBytes(context, spec),
            onRetrain = {
                manageDialogSpec = null
                onRetrainModel(spec)
            },
            onDelete = {
                ModelStorage.delete(context, spec)
                installedMap = readInstalledMap()
                manageDialogSpec = null
            },
            onDismiss = { manageDialogSpec = null },
        )
    }
}

@Composable
private fun SectionHeader(title: String, countText: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = countText,
            style = MonoSmallStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun BackNavigationRow(
    label: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Назад",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

private fun formatEnglishCount(count: Int, singular: String, plural: String): String =
    if (count == 1) "$count $singular" else "$count $plural"

private fun formatRussianCount(count: Int, one: String, few: String, many: String): String {
    val mod100 = count % 100
    val mod10 = count % 10
    val word = when {
        mod100 in 11..19 -> many
        mod10 == 1 -> one
        mod10 in 2..4 -> few
        else -> many
    }
    return "$count $word"
}
