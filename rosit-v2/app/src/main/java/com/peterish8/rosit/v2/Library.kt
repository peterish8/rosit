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

import androidx.compose.foundation.lazy.*
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle

@Composable fun Rosit(a:AppModel,c:CreateModel,p:V2Prefs,incoming:Intent?,consumed:()->Unit) {
    val context=LocalContext.current
    val lib=a.library
    val route=a.route
    val prefs=a.settings ?: return
    var ready by remember { mutableStateOf(false) }
    var preview by remember(route) { mutableStateOf<Float?>(null) }
    LaunchedEffect(Unit) { a.open(); c.ready.await(); ready=true }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { if(a.route=="create") c.flush() }
    LaunchedEffect(incoming,lib.loaded,ready,route) {
        if(!ready || !lib.loaded || lib.problem!=null || incoming==null || route=="create") return@LaunchedEffect
        consumed()
        val uri=incoming.data
        when {
            incoming.action in listOf(Intent.ACTION_SEND,Intent.ACTION_SEND_MULTIPLE) -> {
                val reader=ShareImportCoordinator(context,RositData.database(context),RositData.repository(context))
                val photos=runCatching { reader.sharedUris(incoming).filter { reader.isAllowedExternalUri(it) } }.getOrDefault(emptyList())
                if(photos.isEmpty()) a.say("Choose photos from Gallery to try again.")
                else { c.begin(); c.add(photos); a.go("create") }
            }
            uri?.scheme=="rosit" && uri.host=="keepsakes" -> a.go("days")
            uri?.scheme=="rosit" && uri.host=="draft" -> a.go("drafts")
            uri?.scheme=="rosit" && uri.host in listOf("ring","call") -> a.go("ring")
        }
    }
    BackHandler(a.stack.size>1) { a.back() }
    Box(Modifier.fillMaxSize().background(ink)) {
        Sky(p,preview,route=="home")
        key(route) {
            val back:()->Unit={ a.back() }
            when {
                lib.problem!=null && lib.memories.isEmpty() -> Page("Library") { Label(lib.problem); Pill("Retry"){a.reload()} }
                !ready || !lib.loaded -> Page("Opening your library…") {}
                route=="create" -> Capture(c,a,p) { a.reset() }
                route=="home" && prefs.onboardingStep=="welcome" && lib.memories.isEmpty() && lib.drafts.isEmpty() ->
                    Page("Dear You") {
                        Spacer(Modifier.height(90.dp))
                        Label("What would you like to remember?",38)
                        Label("Keep a photo, a few words or your voice on this phone.")
                        Pill("Get started",true) { c.begin(); a.go("create") }
                        Strip {
                            Pill("Skip") { a.set { it.copy(onboardingStep="done") } }
                            Pill("Restore") { a.go("backup") }
                            Pill("App lock") { a.go("pin") }
                        }
                    }
                route=="home" -> Home(a,c)
                route=="drafts" -> Drafts(a,c)
                route=="shared" -> androidx.compose.material3.MaterialTheme(colorScheme=androidx.compose.material3.darkColorScheme(background=ink,surface=ink,primary=paper)) {
                    androidx.compose.material3.Surface(Modifier.fillMaxSize().safeDrawingPadding()) {
                        com.peterish8.rosit.features.sharing.SharedBucketsScreen(back)
                    }
                }
                route=="days" || route=="buckets" || route.startsWith("bucket/") || route=="bin" || route=="search" -> Browse(a)
                route.startsWith("memory/") -> {
                    val m=lib.memories.find { it.id==route.substringAfter("/") }
                    if(m==null) Page("Library",back){Label("This memory is unavailable.")} else Diary(a,m)
                }
                route=="pin" || route=="screenshots" -> Privacy(a,route=="pin")
                route=="backup" -> Backup(a)
                route=="ring" || route=="nightly" -> Calls(a,c,p)
                else -> Settings(a,p) { preview=it }
            }
        }
        a.note?.let { n ->
            LaunchedEffect(n) { delay(if(n.action==null) 2100 else 4500); a.hush(n) }
            Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start=18.dp,end=18.dp,bottom=100.dp).background(ink,RoundedCornerShape(24.dp)).padding(14.dp),
                verticalAlignment=Alignment.CenterVertically) {
                Label(n.text,16,modifier=Modifier.weight(1f))
                n.action?.let { Pill(it){ a.hush(n); n.run?.invoke() } }
            }
        }
    }
}

