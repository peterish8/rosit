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

import android.os.Build
import androidx.biometric.BiometricPrompt
import androidx.biometric.BiometricManager.Authenticators
import androidx.fragment.app.FragmentActivity
import com.peterish8.rosit.BuildConfig
import com.peterish8.rosit.features.updates.*

@Composable fun Unlock(activity:FragmentActivity,pin:Boolean,done:()->Unit) {
    Page("Welcome back") {
        if(pin) PinForm(false,done)
        else {
            var error by remember { mutableStateOf("") }
            val prompt=remember { BiometricPrompt(activity,object:BiometricPrompt.AuthenticationCallback(){
                override fun onAuthenticationSucceeded(result:BiometricPrompt.AuthenticationResult) { done() }
                override fun onAuthenticationError(code:Int,reason:CharSequence) { error=reason.toString() }
            }) }
            fun open() { prompt.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle("Unlock Rosit")
                .setAllowedAuthenticators(Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL).build()) }
            Pill("Unlock",true){open()}
            Label(error)
            DisposableEffect(Unit){ open(); onDispose { prompt.cancelAuthentication() } }
        }
    }
}

@Composable private fun PinForm(create:Boolean,done:()->Unit) {
    val context=LocalContext.current
    val store=remember { RositPinStore(context) }
    val scope=rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    Field(pin,if(create) "New Rosit PIN · 4–6 digits" else "Rosit PIN",true){ if(it.length<=6 && it.all(Char::isDigit)) pin=it }
    if(create) Field(repeat,"Repeat PIN",true){repeat=it}
    if(message.isNotBlank()) Label(message)
    Pill(if(create) "Set PIN" else "Confirm",true) {
        if(!validRositPin(pin) || create && repeat!=pin) message="Check your 4–6 digit PIN."
        else if(!busy) scope.launch {
            busy=true
            val result=if(create) store.create(pin) else store.verify(pin)
            pin=""; repeat=""; busy=false
            when(result) {
                PinResult.Approved -> done()
                is PinResult.Wait -> message="Try again in "+result.seconds+" seconds."
                PinResult.Incorrect -> message="Incorrect PIN."
                PinResult.Unavailable -> message="PIN unavailable. Check your device security."
            }
        }
    }
}

@Composable fun Privacy(a:AppModel,lock:Boolean) {
    val s=a.settings!!
    val configured=RositPinStore(LocalContext.current).isConfigured()
    val label=if(lock) (if(s.appLockEnabled) "Disable app lock" else "Lock with Rosit PIN")
        else if(s.screenshotsAllowed) "Block screenshots" else "Allow screenshots"
    Page(label,{a.back()}) {
        Label("Your Rosit PIN is separate from your phone’s passcode.")
        PinForm(!configured){
            a.set { if(lock) it.copy(appLockEnabled=!s.appLockEnabled,useRositPin=if(s.appLockEnabled) s.useRositPin else true)
                else it.copy(screenshotsAllowed=!s.screenshotsAllowed) }
            a.back()
        }
    }
}

