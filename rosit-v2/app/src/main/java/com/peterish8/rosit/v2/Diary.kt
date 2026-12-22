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

import androidx.compose.foundation.pager.*
import androidx.compose.ui.geometry.Offset
import com.peterish8.rosit.features.keepsakes.*

@Composable fun Diary(a:AppModel,m:Mem) {
    var mode by rememberSaveable { mutableStateOf("read") }
    var stage by rememberSaveable { mutableIntStateOf(if(m.photos.isEmpty()) 1 else 0) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    val pager=rememberPagerState { m.photos.size }
    val photo=m.photos.getOrNull(pager.currentPage)
    fun back() {
        if(mode!="read") mode="read"
        else if(stage!=0 && photo!=null) stage=0
        else a.back()
    }
    BackHandler { back() }
    if(mode=="card") { CardMaker(a,m,photo){mode="read"};return }
    if(mode=="edit") {
        var title by rememberSaveable { mutableStateOf(m.record.title.orEmpty()) }
        var letter by rememberSaveable { mutableStateOf(m.letter) }
        Page("Edit memory",::back) {
            Field(title,"Title"){title=it}
            Field(letter,"Dear Diary,"){letter=it}
            if(title.isNotBlank() || letter.isNotBlank() || m.photos.isNotEmpty() || m.voice!=null) Pill("Save changes",true){a.edit(m,title,letter){mode="read"}}
            Pill("Move to bin"){a.trash(m);a.back()}
        }
        return
    }
    val tint=Color(m.tint)
    val progress by animateFloatAsState(stage.toFloat(),tween(if(Quiet.current) 0 else 380))
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    var drag by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(stage,pager.currentPage) { zoom=1f; pan=Offset.Zero }
    BoxWithConstraints(Modifier.fillMaxSize().background(tint).pointerInput(photo,stage,zoom>1f) {
        if(photo!=null && zoom==1f) detectVerticalDragGestures(onDragStart={drag=0f},onDragEnd={
            if(kotlin.math.abs(drag)>42.dp.toPx()) stage=(stage+if(drag<0) 1 else -1).coerceIn(-1,1)
        }){_,dy->drag+=dy}
    }) {
        val height=maxHeight
        if(photo!=null && progress<1f) {
            HorizontalPager(pager,Modifier.fillMaxWidth().height(height*(.61f-progress*.39f))
                .offset(y=-height*.25f*progress.coerceAtLeast(0f)),userScrollEnabled=zoom==1f) { page ->
                AsyncImage(m.photos[page],"Photo "+(page+1),Modifier.fillMaxSize().graphicsLayer {
                    scaleX=zoom; scaleY=zoom; translationX=pan.x; translationY=pan.y
                }.pointerInput(stage) {
                    if(stage<0) detectTransformGestures { _,delta,factor,_ ->
                        zoom=(zoom*factor).coerceIn(1f,5f)
                        val bound=size.width*(zoom-1)/2
                        pan=Offset((pan.x+delta.x).coerceIn(-bound,bound),(pan.y+delta.y).coerceIn(-bound,bound))
                    }
                },contentScale=if(stage<0) ContentScale.Fit else ContentScale.Crop)
            }
        }
        if(progress> -1f) {
            val start=height*(.40f-.4f*progress.coerceAtLeast(0f)-.60f*progress.coerceAtMost(0f))
            Column(Modifier.fillMaxSize().padding(top=start).background(Brush.verticalGradient(
                0f to tint.copy(progress.coerceIn(0f,1f)), .28f to tint,1f to tint))
                .padding(horizontal=24.dp).navigationBarsPadding().padding(top=if(stage==1) WindowInsets.statusBars.asPaddingValues().calculateTopPadding()+94.dp else 60.dp,bottom=14.dp),
                Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f).then(if(stage==1) Modifier.verticalScroll(rememberScrollState()) else Modifier.clickable { stage=1 })) {
                    Label(m.title,32,lines=if(stage==1) Int.MAX_VALUE else 2)
                    Spacer(Modifier.height(12.dp))
                    if(m.letter.isNotBlank() && m.letter!=m.title) Label(m.letter,20,lines=if(stage==1) Int.MAX_VALUE else 3)
                    Spacer(Modifier.height(12.dp))
                    Label(metaText(m),15,paper.copy(.8f))
                }
                Strip {
                    if(photo!=null) Pill(if(stage==1) "Show photo" else "Read it all"){stage=if(stage==1) 0 else 1}
                    m.voice?.let { Playback(it) }
                    Pill("Edit"){mode="edit"}
                }
            }
        }
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(16.dp).background(ink.copy(.65f),CircleShape),Arrangement.SpaceBetween,Alignment.CenterVertically) {
            Round(Icon.Back,"Back"){back()}
            if(photo!=null) Pill(if(stage<0) "Show letter" else "Full photo"){stage=if(stage<0) 0 else -1}
            Round(Icon.Share,"Share"){mode=if(mode=="share") "read" else "share"}
        }
        if(mode=="share") Column(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top=76.dp,end=16.dp)
            .background(ink.copy(.76f),RoundedCornerShape(26.dp)).padding(12.dp),Arrangement.spacedBy(10.dp)) {
            if(photo!=null) Pill("Just the photo") {
                scope.launch {
                    runCatching {
                        val bitmap=withContext(Dispatchers.IO){ decodePhoto(photo) }
                        KeepsakeExport.share(ctx,bitmap)
                    }.onFailure{a.say("Photo unavailable. Try another photo.")}
                }
            }
            Pill("Make a card"){mode="card"}
        }
    }
}

