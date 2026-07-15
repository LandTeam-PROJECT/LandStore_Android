package com.landstore.market

import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import coil.load
import com.landstore.market.network.ApiClient
import com.landstore.market.util.DownloadHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AppDetailActivity : AppCompatActivity() {

    private val scope = CoroutineScope(Dispatchers.Main)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_app_detail)

        val appId = intent.getIntExtra("app_id", -1)
        val appName = intent.getStringExtra("app_name") ?: "App"

        // Toolbar с кнопкой "назад" вместо системного NoActionBar-теста
        val toolbar = findViewById<Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title = appName

        val iconView = findViewById<ImageView>(R.id.imageAppIconLarge)
        val descriptionView = findViewById<TextView>(R.id.textAppDescription)
        val container = findViewById<LinearLayout>(R.id.versionsContainer)

        // Шапка: иконка + описание. Не критично для функциональности — если
        // упадёт, просто не покажем шапку, список версий всё равно загрузится.
        scope.launch {
            try {
                val app = ApiClient.fetchAppDetail(appId)
                descriptionView.text = app.description.ifBlank { "" }
                if (app.iconUrl.isNotBlank()) {
                    iconView.load(app.iconUrl) {
                        placeholder(R.drawable.ic_launcher)
                        error(R.drawable.ic_launcher)
                        crossfade(true)
                    }
                } else {
                    iconView.setImageResource(R.drawable.ic_launcher)
                }
            } catch (e: Exception) {
                iconView.setImageResource(R.drawable.ic_launcher)
            }
        }

        scope.launch {
            try {
                val versions = ApiClient.fetchVersions(appId)
                versions.forEach { v ->
                    val row = LayoutInflater.from(this@AppDetailActivity)
                        .inflate(R.layout.item_version, container, false)

                    val nameView = row.findViewById<TextView>(R.id.textVersionName)
                    val incompatibleView = row.findViewById<TextView>(R.id.textIncompatible)
                    val downloadBtn = row.findViewById<Button>(R.id.buttonDownload)

                    nameView.text = "v${v.versionName}  (min SDK ${v.minSdk})"

                    // Проверка совместимости: если версии приложения нужен SDK
                    // выше, чем у текущего устройства — блокируем скачивание
                    // и подсвечиваем версию красным, а не даём скачать
                    // заведомо неустанавливаемый APK.
                    val isCompatible = v.minSdk <= Build.VERSION.SDK_INT
                    if (isCompatible) {
                        nameView.setTextColor(0xFF212121.toInt())
                        incompatibleView.visibility = View.GONE
                        downloadBtn.isEnabled = true
                        downloadBtn.alpha = 1.0f
                        downloadBtn.text = getString(R.string.download)
                        downloadBtn.setOnClickListener {
                            DownloadHelper.downloadApk(
                                this@AppDetailActivity, v.apkUrl, appName, v.versionName
                            )
                        }
                    } else {
                        nameView.setTextColor(0xFFD32F2F.toInt())
                        incompatibleView.visibility = View.VISIBLE
                        incompatibleView.text = getString(
                            R.string.incompatible_version, Build.VERSION.SDK_INT
                        )
                        downloadBtn.isEnabled = false
                        downloadBtn.alpha = 0.4f
                        downloadBtn.text = getString(R.string.not_supported)
                        downloadBtn.setOnClickListener(null)
                    }

                    row.findViewById<TextView>(R.id.textChangelog).text = v.changelog

                    container.addView(row)
                }
            } catch (e: Exception) {
                val errorView = TextView(this@AppDetailActivity)
                errorView.text = getString(R.string.versions_load_error)
                container.addView(errorView)
            }
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressedDispatcher.onBackPressed()
        return true
    }
}
