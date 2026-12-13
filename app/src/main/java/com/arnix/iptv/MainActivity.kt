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
import org.json.JSONArray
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
            text = "ARNIX IPTV  •  OUTPACE"
            textSize = 25f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 4, 0, 12)
        }
        status = TextView(this).apply {
            text = "Запустите Outpace и включите поиск каналов в настройках движка"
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

        // Automatically check for a newer signed release on every app launch.
        updater.checkForUpdates(status)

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
        status.text = "Ищем «$term» через Outpace…"
        executor.execute {
            var connection: HttpURLConnection? = null
            try {
                val encoded = URLEncoder.encode(term, "UTF-8")
                val endpoint = "http://127.0.0.1:6878/search?query=$encoded&page=0&page_size=100"
                connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 7000
                    readTimeout = 15000
                    requestMethod = "GET"
                    setRequestProperty("Accept", "application/json")
                }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code == 404) {
                    throw IllegalStateException("Поиск отключён. В Outpace включите Search / AceStream services и перезапустите движок.")
                }
                if (code == 429) throw IllegalStateException("Поиск временно ограничен. Подождите 30 секунд.")
                if (code !in 200..299) throw IllegalStateException("Outpace ответил HTTP $code: $response")

                val json = JSONObject(response)
                val errorText = json.optString("error", "")
                if (errorText.isNotBlank() && errorText != "null") {
                    throw IllegalStateException("Ошибка Outpace Search: $errorText")
                }
                val result = json.optJSONObject("result")
                    ?: throw IllegalStateException("Outpace вернул пустой результат")
                val results = result.optJSONArray("results")
                    ?: throw IllegalStateException("В ответе Outpace нет списка результатов")
                val found = parseChannels(results)

                runOnUiThread {
                    channels.clear()
                    channels.addAll(found.distinctBy { it.infohash })
                    adapter.clear()
                    adapter.addAll(channels.map {
                        val quality = if (it.availability >= 0.8) "● Хорошая доступность" else "● Доступность неизвестна/низкая"
                        val speed = if (it.bitrate > 0) " • ${it.bitrate / 1000} Кбит/с" else ""
                        "${it.name}\n$quality$speed\n${it.category}"
                    })
                    adapter.notifyDataSetChanged()
                    status.text = if (channels.isEmpty()) {
                        "По запросу «$term» результатов нет. Попробуйте другое название."
                    } else {
                        "Outpace: найдено каналов: ${channels.size}. Нажмите для просмотра."
                    }
                }
            } catch (e: Exception) {
                val message = when (e) {
                    is java.net.ConnectException, is java.net.UnknownHostException ->
                        "Outpace не запущен. Установите Outpace для Android и запустите движок."
                    is java.net.SocketTimeoutException ->
                        "Outpace не ответил вовремя. Проверьте подключение к интернету."
                    else -> e.message ?: "Проверьте, что Outpace запущен."
                }
                runOnUiThread { status.text = "Ошибка поиска: $message" }
            } finally {
                connection?.disconnect()
            }
        }
    }

    private fun parseChannels(results: JSONArray): List<TvChannel> {
        val found = mutableListOf<TvChannel>()
        for (i in 0 until results.length()) {
            val row = results.optJSONObject(i) ?: continue
            val groupedItems = row.optJSONArray("items")
            if (groupedItems != null) {
                val channelName = row.optString("name", "Канал")
                for (j in 0 until groupedItems.length()) {
                    val item = groupedItems.optJSONObject(j) ?: continue
                    addChannel(found, item, channelName)
                }
            } else {
                addChannel(found, row, row.optString("name", "Канал"))
            }
        }
        return found
    }

    private fun addChannel(target: MutableList<TvChannel>, item: JSONObject, fallbackName: String) {
        if (item.optBoolean("disabled", false)) return
        val hash = item.optString("infohash", "").trim()
        if (hash.isBlank()) return
        val name = item.optString("name", fallbackName).ifBlank { fallbackName }
        val categories = item.optJSONArray("categories")
        val category = if (categories != null && categories.length() > 0) {
            categories.optString(0, "Без категории")
        } else {
            "Без категории"
        }
        target.add(
            TvChannel(
                name = name,
                infohash = hash,
                availability = item.optDouble("availability", 0.0),
                bitrate = item.optLong("bitrate", 0L),
                category = category
            )
        )
    }

    override fun onDestroy() {
        if (::updater.isInitialized) updater.release()
        executor.shutdownNow()
        super.onDestroy()
    }
}
