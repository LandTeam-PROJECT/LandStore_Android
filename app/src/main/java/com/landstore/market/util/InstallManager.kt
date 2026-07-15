package com.landstore.market.util

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.ContextCompat
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Скачивает APK потоково (с прогрессом) и ставит его через PackageInstaller —
 * без перехода в "Диспетчер файлов"/просмотрщик APK: система один раз
 * показывает стандартный диалог подтверждения установки поверх нашего
 * экрана, и мы получаем колбэк об успехе/ошибке прямо в приложении.
 * После успешной установки временный .apk удаляется.
 *
 * Каждый вызов [start] — это одноразовый объект, используй новый InstallManager
 * на каждую установку (так проще отслеживать состояние конкретной кнопки).
 */
class InstallManager(context: Context, private val listener: Listener) {

    interface Listener {
        /** 0..100, либо -1 если сервер не прислал Content-Length (индикатор неопределённый) */
        fun onProgress(percent: Int)
        fun onInstalling()
        fun onSuccess()
        fun onError(message: String)
        /** Нужно разрешение "Установка неизвестных приложений" — покажи Settings-интент пользователю */
        fun onNeedPermission(settingsIntent: Intent)
    }

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    @Volatile private var cancelled = false
    private var tempFile: File? = null
    private var receiver: BroadcastReceiver? = null

    fun start(url: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !appContext.packageManager.canRequestPackageInstalls()
        ) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${appContext.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            listener.onNeedPermission(settingsIntent)
            return
        }
        Thread({ downloadThenInstall(url) }, "landstore-install").start()
    }

    fun cancel() {
        cancelled = true
    }

    private fun downloadThenInstall(url: String) {
        val file = File(appContext.cacheDir, "install_${System.currentTimeMillis()}.apk")
        tempFile = file
        try {
            val request = Request.Builder().url(url).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                val body = response.body ?: throw IOException("Пустой ответ сервера")
                val total = body.contentLength()

                body.byteStream().use { input ->
                    FileOutputStream(file).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var readTotal = 0L
                        var lastPercent = -1
                        while (!cancelled) {
                            val n = input.read(buffer)
                            if (n == -1) break
                            output.write(buffer, 0, n)
                            readTotal += n
                            val percent = if (total > 0) ((readTotal * 100) / total).toInt() else -1
                            if (percent != lastPercent) {
                                lastPercent = percent
                                postProgress(percent)
                            }
                        }
                    }
                }
            }
            if (cancelled) {
                file.delete()
                return
            }
            postInstalling()
            installViaPackageInstaller(file)
        } catch (e: Exception) {
            file.delete()
            if (!cancelled) postError(e.message ?: "Ошибка загрузки")
        }
    }

    private fun installViaPackageInstaller(file: File) {
        try {
            val packageInstaller = appContext.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            val sessionId = packageInstaller.createSession(params)
            val session = packageInstaller.openSession(sessionId)

            session.use { s ->
                file.inputStream().use { input ->
                    s.openWrite("landstore_apk", 0, file.length()).use { output ->
                        input.copyTo(output)
                        s.fsync(output)
                    }
                }

                val action = "${appContext.packageName}.INSTALL_STATUS_$sessionId"
                receiver = object : BroadcastReceiver() {
                    override fun onReceive(ctx: Context, intent: Intent) {
                        val status = intent.getIntExtra(
                            PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE
                        )
                        when (status) {
                            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                                val confirmIntent = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                                confirmIntent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                try {
                                    confirmIntent?.let { appContext.startActivity(it) }
                                } catch (e: Exception) {
                                    finish(ctx, false, "Не удалось показать диалог установки")
                                }
                            }
                            PackageInstaller.STATUS_SUCCESS -> finish(ctx, true, null)
                            else -> {
                                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                                finish(ctx, false, msg ?: "Ошибка установки")
                            }
                        }
                    }

                    private fun finish(ctx: Context, success: Boolean, error: String?) {
                        try {
                            ctx.unregisterReceiver(this)
                        } catch (_: IllegalArgumentException) {
                        }
                        file.delete()
                        if (success) postSuccess() else postError(error ?: "Ошибка установки")
                    }
                }
                ContextCompat.registerReceiver(
                    appContext, receiver, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED
                )

                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
                val pendingIntent = PendingIntent.getBroadcast(
                    appContext, sessionId, Intent(action).setPackage(appContext.packageName), flags
                )
                s.commit(pendingIntent.intentSender)
            }
        } catch (e: Exception) {
            file.delete()
            postError(e.message ?: "Не удалось запустить установку")
        }
    }

    private fun postProgress(percent: Int) = mainHandler.post { listener.onProgress(percent) }
    private fun postInstalling() = mainHandler.post { listener.onInstalling() }
    private fun postSuccess() = mainHandler.post { listener.onSuccess() }
    private fun postError(message: String) = mainHandler.post { listener.onError(message) }
}
