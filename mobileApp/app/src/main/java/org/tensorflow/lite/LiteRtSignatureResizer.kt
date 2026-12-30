package org.tensorflow.lite

/**
 * Best-effort подгонка формы входа отдельной сигнатуры TFLite/LiteRT.
 *
 * Публичный `Interpreter.resizeInput` работает только для основного subgraph 0,
 * а сигнатуры (`restore_head`, `train`, ...) живут в отдельных subgraph'ах.
 * `NativeSignatureRunnerWrapper` в `org.tensorflow.lite` package-private, поэтому
 * helper объявлен в том же пакете. Версия LiteRT зафиксирована (2.4.1).
 *
 * Любая ошибка глотается вызывающей стороной: для корректно собранных моделей
 * (kernel уже `[featureSize, 32]`) resize не нужен.
 */
object LiteRtSignatureResizer {

    fun resize(interpreter: Interpreter, signatureKey: String, inputName: String, dims: IntArray): Boolean {
        return try {
            val impl = interpreter as? InterpreterImpl ?: return false
            val wrapper = impl.wrapper ?: return false
            val runner = NativeSignatureRunnerWrapper(
                wrapper.interpreterHandle,
                wrapper.errorHandle,
                signatureKey,
            )
            val ok = runner.resizeInput(inputName, dims)
            runner.allocateTensorsIfNeeded()
            ok
        } catch (_: Throwable) {
            false
        }
    }
}
