package ru.yarsu.mobileai.vm

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.yarsu.mobileai.ml.Dataset
import ru.yarsu.mobileai.ml.DatasetRepository
import ru.yarsu.mobileai.ml.ModelCatalog
import ru.yarsu.mobileai.ml.ModelFamily
import ru.yarsu.mobileai.ml.ModelSpec
import ru.yarsu.mobileai.ml.OnDeviceTrainer
import ru.yarsu.mobileai.ml.PersonalFineTuneMode
import ru.yarsu.mobileai.ml.PersonalLabelMerge
import ru.yarsu.mobileai.ml.PersonalModel
import ru.yarsu.mobileai.ml.PersonalTrainingMode
import ru.yarsu.mobileai.ml.PersonalModelRepository
import ru.yarsu.mobileai.ml.Precision

/** Состояние отдельной вкладки «Дообучение». Весь текст интерфейса — на русском. */
data class TrainingUiState(
    val awaitingChoice: Boolean = false,
    val availableModels: List<ModelSpec> = emptyList(),
    val selectedModel: ModelSpec = ModelCatalog.spec(ModelFamily.MOBILENET_V3_SMALL, Precision.FP32),
    val selectedPersonalModel: PersonalModel? = null,
    val currentPersonalModel: PersonalModel? = null,
    val datasets: List<Dataset> = emptyList(),
    val selectedDataset: Dataset? = null,
    val newModelName: String = "",
    val fineTuneMode: PersonalFineTuneMode = PersonalFineTuneMode.FINE_TUNE_THIS_MODEL,
    val trainingMode: PersonalTrainingMode = PersonalTrainingMode.FINE_TUNE_EXISTING,
    val epochs: Int = 3,
    val training: Boolean = false,
    val progress: String = "",
    val lastLoss: Float? = null,
    val checkpointPath: String? = null,
    val message: String? = null,
    val error: String? = null,
    val activePersonalModel: PersonalModel? = null,
    val lastTrainedModel: PersonalModel? = null,
    val canUsePersonalModel: Boolean = false,
    val personalModels: List<PersonalModel> = emptyList(),
)

class TrainingViewModel(application: Application) : AndroidViewModel(application) {
    private val datasetRepository = DatasetRepository(application)
    private val personalModelRepository = PersonalModelRepository(application)
    private val _state = MutableStateFlow(
        TrainingUiState(availableModels = ModelCatalog.allSpecs())
    )
    val state: StateFlow<TrainingUiState> = _state.asStateFlow()

    init { refresh() }

    fun refresh() {
        _state.update {
            it.copy(
                datasets = datasetRepository.list(),
                personalModels = personalModelRepository.list(),
            )
        }
    }

    fun syncInitialSelection(currentModel: ModelSpec?, currentPersonalModel: PersonalModel?) {
        _state.update {
            it.copy(
                currentPersonalModel = currentPersonalModel,
                selectedModel = currentModel ?: it.selectedModel,
                selectedPersonalModel = currentPersonalModel,
            )
        }
        refresh()
    }

    fun openTrainingMode(currentModel: ModelSpec?, currentPersonalModel: PersonalModel?) {
        _state.update {
            it.copy(
                awaitingChoice = true,
                error = null,
                currentPersonalModel = currentPersonalModel,
                selectedModel = currentModel ?: it.selectedModel,
                selectedPersonalModel = currentPersonalModel,
            )
        }
        refresh()
    }

