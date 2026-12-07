package com.nazim.banglavoicekeyboard.ui

import android.Manifest
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("kb_prefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("user_registered", false)) {
            showAccountSetupScreen()
        } else {
            RemoteAdminClient.sendHeartbeat(this)
            checkRemoteConfig()
            showSettingsScreen()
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
                    .setMessage("নতুন ভার্সন এসেছে। চালিয়ে যেতে আপডেট ডাউনলোড করে ইনস্টল করুন।")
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
            text = "শুরু করতে আপনার নাম ও মোবাইল/ইমেইল দিয়ে অ্যাকাউন্ট তৈরি করুন"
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

        val nameInput = makeInput("আপনার নাম লিখুন")
        val contactInput = makeInput("মোবাইল নম্বর বা ইমেইল")
        root.addView(nameInput)
        root.addView(contactInput)

        val btn = Button(this).apply {
            text = "অ্যাকাউন্ট তৈরি করে শুরু করুন"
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
                    Toast.makeText(this@MainActivity, "অনুগ্রহ করে আপনার নাম লিখুন", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                RemoteAdminClient.registerUser(this@MainActivity, n, c.ifEmpty { "-" })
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
            tf?.let { typeface = it }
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
            hint = "Try it here..."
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

        fun addBtn(txt: String, onClick: () -> Unit) {
            root.addView(Button(this).apply {
                text = txt
                isAllCaps = false
                setTextColor(Color.WHITE)
                tf?.let { typeface = it }
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#181D22"))
                    setStroke(2, Color.parseColor("#262D34"))
                    cornerRadius = 24f
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 8, 0, 8) }
                setOnClickListener { onClick() }
            })
        }

        addBtn("১. কীবোর্ড চালু করুন (Enable Keyboard)") {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }
        addBtn("২. ডিফল্ট কীবোর্ড নির্বাচন করুন (Select Keyboard)") {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
        }
        addBtn("৩. মাইক্রোফোন অনুমতি দিন (Voice Permission)") {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 101)
            } else {
                Toast.makeText(this, "মাইক্রোফোন অনুমতি দেওয়া আছে", Toast.LENGTH_SHORT).show()
            }
        }

        listOf("bn" to "বাংলা (FN Badhon Anmona)", "en" to "English", "hi" to "हिन्दी", "ar" to "العربية").forEach { (code, name) ->
            root.addView(Switch(this).apply {
                text = name
                isChecked = prefs.getBoolean("lang_" + code, true)
                setTextColor(Color.WHITE)
                tf?.let { typeface = it }
                setPadding(16, 18, 16, 18)
                setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean("lang_" + code, checked).apply() }
            })
        }

        root.addView(Switch(this).apply {
            text = "অটো দাঁড়ি ও কমা (Auto Punctuation)"
            isChecked = prefs.getBoolean("auto_punc", true)
            setTextColor(Color.WHITE)
            tf?.let { typeface = it }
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

        // Developer Credit at bottom of Settings
        root.addView(TextView(this).apply {
            text = "App Developer: Ebrahim Nazim"
            textSize = 13f
            setTextColor(Color.parseColor("#94A3B8"))
            gravity = Gravity.CENTER
            tf?.let { typeface = it }
            setPadding(0, 48, 0, 12)
        })

        scroll.addView(root)
        setContentView(scroll)
    }
}
