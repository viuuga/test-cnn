package ru.yarsu.mobileai.ml

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.CompiledModel
import com.google.ai.edge.litert.Environment
import com.google.ai.edge.litert.TensorBuffer
import org.tensorflow.lite.Interpreter
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

/**
 * Обёртка над LiteRT CompiledModel.
 *
 * Модель не потокобезопасна: создание, инференс и закрытие должны выполняться
 * на одном и том же однопоточном executor'е (см. ViewModel).
 *
 * Для CPU есть резервный путь через legacy TFLite Interpreter с отключённым
 * XNNPACK. Он нужен для INT8-графов, которые XNNPACK в LiteRT 2.4.1 не готовит.
 */
class LiteRtClassifier private constructor(
    private val model: CompiledModel?,
    private val inputBuffers: List<TensorBuffer>,
    private val outputBuffers: List<TensorBuffer>,
    private val interpreter: Interpreter?,
    private val interpreterInput: ByteBuffer?,
    private val interpreterOutput: ByteBuffer?,
    val actualAccelerator: AcceleratorKind,
    val modelSizeBytes: Long,
) : MobileClassifier {

    override fun infer(input: FloatArray): FloatArray {
        val legacy = interpreter
        if (legacy != null) {
            val inputBuffer = requireNotNull(interpreterInput)
            val outputBuffer = requireNotNull(interpreterOutput)

            inputBuffer.rewind()
            inputBuffer.asFloatBuffer().put(input)
            inputBuffer.rewind()

            outputBuffer.rewind()
            legacy.run(inputBuffer, outputBuffer)

            outputBuffer.rewind()
            val result = FloatArray(outputBuffer.remaining() / 4)
            outputBuffer.asFloatBuffer().get(result)
            return result
        }

        val activeModel = requireNotNull(model)
        inputBuffers[0].writeFloat(input)
        activeModel.run(inputBuffers, outputBuffers)
        // readFloat для GPU ещё и дожидается завершения вычислений.
        return outputBuffers[0].readFloat()
    }

    override fun close() {
        for (buffer in inputBuffers + outputBuffers) {
            runCatching { buffer.close() }
        }
        runCatching { model?.close() }
        runCatching { interpreter?.close() }
    }

    companion object {
        private const val TAG = "LiteRtClassifier"

        private val environment: Environment by lazy { Environment.create() }

        /**
         * Создаёт модель; при [warmup] = true сразу делает прогревочный инференс.
         *
         * @throws Exception если модель не загрузилась или ускоритель не подошёл.
         */
        fun create(
            context: Context,
            spec: ModelSpec,
            accelerator: AcceleratorKind,
            cpuThreads: Int = 4,
            warmup: Boolean = true,
        ): LiteRtClassifier {
            val modelFile = ModelStorage.modelFile(context, spec)
            check(modelFile.exists() && modelFile.length() > 0L) {
                "Модель ${spec.displayName} не скачана. Загрузите её на экране «Модели»."
            }
            val sizeBytes = modelFile.length()
            if (accelerator == AcceleratorKind.CPU) {
                return try {
                    createCompiled(
                        modelFile = modelFile,
                        spec = spec,
                        accelerator = AcceleratorKind.CPU,
                        cpuThreads = cpuThreads,
                        warmup = warmup,
                        sizeBytes = sizeBytes,
                    )
                } catch (first: Exception) {
                    Log.w(
                        TAG,
                        "CompiledModel CPU не создался для ${spec.displayName}; " +
                            "пробую legacy Interpreter без XNNPACK",
                        first,
                    )
                    createInterpreter(modelFile, spec, cpuThreads, warmup, sizeBytes)
                }
            }
            return createCompiled(
                modelFile = modelFile,
                spec = spec,
                accelerator = accelerator,
                cpuThreads = cpuThreads,
                warmup = warmup,
                sizeBytes = sizeBytes,
            )
        }

        @SuppressLint("RestrictedApi")
        private fun createCompiled(
            modelFile: File,
            spec: ModelSpec,
            accelerator: AcceleratorKind,
            cpuThreads: Int,
            warmup: Boolean,
            sizeBytes: Long,
        ): LiteRtClassifier {
            val options = when (accelerator) {
                AcceleratorKind.GPU -> CompiledModel.Options(Accelerator.GPU)
                    .disableAutoFallbackToCpu()
                AcceleratorKind.NPU -> CompiledModel.Options(Accelerator.NPU)
                    .disableAutoFallbackToCpu()
                AcceleratorKind.CPU -> CompiledModel.Options(Accelerator.CPU).apply {
                    cpuOptions = CompiledModel.CpuOptions(
                        numThreads = cpuThreads.coerceAtLeast(1),
                    )
                }
            }

            val model = CompiledModel.create(
                modelFile.absolutePath,
                options,
                environment,
            )

            var inputs: List<TensorBuffer> = emptyList()
            var outputs: List<TensorBuffer> = emptyList()
            try {
                inputs = model.createInputBuffers()
                outputs = model.createOutputBuffers()
                val classifier = LiteRtClassifier(
                    model = model,
                    inputBuffers = inputs,
                    outputBuffers = outputs,
                    interpreter = null,
                    interpreterInput = null,
                    interpreterOutput = null,
                    actualAccelerator = accelerator,
                    modelSizeBytes = sizeBytes,
                )
                if (warmup) {
                    classifier.infer(FloatArray(spec.inputSize * spec.inputSize * 3))
                }
                return classifier
            } catch (error: Exception) {
                for (buffer in inputs + outputs) {
                    runCatching { buffer.close() }
                }
                runCatching { model.close() }
                throw error
            }
        }

        private fun createInterpreter(
            modelFile: File,
            spec: ModelSpec,
            cpuThreads: Int,
            warmup: Boolean,
            sizeBytes: Long,
        ): LiteRtClassifier {
            val mappedModel = mapFile(modelFile)
            val interpreter = Interpreter(
                mappedModel,
                Interpreter.Options()
                    .setNumThreads(cpuThreads.coerceAtLeast(1))
                    .setUseXNNPACK(false),
            )

            try {
                val inputShape = interpreter.getInputTensor(0).shape()
                val inputElements = inputShape.fold(1) { total, value -> total * value }
                val expectedInput = spec.inputSize * spec.inputSize * 3
                require(inputElements == expectedInput) {
                    "${spec.displayName}: неожиданный вход $inputElements, ожидался $expectedInput"
                }

                val outputShape = interpreter.getOutputTensor(0).shape()
                val outputElements = outputShape.fold(1) { total, value -> total * value }
                val inputBuffer = ByteBuffer.allocateDirect(inputElements * 4)
                    .order(ByteOrder.nativeOrder())
                val outputBuffer = ByteBuffer.allocateDirect(outputElements * 4)
                    .order(ByteOrder.nativeOrder())

                val classifier = LiteRtClassifier(
                    model = null,
                    inputBuffers = emptyList(),
                    outputBuffers = emptyList(),
                    interpreter = interpreter,
                    interpreterInput = inputBuffer,
                    interpreterOutput = outputBuffer,
                    actualAccelerator = AcceleratorKind.CPU,
                    modelSizeBytes = sizeBytes,
                )
                if (warmup) {
                    classifier.infer(FloatArray(inputElements))
                }
                return classifier
            } catch (error: Exception) {
                runCatching { interpreter.close() }
                throw error
            }
        }

        private fun mapFile(file: File): ByteBuffer =
            FileInputStream(file).use { stream ->
                stream.channel.map(FileChannel.MapMode.READ_ONLY, 0L, file.length())
            }
    }
}
