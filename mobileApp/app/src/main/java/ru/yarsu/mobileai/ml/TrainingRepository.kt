package ru.yarsu.mobileai.ml

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/** Локальный датасет: фото + русские классы. Ничего не отправляется в сеть. */
class TrainingRepository(context: Context) {
    private val root = File(context.filesDir, "training_dataset").apply { mkdirs() }
    private val labelsFile = File(root, "labels_ru.txt")
    private val samplesDir = File(root, "samples").apply { mkdirs() }

    fun labelsRu(): List<String> =
        if (labelsFile.exists()) {
            labelsFile.readLines().map { it.trim() }.filter { it.isNotEmpty() }
        } else {
            emptyList()
        }

    fun saveExample(bitmap: Bitmap, labelRu: String): SavedExample {
        val label = labelRu.trim()
        require(label.isNotEmpty()) { "Введите класс на русском" }
        val labels = labelsRu().toMutableList()
        if (label !in labels) labels += label
        require(labels.size <= OnDeviceTrainer.MAX_ON_DEVICE_CLASSES) {
            "Максимум ${OnDeviceTrainer.MAX_ON_DEVICE_CLASSES} классов"
        }
        labelsFile.writeText(labels.joinToString("\n") + "\n")

        val classDir = File(samplesDir, classKey(label)).apply { mkdirs() }
        val imageFile = File(classDir, "photo_${UUID.randomUUID()}.jpg")
        FileOutputStream(imageFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }
        return SavedExample(imageFile, label, labels.indexOf(label))
    }

    fun loadTrainingExamples(): List<OnDeviceTrainer.TrainingExample> {
        val labels = labelsRu()
        return samplesDir.walkTopDown()
            .filter { it.isFile && it.extension.equals("jpg", ignoreCase = true) }
            .mapNotNull { file ->
                val bitmap = BitmapFactory.decodeFile(file.absolutePath) ?: return@mapNotNull null
                val classKey = file.parentFile?.name.orEmpty()
                val labelIndex = labels.indexOfFirst { classKey(it) == classKey }
                if (labelIndex < 0) null else OnDeviceTrainer.TrainingExample(bitmap, labelIndex)
            }
            .toList()
    }

    fun clear() {
        root.deleteRecursively()
        root.mkdirs()
        samplesDir.mkdirs()
    }

    fun stats(): Stats {
        val labels = labelsRu()
        val count = samplesDir.walkTopDown().count { it.isFile && it.extension.equals("jpg", ignoreCase = true) }
        return Stats(labels = labels, exampleCount = count)
    }

    data class SavedExample(val file: File, val labelRu: String, val labelIndex: Int)
    data class Stats(val labels: List<String>, val exampleCount: Int)

    companion object {
        fun classKey(label: String): String =
            label.trim().lowercase()
                .replace(Regex("[^\\p{L}\\p{Nd}_-]+"), "_")
                .trim('_')
                .ifEmpty { "class" }
    }
}
