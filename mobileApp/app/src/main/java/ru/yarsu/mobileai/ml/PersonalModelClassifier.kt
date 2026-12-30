package ru.yarsu.mobileai.ml

import android.graphics.Bitmap
import android.util.Log
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.FloatBuffer

/** Инференс отдельной дообученной модели. Основная модель приложения не меняется. */
class PersonalModelClassifier(
    val personalModel: PersonalModel,
    numThreads: Int = 1,
) : MobileClassifier {
    private val modelSpec = personalModel.sourceModel
    private val inputBuffer = FloatArray(modelSpec.inputSize * modelSpec.inputSize * 3)
    private val interpreter: Interpreter

    companion object { private const val TAG = "PersonalModelClassifier" }

    init {
        require(personalModel.trainingModelFile.exists()) { "Не найдена модель ${personalModel.trainingModelFile.absolutePath}" }
        require(personalModel.headFile.exists()) { "Нужно сначала дообучить модель" }
        val options = Interpreter.Options().setUseXNNPACK(false).setNumThreads(numThreads.coerceAtLeast(1))
        interpreter = Interpreter(personalModel.trainingModelFile, options)
        // Не вызываем allocateTensors() вручную: LiteRT сам выполняет allocation при runSignature.
        // no-input reset нельзя вызвать с пустой map; используем dummy-input.
        try {
            interpreter.resetVariableTensors()
            val resetOutputs = mutableMapOf<String, Any>("ok" to FloatBuffer.allocate(1))
            interpreter.runSignature(mapOf("unused" to FloatBuffer.allocate(1)), resetOutputs, "reset")
            Log.i(TAG, "reset ok; model=${personalModel.trainingModelFile.absolutePath}")
        } catch (error: Exception) {
            Log.e(TAG, "reset failed; model=${personalModel.trainingModelFile.absolutePath}", error)
            throw error
        }
        try {
            restoreHead(personalModel.headFile.readBytes())
            Log.i(TAG, "restore_head ok; classes=${personalModel.numClasses}")
        } catch (error: Exception) {
            Log.e(TAG, "restore_head failed; head=${personalModel.headFile.absolutePath}; size=${personalModel.headFile.length()}", error)
            throw error
        }
    }

    override fun infer(input: FloatArray): FloatArray {
        val direct = ByteBuffer.allocateDirect(input.size * 4).order(java.nio.ByteOrder.nativeOrder()).asFloatBuffer()
        direct.put(input).rewind()
        val output = FloatBuffer.allocate(OnDeviceTrainer.MAX_ON_DEVICE_CLASSES)
        interpreter.runSignature(mapOf("x" to direct), mapOf("probabilities" to output), "infer")
        output.rewind()
        val scores = FloatArray(OnDeviceTrainer.MAX_ON_DEVICE_CLASSES)
        output.get(scores)
        return scores.copyOfRange(0, personalModel.numClasses.coerceIn(1, OnDeviceTrainer.MAX_ON_DEVICE_CLASSES))
    }

    fun classify(bitmap: Bitmap, k: Int = 5): List<Prediction> {
        val spec = personalModel.sourceModel
        val buffer = FloatArray(spec.inputSize * spec.inputSize * 3)
        Preprocessor.fill(bitmap, spec, buffer)
        val scores = infer(buffer)
        val labels = personalModel.labelsRu
        return Predictions.topK(scores, labels, labels, k)
    }

    fun restoreHead(headBytes: ByteArray) {
        Log.i(TAG, "restore_head; headBytes=${headBytes.size}; floats=${headBytes.size / 4}; classes=${personalModel.numClasses}")
        // Единая логика восстановления personal_head (см. PersonalHead / restore_head RESHAPE).
        PersonalHead.restore(interpreter, headBytes, OnDeviceTrainer.MAX_ON_DEVICE_CLASSES)
    }

    override fun close() {
        interpreter.close()
    }
}
