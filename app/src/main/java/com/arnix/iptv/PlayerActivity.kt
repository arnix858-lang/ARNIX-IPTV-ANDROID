package com.arnix.iptv

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean

class PlayerActivity : Activity() {
    private var player: ExoPlayer? = null
    private lateinit var message: TextView
    private val monitorActive = AtomicBoolean(false)
    @Volatile private var destroyed = false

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
            try {
                val health = request("http://127.0.0.1:6878/healthz", 5000)
                if (health.first !in 200..299) error("Outpace недоступен: HTTP ${health.first}")
                val networks = request("http://127.0.0.1:6878/networks", 5000)
                if (networks.first !in 200..299 || !networks.second.contains("\"ace\"")) {
                    error("Outpace не сообщил сеть Ace. Ответ: ${networks.second}")
                }

                // Outpace native HLS endpoint; Media3 HLS module handles playlist and TS segments.
                val streamUrl = "http://127.0.0.1:6878/streams/ace/ih:$infohash.m3u8"
                runOnUiThread {
                    message.text = "Запрашиваем HLS-поток…\nOutpace может собирать первые сегменты до 45 секунд."
                    val httpFactory = DefaultHttpDataSource.Factory()
                        .setConnectTimeoutMs(60000)
                        .setReadTimeoutMs(60000)
                        .setAllowCrossProtocolRedirects(true)
                    val mediaSourceFactory = DefaultMediaSourceFactory(
                        DefaultDataSource.Factory(this, httpFactory)
                    )
                    player = ExoPlayer.Builder(this)
                        .setMediaSourceFactory(mediaSourceFactory)
                        .build().also { exo ->
                            playerView.player = exo
                            exo.addListener(object : Player.Listener {
                                override fun onPlayerError(error: PlaybackException) {
                                    message.text = "Ошибка плеера: ${error.errorCodeName}\nПроверьте доступность HLS-потока в Outpace."
                                    message.visibility = View.VISIBLE
                                }
                                override fun onPlaybackStateChanged(playbackState: Int) {
                                    if (playbackState == Player.STATE_READY) message.visibility = View.GONE
                                    if (playbackState == Player.STATE_BUFFERING) {
                                        message.text = "Буферизация HLS-потока…"
                                        message.visibility = View.VISIBLE
                                    }
                                }
                            })
                            val item = MediaItem.Builder()
                                .setUri(streamUrl)
                                .setMimeType(MimeTypes.APPLICATION_M3U8)
                                .build()
                            exo.setMediaItem(item)
                            exo.prepare()
                            exo.playWhenReady = true
                        }
                    monitorStream(infohash)
                }
            } catch (e: Exception) {
                runOnUiThread {
                    message.text = "Не удалось подключиться к Outpace.\n\n${e.message ?: "Проверьте, что Outpace запущен."}"
                }
            }
        }.start()
    }

    private fun monitorStream(infohash: String) {
        if (!monitorActive.compareAndSet(false, true)) return
        Thread {
            val statusUrl = "http://127.0.0.1:6878/streams/ace/ih:$infohash/status"
            var attempts = 0
            while (!destroyed && attempts < 90) {
                attempts++
                try {
                    val (code, body) = request(statusUrl, 4000)
                    if (code == 200) {
                        val json = JSONObject(body)
                        val phase = json.optString("phase", "unknown")
                        val peers = json.optInt("peers", 0)
                        val error = json.optJSONObject("error")
                        val stalled = json.optBoolean("stalled", false)
                        val bitrate = json.optLong("bitrate", 0L)
                        val detail = when {
                            error != null -> "Outpace: ${error.optString("code")}\n${error.optString("message")}"
                            phase == "resolving" -> "Outpace ищет описание потока…"
                            phase == "connecting" -> "Подключение к пирам…\nПиров: $peers"
                            phase == "buffering" -> "Пиры найдены: $peers\nОжидание видеоданных…"
                            phase == "playing" && stalled -> "Поток остановился: видеоданные не поступают. Пиров: $peers"
                            phase == "playing" -> "Поток работает • пиров: $peers • ${bitrate / 1000} Кбит/с"
                            phase == "ended" -> "Поток завершился: ${json.optString("reason")}"
                            phase == "failed" -> "Outpace не смог запустить поток."
                            else -> "Состояние Outpace: $phase"
                        }
                        runOnUiThread {
                            if (!destroyed && player?.playbackState != Player.STATE_READY) {
                                message.text = detail
                                message.visibility = View.VISIBLE
                            }
                        }
                        if (phase == "failed" || phase == "ended") break
                    } else if (code == 404) {
                        runOnUiThread {
                            if (!destroyed && player?.playbackState != Player.STATE_READY) {
                                message.text = "Outpace пока не создал сессию потока. Проверьте Infohash и доступность канала."
                                message.visibility = View.VISIBLE
                            }
                        }
                    }
                } catch (_: Exception) {
                    // Status monitoring must not interrupt playback.
                }
                try { Thread.sleep(2000) } catch (_: InterruptedException) { break }
            }
            monitorActive.set(false)
        }.start()
    }

    private fun request(address: String, timeout: Int): Pair<Int, String> {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            connectTimeout = timeout
            readTimeout = timeout
            requestMethod = "GET"
            setRequestProperty("Accept", "application/json, text/plain, */*")
        }
        return try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            Pair(code, stream?.bufferedReader()?.use { it.readText() }.orEmpty())
        } finally {
            connection.disconnect()
        }
    }

    override fun onStop() {
        super.onStop()
        player?.release()
        player = null
    }

    override fun onDestroy() {
        destroyed = true
        super.onDestroy()
    }
}
