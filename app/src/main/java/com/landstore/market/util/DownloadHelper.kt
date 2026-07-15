package com.landstore.market.util

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Environment
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File

/**
 * Скачивает APK через системный DownloadManager (поддерживается с API 9,
 * т.е. закрывает и Android 2.3+; для настоящего 1.6 в legacy-сборке
 * нужен ручной стрим через HttpURLConnection, см. README).
 */
object DownloadHelper {

    fun downloadApk(context: Context, url: String, appName: String, versionName: String) {
        val fileName = "${appName}_$versionName.apk".replace(" ", "_")
        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle(appName)
            .setDescription("Загрузка версии $versionName")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, fileName)
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(true)

        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val downloadId = manager.enqueue(request)

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1)
                if (id == downloadId) {
                    val file = File(
                        context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
                        fileName
                    )
                    installApk(context, file)
                    context.unregisterReceiver(this)
                }
            }
        }
        // ContextCompat сам подставит нужный флаг: на Android 13+ (API 33+) системе
        // обязательно нужно явно указать RECEIVER_NOT_EXPORTED, иначе будет краш;
        // на более старых версиях (вплоть до API 21) флаг просто игнорируется.
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    private fun installApk(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(
            context, "${context.packageName}.fileprovider", file
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    }
}