@Composable fun Settings(a:AppModel,p:V2Prefs,preview:(Float?)->Unit) {
    val s=a.settings!!
    val ctx=LocalContext.current
    Page("Settings",{a.back()}) {
        var x by remember { mutableFloatStateOf(0f) }
        Box(Modifier.fillMaxWidth().height(125.dp).pointerInput(Unit){
            detectHorizontalDragGestures(onDragStart={ x=it.x },onDragEnd={
                val n=(x/size.width*3+.5f).toInt().coerceIn(0,3)
                V2Store.update(ctx){it.copy(light=n+1)}; preview(null)
            },onDragCancel={preview(null)}) { _,dx ->
                x=(x+dx).coerceIn(0f,size.width.toFloat()); preview(x/size.width*3)
            }
        },contentAlignment=Alignment.BottomCenter){Label("Drag across the sky")}
        Strip { listOf("Now","Morning","Noon","Evening","Night").forEachIndexed { i,n ->
            Pill(n,p.light==i){ V2Store.update(ctx){it.copy(light=i)} }
        } }
        Label("Movement",22)
        Strip { listOf("Still","Gentle","Full").forEachIndexed { i,n ->
            Pill(n,if(s.reducedMotionOverride==true) i==0 else p.movement==i*.5f){ V2Store.update(ctx){it.copy(movement=i*.5f)}; a.set{it.copy(reducedMotionOverride=i==0)} }
        } }
        Label("Letters sound like",22)
        Strip { listOf("A diary","A text","Just facts").forEachIndexed { i,n ->
            Pill(n,p.voice==i){ V2Store.update(ctx){it.copy(voice=i)} }
        } }
        ModelStatus()
        Pill("Nightly call · "+NightCall.nextText(p)){a.go("nightly")}
        Label("Privacy",24)
        Pill("App lock · "+if(s.appLockEnabled) "On" else "Off"){a.go("pin")}
        Pill("Allow screenshots · "+if(s.screenshotsAllowed) "On" else "Off"){a.go("screenshots")}
        Label("Quick Camera opens capture only after phone unlock. Add the tile from Android Quick Settings.",15)
        Pill("Quick Camera tile · "+if(s.quickCameraShortcut) "On" else "Off"){a.set{it.copy(quickCameraShortcut=!it.quickCameraShortcut)}}
        Pill("Shared buckets"){a.go("shared")}
        Pill("Backup and restore"){a.go("backup")}
        Pill("Bin · "+a.library.trash.size){a.go("bin")}
        Updates()
    }
}

@Composable private fun ModelStatus() {
    val context=LocalContext.current
    var speech by remember { mutableStateOf(SpeechPack.State.Checking) }
    var percent by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { SpeechPack.check(context){ speech=it } }
    Label("Offline speech · "+speech.name.replace("CanDownload","Available to download")+" "+percent)
    if(speech==SpeechPack.State.CanDownload) Pill("Download speech pack"){
        speech=SpeechPack.State.Downloading
        runCatching { SpeechPack.download(context,{percent=if(it<0) "Scheduled" else "$it%"},{ok ->
            percent=if(ok) "" else "Try again"
            SpeechPack.check(context){speech=it}
        }) }.onFailure { speech=SpeechPack.State.CanDownload; percent="Try again" }
    }
    var model by remember { mutableStateOf(PhoneModel.State.Checking) }
    var progress by remember { mutableStateOf("") }
    val scope=rememberCoroutineScope()
    LaunchedEffect(Unit){model=PhoneModel.state()}
    Label("On-device letters · "+model.name.replace("CanDownload","Available to download")+" "+progress)
    if(model==PhoneModel.State.CanDownload) Pill("Download model"){
        scope.launch {
            model=PhoneModel.State.Downloading
            progress=try {
                PhoneModel.download().collect { progress=(it*100).toInt().toString()+"%" }
                ""
            } catch(e:Exception) { "Download failed. Try again." }
            model=PhoneModel.state()
        }
    }
    Label("Without a model, Rosit keeps your own words. Photos and voice stay on this phone.",15)
}

@Composable private fun Updates() {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var offer by remember { mutableStateOf<Upgrade?>(null) }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    val code=BuildConfig.VERSION_CODE.toLong()
    val file=upgradeFile(context)
    Label("App updates",26)
    Label("Rosit "+BuildConfig.VERSION_NAME+" ("+code+")")
    if(message.isNotEmpty()) Label(message)
    if(busy) return
    val update=offer
    if(update==null) Pill("Check for updates") {
        busy=true; message="Checking…"
        scope.launch {
            try {
                val next=withContext(Dispatchers.IO){ fetchUpgrade().getOrThrow() }
                if(!isNewer(next,code,BuildConfig.VERSION_NAME)) message="You’re up to date."
                else if(BuildConfig.DEBUG) message="Production updates require the production app."
                else { offer=next; message="Available · "+next.version+"\n"+next.notes.orEmpty().take(500) }
            } catch(e:Exception){message="Couldn’t check. Check your connection and try again."}
            finally {busy=false}
        }
    } else Pill(if(ready) "Install update" else "Download update",true) {
        busy=true
        scope.launch {
            try {
                if(!ready) {
                    check(update.checksumUrl!=null)
                    withContext(Dispatchers.IO){ download(update,file){ pct -> withContext(Dispatchers.Main){ message="Downloading · $pct%" } } }
                }
                when(val verdict=withContext(Dispatchers.IO){apkVerdict(context,file,code)}) {
                    is ApkVerdict.Refused -> { ready=false; message=verdict.problem.message.orEmpty() }
                    ApkVerdict.Ready -> {
                        ready=true
                        message="Verified. Tap Install update to continue."
                        if(!canInstall(context)){message="Allow installs from Rosit, then return and tap Install update.";openInstallSettings(context)}
                        else if(!openInstaller(context,file)) message="Couldn’t open the Android installer."
                    }
                }
            } catch(e:Exception){ready=false;message="Couldn’t verify the update. Nothing was installed. Try again."}
            finally {busy=false}
        }
    }
}

