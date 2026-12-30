package ru.yarsu.mobileai.ml

import android.content.Context
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Properties
import java.util.UUID

/** Хранит отдельные локальные модели. Исходные TFLite-ассеты не перезаписываются. */
class PersonalModelRepository(context: Context) {
    private val appContext = context.applicationContext
    private val root = File(appContext.filesDir, "personal_models").apply { mkdirs() }

    fun list(): List<PersonalModel> =
        root.listFiles { file -> file.isDirectory }.orEmpty()
            .mapNotNull { read(it) }
            .sortedByDescending { it.updatedAtEpochMs }

    fun find(id: String): PersonalModel? = read(File(root, id))

    fun create(
        displayName: String,
        sourceSpec: ModelSpec,
        sourceModelAsset: String,
        trainingModelAsset: String,
        fineTuneMode: PersonalFineTuneMode,
        copyFrom: PersonalModel? = null,
    ): PersonalModel {
        val id = UUID.randomUUID().toString()
        val dir = File(root, id).apply { mkdirs() }
        val now = System.currentTimeMillis()
        val effectiveSourceSpec = copyFrom?.sourceModel ?: sourceSpec
        val effectiveSourceModelAsset = copyFrom?.sourceModelAsset ?: sourceModelAsset

        val original = File(dir, "original.tflite")
        val training = File(dir, "training.tflite")
        val head = File(dir, "head.bin")
        val labels = File(dir, "labels_ru.txt")
        val metadata = File(dir, "model.properties")

        if (copyFrom != null) {
            copy(copyFrom.originalModelFile, original)
            copy(copyFrom.trainingModelFile, training)
            if (copyFrom.headFile.exists()) copy(copyFrom.headFile, head)
            if (copyFrom.labelsFile.exists()) copy(copyFrom.labelsFile, labels)
        } else {
            val sourceFile = ModelStorage.modelFile(appContext, effectiveSourceSpec)
            require(sourceFile.exists() && sourceFile.length() > 0L) {
                "Модель ${effectiveSourceSpec.displayName} не скачана. Сначала загрузите её на экране «Модели»."
            }
            val trainingFile = ModelStorage.trainingModelFile(appContext, effectiveSourceSpec.family)
            require(trainingFile.exists() && trainingFile.length() > 0L) {
                "Файл дообучения ${trainingFile.name} не скачан. Сначала загрузите его для ${effectiveSourceSpec.family.displayName}."
            }
            copy(sourceFile, original)
            copy(trainingFile, training)
        }

        if (!labels.exists()) labels.writeText("")

        val model = PersonalModel(
            id = id,
            displayName = displayName.ifBlank {
                copyFrom?.displayName?.plus(" (копия)") ?: effectiveSourceSpec.displayName
            },
            sourceModelAsset = effectiveSourceModelAsset,
            sourceModel = effectiveSourceSpec,
            originalModelPath = original.absolutePath,
            trainingModelPath = training.absolutePath,
            headPath = head.absolutePath,
            labelsPath = labels.absolutePath,
            metadataPath = metadata.absolutePath,
            fineTuneMode = fineTuneMode,
            labelsRu = readLabels(labels),
            trained = copyFrom?.trained == true && head.exists(),
            createdAtEpochMs = copyFrom?.createdAtEpochMs ?: now,
            updatedAtEpochMs = now,
        )
        write(model)
        return model
    }

    /** Отдельный режим «сделать копию текущей модели». */
    fun duplicate(id: String, displayName: String? = null): PersonalModel? {
        val source = find(id) ?: return null
        return create(
            displayName = displayName ?: "${source.displayName} (копия)",
            sourceSpec = source.sourceModel,
            sourceModelAsset = source.sourceModelAsset,
            trainingModelAsset = source.trainingModelFile.absolutePath,
            fineTuneMode = PersonalFineTuneMode.MAKE_COPY_AND_FINE_TUNE,
            copyFrom = source,
        )
    }

    fun saveLabels(model: PersonalModel, labelsRu: List<String>): PersonalModel {
        val cleaned = labelsRu.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        require(cleaned.size <= OnDeviceTrainer.MAX_ON_DEVICE_CLASSES) {
            "Максимум ${OnDeviceTrainer.MAX_ON_DEVICE_CLASSES} классов"
        }
        model.labelsFile.writeText(cleaned.joinToString("\n") + if (cleaned.isNotEmpty()) "\n" else "")
        val updated = model.copy(labelsRu = cleaned, updatedAtEpochMs = System.currentTimeMillis())
        write(updated)
        return updated
    }

