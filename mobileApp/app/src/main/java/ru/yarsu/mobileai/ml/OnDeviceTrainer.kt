package ru.yarsu.mobileai.ml

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.tensorflow.lite.Interpreter
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/** Онлайн-дообучение отдельной личной TFLite-модели. Исходная модель не изменяется. */
class OnDeviceTrainer(
    private val personalModel: PersonalModel,
    numThreads: Int = 1,
    /** FRESH_CLEAN: reset head + только новые; FINE_TUNE_EXISTING: восстановить head + сохранить прошлые. */
    private val mode: PersonalTrainingMode = PersonalTrainingMode.FINE_TUNE_EXISTING,
) : AutoCloseable {
    private val modelSpec = personalModel.sourceModel
    private val inputBuffer = FloatArray(modelSpec.inputSize * modelSpec.inputSize * 3)
    private val interpreter: Interpreter

    init {
        require(personalModel.trainingModelFile.exists()) { "Не найдена обучаемая модель ${personalModel.trainingModelFile.absolutePath}" }
        val options = Interpreter.Options()
            .setUseXNNPACK(false)
            .setNumThreads(numThreads.coerceAtLeast(1))
        interpreter = Interpreter(personalModel.trainingModelFile, options)
        interpreter.allocateTensors()

        // FRESH_CLEAN -> reset (чистая); FINE_TUNE_EXISTING -> восстановить уже обученный personal_head, если он есть.
        if (mode == PersonalTrainingMode.FINE_TUNE_EXISTING && personalModel.headFile.exists()) {
            restoreHead(personalModel.headFile.readBytes())
        } else {
            reset()
        }
    }

    fun train(
        examples: List<TrainingExample>,
        labelsRu: List<String>,
        epochs: Int,
        onEpoch: (epoch: Int, loss: Float) -> Unit = { _, _ -> },
    ): TrainingResult {
        require(labelsRu.isNotEmpty()) { "Нужно добавить хотя бы один русский класс" }
        require(labelsRu.size <= MAX_ON_DEVICE_CLASSES) { "Максимум $MAX_ON_DEVICE_CLASSES классов" }
        require(labelsRu.all { it.isNotBlank() }) { "Пустые имена классов недопустимы" }
        require(labelsRu.distinct() == labelsRu) { "Дубликаты классов недопустимы" }
        require(examples.isNotEmpty()) { "Нет сохранённых фото для обучения" }
        require(epochs > 0) { "Эпох должно быть больше нуля" }

        val numClasses = labelsRu.size
        val imageSize = modelSpec.inputSize * modelSpec.inputSize * 3
        // TFLite train получает batch=1. Новые классы можно добавлять; one-hot имеет длину MAX_ON_DEVICE_CLASSES.
        val x = ByteBuffer.allocateDirect(imageSize * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        val y = ByteBuffer.allocateDirect(MAX_ON_DEVICE_CLASSES * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()

        var lastLoss = Float.NaN
        for (epoch in 1..epochs) {
            var lossSum = 0f
            for (example in examples) {
                require(example.labelIndex in 0 until numClasses) { "Неверный индекс класса ${example.labelIndex}" }

                Preprocessor.fill(example.bitmap, modelSpec, inputBuffer)
                x.clear()
                x.put(inputBuffer)
                x.rewind()

                y.clear()
                for (classIndex in 0 until MAX_ON_DEVICE_CLASSES) {
                    y.put(if (classIndex == example.labelIndex) 1f else 0f)
                }
                y.rewind()

                val lossBuffer = FloatBuffer.allocate(1)
                interpreter.runSignature(mapOf("x" to x, "y" to y), mapOf("loss" to lossBuffer), "train")
                lossBuffer.rewind()
                val loss = if (lossBuffer.hasRemaining()) lossBuffer.get(0) else Float.NaN
                if (loss.isFinite()) lossSum += loss
            }

            // Одна эпоха проходит весь локальный датасет; шаги выполняются по одному примеру.
            lastLoss = lossSum / examples.size.toFloat()
            onEpoch(epoch, lastLoss)
        }

        val head = exportHead()
        personalModel.headFile.parentFile?.mkdirs()
        personalModel.headFile.writeBytes(head)
        return TrainingResult(lastLoss, personalModel.headFile.absolutePath, head)
    }

    /** Отдельная модель можно использовать сразу после обучения. */
    fun infer(bitmap: Bitmap): FloatArray {
        val input = ByteBuffer.allocateDirect(modelSpec.inputSize * modelSpec.inputSize * 3 * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer()
        Preprocessor.fill(bitmap, modelSpec, inputBuffer)
        input.put(inputBuffer)
        input.rewind()
        val output = FloatBuffer.allocate(MAX_ON_DEVICE_CLASSES)
        interpreter.runSignature(mapOf("x" to input), mapOf("probabilities" to output), "infer")
        output.rewind()
        val result = FloatArray(MAX_ON_DEVICE_CLASSES)
        output.get(result)
        return result.copyOfRange(0, personalModel.labelsRu.size.coerceIn(1, MAX_ON_DEVICE_CLASSES))
    }

    fun reset() {
        // LiteRT 2.4.1 требует непустой inputs map; reset получает dummy-input.
        val outputs = mutableMapOf<String, Any>("ok" to FloatBuffer.allocate(1))
        interpreter.runSignature(mapOf("unused" to FloatBuffer.allocate(1)), outputs, "reset")
    }

    fun exportHead(): ByteArray {
        val kernelShape = interpreter.getOutputTensorFromSignature("kernel", "export_head").shape()
        val kernelCount = kernelShape.fold(1) { total, value -> total * value }
        val kernel = FloatBuffer.allocate(kernelCount)
        val bias = FloatBuffer.allocate(MAX_ON_DEVICE_CLASSES)
        val outputs = mutableMapOf<String, Any>("kernel" to kernel, "bias" to bias)
        interpreter.runSignature(mapOf("unused" to FloatBuffer.allocate(1)), outputs, "export_head")
        kernel.rewind()
        bias.rewind()
        val kernelValues = FloatArray(kernelCount)
        val biasValues = FloatArray(MAX_ON_DEVICE_CLASSES)
        kernel.get(kernelValues)
        bias.get(biasValues)
        val values = kernelValues + biasValues
        val buffer = ByteBuffer.allocate(values.size * 4).order(ByteOrder.nativeOrder())
        buffer.asFloatBuffer().put(values)
        return buffer.array()
    }

    fun restoreHead(headBytes: ByteArray) {
        // Единая логика восстановления personal_head (см. PersonalHead / restore_head RESHAPE).
        PersonalHead.restore(interpreter, headBytes, MAX_ON_DEVICE_CLASSES)
    }

    fun checkpointPath(): String? = personalModel.headFile.takeIf { it.exists() }?.absolutePath

    override fun close() {
        interpreter.close()
    }

    data class TrainingExample(val bitmap: Bitmap, val labelIndex: Int)
    data class TrainingResult(val lastLoss: Float, val checkpointPath: String, val headBytes: ByteArray)

    companion object {
        const val MAX_ON_DEVICE_CLASSES = 32

        fun loadBitmap(file: File): Bitmap? = BitmapFactory.decodeFile(file.absolutePath)
    }
}
