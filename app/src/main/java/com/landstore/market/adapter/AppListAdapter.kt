package com.landstore.market.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.landstore.market.R
import com.landstore.market.model.AppInfo
import com.landstore.market.util.AppInstallStatus

class AppListAdapter(
    private var items: List<AppInfo>,
    private val onClick: (AppInfo) -> Unit,
    private val onInstallClick: (AppInfo, VH) -> Unit
) : RecyclerView.Adapter<AppListAdapter.VH>() {

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val icon: ImageView = view.findViewById(R.id.imageAppIcon)
        val name: TextView = view.findViewById(R.id.textAppName)
        val meta: TextView = view.findViewById(R.id.textAppMeta)
        val installButton: Button = view.findViewById(R.id.buttonQuickInstall)
        val progressBar: ProgressBar = view.findViewById(R.id.progressQuickInstall)
        // Позволяет коллбэкам, стартовавшим до переиспользования вьюхи под другой
        // элемент списка, понять, что их обновления UI больше не актуальны.
        var boundAppId: Int = -1
    }

    fun submitList(newItems: List<AppInfo>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_app, parent, false)
        return VH(view)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val app = items[position]
        val context = holder.itemView.context
        holder.boundAppId = app.id

        holder.name.text = app.name
        holder.meta.text = "${app.category}  ·  v${app.latestVersion ?: "?"}  ·  Android ${app.minAndroidVersion}+"
        holder.itemView.setOnClickListener { onClick(app) }

        if (app.iconUrl.isNotBlank()) {
            holder.icon.load(app.iconUrl) {
                placeholder(R.drawable.ic_launcher)
                error(R.drawable.ic_launcher)
                crossfade(true)
            }
        } else {
            holder.icon.setImageResource(R.drawable.ic_launcher)
        }

        holder.progressBar.visibility = View.GONE
        holder.installButton.isEnabled = true
        holder.installButton.alpha = 1f
        holder.installButton.background = context.getDrawable(R.drawable.bg_button_install)

        val installed = AppInstallStatus.isInstalled(context, app.packageName)
        if (installed) {
            holder.installButton.text = context.getString(R.string.open)
            holder.installButton.setOnClickListener {
                AppInstallStatus.launch(context, app.packageName)
            }
        } else {
            holder.installButton.text = context.getString(R.string.install)
            holder.installButton.setOnClickListener { onInstallClick(app, holder) }
        }
    }

    override fun getItemCount() = items.size
}
