package com.peterish8.rosit.design

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.peterish8.rosit.v2.Icon as Glyph

object RositSpace {val s=10.dp;val gutter=20.dp}
object RositIcons {val More=Glyph.More;val Buckets=Glyph.Bucket}
enum class RositTint { Buckets }

@Composable fun RositHeader(title:String,tint:RositTint,icon:ImageVector,onBack:()->Unit,content:@Composable ()->Unit) {
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
        RositIconButton(Glyph.Back,"Back",onBack)
        Text(title,Modifier.weight(1f),style=MaterialTheme.typography.headlineSmall)
        content()
    }
}
@Composable fun RositIconButton(icon:ImageVector,label:String,tap:()->Unit,enabled:Boolean=true) {
    IconButton(tap,enabled=enabled){Icon(icon,label)}
}
@Composable fun RositPrimaryButton(label:String,tap:()->Unit,modifier:Modifier=Modifier,enabled:Boolean=true,loading:Boolean=false){
    Button(tap,modifier.heightIn(min=48.dp),enabled=enabled && !loading){Text(if(loading) "Working…" else label)}
}
@Composable fun RositSecondaryButton(label:String,tap:()->Unit,modifier:Modifier=Modifier,enabled:Boolean=true){
    OutlinedButton(tap,modifier.heightIn(min=48.dp),enabled=enabled){Text(label)}
}
@Composable fun RositTextButton(label:String,tap:()->Unit,enabled:Boolean=true){
    TextButton(tap,enabled=enabled){Text(label)}
}
@Composable fun RositTextField(value:String,change:(String)->Unit,hint:String,minLines:Int){
    OutlinedTextField(value,change,label={Text(hint)},minLines=minLines)
}

