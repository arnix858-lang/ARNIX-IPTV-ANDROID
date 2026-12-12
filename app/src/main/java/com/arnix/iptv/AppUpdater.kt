package com.arnix.iptv

import android.app.Activity
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class AppUpdater(private val activity: Activity) {
    private val executor = Executors.newSingleThreadExecutor()
    private val downloadManager = activity.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    private var downloadId = -1L
    private var registered = false

    private val downloadReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L) != downloadId) return
            val query = DownloadManager.Query().setFilterById(downloadId)
            downloadManager.query(query).use { cursor ->
                if (!cursor.moveToFirst()) {
                    setStatus("Не удалось проверить загруженное обновление")
                    return
                }
                val statusColumn = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                val status = if (statusColumn >= 0) cursor.getInt(statusColumn) else -1
                if (status == DownloadManager.STATUS_SUCCESSFUL) {
                    val apkUri = downloadManager.getUriForDownloadedFile(downloadId)
                    if (apkUri == null) {
                        setStatus("Файл обновления не найден")
                    } else {
                        setStatus("Загрузка завершена. Открываем установщик…")
                        installApk(apkUri)
                    }
                } else {
                    val reasonColumn = cursor.getColumnIndex(DownloadManager.COLUMN_REASON)
                    val reason = if (reasonColumn >= 0) cursor.getInt(reasonColumn) else 0
                    setStatus("Ошибка загрузки обновления (код $reason)")
                }
            }
        }
    }

    fun register() {
        if (!registered) {
            ContextCompat.registerReceiver(
                activity,
                downloadReceiver,
                IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            registered = true
        }
    }

    fun checkForUpdates(statusView: android.widget.TextView) {
        statusView.text = "Проверяем наличие обновлений…"
        executor.execute {
            try {
                val connection = (URL("https://raw.githubusercontent.com/arnix858-lang/ARNIX-IPTV-ANDROID/main/update.json")
                    .openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15000
                    readTimeout = 15000
                    setRequestProperty("User-Agent", "ARNIX-IPTV-Android")
                }
                val manifest = connection.inputStream.bufferedReader().use { it.readText() }
                connection.disconnect()
                val update = JSONObject(manifest)
                val latestCode = update.getInt("versionCode")
                val latestName = update.optString("versionName", latestCode.toString())
                val apkUrl = update.getString("apkUrl")
                val changelog = update.optString("changelog", "Исправления и улучшения")
                val currentCode = if (Build.VERSION.SDK_INT >= 28) {
                    activity.packageManager.getPackageInfo(activity.packageName, 0).longVersionCode.toInt()
                } else {
                    @Suppress("DEPRECATION")
                    activity.packageManager.getPackageInfo(activity.packageName, 0).versionCode
                }
                activity.runOnUiThread {
                    if (latestCode <= currentCode) {
                        statusView.text = "У Вас установлена последняя версия"
                    } else if (Build.VERSION.SDK_INT >= 26 && !activity.packageManager.canRequestPackageInstalls()) {
                        statusView.text = "Разрешите установку обновлений и нажмите «Проверить обновления» ещё раз"
                        val settingsIntent = Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:${activity.packageName}")
                        )
                        activity.startActivity(settingsIntent)
                    } else {
                        statusView.text = "Доступна версия $latestName. $changelog"
                        startDownload(apkUrl, latestName, statusView)
                    }
                }
            } catch (e: Exception) {
                activity.runOnUiThread { statusView.text = "Не удалось проверить обновления: ${e.message}" }
            }
        }
    }

    private fun startDownload(apkUrl: String, versionName: String, statusView: android.widget.TextView) {
        try {
            val request = DownloadManager.Request(Uri.parse(apkUrl))
                .setTitle("ARNIX IPTV — обновление $versionName")
                .setDescription("Загрузка обновления приложения")
                .setMimeType("application/vnd.android.package-archive")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(true)
                .setDestinationInExternalFilesDir(activity, Environment.DIRECTORY_DOWNLOADS, "arnix-iptv-update.apk")
            downloadId = downloadManager.enqueue(request)
            statusView.text = "Загружаем обновление $versionName… После загрузки откроется установщик Android."
        } catch (e: Exception) {
            statusView.text = "Не удалось начать загрузку: ${e.message}"
        }
    }

    private fun installApk(uri: Uri) {
        try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            activity.startActivity(intent)
        } catch (e: Exception) {
            setStatus("Не удалось открыть установщик: ${e.message}")
        }
    }

    private fun setStatus(message: String) {
        activity.runOnUiThread {
            val id = activity.resources.getIdentifier("arnix_update_status", "id", activity.packageName)
            val view = if (id != 0) activity.findViewById<android.view.View>(id) as? android.widget.TextView else null
            view?.text = message
        }
    }

    fun release() {
        if (registered) {
            try { activity.unregisterReceiver(downloadReceiver) } catch (_: Exception) {}
            registered = false
        }
        executor.shutdown()
    }
}