    fun closeChoice() { _state.update { it.copy(awaitingChoice = false) } }
    fun setSelectedModel(spec: ModelSpec) {
        _state.update { it.copy(selectedModel = spec, selectedPersonalModel = null, activePersonalModel = null, error = null) }
    }
    fun selectPersonalModel(model: PersonalModel?) {
        _state.update { it.copy(selectedPersonalModel = model, activePersonalModel = null, error = null) }
    }
    fun setDataset(dataset: Dataset) { _state.update { it.copy(selectedDataset = dataset, error = null) } }
    fun setNewModelName(name: String) { _state.update { it.copy(newModelName = name) } }
    fun setFineTuneMode(mode: PersonalFineTuneMode) {
        _state.update { it.copy(fineTuneMode = mode, activePersonalModel = null, error = null) }
    }
    fun setEpochs(value: Int) { _state.update { it.copy(epochs = value.coerceIn(1, MAX_EPOCHS)) } }
    fun clearMessages() { _state.update { it.copy(message = null, error = null) } }

    /** Выбор датасета + модели + имя новой модели; затем создаётся отдельная PersonalModel. */
    fun chooseFineTuneMode(mode: PersonalFineTuneMode, onCreated: () -> Unit = {}) {
        val current = _state.value
        val dataset = current.selectedDataset
        if (dataset == null || dataset.exampleCount == 0) {
            _state.update { it.copy(error = "Выберите датасет с фото и русскими классами") }
            return
        }

        val copyFrom = if (mode == PersonalFineTuneMode.MAKE_COPY_AND_FINE_TUNE) current.selectedPersonalModel else null
        val sourceSpec = copyFrom?.sourceModel ?: current.selectedModel
        val sourceAsset = copyFrom?.sourceModelAsset ?: sourceSpec.assetName
        val trainingAsset = copyFrom?.trainingModelFile?.absolutePath ?: personalModelRepository.trainingModelAssetFor(sourceSpec.family)
        val name = current.newModelName.trim().ifEmpty { sourceSpec.displayName + " (дообученная)" }

        // Для уже отдельной модели «дообучить эту» можно продолжать без создания лишней копии.
        if (mode == PersonalFineTuneMode.FINE_TUNE_THIS_MODEL && copyFrom != null) {
            _state.update {
                it.copy(
                    awaitingChoice = false,
                    activePersonalModel = copyFrom,
                    selectedDataset = dataset,
                    canUsePersonalModel = copyFrom.trained,
                )
            }
            onCreated()
            return
        }

        viewModelScope.launch {
            try {
                val created = withContext(Dispatchers.IO) {
                    personalModelRepository.create(
                        displayName = name,
                        sourceSpec = sourceSpec,
                        sourceModelAsset = sourceAsset,
                        trainingModelAsset = trainingAsset,
                        fineTuneMode = mode,
                        copyFrom = copyFrom,
                    )
                }
                _state.update {
                    it.copy(
                        awaitingChoice = false,
                        fineTuneMode = mode,
                        activePersonalModel = created,
                        selectedPersonalModel = created,
                        selectedDataset = dataset,
                        message = "Выбран датасет и модель. Введите имя или используйте предложенное; модель будет отдельной.",
                    )
                }
                refresh()
                onCreated()
            } catch (error: Exception) {
                _state.update { it.copy(error = error.message ?: error.javaClass.simpleName) }
            }
        }
    }

