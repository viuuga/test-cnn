package ru.yarsu.mobileai.vm

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.camera.core.ImageProxy
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.yarsu.mobileai.ml.AcceleratorKind
import ru.yarsu.mobileai.ml.Labels
import ru.yarsu.mobileai.ml.LiteRtClassifier
import ru.yarsu.mobileai.ml.MobileClassifier
import ru.yarsu.mobileai.ml.ModelCatalog
import ru.yarsu.mobileai.ml.ModelFamily
import ru.yarsu.mobileai.ml.ModelSpec
import ru.yarsu.mobileai.ml.PersonalModel
import ru.yarsu.mobileai.ml.PersonalModelClassifier
import ru.yarsu.mobileai.ml.Precision
import ru.yarsu.mobileai.ml.Predictions
import ru.yarsu.mobileai.ml.Preprocessor
import ru.yarsu.mobileai.util.ImageUtils
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class ClassifierViewModel(application: Application) : AndroidViewModel(application) {

    private val inferenceService: ExecutorService =
        Executors.newSingleThreadExecutor { runnable -> Thread(runnable, "litert-inference") }
    val inferenceExecutor: Executor get() = inferenceService

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _uiState = MutableStateFlow(ClassifierUiState())
    val uiState: StateFlow<ClassifierUiState> = _uiState.asStateFlow()

    private val _liveState = MutableStateFlow<LiveState?>(null)
    val liveState: StateFlow<LiveState?> = _liveState.asStateFlow()

    private val liveSmoother = LiveFrameSmoother()

    @Volatile
    private var classifier: MobileClassifier? = null

    @Volatile
    private var currentSpec: ModelSpec = ModelCatalog.spec(
        ModelFamily.MOBILENET_V3_SMALL,
        Precision.FP32,
    )

    @Volatile
    private var labels: List<String> = emptyList()

    @Volatile
    private var labelsRu: List<String> = emptyList()

    @Volatile
    private var ready: Boolean = false

    private var inferenceBuffer: FloatArray? = null

    @Volatile
    private var reloadGeneration: Int = 0

    init {
        reload()
    }

    fun setFamily(family: ModelFamily) {
        if (_uiState.value.family == family && _uiState.value.personalModel == null) return
        _uiState.update { it.copy(family = family, personalModel = null) }
        reload()
    }

    /** Выбрать отдельную дообученную модель; исходная модель не изменяется. */
    fun usePersonalModel(model: PersonalModel) {
        _uiState.update { it.copy(personalModel = model) }
        reload()
    }

    fun useOriginalModel() {
        _uiState.update { it.copy(personalModel = null) }
        reload()
    }

    fun setPrecision(precision: Precision) {
        if (_uiState.value.precision == precision && _uiState.value.personalModel == null) return
        _uiState.update { it.copy(precision = precision, personalModel = null) }
        reload()
    }

    fun setAccelerator(accelerator: AcceleratorKind) {
        if (_uiState.value.accelerator == accelerator) return
        _uiState.update { it.copy(accelerator = accelerator) }
        reload()
    }

    fun toggleVideoMode() {
        _uiState.update { it.copy(videoMode = !it.videoMode) }
        resetLiveState()
    }

    fun clearPhoto() {
        _uiState.update { it.copy(capturedBitmap = null, photoResult = null) }
    }

    fun clearMessages() {
        _uiState.update { it.copy(error = null, notice = null) }
    }

    fun reportCameraError(message: String) {
        _uiState.update { it.copy(error = message) }
    }

    fun reload() {
        val state = _uiState.value
        val targetSpec = state.spec
        val targetPersonalModel = state.personalModel
        val accelerator = state.accelerator
        val threads = state.threads
        val generation = ++reloadGeneration

        _uiState.update {
            it.copy(
                loading = true,
                ready = false,
                error = null,
                notice = null,
                photoResult = null,
                capturedBitmap = null,
            )
        }
        resetLiveState()

        inferenceService.execute {
            closeActiveClassifier()
            if (generation != reloadGeneration) return@execute

            val app = getApplication<Application>()
            try {
                val loaded = loadClassifier(app, targetSpec, targetPersonalModel, accelerator, threads)
                if (generation != reloadGeneration) {
                    loaded.classifier.close()
                    return@execute
                }

                currentSpec = targetSpec
                inferenceBuffer = Preprocessor.newBuffer(targetSpec)
                labels = loaded.labels
                labelsRu = loaded.labelsRu
                classifier = loaded.classifier
                ready = true

                _uiState.update {
                    if (generation != reloadGeneration) {
                        it
                    } else {
                        it.copy(
                            loading = false,
                            ready = true,
                            error = null,
                            notice = loaded.notice,
                            actualAccelerator = loaded.actualAccelerator,
                        )
                    }
                }
            } catch (error: Exception) {
                if (generation != reloadGeneration) return@execute
                _uiState.update {
                    it.copy(
                        loading = false,
                        ready = false,
                        error = error.message ?: error.javaClass.simpleName,
                    )
                }
            }
        }
    }

    fun classifyUri(uri: Uri) {
        _uiState.update { it.copy(analyzing = true, error = null) }
        scope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                runCatching { ImageUtils.decodeUri(getApplication(), uri, MAX_PHOTO_SIDE) }.getOrNull()
            }
            if (bitmap == null) {
                _uiState.update { it.copy(analyzing = false, error = "Не удалось прочитать изображение") }
                return@launch
            }
            classifyBitmap(bitmap)
        }
    }

    fun classifyBitmap(bitmap: Bitmap) {
        _uiState.update { it.copy(analyzing = true, error = null) }
        inferenceService.execute {
            try {
                val active = classifier
                if (!ready || active == null) {
                    bitmap.recycle()
                    _uiState.update {
                        it.copy(analyzing = false, error = if (!ready) "Модель ещё загружается" else "Модель не готова")
                    }
                    return@execute
                }

                val buffer = inferenceBuffer ?: Preprocessor.newBuffer(currentSpec)
                Preprocessor.fill(bitmap, currentSpec, buffer)

                val start = System.nanoTime()
                val scores = active.infer(buffer)
                val latency = (System.nanoTime() - start) / 1_000_000.0
                val predictions = Predictions.topK(scores, labels, labelsRu, k = 5)

                _uiState.update {
                    it.copy(
                        analyzing = false,
                        capturedBitmap = bitmap,
                        photoResult = ClassifiedImage(
                            bitmap = bitmap,
                            predictions = predictions,
                            latencyMs = latency,
                            modelLabel = it.modelLabel,
                            acceleratorLabel = if (active is LiteRtClassifier) active.actualAccelerator.displayName else "CPU",
                        ),
                    )
                }
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(analyzing = false, error = error.message ?: error.javaClass.simpleName)
                }
            }
        }
    }

    /**
     * Вызывается CameraX-анализатором на том же однопоточном executor'е, что и модель.
     */
    fun processFrame(proxy: ImageProxy) {
        proxy.use { frame ->
            try {
                if (!ready) return
                val active = classifier ?: return
                var bitmap: Bitmap? = null
                try {
                    bitmap = frame.toBitmap().rotateIfNeeded(frame.imageInfo.rotationDegrees)
                    val buffer = inferenceBuffer ?: Preprocessor.newBuffer(currentSpec)
                    Preprocessor.fill(bitmap, currentSpec, buffer)

                    val start = System.nanoTime()
                    val scores = active.infer(buffer)
                    val latency = (System.nanoTime() - start) / 1_000_000.0

                    _liveState.value = liveSmoother.record(scores, latency, labels, labelsRu)
                } finally {
                    bitmap?.recycle()
                }
            } catch (error: Exception) {
                _uiState.update { it.copy(error = error.message ?: error.javaClass.simpleName) }
            }
        }
    }

    override fun onCleared() {
        scope.cancel()
        reloadGeneration++
        inferenceService.execute(::closeActiveClassifier)
        inferenceService.shutdown()
    }

    private fun resetLiveState() {
        _liveState.value = null
        liveSmoother.reset()
    }

    private fun closeActiveClassifier() {
        runCatching { classifier?.close() }
        classifier = null
        ready = false
    }

    private data class LoadedClassifier(
        val classifier: MobileClassifier,
        val labels: List<String>,
        val labelsRu: List<String>,
        val actualAccelerator: AcceleratorKind,
        val notice: String?,
    )

    private fun loadClassifier(
        app: Application,
        targetSpec: ModelSpec,
        personalModel: PersonalModel?,
        accelerator: AcceleratorKind,
        threads: Int,
    ): LoadedClassifier {
        if (personalModel != null) {
            return LoadedClassifier(
                classifier = PersonalModelClassifier(personalModel, threads),
                labels = personalModel.labelsRu,
                labelsRu = personalModel.labelsRu,
                actualAccelerator = AcceleratorKind.CPU,
                notice = "Отдельная личная модель «${personalModel.displayName}» работает на CPU; исходная модель не изменена",
            )
        }

        val loadedLabels = Labels.load(app, targetSpec.labelsAsset)
        val loadedLabelsRu = Labels.load(app, targetSpec.labelsRuAsset)
        var actualAccelerator = accelerator
        var notice: String? = null

        val created = try {
            LiteRtClassifier.create(app, targetSpec, accelerator, cpuThreads = threads)
        } catch (first: Exception) {
            if (accelerator == AcceleratorKind.GPU || accelerator == AcceleratorKind.NPU) {
                notice = "${accelerator.displayName} недоступен (${first.message ?: first.javaClass.simpleName}), используется CPU"
                actualAccelerator = AcceleratorKind.CPU
                LiteRtClassifier.create(app, targetSpec, AcceleratorKind.CPU, cpuThreads = threads)
            } else {
                throw first
            }
        }
        return LoadedClassifier(created, loadedLabels, loadedLabelsRu, actualAccelerator, notice)
    }

    private fun Bitmap.rotateIfNeeded(rotationDegrees: Int): Bitmap {
        if (rotationDegrees == 0) return this
        val rotated = ImageUtils.rotate(this, rotationDegrees)
        if (rotated !== this) recycle()
        return rotated
    }

    companion object {
        private const val MAX_PHOTO_SIDE = 1280
    }
}
