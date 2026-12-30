package ru.yarsu.mobileai.bench

import ru.yarsu.mobileai.ml.AcceleratorKind
import ru.yarsu.mobileai.ml.ModelFamily
import ru.yarsu.mobileai.ml.Precision

data class BenchmarkConfig(
    val family: ModelFamily,
    val precision: Precision,
    val accelerator: AcceleratorKind,
    val threads: Int,
) {
    val label: String
        get() = buildString {
            append(family.displayName)
            append(' ')
            append(precision.displayName)
            append(" · ")
            append(accelerator.displayName)
            if (accelerator == AcceleratorKind.CPU) {
                append(" ×")
                append(threads)
            }
        }
}

data class BenchmarkResult(
    val config: BenchmarkConfig,
    val assetName: String,
    val modelSizeBytes: Long,
    val loadMs: Double,
    val warmups: Int,
    val runs: Int,
    val p50Ms: Double,
    val p95Ms: Double,
    val meanMs: Double,
    val minMs: Double,
    val maxMs: Double,
    val stdMs: Double,
    val fps: Double,
    val batteryTempC: Float?,
    val error: String? = null,
) {
    val ok: Boolean get() = error == null
}
