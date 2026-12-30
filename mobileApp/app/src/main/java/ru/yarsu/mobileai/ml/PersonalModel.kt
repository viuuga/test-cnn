package ru.yarsu.mobileai.ml

import java.io.File

/** Отдельная локальная модель, созданная онлайн-дообучением. Исходная модель не меняется. */
data class PersonalModel(
    val id: String,
    val displayName: String,
    val sourceModelAsset: String,
    val sourceModel: ModelSpec,
    val originalModelPath: String,
    val trainingModelPath: String,
    val headPath: String,
    val labelsPath: String,
    val metadataPath: String,
    val fineTuneMode: PersonalFineTuneMode,
    val labelsRu: List<String>,
    val trained: Boolean,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
) {
    val directory: File get() = File(metadataPath).parentFile ?: File(".")
    val numClasses: Int get() = labelsRu.size
    val originalModelFile: File get() = File(originalModelPath)
    val trainingModelFile: File get() = File(trainingModelPath)
    val headFile: File get() = File(headPath)
    val labelsFile: File get() = File(labelsPath)
    val metadataFile: File get() = File(metadataPath)
}

/**
 * Режим обучения личной модели: чистая (с нуля) vs дообучение существующей.
 * Независимо от источника ([PersonalFineTuneMode]): для дообучения можно выбрать
 * уже личную модель или сделать копию.
 */
enum class PersonalTrainingMode(val id: String, val titleRu: String) {
    FRESH_CLEAN(
        "fresh_clean",
        "Обучить чистую модель с нуля: сбросить head, только новый датасет",
    ),
    FINE_TUNE_EXISTING(
        "fine_tune_existing",
        "Дообучить существующую: сохранить прошлые классы + добавить новые (replay)",
    ),
    ;

    companion object {
        fun fromId(id: String?): PersonalTrainingMode =
            entries.firstOrNull { it.id == id } ?: FINE_TUNE_EXISTING
    }
}

/** Объединение уже известных + новых классов. Pure; тестируется. */
object PersonalLabelMerge {
    fun clean(labels: List<String>): List<String> =
        labels.map { it.trim() }.filter { it.isNotEmpty() }.distinct()

    /**
     * FRESH_CLEAN -> только новые; FINE_TUNE_EXISTING -> старые + новые (дубликаты убраны).
     * Старые классы сохраняются; порядок старых — первыми, новые дописываются.
     */
    fun merged(mode: PersonalTrainingMode, existing: List<String>, newLabels: List<String>, maxClasses: Int): List<String> {
        val existingClean = clean(existing)
        val newClean = clean(newLabels)
        val result = if (mode == PersonalTrainingMode.FINE_TUNE_EXISTING) (existingClean + newClean).distinct() else newClean
        require(result.isNotEmpty()) { "Нужно добавить хотя бы один русский класс" }
        require(result.size <= maxClasses) {
            "Максимум $maxClasses классов: уже ${existingClean.size} старых + ${newClean.size} новых -> ${result.size}. " +
                "Освободите слоты или выберите «обучить чистую»."
        }
        return result
    }
}

enum class PersonalFineTuneMode(val id: String, val titleRu: String) {

    FINE_TUNE_THIS_MODEL("fine_tune_this", "Дообучить эту модель"),
    MAKE_COPY_AND_FINE_TUNE("copy_and_fine_tune", "Сделать копию текущей модели и дообучать её"),
    ;

    companion object {
        fun fromId(id: String): PersonalFineTuneMode =
            entries.firstOrNull { it.id == id } ?: FINE_TUNE_THIS_MODEL
    }
}