@Composable fun Backup(a:AppModel) {
    val ctx=LocalContext.current
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope=rememberCoroutineScope()
    fun transfer(uri:android.net.Uri?,restore:Boolean) {
        if(uri==null || busy) return
        busy=true
        val key=password.toCharArray()
        password=""
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val b=EncryptedBackup(ctx,RositData.database(ctx))
                    val f=File.createTempFile("archive",".rosit",ctx.cacheDir)
                    try {
                        if(restore) {
                            checkNotNull(ctx.contentResolver.openInputStream(uri)).use { input -> f.outputStream().use { input.copyTo(it) } }
                            b.restore(f,key,RestoreMode.ADDITIVE)
                        } else {
                            b.export(f,key)
                            checkNotNull(ctx.contentResolver.openOutputStream(uri,"wt")).use { out -> f.inputStream().use { it.copyTo(out) } }
                        }
                    } finally {f.delete()}
                }
                a.reload(); a.say(if(restore) "Restored to your library" else "Encrypted backup saved")
            } catch(e:Exception){a.say("Couldn’t finish. Check the password, file and available space.")}
            finally {key.fill(' '); busy=false}
        }
    }
    val write=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")){ transfer(it,false) }
    val read=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){ transfer(it,true) }
    BackHandler(busy){}
    Page("Backup and restore",if(busy) null else ({a.back();Unit})) {
        Label("Use at least 10 characters. Keep the password somewhere safe. Restore adds memories to this library.")
        if(busy) Label("Working…") else {
            Field(password,"Recovery password",true){password=it}
            if(password.length>=10) {
                Pill("Export encrypted backup"){write.launch("Rosit.rosit")}
                Pill("Restore from file"){read.launch(arrayOf("*/*"))}
            }
        }
    }
}

@Composable fun Calls(a:AppModel,c:CreateModel,p:V2Prefs) {
    val ctx=LocalContext.current
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){
        if(it) NightCall.set(ctx,true,p.from,p.until) else a.say("Notifications are off. You can still record manually.")
    }
    if(a.route=="ring") {
        Page("How was today?",{NightCall.hush(ctx);a.back()}) {
            Label("Your nightly call")
            Pill("Answer",true){NightCall.answered(ctx);c.begin(true);a.swap("create")}
            Pill("In ten minutes"){NightCall.later(ctx,Again(LocalTime.now().toSecondOfDay()/60+10));a.back()}
            Pill("Skip tonight"){NightCall.answered(ctx);a.back()}
        }
    } else Page("Nightly call",{a.back()}) {
        Label("One call a night, so today gets told.",30)
        Label("Nobody is on the other side. You talk, you hang up. Android may ring a few minutes late.")
        for(start in listOf(true,false)) {
            Label((if(start) "From " else "Until ")+clock(if(start)p.from else p.until),21)
            Strip { for(by in listOf(-15,15)) Pill(if(by<0) "−15 min" else "+15 min") {
                val (from,until)=shiftWindow(p.from,p.until,start,by)
                NightCall.set(ctx,p.nightly,from,until)
            } }
        }
        NightCall.blocked(ctx)?.let { Label(it) }
        Pill(if(p.nightly) "Turn off" else "Turn on nightly call",true){
            if(!p.nightly && Build.VERSION.SDK_INT>=33) permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            else NightCall.set(ctx,!p.nightly,p.from,p.until)
        }
        Pill("Preview call"){a.go("ring")}
    }
}



