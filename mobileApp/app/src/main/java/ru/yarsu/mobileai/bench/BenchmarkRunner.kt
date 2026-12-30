package ru.yarsu.mobileai.bench

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import ru.yarsu.mobileai.ml.LiteRtClassifier
import ru.yarsu.mobileai.ml.ModelCatalog
import kotlin.math.sqrt
import kotlin.math.roundToInt

/**
 * Выполняет один замер. Должен вызываться на однопоточном executor'е:
 * создание, инференс и закрытие модели выполняются на одном потоке.
 */
class BenchmarkRunner(private val context: Context) {

    fun runOne(
        config: BenchmarkConfig,
        input: FloatArray,
        warmups: Int,
        runs: Int,
    ): BenchmarkResult {
        val spec = ModelCatalog.spec(config.family, config.precision)
        val tempBefore = readBatteryTemp()
        var classifier: LiteRtClassifier? = null
        val loadStart = System.nanoTime()
        try {
            classifier = LiteRtClassifier.create(
                context = context,
                spec = spec,
                accelerator = config.accelerator,
                cpuThreads = config.threads,
                // Время загрузки не должно включать прогрев.
                warmup = false,
            )
            val loadMs = (System.nanoTime() - loadStart) / 1_000_000.0

            // Прогрев: компиляция GPU-шейдеров и стабилизация частот CPU.
            repeat(warmups) { classifier.infer(input) }

            val timesNs = LongArray(runs)
            for (i in 0 until runs) {
                val start = System.nanoTime()
                classifier.infer(input)
                timesNs[i] = System.nanoTime() - start
            }

            val sorted = timesNs.sorted()
            fun percentile(q: Double): Double {
                val index = ((sorted.size - 1) * q).roundToInt().coerceIn(0, sorted.lastIndex)
                return sorted[index] / 1_000_000.0
            }

            val meanNs = timesNs.average()
            val variance = timesNs.sumOf { (it - meanNs) * (it - meanNs) } / timesNs.size
            val stdNs = sqrt(variance)

            return BenchmarkResult(
                config = config,
                assetName = spec.assetName,
                modelSizeBytes = classifier.modelSizeBytes,
                loadMs = loadMs,
                warmups = warmups,
                runs = runs,
                p50Ms = percentile(0.50),
                p95Ms = percentile(0.95),
                meanMs = meanNs / 1_000_000.0,
                minMs = sorted.first() / 1_000_000.0,
                maxMs = sorted.last() / 1_000_000.0,
                stdMs = stdNs / 1_000_000.0,
                fps = if (meanNs > 0) 1_000_000_000.0 / meanNs else 0.0,
                batteryTempC = readBatteryTemp() ?: tempBefore,
            )
        } catch (error: Exception) {
            return BenchmarkResult(
                config = config,
                assetName = spec.assetName,
                modelSizeBytes = 0L,
                loadMs = (System.nanoTime() - loadStart) / 1_000_000.0,
                warmups = warmups,
                runs = runs,
                p50Ms = 0.0,
                p95Ms = 0.0,
                meanMs = 0.0,
                minMs = 0.0,
                maxMs = 0.0,
                stdMs = 0.0,
                fps = 0.0,
                batteryTempC = readBatteryTemp() ?: tempBefore,
                error = error.message ?: error.javaClass.simpleName,
            )
        } finally {
            classifier?.close()
        }
    }

    private fun readBatteryTemp(): Float? {
        val intent = context.registerReceiver(
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
        ) ?: return null
        val tenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1)
        return if (tenths > 0) tenths / 10f else null
    }

    companion object {
        /** Детерминированный синтетический вход, одинаковый для всех вариантов. */
        fun benchmarkInput(size: Int = 224): FloatArray {
            val data = FloatArray(size * size * 3)
            var index = 0
            for (y in 0 until size) {
                for (x in 0 until size) {
                    val fx = x / (size - 1f)
                    val fy = y / (size - 1f)
                    data[index++] = fx * 2f - 1f
                    data[index++] = fy * 2f - 1f
                    data[index++] = (fx + fy) - 1f
                }
            }
            return data
        }
    }
}
