package com.olegmmg.appstore

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.olegmmg.appstore.network.ApiClient
import com.olegmmg.appstore.util.DownloadHelper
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
        title = appName

        val container = findViewById<LinearLayout>(R.id.versionsContainer)

        scope.launch {
            try {
                val versions = ApiClient.fetchVersions(appId)
                versions.forEach { v ->
                    val row = LayoutInflater.from(this@AppDetailActivity)
                        .inflate(R.layout.item_version, container, false)
                    row.findViewById<TextView>(R.id.textVersionName).text =
                        "v${v.versionName}  (min SDK ${v.minSdk})"
                    row.findViewById<TextView>(R.id.textChangelog).text = v.changelog
                    row.findViewById<Button>(R.id.buttonDownload).setOnClickListener {
                        DownloadHelper.downloadApk(
                            this@AppDetailActivity, v.apkUrl, appName, v.versionName
                        )
                    }
                    container.addView(row)
                }
            } catch (e: Exception) {
                val errorView = TextView(this@AppDetailActivity)
                errorView.text = "Не удалось загрузить список версий"
                container.addView(errorView)
            }
        }
    }
}
