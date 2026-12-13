package com.arnix.iptv

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import java.net.HttpURLConnection
import java.net.URL

class PlayerActivity : Activity() {
    private var player: ExoPlayer? = null
    private lateinit var message: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY

        val root = FrameLayout(this).apply { setBackgroundColor(0xFF000000.toInt()) }
        val playerView = PlayerView(this).apply { useController = true }
        message = TextView(this).apply {
            text = "Подключение к Ace Stream Engine…"
            textSize = 17f
            gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
            setBackgroundColor(0xCC10141D.toInt())
        }
        root.addView(playerView, FrameLayout.LayoutParams(-1, -1))
        root.addView(message, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER))
        setContentView(root)

        val name = intent.getStringExtra("name") ?: "ARNIX IPTV"
        val infohash = intent.getStringExtra("infohash") ?: run {
            message.text = "Не указан Infohash канала"
            return
        }
        message.text = "Канал: $name\nПроверяем Ace Stream Engine…"

        Thread {
            try {
                val check = (URL("http://127.0.0.1:6878/webui/api/service?method=get_version").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 2500
                    readTimeout = 2500
                }
                val code = check.responseCode
                check.disconnect()
                if (code !in 200..299) error("Engine не отвечает (HTTP $code)")
                val streamUrl = "http://127.0.0.1:6878/ace/manifest.m3u8?infohash=$infohash"
                runOnUiThread {
                    message.text = "Загрузка потока…"
                    player = ExoPlayer.Builder(this).build().also { exo ->
                        playerView.player = exo
                        exo.addListener(object : Player.Listener {
                            override fun onPlayerError(error: PlaybackException) {
                                message.text = "Ошибка воспроизведения: ${error.errorCodeName}\nПроверьте работу Ace Stream Engine."
                                message.visibility = View.VISIBLE
                            }
                            override fun onPlaybackStateChanged(playbackState: Int) {
                                if (playbackState == Player.STATE_READY) message.visibility = View.GONE
                            }
                        })
                        exo.setMediaItem(MediaItem.fromUri(streamUrl))
                        exo.prepare()
                        exo.playWhenReady = true
                    }
                }
            } catch (_: Exception) {
                runOnUiThread {
                    message.text = "Ace Stream Engine не найден.\n\nУстановите и запустите Ace Stream отдельно, затем вернитесь в ARNIX IPTV."
                }
            }
        }.start()
    }

    override fun onStop() {
        super.onStop()
        player?.release()
        player = null
    }
}