@Composable private fun Home(a:AppModel,c:CreateModel) {
    val l=a.library
    val today=LocalDate.now()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val top=maxHeight*.51f
        LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(bottom=125.dp)) {
            item {
                Column(Modifier.fillMaxWidth().heightIn(min=top).statusBarsPadding().padding(20.dp),Arrangement.spacedBy(18.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        Label(today.format(day("EEEE d MMMM")),18,modifier=Modifier.weight(1f))
                        Round(Icon.Phone,"Nightly call"){a.go("nightly")}
                        Round(Icon.Cog,"Settings"){a.go("settings")}
                    }
                    val pick=l.look
                    if(pick!=null) {
                        Column(Modifier.clickable { a.go("memory/"+pick.memory.id) }) {
                            pick.memory.photos.firstOrNull()?.let { AsyncImage(it,null,Modifier.size(98.dp,112.dp).rotate(-6f).clip(RoundedCornerShape(18.dp)),contentScale=ContentScale.Crop) }
                            Label(pick.since,16)
                            Label(pick.memory.title,30,lines=2)
                        }
                    } else {
                        Spacer(Modifier.height(42.dp))
                        Label(if(l.memories.isEmpty()) "How was today?" else "Dear Diary,",38)
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth().background(ink.copy(.78f),RoundedCornerShape(topStart=34.dp,topEnd=34.dp)).padding(18.dp),
                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Label("Lately",26,modifier=Modifier.weight(1f))
                    Pill("Drafts · "+l.drafts.size){a.go("drafts")}
                    Round(Icon.Search,"Search"){a.go("search")}
                }
            }
            item { l.problem?.let { Label(it); Pill("Retry"){a.reload()} } }
            if(l.memories.isEmpty()) item { Label("Tap + to keep your first moment.",17,modifier=Modifier.fillMaxWidth().background(ink.copy(.78f)).padding(24.dp)) }
            items(l.memories,key={it.id}) { Entry(a,it) }
        }
        Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(18.dp).background(ink,CircleShape).padding(7.dp),
            Arrangement.spacedBy(20.dp),Alignment.CenterVertically) {
            Round(Icon.Home,"Home"){a.tab("home")}
            Round(Icon.Plus,"New memory",true){ c.begin(); a.go("create") }
            Round(Icon.Calendar,"Calendar"){a.go("days")}
        }
    }
}

@Composable private fun Entry(a:AppModel,m:Mem) {
    Row(Modifier.fillMaxWidth().background(ink.copy(.78f)).clickable { if(a.route=="bin") a.restore(m) else a.go("memory/"+m.id) }.padding(horizontal=22.dp,vertical=9.dp),
        Arrangement.spacedBy(15.dp),Alignment.CenterVertically) {
        val thumb=Modifier.size(54.dp).clip(RoundedCornerShape(16.dp)).background(Color(m.tint))
        if(m.photos.isEmpty()) Box(thumb,contentAlignment=Alignment.Center){Label("“",32)}
        else AsyncImage(m.photos.first(),null,thumb,contentScale=ContentScale.Crop)
        Column(Modifier.weight(1f)) {
            Label(m.title,18,lines=2)
            Label(if(a.route=="bin") "Tap to restore" else whenText(m.at),14,paper.copy(.8f))
        }
    }
}

