package ru.yarsu.mobileai.ml

/** Единый интерфейс для основных TFLite-моделей и отдельных личных моделей. */
interface MobileClassifier : AutoCloseable {
    fun infer(input: FloatArray): FloatArray
    override fun close()
}
