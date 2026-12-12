package com.arnix.iptv

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView

data class TvChannel(val name: String, val url: String, val group: String = "Все каналы")

class MainActivity : Activity() {
    private val channels = mutableListOf<TvChannel>()
    private lateinit var list: ListView
    private lateinit var status: TextView
    private val openPlaylist = 701
    private lateinit var updater: AppUpdater

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 18, 24, 12)
            setBackgroundColor(0xFF10141D.toInt())
        }
        val header = TextView(this).apply {
            text = "ARNIX IPTV"; textSize = 28f
            setTextColor(0xFFFFFFFF.toInt()); gravity = Gravity.CENTER_VERTICAL
        }
        status = TextView(this).apply {
            text = "Загрузите свой плейлист M3U"; textSize = 15f
            setTextColor(0xFFB8C2D8.toInt())
        }
        updater = AppUpdater(this)
        updater.register()
        val update = Button(this).apply {
            text = "ПРОВЕРИТЬ ОБНОВЛЕНИЯ"
            setOnClickListener { updater.checkForUpdates(status) }
        }
        val open = Button(this).apply {
            text = "ОТКРЫТЬ ПЛЕЙЛИСТ"
            setOnClickListener {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE); type = "*/*"
                }
                startActivityForResult(intent, openPlaylist)
            }
        }
        list = ListView(this).apply { dividerHeight = 1; setBackgroundColor(0xFF171E2A.toInt()) }
        root.addView(header); root.addView(status); root.addView(update); root.addView(open)
        root.addView(list, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        list.setOnItemClickListener { _, _, position, _ ->
            val channel = channels[position]
            startActivity(Intent(this, PlayerActivity::class.java).apply {
                putExtra("name", channel.name); putExtra("url", channel.url)
            })
        }
    }

    override fun onDestroy() {
        if (::updater.isInitialized) updater.release()
        super.onDestroy()
    }

    @Deprecated("Legacy document picker callback")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == openPlaylist && resultCode == RESULT_OK) {
            data?.data?.let { uri ->
                try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
                loadPlaylist(uri)
            }
        }
    }

    private fun loadPlaylist(uri: Uri) {
        try {
            val text = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: error("Не удалось открыть файл")
            channels.clear()
            var name = "Канал"
            var group = "Все каналы"
            text.lineSequence().forEach { raw ->
                val line = raw.trim()
                when {
                    line.startsWith("#EXTINF", true) -> {
                        name = line.substringAfterLast(",").trim().ifBlank { "Канал" }
                        group = Regex("group-title=\\\"([^\\\"]*)\\\"").find(line)?.groupValues?.get(1) ?: "Все каналы"
                    }
                    line.isNotBlank() && !line.startsWith("#") &&
                        (line.startsWith("http://") || line.startsWith("https://")) ->
                        channels.add(TvChannel(name, line, group))
                }
            }
            list.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1,
                channels.mapIndexed { i, channel -> "${i + 1}. ${channel.name}\n${channel.group}" })
            status.text = "Загружено каналов: ${channels.size}"
        } catch (e: Exception) { status.text = "Ошибка плейлиста: ${e.message}" }
    }
}
