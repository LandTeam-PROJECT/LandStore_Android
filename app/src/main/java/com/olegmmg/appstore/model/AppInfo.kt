package com.olegmmg.appstore.model

data class AppInfo(
    val id: Int,
    val name: String,
    val packageName: String,
    val category: String,
    val iconUrl: String,
    val description: String,
    val minAndroidVersion: String,
    val latestVersion: String?
)

data class AppVersion(
    val id: Int,
    val appId: Int,
    val versionName: String,
    val versionCode: Int,
    val apkUrl: String,
    val fileSize: Long,
    val minSdk: Int,
    val changelog: String
)
