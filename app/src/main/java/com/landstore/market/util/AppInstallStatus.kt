package com.landstore.market.util

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.landstore.market.model.AppVersion

object AppInstallStatus {

    /**
     * Пакеты, установленные этим же приложением, автоматически видимы ему
     * даже на Android 11+ с package visibility — доп. разрешения не нужны.
     */
    fun isInstalled(context: Context, packageName: String): Boolean {
        if (packageName.isBlank()) return false
        return try {
            context.packageManager.getPackageInfo(packageName, 0)
            true
        } catch (e: PackageManager.NameNotFoundException) {
            false
        }
    }

    fun launch(context: Context, packageName: String): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        context.startActivity(intent)
        return true
    }

    /** Самая новая версия, совместимая с текущим устройством, либо null если совместимых нет. */
    fun pickBestCompatible(versions: List<AppVersion>): AppVersion? =
        versions.filter { it.minSdk <= Build.VERSION.SDK_INT }
            .maxByOrNull { it.versionCode }
}
