package ru.yarsu.mobileai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.yarsu.mobileai.ml.Predictions

class PredictionsTest {

    @Test
    fun softmax_sums_to_one() {
        val probabilities = Predictions.softmax(floatArrayOf(1f, 2f, 3f, 4f))
        assertEquals(1.0f, probabilities.sum(), 1e-5f)
        assertTrue(probabilities[3] > probabilities[2])
        assertTrue(probabilities[2] > probabilities[1])
    }

    @Test
    fun topK_returns_descending_probabilities() {
        val labels = listOf("a", "b", "c")
        val result = Predictions.topK(floatArrayOf(0.1f, 0.7f, 0.2f), labels, k = 2)
        assertEquals(listOf("b", "c"), result.map { it.label })
        assertEquals(0.7f, result[0].confidence, 1e-6f)
    }

    @Test
    fun topK_treats_logits_as_logits() {
        val labels = listOf("a", "b", "c")
        val result = Predictions.topK(floatArrayOf(10f, -10f, 0f), labels, k = 3)
        assertEquals("a", result.first().label)
        assertTrue(result.first().confidence > 0.99f)
    }
}
