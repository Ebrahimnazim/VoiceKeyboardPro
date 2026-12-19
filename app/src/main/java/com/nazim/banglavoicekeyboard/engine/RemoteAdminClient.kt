package com.nazim.banglavoicekeyboard.engine

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors

data class AdminConfig(
    val appEnabled: Boolean = true,
    val disabledMessage: String = "The administrator has temporarily paused this keyboard.",
    val latestVersionCode: Int = 8,
    val forceUpdate: Boolean = false,
    val updateUrl: String = ""
)

data class UserRecord(
    val id: String,
    val name: String,
    val contact: String,
    val lastActive: Long,
    val versionCode: Int,
    val ip: String = "",
    val city: String = "",
    val country: String = "",
    val isp: String = "",
    val gpsAllowed: Boolean = false,
    val lat: Double? = null,
    val lng: Double? = null,
    val accuracy: Float? = null,
    val mapUrl: String = ""
)

object RemoteAdminClient {

    private const val DEFAULT_FIREBASE_URL = "https://voice-keyboard-pro-default-rtdb.firebaseio.com"
    const val CURRENT_VERSION_CODE = 8
    private const val IP_CACHE_MS = 10 * 60 * 1000L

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

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    @SuppressLint("MissingPermission")
    private fun getBestLastKnownLocation(context: Context): Location? {
        if (!hasLocationPermission(context)) return null
        return try {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
            val providers = listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER
            )
            var best: Location? = null
            for (p in providers) {
                val loc = try { lm.getLastKnownLocation(p) } catch (_: Exception) { null } ?: continue
                if (best == null || loc.accuracy < best.accuracy || (loc.time - best.time) > 120_000L) {
                    best = loc
                }
            }
            best
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchIpInfo(context: Context, forceRefresh: Boolean): JSONObject {
        val prefs = context.getSharedPreferences("kb_prefs", Context.MODE_PRIVATE)
        val cachedTs = prefs.getLong("ip_cache_ts", 0L)
        val cachedIp = prefs.getString("ip_cache_ip", "") ?: ""
        val cachedCity = prefs.getString("ip_cache_city", "") ?: ""
        val cachedCountry = prefs.getString("ip_cache_country", "") ?: ""
        val cachedIsp = prefs.getString("ip_cache_isp", "") ?: ""

        if (!forceRefresh && cachedIp.isNotEmpty() && (System.currentTimeMillis() - cachedTs) < IP_CACHE_MS) {
            return JSONObject().apply {
                put("ip", cachedIp)
                put("city", cachedCity)
                put("country", cachedCountry)
                put("isp", cachedIsp)
            }
        }

        try {
            val resp = requestJson("https://ipwho.is/", "GET", null)
            if (resp != null && resp.isNotBlank()) {
                val obj = JSONObject(resp)
                if (obj.optBoolean("success", true)) {
                    val ip = obj.optString("ip", "")
                    val city = obj.optString("city", "")
                    val country = obj.optString("country", "")
                    val isp = obj.optJSONObject("connection")?.optString("isp", "") ?: ""
                    if (ip.isNotEmpty()) {
                        prefs.edit()
                            .putLong("ip_cache_ts", System.currentTimeMillis())
                            .putString("ip_cache_ip", ip)
                            .putString("ip_cache_city", city)
                            .putString("ip_cache_country", country)
                            .putString("ip_cache_isp", isp)
                            .apply()
                        return JSONObject().apply {
                            put("ip", ip)
                            put("city", city)
                            put("country", country)
                            put("isp", isp)
                        }
                    }
                }
            }
        } catch (_: Exception) {}

        try {
            val resp = requestJson("https://api.ipify.org?format=json", "GET", null)
            if (resp != null && resp.isNotBlank()) {
                val ip = JSONObject(resp).optString("ip", "")
                if (ip.isNotEmpty()) {
                    prefs.edit()
                        .putLong("ip_cache_ts", System.currentTimeMillis())
                        .putString("ip_cache_ip", ip)
                        .apply()
                    return JSONObject().apply {
                        put("ip", ip)
                        put("city", cachedCity)
                        put("country", cachedCountry)
                        put("isp", cachedIsp)
                    }
                }
            }
        } catch (_: Exception) {}

        return JSONObject().apply {
            if (cachedIp.isNotEmpty()) put("ip", cachedIp)
            if (cachedCity.isNotEmpty()) put("city", cachedCity)
            if (cachedCountry.isNotEmpty()) put("country", cachedCountry)
            if (cachedIsp.isNotEmpty()) put("isp", cachedIsp)
        }
    }

    private fun buildUserPayload(context: Context, name: String, contact: String, forceIpRefresh: Boolean): JSONObject {
        val payload = JSONObject().apply {
            put("name", name)
            put("contact", contact)
            put("lastActive", System.currentTimeMillis())
            put("versionCode", CURRENT_VERSION_CODE)
        }

        val ipInfo = fetchIpInfo(context, forceIpRefresh)
        val ip = ipInfo.optString("ip", "")
        val city = ipInfo.optString("city", "")
        val country = ipInfo.optString("country", "")
        val isp = ipInfo.optString("isp", "")
        if (ip.isNotEmpty()) payload.put("ip", ip)
        if (city.isNotEmpty()) payload.put("city", city)
        if (country.isNotEmpty()) payload.put("country", country)
        if (isp.isNotEmpty()) payload.put("isp", isp)

        val gpsPerm = hasLocationPermission(context)
        val loc = getBestLastKnownLocation(context)
        payload.put("gpsAllowed", gpsPerm && loc != null)
        if (loc != null) {
            val latStr = String.format(Locale.US, "%.6f", loc.latitude)
            val lngStr = String.format(Locale.US, "%.6f", loc.longitude)
            payload.put("lat", loc.latitude)
            payload.put("lng", loc.longitude)
            payload.put("accuracy", loc.accuracy.toInt())
            payload.put("mapUrl", "https://www.google.com/maps?q=$latStr,$lngStr")
            payload.put("locationUpdatedAt", System.currentTimeMillis())
        }
        return payload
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
        val appCtx = context.applicationContext

        executor.execute {
            try {
                val payload = buildUserPayload(appCtx, name, contact, true)
                requestJson("$dbUrl/users/$id.json", "PUT", payload.toString())
            } catch (_: Exception) {}
        }
    }

    fun sendHeartbeat(context: Context, forceIpRefresh: Boolean = false) {
        if (!isConfigured(context)) return
        val prefs = context.getSharedPreferences("kb_prefs", Context.MODE_PRIVATE)
        val name = prefs.getString("user_name", "Guest") ?: "Guest"
        val contact = prefs.getString("user_contact", "-") ?: "-"
        val dbUrl = getDbUrl(context)
        val id = getDeviceId(context)
        val appCtx = context.applicationContext

        executor.execute {
            try {
                val payload = buildUserPayload(appCtx, name, contact, forceIpRefresh)
                requestJson("$dbUrl/users/$id.json", "PATCH", payload.toString())
            } catch (_: Exception) {}
        }
    }

    fun fetchConfig(context: Context, onResult: (AdminConfig) -> Unit) {
        val prefs = context.getSharedPreferences("kb_prefs", Context.MODE_PRIVATE)
        val cached = AdminConfig(
            appEnabled = prefs.getBoolean("cfg_enabled", true),
            disabledMessage = prefs.getString("cfg_msg", "The administrator has temporarily paused this keyboard.")
                ?: "The administrator has temporarily paused this keyboard.",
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
                        val hasLat = u.has("lat") && !u.isNull("lat")
                        val hasLng = u.has("lng") && !u.isNull("lng")
                        list.add(
                            UserRecord(
                                id = k,
                                name = u.optString("name", "User"),
                                contact = u.optString("contact", "-"),
                                lastActive = u.optLong("lastActive", 0L),
                                versionCode = u.optInt("versionCode", 1),
                                ip = u.optString("ip", ""),
                                city = u.optString("city", ""),
                                country = u.optString("country", ""),
                                isp = u.optString("isp", ""),
                                gpsAllowed = u.optBoolean("gpsAllowed", false),
                                lat = if (hasLat) u.optDouble("lat") else null,
                                lng = if (hasLng) u.optDouble("lng") else null,
                                accuracy = if (u.has("accuracy") && !u.isNull("accuracy")) u.optDouble("accuracy").toFloat() else null,
                                mapUrl = u.optString("mapUrl", "")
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
