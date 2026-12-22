package com.peterish8.rosit.v2

import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.peterish8.rosit.R

/** One short pass of the matching sea, with the still frame underneath at all times. */
@Composable internal fun Sea(index:Int,modifier:Modifier) {
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    if(!lifecycle.isAtLeast(Lifecycle.State.RESUMED)) return
    val raw=listOf(R.raw.sea_dawn,R.raw.sea_noon,R.raw.sea_dusk,R.raw.sea_night)[index]
    key(raw) {
        AndroidView(modifier=modifier,factory={context->
            TextureView(context).apply {
                isOpaque=false
                alpha=0f
                surfaceTextureListener=object:TextureView.SurfaceTextureListener {
                    var player:MediaPlayer?=null
                    override fun onSurfaceTextureAvailable(texture:SurfaceTexture,w:Int,h:Int) {
                        val surface=Surface(texture)
                        try {
                            val next=MediaPlayer()
                            player=next
                            next.setSurface(surface)
                            next.setVolume(0f,0f)
                            context.resources.openRawResourceFd(raw).use {
                                next.setDataSource(it.fileDescriptor,it.startOffset,it.length)
                            }
                            next.setOnInfoListener { _,what,_ ->
                                if(what==MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) animate().alpha(1f).setDuration(350).start()
                                false
                            }
                            next.setOnErrorListener { _,_,_-> alpha=0f; true }
                            next.setOnCompletionListener { animate().alpha(0f).setDuration(500).start() }
                            next.setOnPreparedListener { if(it===player) it.start() }
                            next.prepareAsync()
                        } catch(_:Exception) {
                            player?.release()
                            player=null
                        } finally {surface.release()}
                    }
                    override fun onSurfaceTextureDestroyed(texture:SurfaceTexture):Boolean {
                        animate().cancel()
                        player?.release()
                        player=null
                        return true
                    }
                    override fun onSurfaceTextureSizeChanged(t:SurfaceTexture,w:Int,h:Int)=Unit
                    override fun onSurfaceTextureUpdated(t:SurfaceTexture)=Unit
                }
            }
        })
    }
}