private fun decodePhoto(file:File):android.graphics.Bitmap {
    val opts=android.graphics.BitmapFactory.Options().apply{inJustDecodeBounds=true}
    android.graphics.BitmapFactory.decodeFile(file.path,opts)
    opts.inJustDecodeBounds=false
    while(maxOf(opts.outWidth,opts.outHeight)/opts.inSampleSize.coerceAtLeast(1)>3000) opts.inSampleSize=opts.inSampleSize.coerceAtLeast(1)*2
    val bitmap=checkNotNull(android.graphics.BitmapFactory.decodeFile(file.path,opts))
    val angle=androidx.exifinterface.media.ExifInterface(file).rotationDegrees
    return android.graphics.Bitmap.createBitmap(bitmap,0,0,bitmap.width,bitmap.height,android.graphics.Matrix().apply{postRotate(angle.toFloat())},true)
}

@Composable private fun CardMaker(a:AppModel,m:Mem,photo:File?,back:()->Unit) {
    val context=LocalContext.current
    var words by remember { mutableStateOf(true) }
    var date by remember { mutableStateOf(true) }
    var style by remember { mutableStateOf(true) }
    val templates=KeepsakeTemplate.entries
    val pages=rememberPagerState { templates.size }
    val scope=rememberCoroutineScope()
    Page("Share",back) {
        val layout=KeepsakePage(if(words)m.title else "",if(words && m.letter!=m.title)m.letter else "",listOf(KeepsakeTile(photo,if(date) whenText(m.at) else "")))
        val selected=pages.currentPage
        val rendered=remember(layout,selected){ mutableStateOf<android.graphics.Bitmap?>(null) }
        HorizontalPager(pages,Modifier.fillMaxWidth().aspectRatio(.8f)) { index ->
            var bitmap by remember(layout,index){mutableStateOf<android.graphics.Bitmap?>(null)}
            LaunchedEffect(layout,index) {
                bitmap=withContext(Dispatchers.Default){runCatching { KeepsakeExport.render(context,templates[index],layout) }.getOrNull()}
            }
            bitmap?.let {
                if(index==selected) SideEffect { rendered.value=it }
                Image(it.asImageBitmap(),templates[index].label,Modifier.fillMaxSize().clip(RoundedCornerShape(20.dp)))
            } ?: Label("Preparing preview…")
        }
        Strip { Pill("Style",style){style=true}; Pill("Keep",!style){style=false} }
        if(style) Strip { templates.forEachIndexed { i,t ->
            Pill(t.label,i==selected){scope.launch{pages.scrollToPage(i)}}
        } } else Strip {
            Pill("Words",words){words=!words}
            Pill("Date",date){date=!date}
        }
        rendered.value?.let { b -> Pill("Share card",true){runCatching { KeepsakeExport.share(context,b) }.onFailure {a.say("Couldn’t share. Try again.")}} }
    }
}