    /** Онлайн-дообучение сразу + сохранение отдельной модели. */
    fun train() {
        if (_state.value.training) return
        val current = _state.value
        val dataset = current.selectedDataset
        if (dataset == null || dataset.exampleCount == 0) {
            _state.update { it.copy(error = "Выберите датасет с фото и русскими классами") }
            return
        }

        _state.update { it.copy(training = true, progress = "Подготовка…", message = null, error = null) }

        viewModelScope.launch {
            val personalModel = try {
                val existing = current.activePersonalModel
                if (existing != null) {
                    existing
                } else {
                    val mode = current.fineTuneMode
                    val selectedPersonal = current.selectedPersonalModel
                    if (mode == PersonalFineTuneMode.FINE_TUNE_THIS_MODEL && selectedPersonal != null) {
                        selectedPersonal
                    } else {
                        val copyFrom = if (mode == PersonalFineTuneMode.MAKE_COPY_AND_FINE_TUNE) selectedPersonal else null
                        val sourceSpec = copyFrom?.sourceModel ?: current.selectedModel
                        val sourceAsset = copyFrom?.sourceModelAsset ?: sourceSpec.assetName
                        val trainingAsset = copyFrom?.trainingModelFile?.absolutePath
                            ?: personalModelRepository.trainingModelAssetFor(sourceSpec.family)
                        val name = current.newModelName.trim().ifEmpty { sourceSpec.displayName + " (дообученная)" }
                        withContext(Dispatchers.IO) {
                            personalModelRepository.create(
                                displayName = name,
                                sourceSpec = sourceSpec,
                                sourceModelAsset = sourceAsset,
                                trainingModelAsset = trainingAsset,
                                fineTuneMode = mode,
                                copyFrom = copyFrom,
                            )
                        }
                    }
                }
            } catch (error: Exception) {
                _state.update { it.copy(training = false, progress = "", error = error.message ?: error.javaClass.simpleName) }
                return@launch
            }

            _state.update { it.copy(activePersonalModel = personalModel) }

            // Режим: чистая модель с нуля vs дообучение существующей с сохранением прошлых классов.
            val trainingMode = _state.value.trainingMode
            val fineTune = trainingMode == PersonalTrainingMode.FINE_TUNE_EXISTING

            val rawExamples = withContext(Dispatchers.IO) { datasetRepository.loadTrainingExamples(dataset.id) }
            val datasetLabels = withContext(Dispatchers.IO) { PersonalLabelMerge.clean(datasetRepository.labelsRu(dataset.id)) }
            if (rawExamples.isEmpty() || datasetLabels.isEmpty()) {
                rawExamples.forEach { it.bitmap.recycle() }
                _state.update { it.copy(training = false, error = "В датасете нет фото или русских классов") }
                return@launch
            }

            // Уже известные классы (только при дообучении существующей); старые классы НЕ теряем.
            val previouslyKnown = if (fineTune) PersonalLabelMerge.clean(personalModel.labelsRu) else emptyList()

            // Метки результата: FRESH -> только новые; FINE_TUNE -> старые + новые (дубликаты убраны, лимит 32).
            val mergedLabels = PersonalLabelMerge.merged(
                mode = trainingMode,
                existing = previouslyKnown,
                newLabels = datasetLabels,
                maxClasses = OnDeviceTrainer.MAX_ON_DEVICE_CLASSES,
            )

            // Список bitmap'ов, которые нужно освободить в finally (raw + replay + remapped используют raw-ref'ы).
            val replay = mutableListOf<OnDeviceTrainer.TrainingExample>()

            val toRecycle = rawExamples.toMutableList()

            try {

                // Ремаппинг dataset-local индексов -> индексы в mergedLabels по ИМЕНИ класса.
                val remapped = rawExamples.mapNotNull { example ->
                    val name = datasetLabels.getOrNull(example.labelIndex)?.trim().orEmpty()
                    val mergedIndex = mergedLabels.indexOf(name)
                    if (name.isEmpty() || mergedIndex < 0) null
                    else OnDeviceTrainer.TrainingExample(example.bitmap, mergedIndex)
                }
                require(remapped.isNotEmpty()) { "Не удалось сопоставить фото с классами датасета" }

                // Replay / rehearsal для борьбы с катастрофическим забыванием:
                // при дообучении добавляем примеры СТАРЫХ классов из других локальных датасетов.
                if (fineTune && previouslyKnown.isNotEmpty()) {
                    val extra = withContext(Dispatchers.IO) {
                        collectReplay(previouslyKnown, excludeDatasetId = dataset.id, mergedLabels = mergedLabels)
                    }
                    replay += extra
                    toRecycle += extra
                }

                val examples = remapped + replay
                require(examples.isNotEmpty()) { "Нет сохранённых фото для обучения" }

                val active = withContext(Dispatchers.IO) { personalModelRepository.saveLabels(personalModel, mergedLabels) }
                val result = withContext(Dispatchers.Default) {
                    OnDeviceTrainer(active, mode = trainingMode).use { trainer ->
                        val trained = trainer.train(
                            examples = examples,
                            labelsRu = mergedLabels,
                            epochs = _state.value.epochs,
                            onEpoch = { epoch, loss ->
                                _state.update { it.copy(progress = "Эпоха $epoch / ${_state.value.epochs} · loss=${formatLoss(loss)}") }
                            },
                        )
                        trained.lastLoss to trained.checkpointPath
                    }
                }

                val trainedModel = withContext(Dispatchers.IO) { personalModelRepository.markTrained(active) }
                // Имя новой дообученной модели задаёт пользователь.
                val requestedName = _state.value.newModelName.trim()
                val renamed = if (requestedName.isNotEmpty()) {
                    withContext(Dispatchers.IO) { personalModelRepository.rename(trainedModel.id, requestedName) ?: trainedModel }
                } else trainedModel

                _state.update {
                    it.copy(
                        training = false,
                        progress = "Обучение завершено",
                        lastLoss = result.first,
                        checkpointPath = result.second,
                        message = "Модель «${renamed.displayName}» дообучена, сохранена отдельно и доступна в списке моделей.",
                        activePersonalModel = renamed,
                        lastTrainedModel = renamed,
                        selectedPersonalModel = renamed,
                        canUsePersonalModel = true,
                    )
                }
                refresh()
            } catch (error: Exception) {
                _state.update { it.copy(training = false, progress = "", error = error.message ?: error.javaClass.simpleName) }
            } finally {
                toRecycle.forEach { it.bitmap.recycle() }
            }
        }
    }

