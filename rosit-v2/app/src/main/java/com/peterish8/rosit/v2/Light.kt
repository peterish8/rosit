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

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.*

val ink = Color(0xff101933)
val paper = Color(0xfffffaf1)
val glass = Color.White.copy(alpha=.15f)
val display = FontFamily(Font(R.font.fraunces))
val sans = FontFamily(Font(R.font.dm_sans))
val Quiet = compositionLocalOf { false }

@Composable fun Label(text:String, size:Int=16, color:Color=Color.White, modifier:Modifier=Modifier,
                      lines:Int=Int.MAX_VALUE, serif:Boolean=size>=25) {
    BasicText(text, modifier, style=TextStyle(color=color, fontSize=size.sp, lineHeight=(size*1.25f).sp,
        fontFamily=if(serif) display else sans), maxLines=lines, overflow=TextOverflow.Ellipsis)
}

@Composable fun Pill(text:String, active:Boolean=false, modifier:Modifier=Modifier, tap:()->Unit) {
    Box(modifier.defaultMinSize(48.dp,48.dp).clip(CircleShape).background(if(active) paper else glass)
        .clickable(role=androidx.compose.ui.semantics.Role.Button,onClick=tap).padding(horizontal=15.dp,vertical=10.dp),
        contentAlignment=Alignment.Center) { Label(text,16,if(active) ink else Color.White) }
}

@Composable fun Round(icon:ImageVector, name:String, active:Boolean=false, tap:()->Unit) {
    Box(Modifier.size(if(active) 56.dp else 48.dp).clip(CircleShape).background(if(active) paper else glass)
        .clickable(role=androidx.compose.ui.semantics.Role.Button,onClick=tap), contentAlignment=Alignment.Center) {
        Image(icon,name,Modifier.size(26.dp), colorFilter=ColorFilter.tint(if(active) ink else Color.White))
    }
}

@Composable fun Field(value:String, hint:String, secret:Boolean=false, change:(String)->Unit) {
    BasicTextField(value,change,Modifier.fillMaxWidth().heightIn(min=56.dp).background(ink.copy(.57f),RoundedCornerShape(20.dp)).padding(16.dp),
        textStyle=TextStyle(color=paper,fontFamily=sans,fontSize=19.sp,lineHeight=26.sp),
        cursorBrush=SolidColor(paper), singleLine=secret,
        visualTransformation=if(secret) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions=KeyboardOptions(keyboardType=if(secret) KeyboardType.Password else KeyboardType.Text),
        decorationBox={ inner -> Box { if(value.isEmpty()) Label(hint,18,paper.copy(.8f)); inner() } })
}

@Composable fun Strip(content:@Composable RowScope.()->Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()),Arrangement.spacedBy(8.dp),Alignment.CenterVertically,content)
}

@Composable fun Page(title:String, back:(()->Unit)?=null, body:@Composable ColumnScope.()->Unit) {
    Column(Modifier.fillMaxSize().background(ink.copy(.49f)).safeDrawingPadding().imePadding()
        .verticalScroll(rememberScrollState()).padding(22.dp),Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            if(back!=null) Round(Icon.Back,"Back",tap=back)
            Label(title,30)
        }
        body()
        Spacer(Modifier.height(48.dp))
    }
}

private val clouds=listOf(R.drawable.cloud_dawn,R.drawable.cloud_noon,R.drawable.cloud_dusk,R.drawable.cloud_night)
private val sea=listOf(R.drawable.sea_dawn,R.drawable.sea_noon,R.drawable.sea_dusk,R.drawable.sea_night)
private val skies=listOf(Skies.Dawn,Skies.Noon,Skies.Dusk,Skies.Night)

internal fun phase(hour:Float):Float = when {
    hour<5 -> 3f
    hour<7 -> 3f+(hour-5)/2
    hour<9 -> 0f
    hour<12 -> (hour-9)/3
    hour<16 -> 1f
    hour<18 -> 1f+(hour-16)/2
    hour<20 -> 2f+(hour-18)/2
    else -> 3f
}

@Composable fun Sky(p:V2Prefs, preview:Float?=null, play:Boolean=false) {
    val time by produceState(LocalTime.now()) { while(true){ delay(30000); value=LocalTime.now() } }
    val now=phase(time.toSecondOfDay()/3600f)
    val target=preview ?: if(p.light==0) now else (p.light-1).toFloat()
    val light by animateFloatAsState(target,tween(if(Quiet.current) 0 else if(preview!=null) 90 else 850))
    val i=light.toInt()%4
    val j=(i+1)%4
    val blend=light%1
    val drift=remember { Animatable(0f) }
    val quiet=Quiet.current
    LaunchedEffect(target,quiet,p.movement) {
        if(!quiet && p.movement>0) {
            drift.snapTo(0f)
            drift.animateTo(p.movement,tween(14000,easing=LinearOutSlowInEasing))
        }
    }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(skies[i].indices.map { lerp(skies[i][it],skies[j][it],blend) }))) {
        for(k in listOf(i,j)){
            val alpha=if(k==i) 1f-blend else blend
            if(alpha<=0f) continue
            Image(painterResource(clouds[k]),null,Modifier.fillMaxWidth().fillMaxHeight(.58f)
                .graphicsLayer { scaleX=1.18f; translationX=size.width*(drift.value-.5f)*.15f },alpha=alpha,contentScale=ContentScale.FillBounds)
            Image(painterResource(if(k==3) R.drawable.moon else R.drawable.sun_low),null,
                Modifier.align(Alignment.TopEnd).fillMaxWidth(if(k==3) .2f else .52f).aspectRatio(1f)
                    .graphicsLayer { translationY=if(k==3) size.height*1.75f else size.height*.84f; translationX=-size.width*.35f },alpha=alpha)
            Image(painterResource(sea[k]),null,Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(.55f),
                alpha=if(k==i) 1f else blend,contentScale=ContentScale.FillBounds)
        }
        if(play && !quiet && p.movement>0 && preview==null && (blend<.04f || blend>.96f)) {
            val index=if(blend>.96f) j else i
            Sea(index,Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(.55f))
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(ink.copy(.25f),Color.Transparent,ink.copy(.72f)))))
    }
}


