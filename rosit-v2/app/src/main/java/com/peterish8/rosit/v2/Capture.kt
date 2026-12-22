package com.peterish8.rosit.v2

import android.content.*
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import com.peterish8.rosit.R
import com.peterish8.rosit.data.*
import coil3.compose.AsyncImage
import kotlinx.coroutines.*
import java.io.File
import java.time.*

import androidx.activity.result.PickVisualMediaRequest
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle

@Composable fun Capture(c:CreateModel,a:AppModel?,p:V2Prefs,exit:()->Unit) {
    val quick=a==null
    val s=c.state
    val context=LocalContext.current
    var camera by rememberSaveable { mutableStateOf(quick) }
    var writing by remember(s.draft.id) { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val busy=s.adding>0 || s.finishing || s.saving
    val pick=rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MOST_PHOTOS)){ c.add(it) }
    val mic=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if(it) c.talk() else message="Microphone access is off. You can still write."
    }
    val cam=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        camera=it
        if(!it) message="Allow camera access to take photos."
    }
    LaunchedEffect(Unit) { if(camera) cam.launch(android.Manifest.permission.CAMERA) }
    fun close() {
        if(!busy) c.saveDraft { saved ->
            if(saved) a?.say("Saved in Drafts")
            exit()
        }
    }
    BackHandler { if(camera && !quick) camera=false else close() }
    if(camera && ContextCompat.checkSelfPermission(context,android.Manifest.permission.CAMERA)==0) {
        Camera(c,{camera=false},{close()})
        return
    }
    Page(if(s.recording) "How was today?" else if(quick) "Quick Camera" else "Pick the moment",::close) {
        if(message.isNotEmpty()) Label(message)
        s.problem?.let { Label(it); Pill("Dismiss"){ c.calm() } }
        if(s.photos.isNotEmpty()) Strip {
            s.photos.forEachIndexed { i,item ->
                Box {
                    AsyncImage(c.file(item),"Photo "+(i+1),Modifier.size(145.dp,178.dp).clip(RoundedCornerShape(24.dp)),contentScale=ContentScale.Crop)
                    if(!busy && !writing) Round(Icon.Close,"Remove photo "+(i+1)){ c.drop(item) }
                }
            }
        }
        if(s.recording || s.finishing) {
            Label(if(s.held) "Paused" else "Listening · "+clockSeconds(c.seconds.toInt()),24)
            Box(Modifier.fillMaxWidth(.05f+.95f*c.level.coerceIn(0f,1f)).height(6.dp).background(paper,CircleShape))
            Label((s.said+" "+s.forming).takeLast(380),21)
            if(!s.finishing) Strip {
                Pill(if(s.held) "Resume" else "Pause"){ c.hold(!s.held) }
                Pill("Done talking",true){ c.doneTalking { if(!it) message="No transcript. You can type your words below." } }
            } else Label("Saving your voice…")
        } else if(writing || a?.library?.drafts?.any { it.draft.id==s.draft.id && it.job?.state==LetterJobs.WORKING }==true) {
            Label(if(s.slow) "This is taking longer than usual. It will carry on in the background." else "Writing your letter…")
            Pill("Go to Drafts"){ c.saveDraft { a?.swap("drafts") } }
        } else if(s.saving) Label("Saving…")
        else {
            if(s.adding>0) Label("Adding photos…")
            else Strip {
                if(!quick) Pill("Gallery"){ pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                Pill("Camera"){cam.launch(android.Manifest.permission.CAMERA)}
                if(s.voice==null && s.said.isBlank()) Pill("Talk"){mic.launch(android.Manifest.permission.RECORD_AUDIO)}
            }
            s.voice?.let { Playback(c.file(it)) }
            if(s.said.isNotBlank()) {
                Label(s.said,17,lines=5)
                if(!quick && s.draft.story.isNullOrBlank() && s.draft.title.isNullOrBlank() && !busy) {
                    Strip {
                        Pill("Write on device",true){ writing=true; c.write(p.voice){writing=false} }
                        Pill("Keep my words"){ c.edit(letter=s.said) }
                    }
                    if(!quick && !com.peterish8.rosit.BuildConfig.DEBUG) {
                        Label("Optional · If on-device writing is unavailable, send only this transcript to Cloudflare. Offline, your own words become the letter.",15)
                        if(com.peterish8.rosit.features.sharing.SharedAccount(context).currentUser!=null) {
                            Pill("Allow Cloudflare for this letter"){ writing=true; c.write(p.voice,true){writing=false} }
                        } else Label("Requires a signed-in Shared buckets account.",15)
                    }
                }
                if(s.call) understand(s.said,LocalTime.now().toSecondOfDay()/60)?.let { again ->
                    Pill(if(again.tomorrow) "Call tomorrow" else "Call at "+clock(again.at)) {
                        NightCall.later(context,again); close()
                    }
                }
            }
            if(!quick) Field(s.draft.title.orEmpty(),"Title (optional)"){ c.edit(title=it) }
            s.draft.body?.let { Label(it) }
            Field(s.draft.story.orEmpty(),if(quick) "Add a caption" else "Dear Diary,"){ c.edit(letter=it) }
            if(!quick && !busy && s.said.isBlank() && !s.draft.story.isNullOrBlank() && s.draft.title.isNullOrBlank()) {
                Pill("Turn words into a letter"){ c.prepareWords() }
            }
            if(!quick) {
                Label("Which bucket?")
                Strip {
                    Pill("None",s.bucketName==null){c.choose(null,null)}
                    a!!.library.buckets.forEach { b -> Pill(b.name,s.bucket==b){ c.choose(b,null) } }
                }
                if(s.bucket==null) Field(s.newBucket.orEmpty(),"New bucket (optional)"){c.choose(null,it)}
            }
            if(!busy) Strip {
                if(!s.empty || s.said.isNotBlank()) Pill("Save",true){
                    c.keep {
                        a?.set { it.copy(onboardingStep="done") }
                        a?.say("Memory kept")
                        if(quick) android.widget.Toast.makeText(context,"Memory kept",android.widget.Toast.LENGTH_SHORT).show()
                        exit()
                    }
                }
                Pill("Save draft"){ close() }
            }
        }
    }
    LaunchedEffect(s.problem) { if(s.problem!=null) writing=false }
}

