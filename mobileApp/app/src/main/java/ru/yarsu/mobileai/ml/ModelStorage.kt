package ru.yarsu.mobileai.ml

import android.content.Context
import java.io.File

/**
 * Управляет локальным хранением скачанных TFLite-моделей вне APK.
 * Все файлы хранятся во внутренней директории приложения (`filesDir/models`).
 */
object ModelStorage {
    private const val PREFS_NAME = "test_cnn_model_storage"
    private const val KEY_BASE_URL = "models_base_url"

    /**
     * Базовый URL для скачивания моделей (Hugging Face Hub).
     */
    const val DEFAULT_BASE_URL = "https://huggingface.co/viuuga/cnn-test/resolve/main/"

    fun modelsDir(context: Context): File =
        File(context.filesDir, "models").apply { mkdirs() }

    fun fileName(spec: ModelSpec): String =
        "${spec.family.assetPrefix}_${spec.precision.id}.tflite"

    fun trainingFileName(family: ModelFamily): String =
        "${family.assetPrefix}_on_device.tflite"

    fun modelFile(context: Context, spec: ModelSpec): File =
        File(modelsDir(context), fileName(spec))

    fun trainingModelFile(context: Context, family: ModelFamily): File =
        File(modelsDir(context), trainingFileName(family))

    fun isDownloaded(context: Context, spec: ModelSpec): Boolean {
        val file = modelFile(context, spec)
        return file.exists() && file.length() > 0L
    }

    fun isFamilyAnyDownloaded(context: Context, family: ModelFamily): Boolean =
        ModelCatalog.precisionsFor(family).any { precision -> isDownloaded(context, ModelCatalog.spec(family, precision)) }

    fun isTrainingModelDownloaded(context: Context, family: ModelFamily): Boolean {
        val file = trainingModelFile(context, family)
        return file.exists() && file.length() > 0L
    }

    fun downloadedSizeBytes(context: Context, spec: ModelSpec): Long {
        val file = modelFile(context, spec)
        return if (file.exists()) file.length() else 0L
    }

    fun delete(context: Context, spec: ModelSpec): Boolean {
        val file = modelFile(context, spec)
        val part = File(file.parentFile, "${file.name}.part")
        if (part.exists()) part.delete()
        return if (file.exists()) file.delete() else false
    }

    fun deleteTrainingModel(context: Context, family: ModelFamily): Boolean {
        val file = trainingModelFile(context, family)
        val part = File(file.parentFile, "${file.name}.part")
        if (part.exists()) part.delete()
        return if (file.exists()) file.delete() else false
    }