    fun markTrained(model: PersonalModel, trained: Boolean = true): PersonalModel {
        val updated = model.copy(trained = trained, updatedAtEpochMs = System.currentTimeMillis())
        write(updated)
        return updated
    }

    fun rename(id: String, displayName: String): PersonalModel? {
        val model = find(id) ?: return null
        val updated = model.copy(displayName = displayName.trim().ifEmpty { model.displayName }, updatedAtEpochMs = System.currentTimeMillis())
        write(updated)
        return updated
    }

    fun delete(id: String) {
        File(root, id).deleteRecursively()
    }

    fun rootDir(): File = root

    fun trainingModelAssetFor(family: ModelFamily): String =
        ModelStorage.trainingFileName(family)

    private fun read(dir: File): PersonalModel? {
        val metadata = File(dir, "model.properties")
        if (!metadata.exists()) return null
        val props = Properties().apply { metadata.inputStream().use { load(it) } }
        val sourceFamily = ModelFamily.fromId(props.getProperty("sourceFamily", ModelFamily.MOBILENET_V3_SMALL.id))
        val sourcePrecision = Precision.entries.firstOrNull { it.id == props.getProperty("sourcePrecision", Precision.FP32.id) } ?: Precision.FP32
        val sourceSpec = ModelSpec(sourceFamily, sourcePrecision)
        val labelsFile = File(props.getProperty("labelsPath", File(dir, "labels_ru.txt").absolutePath))
        return PersonalModel(
            id = props.getProperty("id", dir.name),
            displayName = props.getProperty("displayName", "Личная модель"),
            sourceModelAsset = props.getProperty("sourceModelAsset", sourceSpec.assetName),
            sourceModel = sourceSpec,
            originalModelPath = props.getProperty("originalModelPath", File(dir, "original.tflite").absolutePath),
            trainingModelPath = props.getProperty("trainingModelPath", File(dir, "training.tflite").absolutePath),
            headPath = props.getProperty("headPath", File(dir, "head.bin").absolutePath),
            labelsPath = labelsFile.absolutePath,
            metadataPath = metadata.absolutePath,
            fineTuneMode = PersonalFineTuneMode.fromId(props.getProperty("fineTuneMode", PersonalFineTuneMode.FINE_TUNE_THIS_MODEL.id)),
            labelsRu = readLabels(labelsFile),
            trained = props.getProperty("trained", "false").toBoolean(),
            createdAtEpochMs = props.getProperty("createdAtEpochMs", "0").toLongOrNull() ?: 0L,
            updatedAtEpochMs = props.getProperty("updatedAtEpochMs", "0").toLongOrNull() ?: 0L,
        )
    }

    private fun write(model: PersonalModel) {
        val props = Properties().apply {
            setProperty("id", model.id)
            setProperty("displayName", model.displayName)
            setProperty("sourceModelAsset", model.sourceModelAsset)
            setProperty("sourceFamily", model.sourceModel.family.id)
            setProperty("sourcePrecision", model.sourceModel.precision.id)
            setProperty("originalModelPath", model.originalModelPath)
            setProperty("trainingModelPath", model.trainingModelPath)
            setProperty("headPath", model.headPath)
            setProperty("labelsPath", model.labelsPath)
            setProperty("fineTuneMode", model.fineTuneMode.id)
            setProperty("trained", model.trained.toString())
            setProperty("createdAtEpochMs", model.createdAtEpochMs.toString())
            setProperty("updatedAtEpochMs", model.updatedAtEpochMs.toString())
        }
        model.metadataFile.parentFile?.mkdirs()
        model.metadataFile.outputStream().use { props.store(it, "MobileAI personal model") }
    }

    private fun readLabels(file: File): List<String> =
        if (file.exists()) file.readText().lines().map { it.trim() }.filter { it.isNotEmpty() } else emptyList()

    private fun copy(source: File, target: File) {
        require(source.exists()) { "Не найден файл ${source.absolutePath}" }
        FileInputStream(source).use { input ->
            FileOutputStream(target).use { output -> input.copyTo(output) }
        }
    }
}
