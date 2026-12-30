package ru.yarsu.mobileai.ml

import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.LiteRtSignatureResizer
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/**
 * Восстановление обученного `personal_head` (kernel + bias) из `head.bin`.
 *
 * head.bin хранится как little-endian float32:
 * `[kernel(featureSize × MAX_ON_DEVICE_CLASSES), bias(MAX_ON_DEVICE_CLASSES)]`.
 *
 * Раньше `restore_head.kernel` в TFLite объявлялся как `[None, 32]`, но LiteRT
 * фиксировал вход как `[1, 32]`, а внутри вставлял RESHAPE `[1,32] -> [featureSize,32]`.
 * Передавая `featureSize*32` элементов, получали
 * `num_input_elements != num_output_elements (32 != 18432)`, `Node number 3 (RESHAPE)
 * failed to prepare`. Сейчас модель создаётся с фиксированной формой kernel
 * `[featureSize, 32]`, а здесь мы дополнительно проверяем размер файла и (best-effort)
 * принудительно подгоняем форму входа сигнатуры.
 */
object PersonalHead {

    const val SIGNATURE_RESTORE_HEAD = "restore_head"
    const val SIGNATURE_EXPORT_HEAD = "export_head"
    const val KERNEL_INPUT = "kernel"
    const val BIAS_INPUT = "bias"
    const val KERNEL_OUTPUT = "kernel"

    data class Sizes(val kernelRows: Int, val numClasses: Int, val kernelCount: Int)

    /** Ожидаемые размеры kernel из `export_head`. */
    fun sizes(interpreter: Interpreter, numClasses: Int): Sizes {
        val shape = interpreter.getOutputTensorFromSignature(KERNEL_OUTPUT, SIGNATURE_EXPORT_HEAD).shape()
        val total = shape.fold(1) { acc, v -> acc * v }.coerceAtLeast(0)
        val rows = if (numClasses > 0) total / numClasses else 0
        return Sizes(kernelRows = rows, numClasses = numClasses, kernelCount = total)
    }

    /**
     * Восстанавливает head. Бросает [IllegalArgumentException] с понятным сообщением,
     * если head.bin повреждён или не подходит к этой модели.
     */
    fun restore(interpreter: Interpreter, headBytes: ByteArray, numClasses: Int) {
        val floats = ByteBuffer.wrap(headBytes).order(ByteOrder.nativeOrder()).asFloatBuffer()
        val totalFloats = floats.remaining()
        val biasCount = numClasses
        require(headBytes.size % 4 == 0) { "Повреждён checkpoint personal_head: размер ${headBytes.size} не кратен 4" }
        require(totalFloats > biasCount) { "Повреждён checkpoint personal_head: слишком мало данных ($totalFloats float, bias=$biasCount)" }

        val kernelCount = totalFloats - biasCount
        val expected = sizes(interpreter, numClasses)
        require(expected.kernelCount <= 0 || kernelCount == expected.kernelCount) {
            "Повреждён checkpoint personal_head: kernel=$kernelCount, ожидалось ${expected.kernelCount} " +
                "(featureSize=${expected.kernelRows}, classes=$numClasses). Переобучите модель или восстановите head.bin."
        }
        val kernelRows = if (kernelCount % numClasses == 0) kernelCount / numClasses else 0
        require(kernelRows > 0 && kernelRows * numClasses == kernelCount) {
            "Повреждён checkpoint personal_head: kernel=$kernelCount не делится на classes=$numClasses"
        }

        val kernelValues = FloatArray(kernelCount)
        val biasValues = FloatArray(biasCount)
        floats.get(kernelValues)
        floats.get(biasValues)

        // Подгоняем форму входа сигнатуры restore_head под [kernelRows, numClasses].
        // Для новых моделей форма уже совпадает; для старых сохранённых копий
        // (restore_head.kernel = [1,32]) это приводит вход к нужному виду.
        runCatching { LiteRtSignatureResizer.resize(interpreter, SIGNATURE_RESTORE_HEAD, KERNEL_INPUT, intArrayOf(kernelRows, numClasses)) }
        runCatching { LiteRtSignatureResizer.resize(interpreter, SIGNATURE_RESTORE_HEAD, BIAS_INPUT, intArrayOf(numClasses)) }

        val kernel = FloatBuffer.allocate(kernelCount).put(kernelValues).apply { rewind() }
        val bias = FloatBuffer.allocate(biasCount).put(biasValues).apply { rewind() }
        interpreter.runSignature(
            mapOf(KERNEL_INPUT to kernel, BIAS_INPUT to bias),
            mutableMapOf<String, Any>("ok" to FloatBuffer.allocate(1)),
            SIGNATURE_RESTORE_HEAD,
        )
    }
}
