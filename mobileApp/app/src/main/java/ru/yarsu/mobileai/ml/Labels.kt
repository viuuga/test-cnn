package ru.yarsu.mobileai.ml

import android.content.Context
import java.util.concurrent.ConcurrentHashMap

/** Загрузка списка классов ImageNet из assets. */
object Labels {
    private val cache = ConcurrentHashMap<String, List<String>>()

    fun load(context: Context, asset: String): List<String> = cache.getOrPut(asset) {
        context.assets.open(asset).bufferedReader().use { reader ->
            reader.readLines().map { it.trim() }.filter { it.isNotEmpty() }
        }
    }
}

data class Prediction(
    val index: Int,
    val label: String,
    val confidence: Float,
    /** Исходное английское имя ImageNet для справки/проверки перевода. */
    val originalLabel: String = label,
)

object Predictions {
    /**
     * Модели Keras отдают softmax-вероятности, но после конвертации/квантизации
     * сумма может немного плавать. Если на выходе явно логиты — применяем softmax.
     */
    fun topK(
        scores: FloatArray,
        labels: List<String>,
        labelsRu: List<String> = emptyList(),
        k: Int = 5,
    ): List<Prediction> {
        if (scores.isEmpty()) return emptyList()
        val probabilities = probabilities(scores)
        return probabilities.indices
            .sortedByDescending { probabilities[it] }
            .take(k)
            .map { index ->
                val original = labels.getOrElse(index) { "class_$index" }
                Prediction(
                    index = index,
                    label = labelsRu.getOrNull(index)?.takeIf { it.isNotBlank() } ?: original,
                    confidence = probabilities[index].coerceIn(0f, 1f),
                    originalLabel = original,
                )
            }
    }

    fun top1(
        scores: FloatArray,
        labels: List<String>,
        labelsRu: List<String> = emptyList(),
    ): Prediction? = topK(scores, labels, labelsRu, k = 1).firstOrNull()

    /** Возвращает вероятности [0,1], нормализуя логиты при необходимости. */
    fun probabilities(scores: FloatArray): FloatArray =
        if (looksLikeProbabilities(scores)) scores.copyOf() else softmax(scores)

    private fun looksLikeProbabilities(scores: FloatArray): Boolean {
        var sum = 0f
        for (score in scores) {
            if (!score.isFinite() || score < -1e-3f || score > 1.001f) return false
            sum += score
        }
        return sum in 0.9f..1.1f
    }

    fun softmax(logits: FloatArray): FloatArray {
        var max = Float.NEGATIVE_INFINITY
        for (value in logits) {
            if (value.isFinite() && value > max) max = value
        }
        if (!max.isFinite()) return FloatArray(logits.size)
        val result = FloatArray(logits.size)
        var sum = 0.0
        for (i in logits.indices) {
            val value = logits[i]
            val exp = if (value.isFinite()) kotlin.math.exp((value - max).toDouble()) else 0.0
            result[i] = exp.toFloat()
            sum += exp
        }
        if (sum <= 0.0) return FloatArray(logits.size)
        for (i in result.indices) result[i] = (result[i] / sum).toFloat()
        return result
    }
}
