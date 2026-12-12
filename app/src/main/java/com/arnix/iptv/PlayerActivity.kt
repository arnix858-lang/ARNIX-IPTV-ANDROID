package com.arnix.iptv

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

class PlayerActivity : Activity() {
    private var player: ExoPlayer? = null
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        val root = FrameLayout(this).apply { setBackgroundColor(0xFF000000.toInt()) }
        val playerView = PlayerView(this)
        val title = TextView(this).apply {
            text = intent.getStringExtra("name") ?: "ARNIX IPTV"
            textSize = 18f; setTextColor(0xFFFFFFFF.toInt())
            setPadding(20, 16, 20, 16); setBackgroundColor(0x99000000.toInt())
        }
        root.addView(playerView, FrameLayout.LayoutParams(-1, -1))
        root.addView(title, FrameLayout.LayoutParams(-1, -2))
        setContentView(root)
        val url = intent.getStringExtra("url") ?: return
        player = ExoPlayer.Builder(this).build().also {
            playerView.player = it; it.setMediaItem(MediaItem.fromUri(url)); it.prepare(); it.playWhenReady = true
        }
    }
    override fun onStop() {
        super.onStop(); player?.release(); player = null
    }
}
