package com.peterish8.rosit.features.craft

import android.Manifest
import android.content.pm.PackageManager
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.peterish8.rosit.design.RositPrimaryButton
import java.io.File

/** Captures a temporary JPEG; caller must stage it through MemoryRepository's media import path. */
@Composable
fun InlineCamera(onCaptured: (File) -> Unit, onClose: () -> Unit, onChoosePhoto: () -> Unit) {
    CameraCapture(onCaptured) { preview, takePhoto, _, busy, message ->
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            preview(Modifier.fillMaxWidth().height(320.dp))
            RositPrimaryButton(if (busy) "Taking photo…" else "Take photo", { takePhoto?.invoke() },
                Modifier.fillMaxWidth(), enabled = takePhoto != null)
            com.peterish8.rosit.design.RositSecondaryButton("Choose photo", onChoosePhoto, Modifier.fillMaxWidth(), enabled = !busy)
            com.peterish8.rosit.design.RositSecondaryButton("Close camera", onClose, Modifier.fillMaxWidth())
            message?.let { Text(it) }
        }
    }
}

@Composable
internal fun CameraCapture(
    onCaptured: (File) -> Unit,
    requestOnOpen: Boolean = false,
    content: @Composable (@Composable (Modifier) -> Unit, (() -> Unit)?, (() -> Unit)?, Boolean, String?) -> Unit,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var message by remember { mutableStateOf<String?>(null) }
    var capture by remember { mutableStateOf<ImageCapture?>(null) }
    var previewUseCase by remember { mutableStateOf<Preview?>(null) }
    var busy by remember { mutableStateOf(false) }
    val previewView = remember { mutableStateOf<PreviewView?>(null) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        message = if (it) null else "Camera access was declined. You can allow it in Android settings."
    }
    val onPhoto by rememberUpdatedState(onCaptured)
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }
    var front by rememberSaveable { mutableStateOf(false) }
    var canFlip by remember { mutableStateOf(false) }
    var asked by rememberSaveable { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(requestOnOpen) {
        if (requestOnOpen && !granted && !asked) {
            asked = true
            request.launch(Manifest.permission.CAMERA)
        }
    }
    val active = remember { mutableStateOf(true) }
    DisposableEffect(Unit) { onDispose { active.value = false } }
    DisposableEffect(owner, granted, front) {
        var provider: ProcessCameraProvider? = null
        var boundPreview: Preview? = null
        var boundCapture: ImageCapture? = null
        var disposed = false
        if (granted) {
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                if (disposed) return@addListener
                runCatching {
                    val cameraProvider = future.get()
                    provider = cameraProvider
                    val rear = cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
                    val selfie = cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
                    canFlip = rear && selfie
                    val selector = if ((front || !rear) && selfie) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                    val preview = Preview.Builder().build()
                    val image = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
                    boundPreview = preview
                    boundCapture = image
                    previewUseCase = preview
                    previewView.value?.let { preview.setSurfaceProvider(it.surfaceProvider) }
                    cameraProvider.bindToLifecycle(owner, selector, preview, image)
                    capture = image
                }.onFailure { message = "The camera isn’t available right now." }
            }, mainExecutor)
        }
        onDispose {
            disposed = true
            boundPreview?.let { preview -> boundCapture?.let { provider?.unbind(preview, it) } }
            capture = null
            previewUseCase = null
        }
    }
    val preview: @Composable (Modifier) -> Unit = { modifier ->
        androidx.compose.foundation.layout.Box(modifier, contentAlignment = androidx.compose.ui.Alignment.Center) {
            if (!granted) {
                RositPrimaryButton("Allow camera", { request.launch(Manifest.permission.CAMERA) })
            } else {
                AndroidView(factory = { view ->
                    PreviewView(view).also {
                        previewView.value = it
                        it.scaleType = PreviewView.ScaleType.FILL_CENTER
                        it.implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    }
                }, update = { view -> previewUseCase?.setSurfaceProvider(view.surfaceProvider) },
                    modifier = Modifier.fillMaxSize())
            }
        }
    }
    val takePhoto: (() -> Unit)? = capture?.takeUnless { busy }?.let { useCase ->
        {
            if (!busy) {
                busy = true
                message = null
                useCase.targetRotation = previewView.value?.display?.rotation ?: android.view.Surface.ROTATION_0
                val file = File(context.cacheDir, "camera-${System.nanoTime()}.jpg")
                useCase.takePicture(ImageCapture.OutputFileOptions.Builder(file).build(), mainExecutor, object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                        busy = false
                        if (active.value) onPhoto(file) else file.delete()
                    }

                    override fun onError(exception: ImageCaptureException) {
                        busy = false
                        message = "That photo couldn’t be captured. Try again."
                        file.delete()
                    }
                })
            }
        }
    }
    val flip: (() -> Unit)? = if (canFlip && !busy) ({ front = !front }) else null
    content(preview, takePhoto, flip, busy, message ?: "Starting camera…".takeIf { granted && capture == null })
}
