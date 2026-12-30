package ru.yarsu.mobileai.vm

import ru.yarsu.mobileai.ml.Predictions

/**
 * Сглаживает поток кадров живого режима: считает FPS по скользящему окну,
 * EMA-задержку и усредняет вероятности классов за 3-секундное окно.
 */
internal class LiveFrameSmoother(
    private val fpsWindow: Int = 30,
    private val accumulationWindowNanos: Long = 3_000_000_000L,
    private val maxScoreSamples: Int = 300,
) {
    private data class ScoreSample(
        val timeNanos: Long,
        val probabilities: FloatArray,
    )

    private val lock = Any()
    private val frameTimes = ArrayDeque<Long>(fpsWindow + 2)
    private val scoreSamples = ArrayDeque<ScoreSample>(maxScoreSamples)
    private var stablePredictions: List<ru.yarsu.mobileai.ml.Prediction> = emptyList()
    private var lastPredictionUpdateNanos: Long = 0L
    private var smoothedLatencyMs: Double = 0.0

    fun reset() {
        synchronized(lock) {
            frameTimes.clear()
            scoreSamples.clear()
            stablePredictions = emptyList()
            lastPredictionUpdateNanos = 0L
            smoothedLatencyMs = 0.0
        }
    }

    fun record(
        scores: FloatArray,
        latencyMs: Double,
        labels: List<String>,
        labelsRu: List<String>,
        nowNanos: Long = System.nanoTime(),
    ): LiveState = synchronized(lock) {
        frameTimes.addLast(nowNanos)
        while (frameTimes.size > fpsWindow) frameTimes.removeFirst()

        val fps = if (frameTimes.size >= 2) {
            val spanSec = (frameTimes.last() - frameTimes.first()) / 1_000_000_000.0
            if (spanSec > 0.0) (frameTimes.size - 1) / spanSec else 0.0
        } else {
            0.0
        }

        smoothedLatencyMs = if (smoothedLatencyMs == 0.0) {
            latencyMs
        } else {
            smoothedLatencyMs * 0.8 + latencyMs * 0.2
        }

        val probabilities = Predictions.probabilities(scores)
        scoreSamples.addLast(ScoreSample(nowNanos, probabilities))
        while (scoreSamples.isNotEmpty() && nowNanos - scoreSamples.first().timeNanos > accumulationWindowNanos) {
            scoreSamples.removeFirst()
        }
        while (scoreSamples.size > maxScoreSamples) scoreSamples.removeFirst()

        if (stablePredictions.isEmpty() || nowNanos - lastPredictionUpdateNanos >= accumulationWindowNanos) {
            val averaged = averageProbabilities(probabilities.size)
            stablePredictions = Predictions.topK(averaged, labels, labelsRu, k = 5)
            lastPredictionUpdateNanos = nowNanos
        }

        LiveState(
            fps = fps,
            latencyMs = smoothedLatencyMs,
            prediction = stablePredictions.firstOrNull(),
            predictions = stablePredictions,
        )
    }

    private fun averageProbabilities(size: Int): FloatArray {
        val sum = FloatArray(size)
        for (sample in scoreSamples) {
            val limit = minOf(sum.size, sample.probabilities.size)
            for (i in 0 until limit) {
                sum[i] += sample.probabilities[i]
            }
        }
        if (scoreSamples.isNotEmpty()) {
            val count = scoreSamples.size.toFloat()
            for (i in sum.indices) sum[i] /= count
        }
        return sum
    }
}
