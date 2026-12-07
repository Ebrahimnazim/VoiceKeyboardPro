package com.nazim.banglavoicekeyboard.engine

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.Executors

data class AdminConfig(
    val appEnabled: Boolean = true,
    val disabledMessage: String = "অ্যাডমিন সাময়িকভাবে কীবোর্ডটি বন্ধ রেখেছেন।",
    val latestVersionCode: Int = 2,
    val forceUpdate: Boolean = false,
    val updateUrl: String = ""
)

data class UserRecord(
    val id: String,
    val name: String,
    val contact: String,
    val lastActive: Long,
    val versionCode: Int
)

object RemoteAdminClient {

    // Paste your Firebase Realtime Database URL here (or set it inside Admin Panel)
    private const val DEFAULT_FIREBASE_URL = "https://voice-keyboard-pro-default-rtdb.firebaseio.com"
    const val CURRENT_VERSION_CODE = 2

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    fun getDbUrl(context: Context): String {
        val prefs = context.getSharedPreferences("kb_prefs", Context.MODE_PRIVATE)
        val saved = prefs.getString("firebase_url", "")?.trim().orEmpty()
        return (if (saved.isNotEmpty()) saved else DEFAULT_FIREBASE_URL).trimEnd('/')
    }

    fun isConfigured(context: Context): Boolean {
        val url = getDbUrl(context)
        return url.startsWith("https://") && !url.contains("YOUR-PROJECT-ID")
    }

    fun getDeviceId(context: Context): String {
        val prefs = context.getSharedPreferences("kb_prefs", Context.MODE_PRIVATE)
        var id = prefs.getString("device_id", null)
        if (id == null) {
            id = UUID.randomUUID().toString().replace("-", "").take(16)
            prefs.edit().putString("device_id", id).apply()
        }
        return id
    }

    fun registerUser(context: Context, name: String, contact: String) {
        val prefs = context.getSharedPreferences("kb_prefs", Context.MODE_PRIVATE)
        prefs.edit()
            .putString("user_name", name)
            .putString("user_contact", contact)
            .putBoolean("user_registered", true)
            .apply()

        if (!isConfigured(context)) return
        val dbUrl = getDbUrl(context)
        val id = getDeviceId(context)

        executor.execute {
            try {
                val payload = JSONObject().apply {
                    put("name", name)
                    put("contact", contact)
                    put("lastActive", System.currentTimeMillis())
                    put("versionCode", CURRENT_VERSION_CODE)
                }
                requestJson("$dbUrl/users/$id.json", "PUT", payload.toString())
            } catch (_: Exception) {}
        }
    }

    fun sendHeartbeat(context: Context) {
        if (!isConfigured(context)) return
        val prefs = context.getSharedPreferences("kb_prefs", Context.MODE_PRIVATE)
        val name = prefs.getString("user_name", "Guest") ?: "Guest"
        val contact = prefs.getString("user_contact", "-") ?: "-"
        val dbUrl = getDbUrl(context)
        val id = getDeviceId(context)

        executor.execute {
            try {
                val payload = JSONObject().apply {
                    put("name", name)
                    put("contact", contact)
                    put("lastActive", System.currentTimeMillis())
                    put("versionCode", CURRENT_VERSION_CODE)
                }
                requestJson("$dbUrl/users/$id.json", "PATCH", payload.toString())
            } catch (_: Exception) {}
        }
    }

    fun fetchConfig(context: Context, onResult: (AdminConfig) -> Unit) {
        val prefs = context.getSharedPreferences("kb_prefs", Context.MODE_PRIVATE)
        val cached = AdminConfig(
            appEnabled = prefs.getBoolean("cfg_enabled", true),
            disabledMessage = prefs.getString("cfg_msg", "অ্যাডমিন সাময়িকভাবে কীবোর্ডটি বন্ধ রেখেছেন।") ?: "",
            latestVersionCode = prefs.getInt("cfg_ver", CURRENT_VERSION_CODE),
            forceUpdate = prefs.getBoolean("cfg_force", false),
            updateUrl = prefs.getString("cfg_url", "") ?: ""
        )

        if (!isConfigured(context)) {
            mainHandler.post { onResult(cached) }
            return
        }

        val dbUrl = getDbUrl(context)
        executor.execute {
            try {
                val resp = requestJson("$dbUrl/admin_config.json", "GET", null)
                if (resp != null && resp != "null") {
                    val obj = JSONObject(resp)
                    val cfg = AdminConfig(
                        appEnabled = obj.optBoolean("appEnabled", true),
                        disabledMessage = obj.optString("disabledMessage", cached.disabledMessage),
                        latestVersionCode = obj.optInt("latestVersionCode", CURRENT_VERSION_CODE),
                        forceUpdate = obj.optBoolean("forceUpdate", false),
                        updateUrl = obj.optString("updateUrl", "")
                    )
                    prefs.edit()
                        .putBoolean("cfg_enabled", cfg.appEnabled)
                        .putString("cfg_msg", cfg.disabledMessage)
                        .putInt("cfg_ver", cfg.latestVersionCode)
                        .putBoolean("cfg_force", cfg.forceUpdate)
                        .putString("cfg_url", cfg.updateUrl)
                        .apply()
                    mainHandler.post { onResult(cfg) }
                    return@execute
                }
            } catch (_: Exception) {}
            mainHandler.post { onResult(cached) }
        }
    }

    fun saveConfig(context: Context, cfg: AdminConfig, onDone: (Boolean) -> Unit) {
        if (!isConfigured(context)) {
            mainHandler.post { onDone(false) }
            return
        }
        val dbUrl = getDbUrl(context)
        executor.execute {
            var ok = false
            try {
                val obj = JSONObject().apply {
                    put("appEnabled", cfg.appEnabled)
                    put("disabledMessage", cfg.disabledMessage)
                    put("latestVersionCode", cfg.latestVersionCode)
                    put("forceUpdate", cfg.forceUpdate)
                    put("updateUrl", cfg.updateUrl)
                }
                ok = requestJson("$dbUrl/admin_config.json", "PUT", obj.toString()) != null
            } catch (_: Exception) {}
            mainHandler.post { onDone(ok) }
        }
    }

    fun fetchUsers(context: Context, onResult: (List<UserRecord>) -> Unit) {
        if (!isConfigured(context)) {
            mainHandler.post { onResult(emptyList()) }
            return
        }
        val dbUrl = getDbUrl(context)
        executor.execute {
            val list = mutableListOf<UserRecord>()
            try {
                val resp = requestJson("$dbUrl/users.json", "GET", null)
                if (resp != null && resp != "null") {
                    val obj = JSONObject(resp)
                    val keys = obj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val u = obj.optJSONObject(k) ?: continue
                        list.add(
                            UserRecord(
                                id = k,
                                name = u.optString("name", "User"),
                                contact = u.optString("contact", "-"),
                                lastActive = u.optLong("lastActive", 0L),
                                versionCode = u.optInt("versionCode", 1)
                            )
                        )
                    }
                }
            } catch (_: Exception) {}
            mainHandler.post { onResult(list.sortedByDescending { it.lastActive }) }
        }
    }

    private fun requestJson(urlStr: String, method: String, body: String?): String? {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 7000
            readTimeout = 7000
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        }
        if (body != null) {
            conn.doOutput = true
            OutputStreamWriter(conn.outputStream, "UTF-8").use { it.write(body) }
        }
        val code = conn.responseCode
        return if (code in 200..299) {
            conn.inputStream.bufferedReader().use { it.readText() }
        } else null
    }
}
