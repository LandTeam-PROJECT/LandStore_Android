package com.landstore.market.util

import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.Button
import android.widget.ProgressBar
import android.widget.Toast
import com.landstore.market.R

/**
 * Обвязка вокруг [InstallManager] для одной кнопки-"пилюли" в стиле Play Маркета:
 * "Установить" -> "45%" (с прогресс-баром) -> "Установка…" -> "Открыть".
 *
 * [isStillValid] нужен для RecyclerView: вьюха может переиспользоваться под
 * другое приложение, пока установка идёт в фоне — перед каждым обновлением UI
 * проверяем, что кнопка всё ещё "принадлежит" тому же элементу списка.
 */
class InstallButtonController(
    private val context: Context,
    private val button: Button,
    private val progressBar: ProgressBar?,
    private val isStillValid: () -> Boolean = { true },
    private val onOpen: () -> Unit
) {
    private var manager: InstallManager? = null

    fun showInstall() {
        manager?.cancel()
        manager = null
        progressBar?.visibility = View.GONE
        progressBar?.isIndeterminate = false
        button.isEnabled = true
        button.alpha = 1f
        button.text = context.getString(R.string.install)
    }

    fun showOpen(onOpenClick: () -> Unit = onOpen) {
        manager = null
        progressBar?.visibility = View.GONE
        button.isEnabled = true
        button.alpha = 1f
        button.text = context.getString(R.string.open)
        button.setOnClickListener { onOpenClick() }
    }

    fun showUnsupported() {
        manager = null
        progressBar?.visibility = View.GONE
        button.isEnabled = false
        button.alpha = 0.4f
        button.text = context.getString(R.string.not_supported)
    }

    fun startInstall(url: String) {
        button.isEnabled = false
        button.text = context.getString(R.string.preparing)
        progressBar?.visibility = View.VISIBLE
        progressBar?.isIndeterminate = true
        progressBar?.progress = 0

        manager = InstallManager(context, object : InstallManager.Listener {
            override fun onProgress(percent: Int) {
                if (!isStillValid()) return
                if (percent in 0..100) {
                    progressBar?.isIndeterminate = false
                    progressBar?.progress = percent
                    button.text = context.getString(R.string.percent_format, percent)
                } else {
                    progressBar?.isIndeterminate = true
                    button.text = context.getString(R.string.downloading)
                }
            }

            override fun onInstalling() {
                if (!isStillValid()) return
                progressBar?.isIndeterminate = true
                button.text = context.getString(R.string.installing)
            }

            override fun onSuccess() {
                if (!isStillValid()) {
                    Toast.makeText(context, R.string.install_success, Toast.LENGTH_SHORT).show()
                    return
                }
                Toast.makeText(context, R.string.install_success, Toast.LENGTH_SHORT).show()
                showOpen()
            }

            override fun onError(message: String) {
                if (!isStillValid()) return
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                showInstall()
            }

            override fun onNeedPermission(settingsIntent: Intent) {
                Toast.makeText(context, R.string.need_unknown_sources, Toast.LENGTH_LONG).show()
                context.startActivity(settingsIntent)
                if (isStillValid()) showInstall()
            }
        }).also { it.start(url) }
    }
}
