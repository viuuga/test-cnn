package ru.yarsu.mobileai.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.UseCase
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ru.yarsu.mobileai.util.ImageUtils
import ru.yarsu.mobileai.vm.DatasetViewModel
import java.util.concurrent.atomic.AtomicBoolean

/** Отдельная вкладка редактирования выбранного датасета. */
@Composable
fun DatasetEditScreen(
    viewModel: DatasetViewModel = viewModel(),
    datasetId: String?,
    onOpenDatasets: () -> Unit,
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val dataset = state.datasets.firstOrNull { it.id == datasetId } ?: state.datasets.firstOrNull { it.id == state.selectedDatasetId }
    var adding by remember { mutableStateOf(false) }
    var hasPermission by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasPermission = it }
    val focusRequester = remember { FocusRequester() }

    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) {
            val bitmap = runCatching { ImageUtils.decodeUri(context, uri, 1200) }.getOrNull()
            if (bitmap != null) {
                val scaled = ImageUtils.downscale(bitmap, 224)
                if (scaled !== bitmap) bitmap.recycle()
                viewModel.setPendingBitmap(scaled)
            }
        }
    }

    LaunchedEffect(Unit) { viewModel.refresh() }
    LaunchedEffect(datasetId) { datasetId?.let { viewModel.selectDataset(it) } }

    fun submitClass() {
        if (dataset == null) return
        val label = state.classInput.trim()
        val pending = state.pendingBitmap ?: return
        if (label.isEmpty()) return
        viewModel.addExample(onAdded = {
            adding = false
            viewModel.setPendingBitmap(null)
            viewModel.setClassInput("")
        })
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (dataset == null) {
            Text("Датасет не выбран", style = MaterialTheme.typography.titleMedium)
            Button(onClick = onOpenDatasets, modifier = Modifier.fillMaxWidth()) { Text("Открыть список датасетов") }
            return
        }

        OutlinedTextField(
            value = dataset.name,
            onValueChange = { viewModel.renameDataset(dataset.id, it) },
            label = { Text("Название датасета") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )

        if (!adding) {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        adding = true
                        if (!hasPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
                    }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Text("Добавить элемент")
                    }
                    OutlinedButton(onClick = { viewModel.deleteDataset(dataset.id); onOpenDatasets() }) { Icon(Icons.Filled.Delete, contentDescription = "Удалить датасет") }
                }

                Text("Классы", style = MaterialTheme.typography.titleSmall)
                dataset.labelsRu.forEach { label ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(label, modifier = Modifier.weight(1f))
                        IconButton(onClick = { viewModel.removeClass(label) }) { Icon(Icons.Filled.Delete, contentDescription = "Удалить класс") }
                    }
                }

                Text("Фото", style = MaterialTheme.typography.titleSmall)
                if (state.examples.isEmpty()) Text("Фото пока нет", style = MaterialTheme.typography.bodySmall)
                state.examples.forEach { example ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(example.labelRu)
                            Text(example.file.name, style = MaterialTheme.typography.labelSmall)
                        }
                        IconButton(onClick = { viewModel.removeExample(example) }) { Icon(Icons.Filled.Delete, contentDescription = "Удалить фото") }
                    }
                }
            }
        } else {
            // Добавление элемента: камера включается сразу.
            Box(modifier = Modifier.fillMaxWidth().weight(1f).background(Color.Black)) {
                if (!hasPermission) {
                    Column(modifier = Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Нужен доступ к камере", color = Color.White)
                        Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) { Text("Разрешить камеру") }
                    }
                } else if (state.pendingBitmap == null) {
                    DatasetCamera(
                        onCapture = { bitmap ->
                            val scaled = ImageUtils.downscale(bitmap, 224)
                            if (scaled !== bitmap) bitmap.recycle()
                            viewModel.setPendingBitmap(scaled)
                        },
                        onGallery = { galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    )
                }
            }

            // Если фото уже получено, показываем его; камера скрывается.
            state.pendingBitmap?.let { bitmap ->
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(12.dp)),
                )
            }

            // Поле класса под фото. Enter/Done сразу добавляет элемент и возвращает к съёмке.
            OutlinedTextField(
                value = state.classInput,
                onValueChange = viewModel::setClassInput,
                label = { Text("Название класса на русском") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submitClass(); focusRequester.freeFocus() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                enabled = state.pendingBitmap != null,
            )
        }
    }
}

@Composable
private fun DatasetCamera(onCapture: (android.graphics.Bitmap) -> Unit, onGallery: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember(context) { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }

    DisposableEffect(lifecycleOwner) {
        val future = ProcessCameraProvider.getInstance(context)
        val disposed = AtomicBoolean(false)
        val listener = Runnable {
            if (disposed.get()) return@Runnable
            runCatching {
                val provider = future.get()
                val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
                val capture = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
                imageCapture = capture
                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, *listOf<UseCase>(preview, capture).toTypedArray())
            }
        }
        future.addListener(listener, ContextCompat.getMainExecutor(context))
        onDispose { disposed.set(true); imageCapture = null; if (future.isDone) runCatching { future.get().unbindAll() } }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView({ previewView }, modifier = Modifier.fillMaxSize())
        Row(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalButton(onClick = onGallery) { Icon(Icons.Filled.PhotoLibrary, contentDescription = "Выбрать из галереи") }
            Spacer(Modifier.width(20.dp))
            FilledIconButton(
                onClick = {
                    imageCapture?.takePicture(ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageCapturedCallback() {
                        override fun onCaptureSuccess(image: androidx.camera.core.ImageProxy) {
                            try {
                                var bitmap = image.toBitmap()
                                if (image.imageInfo.rotationDegrees != 0) {
                                    val rotated = ImageUtils.rotate(bitmap, image.imageInfo.rotationDegrees)
                                    if (rotated !== bitmap) bitmap.recycle()
                                    bitmap = rotated
                                }
                                val scaled = ImageUtils.downscale(bitmap, 224)
                                if (scaled !== bitmap) bitmap.recycle()
                                onCapture(scaled)
                            } finally { image.close() }
                        }

                        override fun onError(exception: ImageCaptureException) { }
                    })
                },
                modifier = Modifier.size(78.dp),
            ) { Icon(Icons.Filled.PhotoCamera, contentDescription = "Сделать фото", modifier = Modifier.size(32.dp)) }
        }
    }
}
