package ru.yarsu.mobileai.ml

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import ru.yarsu.mobileai.util.ImageUtils
import java.io.File
import java.io.FileOutputStream
import java.util.Properties
import java.util.UUID

/** Именованные локальные датасеты: фото + русские классы. */
class DatasetRepository(context: Context) {
    private val root = File(context.applicationContext.filesDir, "datasets").apply { mkdirs() }

    fun list(): List<Dataset> =
        root.listFiles { file -> file.isDirectory }.orEmpty()
            .mapNotNull { read(it) }
            .sortedBy { it.name.lowercase() }

    fun find(id: String): Dataset? = read(File(root, id))

    fun create(name: String): Dataset {
        val id = UUID.randomUUID().toString()
        val dir = File(root, id).apply { mkdirs() }
        File(dir, "samples").mkdirs()
        File(dir, "labels_ru.txt").writeText("")
        val props = Properties().apply {
            setProperty("id", id)
            setProperty("name", name.trim().ifEmpty { "Датасет" })
        }
        File(dir, "dataset.properties").outputStream().use { props.store(it, "MobileAI dataset") }
        return read(dir) ?: error("Не удалось создать датасет")
    }

    fun rename(id: String, name: String): Dataset? {
        val dir = File(root, id)
        val metadata = File(dir, "dataset.properties")
        if (!metadata.exists()) return null
        val props = Properties().apply { metadata.inputStream().use { load(it) } }
        props.setProperty("name", name.trim().ifEmpty { props.getProperty("name", "Датасет") })
        metadata.outputStream().use { props.store(it, "MobileAI dataset") }
        return read(dir)
    }

    fun delete(id: String): Boolean = File(root, id).deleteRecursively()

    fun addExample(id: String, bitmap: Bitmap, labelRu: String): Dataset {
        val dir = File(root, id).apply { mkdirs() }
        val label = labelRu.trim()
        require(label.isNotEmpty()) { "Введите класс на русском" }
        val labelsFile = File(dir, "labels_ru.txt")
        val labels = readLabels(labelsFile).toMutableList()
        if (label !in labels) labels += label
        require(labels.size <= OnDeviceTrainer.MAX_ON_DEVICE_CLASSES) { "Максимум ${OnDeviceTrainer.MAX_ON_DEVICE_CLASSES} классов" }
        labelsFile.writeText(labels.joinToString("\n") + "\n")

        val classDir = File(File(dir, "samples"), classKey(label)).apply { mkdirs() }
        val file = File(classDir, "photo_${UUID.randomUUID()}.jpg")
        // Сразу уменьшаем изображение до нужной 224×224 максимальной стороны и сохраняем JPEG.
        val prepared = ImageUtils.downscale(bitmap, 224)
        FileOutputStream(file).use { out -> prepared.compress(Bitmap.CompressFormat.JPEG, 88, out) }
        if (prepared !== bitmap) prepared.recycle()
        return read(dir) ?: error("Не удалось обновить датасет")
    }

    fun removeExample(id: String, samplePath: String): Dataset? {
        val file = File(samplePath)
        val samplesRoot = File(File(root, id), "samples").canonicalFile
        if (file.canonicalFile.startsWith(samplesRoot)) file.delete()
        return read(File(root, id))
    }

    fun removeClass(id: String, labelRu: String): Dataset? {
        val dir = File(root, id)
        val key = classKey(labelRu)
        File(File(dir, "samples"), key).deleteRecursively()
        val labelsFile = File(dir, "labels_ru.txt")
        val labels = readLabels(labelsFile).filterNot { it == labelRu.trim() }
        labelsFile.writeText(if (labels.isEmpty()) "" else labels.joinToString("\n") + "\n")
        return read(dir)
    }

    fun examples(id: String): List<DatasetExample> {
        val dir = File(root, id)
        val labels = readLabels(File(dir, "labels_ru.txt"))
        val samples = File(dir, "samples")
        return samples.listFiles { file -> file.isDirectory }.orEmpty()
            .flatMap { classDir ->
                classDir.listFiles { file -> file.isFile && file.extension.equals("jpg", ignoreCase = true) }.orEmpty().toList()
            }
            .mapNotNull { file ->
                val classKey = file.parentFile?.name.orEmpty()
                val labelIndex = labels.indexOfFirst { classKey(it) == classKey }
                if (labelIndex < 0) null else DatasetExample(file = file, labelRu = labels[labelIndex], labelIndex = labelIndex)
            }
    }

    fun loadTrainingExamples(id: String): List<OnDeviceTrainer.TrainingExample> =
        examples(id).mapNotNull { example ->
            val bitmap = BitmapFactory.decodeFile(example.file.absolutePath) ?: return@mapNotNull null
            OnDeviceTrainer.TrainingExample(bitmap, example.labelIndex)
        }

    fun labelsRu(id: String): List<String> = readLabels(File(File(root, id), "labels_ru.txt"))

    fun classKey(label: String): String =
        label.trim().lowercase()
            .replace(Regex("[^\\p{L}\\p{Nd}_-]+"), "_")
            .trim('_')
            .ifEmpty { "class" }

    private fun read(dir: File): Dataset? {
        val metadata = File(dir, "dataset.properties")
        if (!metadata.exists()) return null
        val props = Properties().apply { metadata.inputStream().use { load(it) } }
        val labels = readLabels(File(dir, "labels_ru.txt"))
        val sampleCount = File(dir, "samples").listFiles { file -> file.isDirectory }.orEmpty()
            .sumOf { classDir -> classDir.listFiles { file -> file.isFile && file.extension.equals("jpg", ignoreCase = true) }.orEmpty().size }
        return Dataset(
            id = props.getProperty("id", dir.name),
            name = props.getProperty("name", "Датасет"),
            labelsRu = labels,
            exampleCount = sampleCount,
        )
    }

    private fun readLabels(file: File): List<String> =
        if (file.exists()) file.readText().lines().map { it.trim() }.filter { it.isNotEmpty() } else emptyList()
}

data class Dataset(
    val id: String,
    val name: String,
    val labelsRu: List<String>,
    val exampleCount: Int,
)

data class DatasetExample(
    val file: File,
    val labelRu: String,
    val labelIndex: Int,
)
