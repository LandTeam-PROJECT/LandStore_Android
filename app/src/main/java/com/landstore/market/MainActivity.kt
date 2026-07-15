package com.landstore.market

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.Spinner
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.landstore.market.adapter.AppListAdapter
import com.landstore.market.model.AppInfo
import com.landstore.market.network.ApiClient
import com.landstore.market.util.AppInstallStatus
import com.landstore.market.util.InstallButtonController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var adapter: AppListAdapter
    private lateinit var spinnerCategory: Spinner
    private lateinit var spinnerVersion: Spinner
    private val scope = CoroutineScope(Dispatchers.Main)

    // Полный список с сервера — фильтры и поиск работают поверх него локально,
    // без лишних запросов к API (простой и предсказуемый вариант).
    private var allApps: List<AppInfo> = emptyList()
    private var searchQuery: String = ""

    private val allCategoriesLabel by lazy { getString(R.string.filter_all_categories) }
    private val versionThresholds: List<Pair<String, Double?>> by lazy {
        // Первый пункт ("Любая версия") -> null = фильтр выключен.
        resources.getStringArray(R.array.android_version_filters).mapIndexed { index, label ->
            label to if (index == 0) null else label.removeSuffix("+").toDoubleOrNull()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val recycler = findViewById<RecyclerView>(R.id.recyclerApps)
        recycler.layoutManager = LinearLayoutManager(this)
        adapter = AppListAdapter(
            emptyList(),
            onClick = { app -> openDetail(app) },
            onInstallClick = { app, holder -> handleQuickInstall(app, holder) }
        )
        recycler.adapter = adapter

        val searchField = findViewById<EditText>(R.id.editSearch)
        searchField.addTextChangedListener(afterChanged = { text ->
            searchQuery = text
            applyFilters()
        })

        spinnerCategory = findViewById(R.id.spinnerCategory)
        spinnerVersion = findViewById(R.id.spinnerVersion)
        setupVersionSpinner()

        loadApps()
    }

    private fun loadApps() {
        scope.launch {
            try {
                allApps = ApiClient.fetchApps()
                setupCategorySpinner()
                applyFilters()
            } catch (e: Exception) {
                Toast.makeText(
                    this@MainActivity, "Не удалось загрузить список приложений", Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun setupCategorySpinner() {
        val categories = mutableListOf(allCategoriesLabel)
        categories += allApps.map { it.category }.filter { it.isNotBlank() }.distinct().sorted()

        spinnerCategory.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_item, categories
        ).also { it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }

        spinnerCategory.onItemSelectedListener = simpleSelectionListener { applyFilters() }
    }

    private fun setupVersionSpinner() {
        spinnerVersion.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_item, versionThresholds.map { it.first }
        ).also { it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }

        spinnerVersion.onItemSelectedListener = simpleSelectionListener { applyFilters() }
    }

    private fun applyFilters() {
        val selectedCategory = (spinnerCategory.selectedItem as? String) ?: allCategoriesLabel
        val minVersionThreshold = versionThresholds.getOrNull(spinnerVersion.selectedItemPosition)?.second

        val filtered = allApps.filter { app ->
            val matchesQuery = searchQuery.isBlank() ||
                app.name.contains(searchQuery, ignoreCase = true)
            val matchesCategory = selectedCategory == allCategoriesLabel || app.category == selectedCategory
            val matchesVersion = minVersionThreshold == null ||
                (app.minAndroidVersion.toMajorMinorOrNull() ?: 0.0) <= minVersionThreshold

            matchesQuery && matchesCategory && matchesVersion
        }
        adapter.submitList(filtered)
    }

    // Установка прямо из списка (как в Play Маркете): тянем версии приложения,
    // берём самую новую совместимую с этим устройством и запускаем загрузку+установку.
    private fun handleQuickInstall(app: AppInfo, holder: AppListAdapter.VH) {
        val controller = InstallButtonController(
            context = this,
            button = holder.installButton,
            progressBar = holder.progressBar,
            isStillValid = { holder.boundAppId == app.id },
            onOpen = { AppInstallStatus.launch(this, app.packageName) }
        )

        holder.installButton.isEnabled = false
        holder.installButton.text = getString(R.string.preparing)

        scope.launch {
            try {
                val versions = ApiClient.fetchVersions(app.id)
                val best = AppInstallStatus.pickBestCompatible(versions)
                if (holder.boundAppId != app.id) return@launch
                if (best == null) {
                    Toast.makeText(this@MainActivity, R.string.no_compatible_version, Toast.LENGTH_SHORT).show()
                    holder.installButton.isEnabled = true
                    holder.installButton.text = getString(R.string.install)
                    return@launch
                }
                controller.startInstall(best.apkUrl)
            } catch (e: Exception) {
                if (holder.boundAppId != app.id) return@launch
                Toast.makeText(this@MainActivity, "Не удалось получить версии", Toast.LENGTH_SHORT).show()
                holder.installButton.isEnabled = true
                holder.installButton.text = getString(R.string.install)
            }
        }
    }

    private fun openDetail(app: AppInfo) {
        val intent = Intent(this, AppDetailActivity::class.java)
        intent.putExtra("app_id", app.id)
        intent.putExtra("app_name", app.name)
        startActivity(intent)
    }
}

// Превращает "5.1.1" -> 5.1, "8" -> 8.0 и т.п. для сравнения с порогом фильтра.
private fun String.toMajorMinorOrNull(): Double? {
    val parts = trim().split(".")
    if (parts.isEmpty() || parts[0].toIntOrNull() == null) return null
    val major = parts[0]
    val minor = parts.getOrNull(1)?.filter { it.isDigit() }?.take(2) ?: "0"
    return "$major.$minor".toDoubleOrNull()
}

private fun simpleSelectionListener(onSelected: () -> Unit) = object : AdapterView.OnItemSelectedListener {
    override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) = onSelected()
    override fun onNothingSelected(parent: AdapterView<*>?) {}
}

private fun EditText.addTextChangedListener(afterChanged: (String) -> Unit) {
    this.addTextChangedListener(object : android.text.TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        override fun afterTextChanged(s: android.text.Editable?) {
            afterChanged(s?.toString() ?: "")
        }
    })
}
