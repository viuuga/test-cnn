package ru.yarsu.mobileai.ui.camera

import android.graphics.Bitmap
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.UseCase
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import ru.yarsu.mobileai.util.ImageUtils
import ru.yarsu.mobileai.vm.ClassifierViewModel
import java.util.concurrent.atomic.AtomicBoolean

@Composable
internal fun CameraPreview(
    viewModel: ClassifierViewModel,
    videoMode: Boolean,
    onImageCaptureChanged: (ImageCapture?) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val previewView = remember(context) {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    var cameraError by remember { mutableStateOf<String?>(null) }

    DisposableEffect(lifecycleOwner, videoMode) {
        val future = ProcessCameraProvider.getInstance(context)
        val disposed = AtomicBoolean(false)
        val listener = Runnable {
            if (disposed.get()) return@Runnable
            try {
                val provider = future.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val capture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()
                onImageCaptureChanged(capture)

                val useCases = mutableListOf<UseCase>(preview, capture)
                if (videoMode) {
                    val analysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                        .build()
                    analysis.setAnalyzer(viewModel.inferenceExecutor, viewModel::processFrame)
                    useCases += analysis
                }

                provider.unbindAll()
                provider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    *useCases.toTypedArray(),
                )
                cameraError = null
            } catch (error: Exception) {
                val message = error.message ?: error.javaClass.simpleName
                cameraError = message
                viewModel.reportCameraError("Камера: $message")
            }
        }
        future.addListener(listener, ContextCompat.getMainExecutor(context))

        onDispose {
            disposed.set(true)
            onImageCaptureChanged(null)
            if (future.isDone) {
                runCatching { future.get().unbindAll() }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
        cameraError?.let { text ->
            Text(
                text = text,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
            )
        }
    }
}

internal fun capturePhotoWithCamera(
    imageCapture: ImageCapture?,
    viewModel: ClassifierViewModel,
) {
    if (imageCapture == null) {
        viewModel.reportCameraError("Камера ещё не готова")
        return
    }
    imageCapture.takePicture(
        viewModel.inferenceExecutor,
        object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                image.use { proxy ->
                    runCatching { proxy.toNormalizedBitmap(maxSide = 1280) }
                        .onSuccess(viewModel::classifyBitmap)
                        .onFailure { error ->
                            viewModel.reportCameraError(
                                "Снимок: ${error.message ?: error.javaClass.simpleName}",
                            )
                        }
                }
            }

            override fun onError(exception: ImageCaptureException) {
                viewModel.reportCameraError(
                    "Снимок: ${exception.message ?: exception.javaClass.simpleName}",
                )
            }
        },
    )
}

private fun ImageProxy.toNormalizedBitmap(maxSide: Int): Bitmap {
    var bitmap: Bitmap = toBitmap()
    val rotation = imageInfo.rotationDegrees
    if (rotation != 0) {
        val rotated = ImageUtils.rotate(bitmap, rotation)
        if (rotated !== bitmap) {
            bitmap.recycle()
            bitmap = rotated
        }
    }
    val scaled = ImageUtils.downscale(bitmap, maxSide)
    if (scaled !== bitmap) bitmap.recycle()
    return scaled
}