@Composable private fun Browse(a:AppModel) {
    val l=a.library
    var q by rememberSaveable { mutableStateOf("") }
    var date by remember { mutableStateOf(LocalDate.now()) }
    val month=YearMonth.from(date)
    val bucket=l.buckets.find { it.id==a.route.substringAfter("/") }
    val entries=when(a.route) {
        "days" -> l.memories.filter { it.day==date }
        "bin" -> l.trash
        "search" -> l.memories.filter { it.title.contains(q,true) || it.letter.contains(q,true) }
        else -> l.memories.filter { bucket in it.buckets }
    }
    LazyColumn(Modifier.fillMaxSize().background(ink.copy(.58f)).safeDrawingPadding().imePadding(),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        item { Strip {
            Round(Icon.Back,"Back"){a.back()}
            if(a.route in listOf("days","buckets")) {
                Pill("Days",a.route=="days"){a.swap("days")}
                Pill("Buckets",a.route=="buckets"){a.swap("buckets")}
            } else Label(bucket?.name ?: if(a.route=="bin") "Bin" else "Search",26)
        } }
        if(a.route=="search") item { Field(q,"Search your words"){ q=it } }
        if(a.route=="days") item {
            Strip {
                Round(Icon.Back,"Previous month"){date=date.minusMonths(1)}
                Label(month.format(day("MMMM yyyy")),23)
                Round(Icon.Next,"Next month"){date=date.plusMonths(1)}
            }
            val offset=month.atDay(1).dayOfWeek.value-1
            Column(Modifier.horizontalScroll(rememberScrollState())) {
                Row { for(d in "MTWTFSS") Box(Modifier.width(48.dp),contentAlignment=Alignment.Center){Label(d.toString())} }
                for(week in 0..(offset+month.lengthOfMonth()-1)/7) Row {
                    for(col in 0..6) {
                        val n=week*7+col-offset+1
                        if(n !in 1..month.lengthOfMonth()) Spacer(Modifier.width(48.dp)) else {
                            val d=month.atDay(n)
                            Box(Modifier.size(48.dp).clip(CircleShape).background(if(d==date) paper else Color.Transparent).clickable { date=d },contentAlignment=Alignment.Center) {
                                Label("$n"+if(l.memories.any { it.day==d }) "·" else "",16,if(d==date) ink else paper)
                            }
                        }
                    }
                }
            }
            Label(date.format(day("EEEE d")),26)
        }
        if(a.route=="buckets") {
            item { Pill("Shared buckets"){a.go("shared")} }
            if(l.buckets.isEmpty()) item { Label("Choose a bucket when you save a memory.") }
            items(l.buckets) { b -> Pill(b.name+" · "+l.memories.count { b in it.buckets }){a.go("bucket/"+b.id)} }
        } else {
            if(entries.isEmpty()) item { Label("No memories here yet.") }
            items(entries) { Entry(a,it) }
        }
    }
}

@Composable private fun Drafts(a:AppModel,c:CreateModel) {
    val scope=rememberCoroutineScope()
    var opening by remember { mutableStateOf(false) }
    Page("Drafts",{a.back()}) {
        if(a.library.drafts.isEmpty()) Label("Unfinished memories will appear here.")
        a.library.drafts.forEach { card ->
            val d=card.draft
            Row(Modifier.fillMaxWidth().clickable(enabled=!opening) {
                opening=true
                scope.launch {
                    if(c.open(d.id)) a.go("create") else a.say("Couldn’t open that draft.")
                    opening=false
                }
            }.padding(12.dp),Arrangement.spacedBy(12.dp)) {
                card.photo?.let { AsyncImage(it,null,Modifier.size(60.dp).clip(CircleShape),contentScale=ContentScale.Crop) }
                Column {
                    Label(d.title ?: d.story ?: d.transcript ?: d.body ?: "Untitled memory",19,lines=2)
                    Label(card.job?.state ?: "Continue",15)
                }
            }
        }
    }
}


