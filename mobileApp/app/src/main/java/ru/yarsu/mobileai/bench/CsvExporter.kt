package ru.yarsu.mobileai.bench

import android.content.Context
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CsvExporter {

    fun write(context: Context, results: List<BenchmarkResult>): File {
        val directory = File(context.filesDir, "benchmarks").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val file = File(directory, "bench_$stamp.csv")
        file.writeText(buildString {
            appendLine(HEADER)
            for (result in results) appendLine(row(result))
        })
        return file
    }

    private const val HEADER =
        "timestamp,device,android_sdk,android_release,soc,model,variant,accelerator,threads," +
            "asset,size_bytes,load_ms,warmups,runs,p50_ms,p95_ms,mean_ms,min_ms,max_ms,std_ms,fps," +
            "battery_temp_c,error"

    private fun row(result: BenchmarkResult): String {
        val config = result.config
        return listOf(
            now(),
            "${Build.MANUFACTURER} ${Build.MODEL}",
            Build.VERSION.SDK_INT.toString(),
            Build.VERSION.RELEASE,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.SOC_MODEL else "",
            config.family.displayName,
            config.precision.displayName,
            config.accelerator.displayName,
            config.threads.toString(),
            result.assetName,
            result.modelSizeBytes.toString(),
            format(result.loadMs),
            result.warmups.toString(),
            result.runs.toString(),
            format(result.p50Ms),
            format(result.p95Ms),
            format(result.meanMs),
            format(result.minMs),
            format(result.maxMs),
            format(result.stdMs),
            format(result.fps),
            result.batteryTempC?.let { format(it.toDouble()) } ?: "",
            result.error.orEmpty(),
        ).joinToString(",") { escape(it) }
    }

    private fun now(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())

    private fun format(value: Double): String = String.format(Locale.US, "%.4f", value)

    private fun escape(value: String): String {
        if (value.none { it == ',' || it == '"' || it == '\n' }) return value
        return "\"" + value.replace("\"", "\"\"") + "\""
    }
}