    /** Собрать replay-примеры СТАРЫХ классов из других датасетов (чтобы не забывать прошлое). */
    private fun collectReplay(
        previouslyKnown: List<String>,
        excludeDatasetId: String,
        mergedLabels: List<String>,
    ): List<OnDeviceTrainer.TrainingExample> {
        if (previouslyKnown.isEmpty()) return emptyList()
        val out = mutableListOf<OnDeviceTrainer.TrainingExample>()
        val perClass = mutableMapOf<String, Int>()
        val knownSet = previouslyKnown.toSet()
        val mergedSet = mergedLabels.toSet()
        val datasets = datasetRepository.list()
        outer@ for (ds in datasets) {
            if (ds.id == excludeDatasetId) continue
            for (example in datasetRepository.examples(ds.id)) {
                val name = example.labelRu.trim()
                if (name !in knownSet || name !in mergedSet) continue
                if ((perClass[name] ?: 0) >= MAX_REPLAY_PER_CLASS) continue
                if (out.size >= MAX_REPLAY_TOTAL) break@outer
                val bitmap = OnDeviceTrainer.loadBitmap(example.file) ?: continue
                val mergedIndex = mergedLabels.indexOf(name)
                if (mergedIndex < 0) { bitmap.recycle(); continue }
                out += OnDeviceTrainer.TrainingExample(bitmap, mergedIndex)
                perClass[name] = (perClass[name] ?: 0) + 1
            }
        }
        return out
    }

    fun setTrainingMode(mode: PersonalTrainingMode) { _state.update { it.copy(trainingMode = mode) } }

    fun personalModelForUse(): PersonalModel? = _state.value.lastTrainedModel ?: _state.value.activePersonalModel
    fun deletePersonalModel(model: PersonalModel) { personalModelRepository.delete(model.id); refresh() }

    private fun formatLoss(value: Float): String = if (value.isFinite()) String.format("%.4f", value) else "—"

    companion object {
        const val MAX_EPOCHS = 50
        private const val MAX_REPLAY_PER_CLASS = 8
        private const val MAX_REPLAY_TOTAL = 128
    }
}