private fun clockSeconds(n:Int)="${n/60}:"+ (n%60).toString().padStart(2,'0')

@Composable private fun Camera(c:CreateModel,review:()->Unit,close:()->Unit) {
    val context=LocalContext.current
    val owner=LocalLifecycleOwner.current
    val view=remember { PreviewView(context).apply { implementationMode=PreviewView.ImplementationMode.COMPATIBLE } }
    val capture=remember { ImageCapture.Builder().build() }
    val executor=ContextCompat.getMainExecutor(context)
    var front by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var shooting by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    DisposableEffect(front,owner) {
        var alive=true
        val future=ProcessCameraProvider.getInstance(context)
        val preview=Preview.Builder().build().apply { setSurfaceProvider(view.surfaceProvider) }
        future.addListener({
            if(alive) runCatching {
                future.get().bindToLifecycle(owner,if(front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA,preview,capture)
                ready=true; error=""
            }.onFailure { error="Camera unavailable. Try the other camera or review your draft." }
        },executor)
        onDispose { alive=false; ready=false; if(future.isDone) runCatching { future.get().unbind(preview,capture) } }
    }
    val count=c.state.photos.size
    val busy=shooting || c.state.adding>0
    BackHandler { if(!busy) review() }
    Column(Modifier.fillMaxSize().background(ink).safeDrawingPadding().padding(12.dp),Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(),Arrangement.SpaceBetween,Alignment.CenterVertically) {
            Round(Icon.Close,"Save draft and close"){if(!busy) close()}
            Label("Instant",24)
            Round(Icon.Flip,"Switch camera"){if(!busy) front=!front}
        }
        AndroidView({view},Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(36.dp)))
        if(error.isNotBlank()) Label(error)
        c.state.problem?.let { Label(it) }
        Row(Modifier.fillMaxWidth(),Arrangement.SpaceEvenly,Alignment.CenterVertically) {
            Round(Icon.Camera,"Take photo",true){
                if(ready && !busy && count<MOST_PHOTOS) {
                    shooting=true
                    val file=File(context.cacheDir,"shot-"+System.nanoTime()+".jpg")
                    capture.takePicture(ImageCapture.OutputFileOptions.Builder(file).build(),executor,object:ImageCapture.OnImageSavedCallback{
                        override fun onImageSaved(output:ImageCapture.OutputFileResults) { c.add(file); shooting=false }
                        override fun onError(exception:ImageCaptureException) { file.delete(); shooting=false; error="Photo failed. Tap the shutter to retry." }
                    })
                }
            }
            Pill("Review · $count"){if(!busy) review()}
        }
    }
}

@Composable fun Playback(file:File) {
    val player=remember(file){ android.media.MediaPlayer() }
    var playing by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    DisposableEffect(player) {
        runCatching {
            player.setDataSource(file.path)
            player.setOnCompletionListener { playing=false }
            player.setOnErrorListener { _,_,_->failed=true; true }
            player.setOnPreparedListener { ready=true }
            player.prepareAsync()
        }.onFailure { failed=true }
        onDispose { player.release() }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP){ if(playing){ player.pause(); playing=false } }
    if(failed) Label("Voice unavailable") else Pill(if(playing) "Pause" else "Play your voice"){
        if(ready) { if(playing) player.pause() else player.start(); playing=!playing }
    }
}

