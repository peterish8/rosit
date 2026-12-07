package com.peterish8.rosit.features.craft

import android.Manifest
import android.content.pm.PackageManager
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.peterish8.rosit.design.RositPrimaryButton
import java.io.File
import java.util.concurrent.Executors

/** Captures a temporary JPEG; caller must stage it through MemoryRepository's media import path. */
@Composable
fun InlineCamera(onCaptured: (File) -> Unit, onClose: () -> Unit, onChoosePhoto: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var message by remember { mutableStateOf<String?>(null) }
    var capture by remember { mutableStateOf<ImageCapture?>(null) }
    var previewUseCase by remember { mutableStateOf<Preview?>(null) }
    var busy by remember { mutableStateOf(false) }
    val previewView = remember { mutableStateOf<PreviewView?>(null) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it; if (!it) message = "Camera access was declined. You can choose an existing photo instead." }
    val executor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) { onDispose { executor.shutdown() } }
    DisposableEffect(owner, granted) {
        var provider: ProcessCameraProvider? = null
        var disposed = false
        if (granted) {
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                if (disposed) return@addListener
                runCatching {
                    provider = future.get()
                    val preview = Preview.Builder().setTargetResolution(Size(1280, 720)).build()
                    val image = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
                    previewUseCase = preview
                    previewView.value?.let { preview.setSurfaceProvider(it.surfaceProvider) }
                    provider?.unbindAll()
                    provider?.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, image)
                    capture = image
                }.onFailure { message = "The camera isn’t available right now. Choose a photo from your library." }
            }, ContextCompat.getMainExecutor(context))
        }
        onDispose { disposed = true; provider?.unbindAll(); capture = null; previewUseCase = null }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!granted) {
            Text(message ?: "Allow camera access to take a photo. You can also choose an existing photo.")
            RositPrimaryButton("Allow camera", { request.launch(Manifest.permission.CAMERA) }, Modifier.fillMaxWidth())
        } else {
            AndroidView(factory = { view -> PreviewView(view).also { previewView.value = it; it.scaleType = PreviewView.ScaleType.FILL_CENTER; it.implementationMode = PreviewView.ImplementationMode.COMPATIBLE; previewUseCase?.setSurfaceProvider(it.surfaceProvider) } }, update = { view -> previewUseCase?.setSurfaceProvider(view.surfaceProvider) }, modifier = Modifier.fillMaxWidth().height(320.dp))
            Text(message ?: if (capture == null) "Starting camera..." else "Camera ready")
            RositPrimaryButton(if (busy) "Taking photo…" else "Take photo", {
                val useCase = capture ?: return@RositPrimaryButton
                busy = true
                val file = File(context.cacheDir, "camera-${System.nanoTime()}.jpg")
                useCase.takePicture(ImageCapture.OutputFileOptions.Builder(file).build(), executor, object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(output: ImageCapture.OutputFileResults) { ContextCompat.getMainExecutor(context).execute { busy = false; onCaptured(file) } }
                    override fun onError(exception: ImageCaptureException) { ContextCompat.getMainExecutor(context).execute { busy = false; message = "That photo couldn’t be captured. Please try again."; file.delete() } }
                })
            }, Modifier.fillMaxWidth(), enabled = !busy && capture != null)
        }
        com.peterish8.rosit.design.RositSecondaryButton("Choose photo", onChoosePhoto, Modifier.fillMaxWidth(), enabled = !busy)
        com.peterish8.rosit.design.RositSecondaryButton("Close camera", onClose, Modifier.fillMaxWidth())
    }
}
