package com.landstore.market

import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import coil.load
import com.landstore.market.model.AppVersion
import com.landstore.market.network.ApiClient
import com.landstore.market.util.AppInstallStatus
import com.landstore.market.util.InstallButtonController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AppDetailActivity : AppCompatActivity() {

    private val scope = CoroutineScope(Dispatchers.Main)
    private var packageName: String = ""
    private var loadedVersions: List<AppVersion> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_app_detail)

        val appId = intent.getIntExtra("app_id", -1)
        val appName = intent.getStringExtra("app_name") ?: "App"

        val toolbar = findViewById<Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title = appName

        val iconView = findViewById<ImageView>(R.id.imageAppIconLarge)
        val metaView = findViewById<TextView>(R.id.textAppMeta)
        val descriptionView = findViewById<TextView>(R.id.textAppDescription)
        val installButton = findViewById<Button>(R.id.buttonInstallMain)
        val installProgress = findViewById<ProgressBar>(R.id.progressInstallMain)
        val container = findViewById<LinearLayout>(R.id.versionsContainer)

        val mainController = InstallButtonController(
            context = this,
            button = installButton,
            progressBar = installProgress,
            onOpen = { AppInstallStatus.launch(this, packageName) }
        )
        installButton.text = getString(R.string.preparing)
        installButton.isEnabled = false

        // Шапка: иконка + категория/версия. Не критично для функциональности —
        // если упадёт, просто не покажем описание, список версий всё равно загрузится.
        scope.launch {
            try {
                val app = ApiClient.fetchAppDetail(appId)
                packageName = app.packageName
                metaView.text = "${app.category}  ·  Android ${app.minAndroidVersion}+"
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
            refreshMainButton(installButton, mainController)
        }

        scope.launch {
            try {
                val versions = ApiClient.fetchVersions(appId)
                loadedVersions = versions
                refreshMainButton(installButton, mainController)

                versions.forEach { v -> container.addView(buildVersionRow(container, appName, v)) }
            } catch (e: Exception) {
                val errorView = TextView(this@AppDetailActivity)
                errorView.text = getString(R.string.versions_load_error)
                container.addView(errorView)
            }
        }
    }

    private fun refreshMainButton(button: Button, controller: InstallButtonController) {
        if (packageName.isNotBlank() && AppInstallStatus.isInstalled(this, packageName)) {
            controller.showOpen()
            return
        }
        val best = AppInstallStatus.pickBestCompatible(loadedVersions)
        if (loadedVersions.isEmpty()) return
        if (best == null) {
            button.text = getString(R.string.no_compatible_version)
            button.isEnabled = false
            button.alpha = 0.5f
            return
        }
        button.isEnabled = true
        button.alpha = 1f
        button.text = getString(R.string.install)
        button.setOnClickListener { controller.startInstall(best.apkUrl) }
    }

    private fun buildVersionRow(container: LinearLayout, appName: String, v: AppVersion): View {
        val row = LayoutInflater.from(this).inflate(R.layout.item_version, container, false)

        val nameView = row.findViewById<TextView>(R.id.textVersionName)
        val incompatibleView = row.findViewById<TextView>(R.id.textIncompatible)
        val downloadBtn = row.findViewById<Button>(R.id.buttonDownload)
        val progressBar = row.findViewById<ProgressBar>(R.id.progressDownload)

        nameView.text = "v${v.versionName}  ·  min SDK ${v.minSdk}"
        row.findViewById<TextView>(R.id.textChangelog).text = v.changelog

        val controller = InstallButtonController(
            context = this,
            button = downloadBtn,
            progressBar = progressBar,
            onOpen = { AppInstallStatus.launch(this, packageName) }
        )

        val isCompatible = v.minSdk <= Build.VERSION.SDK_INT
        if (isCompatible) {
            incompatibleView.visibility = View.GONE
            controller.showInstall()
            downloadBtn.setOnClickListener { controller.startInstall(v.apkUrl) }
        } else {
            incompatibleView.visibility = View.VISIBLE
            incompatibleView.text = getString(R.string.incompatible_version, Build.VERSION.SDK_INT)
            controller.showUnsupported()
        }

        return row
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressedDispatcher.onBackPressed()
        return true
    }
}
