package ru.yarsu.mobileai.vm

import android.graphics.Bitmap
import ru.yarsu.mobileai.ml.AcceleratorKind
import ru.yarsu.mobileai.ml.ModelCatalog
import ru.yarsu.mobileai.ml.ModelFamily
import ru.yarsu.mobileai.ml.ModelSpec
import ru.yarsu.mobileai.ml.PersonalModel
import ru.yarsu.mobileai.ml.Precision
import ru.yarsu.mobileai.ml.Prediction

data class ClassifiedImage(
    val bitmap: Bitmap,
    val predictions: List<Prediction>,
    val latencyMs: Double,
    val modelLabel: String,
    val acceleratorLabel: String,
)

data class LiveState(
    val fps: Double,
    val latencyMs: Double,
    val prediction: Prediction?,
    val predictions: List<Prediction> = emptyList(),
)

data class ClassifierUiState(
    val family: ModelFamily = ModelFamily.MOBILENET_V3_SMALL,
    val precision: Precision = Precision.FP32,
    val accelerator: AcceleratorKind = AcceleratorKind.CPU,
    val threads: Int = 4,
    val actualAccelerator: AcceleratorKind = AcceleratorKind.CPU,
    val loading: Boolean = true,
    val ready: Boolean = false,
    val analyzing: Boolean = false,
    val error: String? = null,
    val notice: String? = null,
    val capturedBitmap: Bitmap? = null,
    val photoResult: ClassifiedImage? = null,
    val videoMode: Boolean = false,
    val personalModel: PersonalModel? = null,
) {
    val spec: ModelSpec get() = personalModel?.sourceModel ?: ModelCatalog.spec(family, precision)
    val modelLabel: String get() = personalModel?.displayName ?: spec.displayName
}
