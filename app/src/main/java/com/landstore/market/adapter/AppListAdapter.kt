package com.landstore.market.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.landstore.market.R
import com.landstore.market.model.AppInfo

class AppListAdapter(
    private var items: List<AppInfo>,
    private val onClick: (AppInfo) -> Unit
) : RecyclerView.Adapter<AppListAdapter.VH>() {

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val icon: ImageView = view.findViewById(R.id.imageAppIcon)
        val name: TextView = view.findViewById(R.id.textAppName)
        val meta: TextView = view.findViewById(R.id.textAppMeta)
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
    }

    override fun getItemCount() = items.size
}
