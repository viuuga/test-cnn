package ru.yarsu.mobileai.vm

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.yarsu.mobileai.bench.BenchmarkConfig
import ru.yarsu.mobileai.bench.BenchmarkResult
import ru.yarsu.mobileai.bench.BenchmarkRunner
import ru.yarsu.mobileai.bench.CsvExporter
import ru.yarsu.mobileai.ml.AcceleratorKind
import ru.yarsu.mobileai.ml.ModelCatalog
import ru.yarsu.mobileai.ml.ModelFamily
import ru.yarsu.mobileai.ml.Precision
import java.io.File
import java.util.concurrent.Executors

data class BenchmarkUiState(
    val families: Set<ModelFamily> = ModelFamily.entries.toSet(),
    val precisions: Set<Precision> = Precision.entries.toSet(),
    val useCpu: Boolean = true,
    val useGpu: Boolean = true,
    val useNpu: Boolean = false,
    val threads: Set<Int> = setOf(1, 2, 4),
    val warmups: Int = 5,
    val runs: Int = 30,
    val running: Boolean = false,
    val completed: Int = 0,
    val total: Int = 0,
    val current: String = "",
    val results: List<BenchmarkResult> = emptyList(),
    val csvFile: File? = null,
    val error: String? = null,
)

class BenchmarkViewModel(application: Application) : AndroidViewModel(application) {

    private val benchService = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "litert-benchmark")
    }
    private val benchDispatcher = benchService.asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _uiState = MutableStateFlow(BenchmarkUiState())
    val uiState: StateFlow<BenchmarkUiState> = _uiState.asStateFlow()

    fun toggleFamily(family: ModelFamily) = _uiState.update { state ->
        state.copy(families = state.families.toggle(family))
    }

    fun togglePrecision(precision: Precision) = _uiState.update { state ->
        state.copy(precisions = state.precisions.toggle(precision))
    }

    fun setCpu(enabled: Boolean) = _uiState.update { it.copy(useCpu = enabled) }

    fun setGpu(enabled: Boolean) = _uiState.update { it.copy(useGpu = enabled) }

    fun setNpu(enabled: Boolean) = _uiState.update { it.copy(useNpu = enabled) }

    fun toggleThreads(threads: Int) = _uiState.update { state ->
        val next = if (threads in state.threads) state.threads - threads else state.threads + threads
        state.copy(threads = next.ifEmpty { setOf(threads) })
    }

    fun setWarmups(value: Int) = _uiState.update {
        it.copy(warmups = value.coerceIn(0, 50))
    }

    fun setRuns(value: Int) = _uiState.update {
        it.copy(runs = value.coerceIn(5, 200))
    }

    fun run() {
        val state = _uiState.value
        if (state.running) return
        val configs = buildConfigs(state)
        if (configs.isEmpty()) {
            _uiState.update { it.copy(error = "Выберите хотя бы одну модель и один ускоритель") }
            return
        }

        _uiState.update {
            it.copy(
                running = true,
                completed = 0,
                total = configs.size,
                current = configs.first().label,
                results = emptyList(),
                csvFile = null,
                error = null,
            )
        }

        scope.launch {
            val runner = BenchmarkRunner(getApplication())
            val input = BenchmarkRunner.benchmarkInput(224)
            val collected = mutableListOf<BenchmarkResult>()

            for ((index, config) in configs.withIndex()) {
                _uiState.update {
                    it.copy(completed = index, current = config.label)
                }
                val result = withContext(benchDispatcher) {
                    runner.runOne(
                        config = config,
                        input = input,
                        warmups = state.warmups,
                        runs = state.runs,
                    )
                }
                collected += result
                _uiState.update {
                    it.copy(results = collected.toList(), completed = index + 1)
                }
                if (index != configs.lastIndex) delay(COOLDOWN_MS)
            }

            val csv = runCatching { CsvExporter.write(getApplication(), collected) }
            _uiState.update {
                it.copy(
                    running = false,
                    current = "",
                    csvFile = csv.getOrNull(),
                    error = csv.exceptionOrNull()?.let { error ->
                        "CSV: ${error.message ?: error.javaClass.simpleName}"
                    },
                )
            }
        }
    }

    fun clearError() = _uiState.update { it.copy(error = null) }

    private fun buildConfigs(state: BenchmarkUiState): List<BenchmarkConfig> {
        val configs = mutableListOf<BenchmarkConfig>()
        for (family in ModelFamily.entries.filter { it in state.families }) {
            for (precision in ModelCatalog.precisionsFor(family).filter { it in state.precisions }) {
                if (state.useCpu) {
                    val threads = when (precision) {
                        Precision.FP32, Precision.INT8 -> state.threads
                        Precision.FP16, Precision.DRQ, Precision.INT4_KL -> setOf(4)
                    }
                    threads.sorted().forEach { thread ->
                        configs += BenchmarkConfig(
                            family = family,
                            precision = precision,
                            accelerator = AcceleratorKind.CPU,
                            threads = thread,
                        )
                    }
                }
                if (state.useGpu && precision != Precision.DRQ && precision != Precision.INT4_KL) {
                    configs += BenchmarkConfig(
                        family = family,
                        precision = precision,
                        accelerator = AcceleratorKind.GPU,
                        threads = 0,
                    )
                }
                if (state.useNpu) {
                    configs += BenchmarkConfig(
                        family = family,
                        precision = precision,
                        accelerator = AcceleratorKind.NPU,
                        threads = 0,
                    )
                }
            }
        }
        return configs
    }

    override fun onCleared() {
        scope.cancel()
        benchService.shutdown()
    }

    companion object {
        private const val COOLDOWN_MS = 400L
    }
}

private fun <T> Set<T>.toggle(value: T): Set<T> =
    if (value in this) this - value else this + value
