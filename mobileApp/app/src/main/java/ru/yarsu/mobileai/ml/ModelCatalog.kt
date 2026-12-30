package ru.yarsu.mobileai.ml

/** Семейство моделей, доступных в приложении. */
enum class ModelFamily(
    val id: String,
    val displayName: String,
    val assetPrefix: String,
    val description: String,
    val supportsOnDeviceTraining: Boolean = true,
) {
    MOBILENET_V3_SMALL(
        id = "v3_small",
        displayName = "MobileNetV3-Small",
        assetPrefix = "mobilenet_v3_small",
        description = "Лёгкая модель, ImageNet-1k, 224×224",
    ),
    MOBILENET_V3_LARGE(
        id = "v3_large",
        displayName = "MobileNetV3-Large",
        assetPrefix = "mobilenet_v3_large",
        description = "Более точный мобильный вариант MobileNetV3, ImageNet-1k, 224×224",
    ),
    MOBILENET_V2(
        id = "v2",
        displayName = "MobileNetV2",
        assetPrefix = "mobilenet_v2",
        description = "Классический бейзлайн, ImageNet-1k, 224×224",
    ),
    RESNET50_V2(
        id = "resnet50_v2",
        displayName = "ResNet50V2",
        assetPrefix = "resnet50_v2",
        description = "Более тяжёлая и обычно точная ResNet-50 V2, ImageNet-1k, 224×224",
    ),
    CONVNEXT_V2_LARGE(
        id = "convnext_v2_large",
        displayName = "ConvNeXt V2-Large",
        assetPrefix = "convnext_v2_large",
        description = "Сверхтяжёлая ConvNeXt V2-Large (~198M), ImageNet-1k, 224×224",
        supportsOnDeviceTraining = false,
    ),
    MOBILENET_V4_SMALL(
        id = "v4_small",
        displayName = "MobileNetV4-Small",
        assetPrefix = "mobilenet_v4_small",
        description = "Google (2024), Universal Inverted Bottleneck, ImageNet-1k, 224×224",
        supportsOnDeviceTraining = false,
    ),
    MOBILENET_V4_MEDIUM(
        id = "v4_medium",
        displayName = "MobileNetV4-Medium",
        assetPrefix = "mobilenet_v4_medium",
        description = "Google (2024), UIB (conv_medium), ImageNet-1k, 224×224",
        supportsOnDeviceTraining = false,
    ),
    STARNET_S1(
        id = "starnet_s1",
        displayName = "StarNet-S1",
        assetPrefix = "starnet_s1",
        description = "Microsoft (CVPR 2024), Star Operation, ImageNet-1k, 224×224",
        supportsOnDeviceTraining = false,
    ),
    STARNET_S2(
        id = "starnet_s2",
        displayName = "StarNet-S2",
        assetPrefix = "starnet_s2",
        description = "Microsoft (CVPR 2024), Star Operation, ImageNet-1k, 224×224",
        supportsOnDeviceTraining = false,
    ),
    STARNET_S3(
        id = "starnet_s3",
        displayName = "StarNet-S3",
        assetPrefix = "starnet_s3",
        description = "Microsoft (CVPR 2024), Star Operation, ImageNet-1k, 224×224",
        supportsOnDeviceTraining = false,
    ),
    STARNET_S4(
        id = "starnet_s4",
        displayName = "StarNet-S4",
        assetPrefix = "starnet_s4",
        description = "Microsoft (CVPR 2024), Star Operation, ImageNet-1k, 224×224",
        supportsOnDeviceTraining = false,
    ),
    ;

    companion object {
        fun fromId(id: String): ModelFamily = entries.firstOrNull { it.id == id } ?: MOBILENET_V3_SMALL
    }
}

/** Вариант точности/квантизации модели. */
enum class Precision(val id: String, val displayName: String, val note: String) {
    FP32("fp32", "FP32", "Без квантизации"),
    FP16("fp16", "FP16", "Веса в float16"),
    INT8("int8", "INT8", "Full integer, калибровка"),
    DRQ("drq", "INT8-DRQ", "Dynamic range quant"),
}

/** Аппаратный ускоритель LiteRT. */
enum class AcceleratorKind(val displayName: String) {
    CPU("CPU"),
    GPU("GPU"),
    NPU("NPU"),
}

/** Конкретная модель = семейство + вариант квантизации. */
data class ModelSpec(
    val family: ModelFamily,
    val precision: Precision,
    val inputSize: Int = 224,
    val labelsAsset: String = "labels/imagenet_labels.txt",
    val labelsRuAsset: String = "labels/imagenet_labels_ru.txt",
) {
    val assetName: String
        get() = "models/${family.assetPrefix}_${precision.id}.tflite"

    val displayName: String
        get() = "${family.displayName} ${precision.displayName}"
}

object ModelCatalog {
    val families: List<ModelFamily> = ModelFamily.entries
    val precisions: List<Precision> = Precision.entries

    fun spec(family: ModelFamily, precision: Precision): ModelSpec = ModelSpec(family, precision)

    fun allSpecs(): List<ModelSpec> = families.flatMap { family ->
        precisions.map { precision -> spec(family, precision) }
    }
}