    fun getBaseUrl(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_BASE_URL, DEFAULT_BASE_URL) ?: DEFAULT_BASE_URL
        return if (raw.endsWith("/")) raw else "$raw/"
    }

    fun setBaseUrl(context: Context, url: String) {
        val normalized = url.trim().let { if (it.isEmpty()) DEFAULT_BASE_URL else if (it.endsWith("/")) it else "$it/" }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_BASE_URL, normalized)
            .apply()
    }

    fun downloadUrl(context: Context, spec: ModelSpec): String =
        getBaseUrl(context) + fileName(spec)

    fun trainingDownloadUrl(context: Context, family: ModelFamily): String =
        getBaseUrl(context) + trainingFileName(family)

    /** Точные размеры файлов из cnnModels/models/ (в байтах) для отображения до скачивания. */
    fun expectedSizeBytes(spec: ModelSpec): Long = KNOWN_MODEL_SIZES[fileName(spec)] ?: 0L

    fun expectedTrainingSizeBytes(family: ModelFamily): Long = KNOWN_MODEL_SIZES[trainingFileName(family)] ?: 0L

    private val KNOWN_MODEL_SIZES: Map<String, Long> = mapOf(
        "convnext_v2_large_fp32.tflite" to 792_102_460L,
        "convnext_v2_large_fp16.tflite" to 396_233_836L,
        "convnext_v2_large_int8.tflite" to 202_776_896L,
        "convnext_v2_large_drq.tflite" to 201_549_288L,
        "convnext_v2_large_int4_kl.tflite" to 197_709_552L,
        "resnet50_v2_int4_kl.tflite" to 13_388_960L,
        "mobilenet_v2_fp32.tflite" to 14_013_408L,
        "mobilenet_v2_fp16.tflite" to 7_074_392L,
        "mobilenet_v2_int8.tflite" to 4_033_280L,
        "mobilenet_v2_drq.tflite" to 3_827_520L,
        "mobilenet_v2_on_device.tflite" to 9_700_448L,
        "mobilenet_v3_large_fp32.tflite" to 21_964_948L,
        "mobilenet_v3_large_fp16.tflite" to 11_064_800L,
        "mobilenet_v3_large_int8.tflite" to 6_079_496L,
        "mobilenet_v3_large_drq.tflite" to 5_851_184L,
        "mobilenet_v3_large_on_device.tflite" to 12_672_332L,
        "mobilenet_v3_small_fp32.tflite" to 10_215_948L,
        "mobilenet_v3_small_fp16.tflite" to 5_176_288L,
        "mobilenet_v3_small_int8.tflite" to 2_901_976L,
        "mobilenet_v3_small_drq.tflite" to 2_775_960L,
        "mobilenet_v3_small_on_device.tflite" to 4_278_884L,
        "resnet50_v2_fp32.tflite" to 102_306_976L,
        "resnet50_v2_fp16.tflite" to 51_218_904L,
        "resnet50_v2_int8.tflite" to 26_316_576L,
        "resnet50_v2_drq.tflite" to 26_130_096L,
        "resnet50_v2_on_device.tflite" to 95_090_904L,
        "mobilenet_v4_small_fp32.tflite" to 15_074_060L,
        "mobilenet_v4_small_fp16.tflite" to 7_567_128L,
        "mobilenet_v4_small_int8.tflite" to 4_160_128L,
        "mobilenet_v4_small_drq.tflite" to 3_998_968L,
        "mobilenet_v4_medium_fp32.tflite" to 38_771_040L,
        "mobilenet_v4_medium_fp16.tflite" to 19_434_224L,
        "mobilenet_v4_medium_int8.tflite" to 10_677_592L,
        "mobilenet_v4_medium_drq.tflite" to 10_257_728L,
        "starnet_s1_fp32.tflite" to 11_496_732L,
        "starnet_s1_fp16.tflite" to 5_798_784L,
        "starnet_s1_int8.tflite" to 3_397_336L,
        "starnet_s1_drq.tflite" to 3_181_176L,
        "starnet_s2_fp32.tflite" to 14_736_920L,
        "starnet_s2_fp16.tflite" to 7_406_780L,
        "starnet_s2_int8.tflite" to 4_186_224L,
        "starnet_s2_drq.tflite" to 3_976_728L,
        "starnet_s3_fp32.tflite" to 23_012_988L,
        "starnet_s3_fp16.tflite" to 11_559_928L,
        "starnet_s3_int8.tflite" to 6_505_512L,
        "starnet_s3_drq.tflite" to 6_188_696L,
        "starnet_s4_fp32.tflite" to 29_946_276L,
        "starnet_s4_fp16.tflite" to 15_047_836L,
        "starnet_s4_int8.tflite" to 8_513_320L,
        "starnet_s4_drq.tflite" to 8_079_928L,
        "unireplknet_a_fp32.tflite" to 17_840_792L,
        "unireplknet_a_fp16.tflite" to 8_990_872L,
        "unireplknet_a_int8.tflite" to 4_952_696L,
        "unireplknet_a_drq.tflite" to 4_788_648L,
        "unireplknet_f_fp32.tflite" to 25_032_456L,
        "unireplknet_f_fp16.tflite" to 12_586_704L,
        "unireplknet_f_int8.tflite" to 6_826_000L,
        "unireplknet_f_drq.tflite" to 6_636_376L,
        "unireplknet_p_fp32.tflite" to 43_058_408L,
        "unireplknet_p_fp16.tflite" to 21_599_680L,
        "unireplknet_p_int8.tflite" to 11_483_256L,
        "unireplknet_p_drq.tflite" to 11_233_368L,
        "unireplknet_n_fp32.tflite" to 73_378_068L,
        "unireplknet_n_fp16.tflite" to 36_768_980L,
        "unireplknet_n_int8.tflite" to 19_351_040L,
        "unireplknet_n_drq.tflite" to 18_993_112L,
        "unireplknet_t_fp32.tflite" to 124_336_360L,
        "unireplknet_t_fp16.tflite" to 62_310_716L,
        "unireplknet_t_int8.tflite" to 32_966_816L,
        "unireplknet_t_drq.tflite" to 32_288_304L,
        "unireplknet_s_fp32.tflite" to 222_823_808L,
        "unireplknet_s_fp16.tflite" to 111_597_492L,
        "unireplknet_s_int8.tflite" to 58_654_232L,
        "unireplknet_s_drq.tflite" to 57_579_576L,
    )
}
