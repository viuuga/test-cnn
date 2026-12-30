package ru.yarsu.mobileai.ml

/** Семейство моделей, доступных в приложении. */
enum class ModelFamily(
    val id: String,
    val displayName: String,
    val assetPrefix: String,
    val description: String,
    val descriptionEn: String,
    val supportsOnDeviceTraining: Boolean = true,
) {
    MOBILENET_V3_SMALL(
        id = "v3_small",
        displayName = "MobileNetV3-Small",
        assetPrefix = "mobilenet_v3_small",
        description = "Лёгкая модель, ImageNet-1k, 224×224",
        descriptionEn = "Lightweight model, ImageNet-1k, 224×224",
    ),
    MOBILENET_V3_LARGE(
        id = "v3_large",
        displayName = "MobileNetV3-Large",
        assetPrefix = "mobilenet_v3_large",
        description = "Более точный мобильный вариант MobileNetV3, ImageNet-1k, 224×224",
        descriptionEn = "Higher-accuracy MobileNetV3 variant, ImageNet-1k, 224×224",
    ),
    MOBILENET_V2(
        id = "v2",
        displayName = "MobileNetV2",
        assetPrefix = "mobilenet_v2",
        description = "Классический бейзлайн, ImageNet-1k, 224×224",
        descriptionEn = "Classic baseline, ImageNet-1k, 224×224",
    ),
    RESNET50_V2(
        id = "resnet50_v2",
        displayName = "ResNet50V2",
        assetPrefix = "resnet50_v2",
        description = "Более тяжёлая и обычно точная ResNet-50 V2, ImageNet-1k, 224×224",
        descriptionEn = "Heavier and more accurate ResNet-50 V2, ImageNet-1k, 224×224",
    ),
    CONVNEXT_V2_LARGE(
        id = "convnext_v2_large",
        displayName = "ConvNeXt V2-Large",
        assetPrefix = "convnext_v2_large",
        description = "Сверхтяжёлая ConvNeXt V2-Large (~198M), ImageNet-1k, 224×224",
        descriptionEn = "Heavyweight ConvNeXt V2-Large (~198M), ImageNet-1k, 224×224",
        supportsOnDeviceTraining = false,
    ),
    MOBILENET_V4_SMALL(
        id = "v4_small",
        displayName = "MobileNetV4-Small",
        assetPrefix = "mobilenet_v4_small",
        description = "Google (2024), Universal Inverted Bottleneck, ImageNet-1k, 224×224",
        descriptionEn = "Google (2024), Universal Inverted Bottleneck, ImageNet-1k, 224×224",
        supportsOnDeviceTraining = false,
    ),
    MOBILENET_V4_MEDIUM(
        id = "v4_medium",
        displayName = "MobileNetV4-Medium",
        assetPrefix = "mobilenet_v4_medium",
        description = "Google (2024), UIB (conv_medium), ImageNet-1k, 224×224",
        descriptionEn = "Google (2024), UIB (conv_medium), ImageNet-1k, 224×224",
        supportsOnDeviceTraining = false,
    ),
    STARNET_S1(
        id = "starnet_s1",
        displayName = "StarNet-S1",
        assetPrefix = "starnet_s1",
        description = "Microsoft (CVPR 2024), Star Operation, ImageNet-1k, 224×224",
        descriptionEn = "Microsoft (CVPR 2024), Star Operation, ImageNet-1k, 224×224",
        supportsOnDeviceTraining = false,
    ),
    STARNET_S2(
        id = "starnet_s2",
        displayName = "StarNet-S2",
        assetPrefix = "starnet_s2",
        description = "Microsoft (CVPR 2024), Star Operation, ImageNet-1k, 224×224",
        descriptionEn = "Microsoft (CVPR 2024), Star Operation, ImageNet-1k, 224×224",
        supportsOnDeviceTraining = false,
    ),
    STARNET_S3(
        id = "starnet_s3",
        displayName = "StarNet-S3",
        assetPrefix = "starnet_s3",
        description = "Microsoft (CVPR 2024), Star Operation, ImageNet-1k, 224×224",
        descriptionEn = "Microsoft (CVPR 2024), Star Operation, ImageNet-1k, 224×224",
        supportsOnDeviceTraining = false,
    ),
    STARNET_S4(
        id = "starnet_s4",
        displayName = "StarNet-S4",
        assetPrefix = "starnet_s4",
        description = "Microsoft (CVPR 2024), Star Operation, ImageNet-1k, 224×224",
        descriptionEn = "Microsoft (CVPR 2024), Star Operation, ImageNet-1k, 224×224",
        supportsOnDeviceTraining = false,
    ),
    UNIREPLKNET_A(
        id = "unireplknet_a",
        displayName = "UniRepLKNet-A",
        assetPrefix = "unireplknet_a",
        description = "Large-Kernel CNN (13×13), ImageNet-1k, 224×224",
        descriptionEn = "Large-Kernel CNN (13×13), ImageNet-1k, 224×224",
        supportsOnDeviceTraining = false,
    ),
    UNIREPLKNET_F(
        id = "unireplknet_f",
        displayName = "UniRepLKNet-F",
        assetPrefix = "unireplknet_f",
        description = "Large-Kernel CNN (13×13), ImageNet-1k, 224×224",
        descriptionEn = "Large-Kernel CNN (13×13), ImageNet-1k, 224×224",
        supportsOnDeviceTraining = false,
    ),
    UNIREPLKNET_P(
        id = "unireplknet_p",
        displayName = "UniRepLKNet-P",
        assetPrefix = "unireplknet_p",
        description = "Large-Kernel CNN (13×13), ImageNet-1k, 224×224",
        descriptionEn = "Large-Kernel CNN (13×13), ImageNet-1k, 224×224",
        supportsOnDeviceTraining = false,
    ),
    UNIREPLKNET_N(
        id = "unireplknet_n",
        displayName = "UniRepLKNet-N",
        assetPrefix = "unireplknet_n",
        description = "Large-Kernel CNN (13×13), ImageNet-1k, 224×224",
        descriptionEn = "Large-Kernel CNN (13×13), ImageNet-1k, 224×224",
        supportsOnDeviceTraining = false,
    ),
    UNIREPLKNET_T(
        id = "unireplknet_t",
        displayName = "UniRepLKNet-T",
        assetPrefix = "unireplknet_t",
        description = "Large-Kernel CNN (13×13), ImageNet-1k, 224×224",
        descriptionEn = "Large-Kernel CNN (13×13), ImageNet-1k, 224×224",
        supportsOnDeviceTraining = false,
    ),
    UNIREPLKNET_S(
        id = "unireplknet_s",
        displayName = "UniRepLKNet-S",
        assetPrefix = "unireplknet_s",
        description = "Large-Kernel CNN (13×13), ImageNet-1k, 224×224",
        descriptionEn = "Large-Kernel CNN (13×13), ImageNet-1k, 224×224",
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
    INT4_KL("int4_kl", "INT4-KL", "Mixed 4-bit + 8-bit"),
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

/** Версия внутри семейства моделей (например, MobileNetV2, V3, V4). */
data class ModelVersionGroup(
    val id: String,
    val displayName: String,
    val description: String,
    val descriptionEn: String,
    val models: List<ModelFamily>,
)

/** Семейство моделей верхнего уровня для навигации в каталоге. */
data class ModelArchitectureGroup(
    val id: String,
    val displayName: String,
    val description: String,
    val descriptionEn: String,
    val versions: List<ModelVersionGroup>,
) {
    val allModels: List<ModelFamily>
        get() = versions.flatMap { it.models }
}

object ModelCatalog {
    val families: List<ModelFamily> = ModelFamily.entries
    val precisions: List<Precision> = Precision.entries

    val architectureGroups: List<ModelArchitectureGroup> = listOf(
        ModelArchitectureGroup(
            id = "mobilenet",
            displayName = "MobileNet",
            description = "Лёгкие мобильные CNN от Google: V2, V3 и V4",
            descriptionEn = "Lightweight mobile CNNs by Google: V2, V3, and V4",
            versions = listOf(
                ModelVersionGroup(
                    id = "mobilenet_v2",
                    displayName = "MobileNetV2",
                    description = "Классический бейзлайн, ImageNet-1k, 224×224",
                    descriptionEn = "Classic baseline, ImageNet-1k, 224×224",
                    models = listOf(ModelFamily.MOBILENET_V2),
                ),
                ModelVersionGroup(
                    id = "mobilenet_v3",
                    displayName = "MobileNetV3",
                    description = "Small (2.5M) и Large (5.4M), ImageNet-1k, 224×224",
                    descriptionEn = "Small (2.5M) and Large (5.4M), ImageNet-1k, 224×224",
                    models = listOf(
                        ModelFamily.MOBILENET_V3_SMALL,
                        ModelFamily.MOBILENET_V3_LARGE,
                    ),
                ),
                ModelVersionGroup(
                    id = "mobilenet_v4",
                    displayName = "MobileNetV4",
                    description = "Google (2024), UIB: Small (3.8M) и Medium (9.7M)",
                    descriptionEn = "Google (2024), UIB: Small (3.8M) and Medium (9.7M)",
                    models = listOf(
                        ModelFamily.MOBILENET_V4_SMALL,
                        ModelFamily.MOBILENET_V4_MEDIUM,
                    ),
                ),
            ),
        ),
        ModelArchitectureGroup(
            id = "starnet",
            displayName = "StarNet",
            description = "Microsoft (CVPR 2024), Star Operation: S1–S4",
            descriptionEn = "Microsoft (CVPR 2024), Star Operation: S1–S4",
            versions = listOf(
                ModelVersionGroup(
                    id = "starnet_s",
                    displayName = "StarNet",
                    description = "Варианты S1, S2, S3 и S4, ImageNet-1k, 224×224",
                    descriptionEn = "S1, S2, S3, and S4 variants, ImageNet-1k, 224×224",
                    models = listOf(
                        ModelFamily.STARNET_S1,
                        ModelFamily.STARNET_S2,
                        ModelFamily.STARNET_S3,
                        ModelFamily.STARNET_S4,
                    ),
                ),
            ),
        ),
        ModelArchitectureGroup(
            id = "resnet",
            displayName = "ResNet",
            description = "Глубокая остаточная сеть ResNet50V2 (25.6M)",
            descriptionEn = "Deep residual network ResNet50V2 (25.6M)",
            versions = listOf(
                ModelVersionGroup(
                    id = "resnet_v2",
                    displayName = "ResNet50V2",
                    description = "ResNet-50 V2, ImageNet-1k, 224×224",
                    descriptionEn = "ResNet-50 V2, ImageNet-1k, 224×224",
                    models = listOf(ModelFamily.RESNET50_V2),
                ),
            ),
        ),
        ModelArchitectureGroup(
            id = "convnext",
            displayName = "ConvNeXt",
            description = "Сверхтяжёлая современная CNN ConvNeXt V2-Large (198M)",
            descriptionEn = "Heavyweight modern CNN ConvNeXt V2-Large (198M)",
            versions = listOf(
                ModelVersionGroup(
                    id = "convnext_v2",
                    displayName = "ConvNeXt V2",
                    description = "ConvNeXt V2-Large, ImageNet-1k, 224×224",
                    descriptionEn = "ConvNeXt V2-Large, ImageNet-1k, 224×224",
                    models = listOf(ModelFamily.CONVNEXT_V2_LARGE),
                ),
            ),
        ),
        ModelArchitectureGroup(
            id = "unireplknet",
            displayName = "UniRepLKNet",
            description = "Крупноядерная CNN (13×13, TPAMI/CVPR 2024): A, F, P, N, T, S",
            descriptionEn = "Large-Kernel CNN (13×13, TPAMI/CVPR 2024): A, F, P, N, T, S",
            versions = listOf(
                ModelVersionGroup(
                    id = "unireplknet_1k",
                    displayName = "UniRepLKNet",
                    description = "Варианты A, F, P, N, T и S, ImageNet-1k, 224×224",
                    descriptionEn = "A, F, P, N, T, and S variants, ImageNet-1k, 224×224",
                    models = listOf(
                        ModelFamily.UNIREPLKNET_A,
                        ModelFamily.UNIREPLKNET_F,
                        ModelFamily.UNIREPLKNET_P,
                        ModelFamily.UNIREPLKNET_N,
                        ModelFamily.UNIREPLKNET_T,
                        ModelFamily.UNIREPLKNET_S,
                    ),
                ),
            ),
        ),
    )

    fun precisionsFor(family: ModelFamily): List<Precision> = when (family) {
        ModelFamily.RESNET50_V2, ModelFamily.CONVNEXT_V2_LARGE -> Precision.entries
        else -> listOf(Precision.FP32, Precision.FP16, Precision.INT8, Precision.DRQ)
    }

    fun spec(family: ModelFamily, precision: Precision): ModelSpec = ModelSpec(family, precision)

    fun allSpecs(): List<ModelSpec> = families.flatMap { family ->
        precisionsFor(family).map { precision -> spec(family, precision) }
    }
}
