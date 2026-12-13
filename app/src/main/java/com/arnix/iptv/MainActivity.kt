package com.arnix.iptv

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URLEncoder
import java.net.URL
import java.util.concurrent.Executors

data class TvChannel(
    val name: String,
    val infohash: String,
    val availability: Double,
    val bitrate: Long,
    val category: String
)

class MainActivity : Activity() {
    private val executor = Executors.newSingleThreadExecutor()
    private val channels = mutableListOf<TvChannel>()
    private lateinit var list: ListView
    private lateinit var status: TextView
    private lateinit var query: EditText
    private lateinit var adapter: ArrayAdapter<String>
    private lateinit var updater: AppUpdater

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 16, 22, 12)
            setBackgroundColor(0xFF10141D.toInt())
        }
        val header = TextView(this).apply {
            text = "ARNIX IPTV  •  ACE STREAM"
            textSize = 25f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 4, 0, 12)
        }
        status = TextView(this).apply {
            text = "Поиск каналов Ace Stream"
            textSize = 14f
            setTextColor(0xFFB8C2D8.toInt())
            setPadding(0, 0, 0, 10)
        }
        query = EditText(this).apply {
            hint = "Название канала"
            setSingleLine(true)
            maxLines = 1
            textSize = 16f
            setTextColor(0xFFFFFFFF.toInt())
            setHintTextColor(0xFF8994A8.toInt())
            setPadding(14, 8, 14, 8)
            setBackgroundColor(0xFF202938.toInt())
        }
        val search = Button(this).apply {
            text = "ИСКАТЬ КАНАЛЫ"
            setOnClickListener { searchChannels() }
        }
        val update = Button(this).apply {
            text = "ПРОВЕРИТЬ ОБНОВЛЕНИЯ"
            setOnClickListener { updater.checkForUpdates(status) }
        }
        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, mutableListOf())
        list = ListView(this).apply {
            dividerHeight = 1
            setBackgroundColor(0xFF171E2A.toInt())
            this.adapter = this@MainActivity.adapter
        }
        updater = AppUpdater(this)
        updater.register()

        root.addView(header)
        root.addView(status)
        root.addView(query, LinearLayout.LayoutParams(-1, -2))
        root.addView(search)
        root.addView(update)
        root.addView(list, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)

        list.setOnItemClickListener { _, _, position, _ ->
            val channel = channels[position]
            startActivity(Intent(this, PlayerActivity::class.java).apply {
                putExtra("name", channel.name)
                putExtra("infohash", channel.infohash)
            })
        }
    }

    private fun searchChannels() {
        val term = query.text.toString().trim()
        if (term.isBlank()) {
            status.text = "Введите название канала"
            return
        }
        status.text = "Ищем «$term» в Ace Stream Search…"
        executor.execute {
            try {
                val encoded = URLEncoder.encode(term, "UTF-8")
                val endpoint = "https://search.acestream.net/?method=search&api_version=1&api_key=test_api_key&query=$encoded&page=0&page_size=100"
                val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15000
                    readTimeout = 20000
                    requestMethod = "GET"
                    setRequestProperty("Accept", "application/json")
                }
                val response = connection.inputStream.bufferedReader().use { it.readText() }
                connection.disconnect()
                val json = JSONObject(response)
                val errorText = json.optString("error", "")
                if (errorText.isNotBlank() && errorText != "null") throw IllegalStateException(errorText)
                val results = json.optJSONObject("result")?.optJSONArray("results")
                    ?: error("Сервис не вернул список результатов")
                val found = mutableListOf<TvChannel>()
                for (i in 0 until results.length()) {
                    val item = results.optJSONObject(i) ?: continue
                    val name = item.optString("name", "Канал Ace Stream")
                    val hash = item.optString("infohash", "")
                    if (hash.isBlank()) continue
                    val categories = item.optJSONArray("categories")
                    val category = if (categories != null && categories.length() > 0) categories.optString(0) else "Без категории"
                    found.add(
                        TvChannel(
                            name = name,
                            infohash = hash,
                            availability = item.optDouble("availability", 0.0),
                            bitrate = item.optLong("bitrate", 0L),
                            category = category
                        )
                    )
                }
                runOnUiThread {
                    channels.clear()
                    channels.addAll(found)
                    adapter.clear()
                    adapter.addAll(found.map {
                        val quality = if (it.availability >= 0.8) "● Доступен" else "● Низкая доступность"
                        val speed = if (it.bitrate > 0) " • ${it.bitrate / 1000} Кбит/с" else ""
                        "${it.name}\n$quality$speed\n${it.category}"
                    })
                    adapter.notifyDataSetChanged()
                    status.text = "Найдено каналов: ${found.size}. Нажмите на канал для просмотра."
                }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Ошибка поиска: ${e.message ?: "проверьте интернет"}" }
            }
        }
    }

    override fun onDestroy() {
        if (::updater.isInitialized) updater.release()
        executor.shutdownNow()
        super.onDestroy()
    }
}
