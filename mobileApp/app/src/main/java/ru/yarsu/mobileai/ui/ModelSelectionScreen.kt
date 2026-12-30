package ru.yarsu.mobileai.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import ru.yarsu.mobileai.ui.models.ModelFamilyCard
import ru.yarsu.mobileai.ui.models.PersonalModelCard
import ru.yarsu.mobileai.ui.theme.MonoSmallStyle

/**
 * Начальный экран выбора модели.
 * - Нескачанные модели и квантизации подсвечиваются лёгким красным цветом.
 * - Короткое нажатие на нескачанную кнопку открывает окно скачивания.
 * - Короткое нажатие на скачанную кнопку открывает модель на камере.
 * - Зажатие на скачанной кнопке открывает окно с действиями «Удалить» и «Переобучить».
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
    val scope = rememberCoroutineScope()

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

    val fp32Sizes = remember {
        ModelFamily.entries.associateWith { family ->
            ModelStorage.expectedSizeBytes(ModelCatalog.spec(family, Precision.FP32))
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
                text = "Выберите модель",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "Нажмите на квантизацию, чтобы открыть или скачать. Зажмите скачанную — для удаления или переобучения.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SectionHeader(title = "Основные модели", countText = "${ModelFamily.entries.size} моделей")

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ModelFamily.entries.forEach { family ->
                ModelFamilyCard(
                    family = family,
                    fp32SizeBytes = fp32Sizes[family] ?: 0L,
                    installedMap = installedMap,
                    onPrecisionClick = { spec, isInstalled ->
                        if (isInstalled) onOriginalModelSelected(spec) else openDownloadDialog(spec)
                    },
                    onPrecisionLongClick = { spec, isInstalled ->
                        if (isInstalled) manageDialogSpec = spec else openDownloadDialog(spec)
                    },
                )
            }
        }

        if (personalModels.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            SectionHeader(title = "Добавленные модели", countText = "${personalModels.size}")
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
