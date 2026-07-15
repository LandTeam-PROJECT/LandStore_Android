package com.landstore.market.network

import com.landstore.market.model.AppInfo
import com.landstore.market.model.AppVersion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object ApiClient {

    // Актуальный деплой: olegmmg.online/appstore, отдаётся и по http, и по https.
    var baseUrl: String = "https://olegmmg.online/appstore"

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private suspend fun get(path: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(baseUrl + path).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw RuntimeException("HTTP ${response.code}")
            response.body?.string() ?: ""
        }
    }

    suspend fun fetchApps(): List<AppInfo> {
        val body = get("/api/apps")
        val arr = JSONArray(body)
        return (0 until arr.length()).map { i -> parseApp(arr.getJSONObject(i)) }
    }

    suspend fun searchApps(query: String): List<AppInfo> {
        val body = get("/api/search?q=${java.net.URLEncoder.encode(query, "UTF-8")}")
        val arr = JSONArray(body)
        return (0 until arr.length()).map { i -> parseApp(arr.getJSONObject(i)) }
    }

    suspend fun fetchAppDetail(appId: Int): AppInfo {
        val body = get("/api/apps/$appId")
        return parseApp(JSONObject(body))
    }

    suspend fun fetchVersions(appId: Int): List<AppVersion> {
        val body = get("/api/apps/$appId/versions")
        val arr = JSONArray(body)
        return (0 until arr.length()).map { i -> parseVersion(arr.getJSONObject(i)) }
    }

    private fun parseApp(o: JSONObject) = AppInfo(
        id = o.getInt("id"),
        name = o.getString("name"),
        packageName = o.optString("package"),
        category = o.optString("category"),
        iconUrl = o.optString("icon_url"),
        description = o.optString("description"),
        minAndroidVersion = o.optString("min_android_version", "1.6"),
        latestVersion = if (o.isNull("latest_version")) null else o.optString("latest_version")
    )

    private fun parseVersion(o: JSONObject) = AppVersion(
        id = o.getInt("id"),
        appId = o.getInt("app_id"),
        versionName = o.getString("version_name"),
        versionCode = o.optInt("version_code", 0),
        apkUrl = o.getString("apk_url"),
        fileSize = o.optLong("file_size", 0),
        minSdk = o.optInt("min_sdk", 4),
        changelog = o.optString("changelog")
    )
}
