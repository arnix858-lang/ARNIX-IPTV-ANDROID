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
import org.json.JSONObject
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
            text = "Подключение к Outpace…"
            textSize = 17f
            gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
            setBackgroundColor(0xCC10141D.toInt())
            setPadding(18, 18, 18, 18)
        }
        root.addView(playerView, FrameLayout.LayoutParams(-1, -1))
        root.addView(message, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER))
        setContentView(root)

        val name = intent.getStringExtra("name") ?: "ARNIX IPTV"
        val infohash = intent.getStringExtra("infohash")?.trim()?.lowercase() ?: ""
        if (!infohash.matches(Regex("^[a-f0-9]{40}$"))) {
            message.text = "Некорректный Infohash канала"
            return
        }
        message.text = "Канал: $name\nПроверяем Outpace…"

        Thread {
            var check: HttpURLConnection? = null
            try {
                check = (URL("http://127.0.0.1:6878/healthz").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 5000
                    requestMethod = "GET"
                }
                val code = check.responseCode
                val health = (if (code in 200..299) check.inputStream else check.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code !in 200..299) throw IllegalStateException("Outpace недоступен: HTTP $code $health")
                
                // Outpace native API expects an explicit ih: selector for a swarm hash.
                // A bare 40-character value is interpreted as an AceStream content ID.
                val streamUrl = "http://127.0.0.1:6878/streams/ace/ih:$infohash.m3u8"
                runOnUiThread {
                    message.text = "Загрузка потока…\nOutpace подключается к источникам."
                    player = ExoPlayer.Builder(this).build().also { exo ->
                        playerView.player = exo
                        exo.addListener(object : Player.Listener {
                            override fun onPlayerError(error: PlaybackException) {
                                val codeName = error.errorCodeName
                                message.text = when {
                                    codeName.contains("TIMEOUT") ->
                                        "Outpace не успел получить поток. Это может означать, что сейчас нет доступных пиров или источник не отвечает. Подождите и попробуйте снова.\n\n$codeName"
                                    else ->
                                        "Ошибка воспроизведения: $codeName\nПроверьте доступность канала в Outpace."
                                }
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
            } catch (e: Exception) {
                runOnUiThread {
                    message.text = "Не удалось подключиться к Outpace.\n\n${e.message ?: "Проверьте, что Outpace запущен."}"
                }
            } finally {
                check?.disconnect()
            }
        }.start()
    }

    override fun onStop() {
        super.onStop()
        player?.release()
        player = null
    }
}
