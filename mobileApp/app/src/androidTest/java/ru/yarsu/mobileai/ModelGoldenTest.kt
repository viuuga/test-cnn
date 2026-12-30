package ru.yarsu.mobileai

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import ru.yarsu.mobileai.ml.AcceleratorKind
import ru.yarsu.mobileai.ml.LiteRtClassifier
import ru.yarsu.mobileai.ml.ModelCatalog
import ru.yarsu.mobileai.ml.Precision
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Сверяет выходы всех TFLite-моделей с эталонами, посчитанными в Python
 * (ml/convert_models.py). Запускается на устройстве.
 */
@RunWith(AndroidJUnit4::class)
class ModelGoldenTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val targetContext = instrumentation.targetContext
    private val testAssets = instrumentation.context.assets

    private fun readFloats(asset: String): FloatArray {
        val bytes = testAssets.open(asset).use { it.readBytes() }
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val result = FloatArray(bytes.size / 4)
        buffer.asFloatBuffer().get(result)
        return result
    }

    @Test
    fun allModels_matchPythonGolden() {
        val input = readFloats("golden/input.bin")
        assertEquals(224 * 224 * 3, input.size)

        for (family in ModelCatalog.families) {
            for (precision in ModelCatalog.precisions) {
                val spec = ModelCatalog.spec(family, precision)
                val golden = readFloats("golden/${family.assetPrefix}_${precision.id}.bin")
                assertEquals(1000, golden.size)

                val classifier = LiteRtClassifier.create(
                    context = targetContext,
                    spec = spec,
                    accelerator = AcceleratorKind.CPU,
                    cpuThreads = 4,
                )
                try {
                    val output = classifier.infer(input)
                    assertEquals(1000, output.size)

                    val goldenTop = golden.indices.maxBy { golden[it] }
                    val actualTop = output.indices.maxBy { output[it] }
                    if (precision == Precision.FP32 || precision == Precision.FP16) {
                        assertEquals(
                            "${spec.displayName}: top-1 должен совпадать с Python",
                            goldenTop,
                            actualTop,
                        )
                    } else {
                        // У INT8/DRQ разные CPU-ядра могут дать почти равные
                        // вероятности; требуем хотя бы попадание эталонного
                        // top-1 в фактический top-5.
                        val actualTop5 = output.indices
                            .sortedByDescending { output[it] }
                            .take(5)
                        assertTrue(
                            "${spec.displayName}: top-1 Python ($goldenTop) не попал в top-5 устройства",
                            goldenTop in actualTop5,
                        )
                    }

                    val tolerance = when (precision.id) {
                        "fp32" -> 1e-3f
                        "fp16" -> 2e-2f
                        else -> 1.5e-1f
                    }
                    val maxDiff = output.indices.maxOf { kotlin.math.abs(output[it] - golden[it]) }
                    assertTrue(
                        "${spec.displayName}: max|diff|=$maxDiff > $tolerance",
                        maxDiff <= tolerance,
                    )
                } finally {
                    classifier.close()
                }
            }
        }
    }
}
