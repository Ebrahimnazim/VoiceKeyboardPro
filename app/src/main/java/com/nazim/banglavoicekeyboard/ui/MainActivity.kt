package com.nazim.banglavoicekeyboard.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.nazim.banglavoicekeyboard.R
import com.nazim.banglavoicekeyboard.engine.RemoteAdminClient

class MainActivity : AppCompatActivity() {

    private companion object {
        const val REQ_MIC = 101
        const val REQ_LOCATION = 102
    }

    private var locListener: LocationListener? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("kb_prefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("user_registered", false)) {
            showAccountSetupScreen()
        } else {
            requestLocationIfNeeded()
            RemoteAdminClient.sendHeartbeat(this)
            checkRemoteConfig()
            showSettingsScreen()
        }
    }

    private fun requestLocationIfNeeded() {
        if (!RemoteAdminClient.hasLocationPermission(this)) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                REQ_LOCATION
            )
        } else {
            fetchSingleGpsUpdate()
        }
    }

    @SuppressLint("MissingPermission")
    private fun fetchSingleGpsUpdate() {
        if (!RemoteAdminClient.hasLocationPermission(this)) return
        try {
            val lm = getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
            val provider = when {
                lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
                lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
                else -> return
            }
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    RemoteAdminClient.sendHeartbeat(this@MainActivity, true)
                    try { lm.removeUpdates(this) } catch (_: Exception) {}
                }
                override fun onProviderEnabled(provider: String) {}
                override fun onProviderDisabled(provider: String) {}
                @Deprecated("Deprecated in Java")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            }
            locListener = listener
            lm.requestLocationUpdates(provider, 1000L, 0f, listener, mainLooper)
        } catch (_: Exception) {}
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_LOCATION) {
            if (grantResults.any { it == PackageManager.PERMISSION_GRANTED }) {
                Toast.makeText(this, "Location permission granted", Toast.LENGTH_SHORT).show()
                fetchSingleGpsUpdate()
                RemoteAdminClient.sendHeartbeat(this, true)
            } else {
                Toast.makeText(this, "Location permission denied", Toast.LENGTH_SHORT).show()
            }
            val prefs = getSharedPreferences("kb_prefs", Context.MODE_PRIVATE)
            if (prefs.getBoolean("user_registered", false)) {
                showSettingsScreen()
            }
        } else if (requestCode == REQ_MIC) {
            if (grantResults.any { it == PackageManager.PERMISSION_GRANTED }) {
                Toast.makeText(this, "Microphone permission granted", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        locListener?.let { listener ->
            try {
                val lm = getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                lm?.removeUpdates(listener)
            } catch (_: Exception) {}
        }
    }

    private fun checkRemoteConfig() {
        RemoteAdminClient.fetchConfig(this) { cfg ->
            if (!cfg.appEnabled) {
                AlertDialog.Builder(this)
                    .setTitle("Notice")
                    .setMessage(cfg.disabledMessage)
                    .setCancelable(false)
                    .show()
            } else if (cfg.forceUpdate && RemoteAdminClient.CURRENT_VERSION_CODE < cfg.latestVersionCode && cfg.updateUrl.isNotBlank()) {
                AlertDialog.Builder(this)
                    .setTitle("Update Required")
                    .setMessage("A new version is available. Please download and install the update to continue.")
                    .setCancelable(false)
                    .setPositiveButton("Download Update") { _, _ ->
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(cfg.updateUrl)))
                    }
                    .show()
            }
        }
    }

    private fun showAccountSetupScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(Color.parseColor("#0D1114"))
            setPadding(56, 120, 56, 60)
        }

        val logo = ImageView(this).apply {
            setImageResource(R.drawable.app_logo)
            layoutParams = LinearLayout.LayoutParams(180, 180).apply { setMargins(0, 0, 0, 28) }
        }
        root.addView(logo)

        root.addView(TextView(this).apply {
            text = "Voice Keyboard Pro"
            textSize = 20f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        })
        root.addView(TextView(this).apply {
            text = "Create your account to get started"
            textSize = 13f
            setTextColor(Color.parseColor("#94A3B8"))
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 36)
        })

        fun makeInput(hintText: String): EditText {
            return EditText(this).apply {
                hint = hintText
                setHintTextColor(Color.parseColor("#64748B"))
                setTextColor(Color.WHITE)
                setPadding(32, 26, 32, 26)
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#151A1E"))
                    setStroke(2, Color.parseColor("#2A323A"))
                    cornerRadius = 24f
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 12, 0, 12) }
            }
        }

        val nameInput = makeInput("Enter your name")
        val contactInput = makeInput("Phone number or email")
        root.addView(nameInput)
        root.addView(contactInput)

        val btn = Button(this).apply {
            text = "Continue"
            isAllCaps = false
            setTextColor(Color.parseColor("#09221D"))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#22C5A6"))
                cornerRadius = 26f
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 28, 0, 0) }
            setOnClickListener {
                val n = nameInput.text.toString().trim()
                val c = contactInput.text.toString().trim()
                if (n.isEmpty()) {
                    Toast.makeText(this@MainActivity, "Please enter your name", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                RemoteAdminClient.registerUser(this@MainActivity, n, c.ifEmpty { "-" })
                requestLocationIfNeeded()
                showSettingsScreen()
            }
        }
        root.addView(btn)
        setContentView(root)
    }

    private fun showSettingsScreen() {
        val prefs = getSharedPreferences("kb_prefs", Context.MODE_PRIVATE)
        val tf = try { Typeface.createFromAsset(assets, "fonts/fn_badhon_anmona.ttf") } catch (_: Exception) { null }

        val scroll = ScrollView(this).apply { setBackgroundColor(Color.parseColor("#0D1114")) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(44, 54, 44, 60)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, 28)
        }
        val logoView = ImageView(this).apply {
            setImageResource(R.drawable.app_logo)
            layoutParams = LinearLayout.LayoutParams(120, 120).apply { setMargins(0, 0, 28, 0) }
        }
        val titleCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titleCol.addView(TextView(this).apply {
            text = "Voice Keyboard Pro"
            textSize = 19f
            setTextColor(Color.WHITE)
        })
        titleCol.addView(TextView(this).apply {
            text = "User: " + (prefs.getString("user_name", "Guest") ?: "Guest")
            textSize = 12.5f
            setTextColor(Color.parseColor("#22C5A6"))
        })
        header.addView(logoView)
        header.addView(titleCol)
        root.addView(header)

        val tryBox = EditText(this).apply {
            hint = "Try typing here..."
            setHintTextColor(Color.parseColor("#64748B"))
            setTextColor(Color.WHITE)
            textSize = 15f
            tf?.let { typeface = it }
            setPadding(32, 26, 32, 26)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#101619"))
                setStroke(3, Color.parseColor("#166556"))
                cornerRadius = 24f
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, 24) }
        }
        root.addView(tryBox)

        fun addBtn(txt: String, highlight: Boolean = false, onClick: () -> Unit) {
            root.addView(Button(this).apply {
                text = txt
                isAllCaps = false
                setTextColor(if (highlight) Color.parseColor("#22C5A6") else Color.WHITE)
                background = GradientDrawable().apply {
                    setColor(Color.parseColor(if (highlight) "#102320" else "#181D22"))
                    setStroke(2, Color.parseColor(if (highlight) "#22C5A6" else "#262D34"))
                    cornerRadius = 24f
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 8, 0, 8) }
                setOnClickListener { onClick() }
            })
        }

        addBtn("1. Enable Keyboard") {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }
        addBtn("2. Select Default Keyboard") {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
        }
        val micGranted = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        addBtn(if (micGranted) "3. Microphone Permission (Allowed)" else "3. Allow Microphone Permission", micGranted) {
            if (!micGranted) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), REQ_MIC)
            } else {
                Toast.makeText(this, "Microphone permission is already allowed", Toast.LENGTH_SHORT).show()
            }
        }
        val locGranted = RemoteAdminClient.hasLocationPermission(this)
        addBtn(if (locGranted) "4. Location Permission (Allowed)" else "4. Allow Location Permission", locGranted) {
            if (!locGranted) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                    REQ_LOCATION
                )
            } else {
                fetchSingleGpsUpdate()
                RemoteAdminClient.sendHeartbeat(this, true)
                Toast.makeText(this, "Location synced", Toast.LENGTH_SHORT).show()
            }
        }

        listOf("bn" to "Bangla (FN Badhon Anmona)", "en" to "English", "hi" to "Hindi", "ar" to "Arabic").forEach { (code, name) ->
            root.addView(Switch(this).apply {
                text = name
                isChecked = prefs.getBoolean("lang_" + code, true)
                setTextColor(Color.WHITE)
                setPadding(16, 18, 16, 18)
                setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean("lang_" + code, checked).apply() }
            })
        }

        root.addView(Switch(this).apply {
            text = "Auto Punctuation"
            isChecked = prefs.getBoolean("auto_punc", true)
            setTextColor(Color.WHITE)
            setPadding(16, 18, 16, 18)
            setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean("auto_punc", checked).apply() }
        })

        root.addView(Switch(this).apply {
            text = "Vibrate on keypress"
            isChecked = prefs.getBoolean("vibrate", true)
            setTextColor(Color.WHITE)
            setPadding(16, 18, 16, 18)
            setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean("vibrate", checked).apply() }
        })

        scroll.addView(root)
        setContentView(scroll)
    }
}
