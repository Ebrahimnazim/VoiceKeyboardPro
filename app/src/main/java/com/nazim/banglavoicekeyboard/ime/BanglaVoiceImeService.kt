package com.nazim.banglavoicekeyboard.ime

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.Manifest
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.TypedValue
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import com.nazim.banglavoicekeyboard.R
import com.nazim.banglavoicekeyboard.engine.AdminConfig
import com.nazim.banglavoicekeyboard.engine.AutoPunctuator
import com.nazim.banglavoicekeyboard.engine.BanglishTransliterator
import com.nazim.banglavoicekeyboard.engine.RemoteAdminClient
import com.nazim.banglavoicekeyboard.engine.ThemeRegistry
import com.nazim.banglavoicekeyboard.ui.MainActivity
import org.json.JSONArray

class BanglaVoiceImeService : InputMethodService() {

    private lateinit var rootContainer: LinearLayout
    private lateinit var toolbarRow: LinearLayout
    private lateinit var vmodeDropdown: LinearLayout
    private lateinit var toolsPanel: LinearLayout
    private lateinit var clipboardPanel: LinearLayout
    private lateinit var diacriticBar: LinearLayout
    private lateinit var keysContainer: LinearLayout
    private lateinit var voiceStatusText: TextView
    private var customTypeface: Typeface? = null

    private var activeLang = "bn"
    private var layer = "alpha" // alpha, numpad, sym
    private var isShift = false
    private var activeConsonant: String? = null
    private var diacriticBarOpen = false
    private var bnRow1Buttons = mutableListOf<Button>()
    private var bnRiButton: Button? = null
    private var topMicBtn: ImageButton? = null
    private var voiceMode = "bn"
    private var speechRecognizer: SpeechRecognizer? = null
    private var isListening = false
    private var continuousVoice = false
    private var isVoiceHeld = false
    private var toolsOpen = false
    private var clipOpen = false
    private var vmodeMenuOpen = false
    private var remoteConfig = AdminConfig()

    private val mainHandler = Handler(Looper.getMainLooper())
    private var deleteRunnable: Runnable? = null

    private val karMap = listOf("", "া", "ি", "ী", "ু", "ূ", "ে", "ৈ", "ো", "ৌ")
    private val bnConsonants = setOf(
        "ক", "খ", "গ", "ঘ", "ঙ", "চ", "ছ", "জ", "ঝ", "ঞ",
        "ট", "ঠ", "ড", "ঢ", "ণ", "ত", "থ", "দ", "ধ", "ন",
        "প", "ফ", "ব", "ভ", "ম", "য", "র", "ল", "শ", "ষ",
        "স", "হ", "ড়", "ঢ়", "য়"
    )

    private val bnRows = listOf(
        listOf("অ", "আ", "ই", "ঈ", "উ", "ঊ", "এ", "ঐ", "ও", "ঔ"),
        listOf("ক", "খ", "গ", "ঘ", "ঙ", "চ", "ছ", "জ", "ঝ", "ঞ"),
        listOf("ট", "ঠ", "ড", "ঢ", "ণ", "ত", "থ", "দ", "ধ", "ন"),
        listOf("প", "ফ", "ব", "ভ", "ম", "য", "র", "ল", "শ", "ষ"),
        listOf("স", "হ", "ড়", "ঢ়", "য়", "ৎ", "্য", "ঋ", "◌্", "⌫")
    )

    private val enRows = listOf(
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"),
        listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
        listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"),
        listOf("⇧", "z", "x", "c", "v", "b", "n", "m", "⌫")
    )

    private val hiRows = listOf(
        listOf("अ", "आ", "इ", "ई", "उ", "ऊ", "ए", "ऐ", "ओ", "औ"),
        listOf("क", "ख", "ग", "घ", "च", "छ", "ज", "झ", "ट", "ठ"),
        listOf("ड", "ढ", "ण", "त", "थ", "द", "ध", "न", "प", "फ"),
        listOf("ब", "भ", "म", "य", "र", "ल", "व", "श", "स", "⌫")
    )

    private val arRows = listOf(
        listOf("ض", "ص", "ث", "ق", "ف", "غ", "ع", "ه", "خ", "ح"),
        listOf("ج", "د", "ش", "س", "ي", "ب", "ل", "ا", "ت", "ن"),
        listOf("م", "ك", "ط", "ئ", "ء", "ؤ", "ر", "لا", "ى", "ة"),
        listOf("و", "ز", "ظ", "ذ", "أ", "إ", "آ", "⌫")
    )

    private val symRows = listOf(
        listOf("@", "#", "৳", "%", "&", "-", "+", "(", ")", "/"),
        listOf("*", "\"", "'", ":", ";", "!", "?", "_", "=", "~"),
        listOf("123", "<", ">", "[", "]", "{", "}", "\\", "⌫")
    )

    override fun onCreate() {
        super.onCreate()
        customTypeface = try {
            Typeface.createFromAsset(assets, "fonts/fn_badhon_anmona.ttf")
        } catch (_: Exception) {
            null
        }
        setupClipboardListener()
    }

    private fun setupClipboardListener() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.addPrimaryClipChangedListener {
            val txt = cm.primaryClip?.getItemAt(0)?.text?.toString()?.trim()
            if (!txt.isNullOrEmpty()) saveClipItem(txt)
        }
    }

    private fun getClipItems(): MutableList<String> {
        val prefs = getSharedPreferences("kb_prefs", Context.MODE_PRIVATE)
        val raw = prefs.getString("clip_history", "[]") ?: "[]"
        val list = mutableListOf<String>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) list.add(arr.getString(i))
        } catch (_: Exception) {}
        return list
    }

    private fun saveClipItem(text: String) {
        val list = getClipItems().filter { it != text }.toMutableList()
        list.add(0, text)
        val trimmed = list.take(25)
        val arr = JSONArray()
        trimmed.forEach { arr.put(it) }
        getSharedPreferences("kb_prefs", Context.MODE_PRIVATE)
            .edit().putString("clip_history", arr.toString()).apply()
    }

    override fun onCreateInputView(): View {
        rootContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(8))
        }
        toolbarRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(2), dp(8), dp(4))
        }
        rootContainer.addView(toolbarRow)

        vmodeDropdown = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            visibility = View.GONE
            setPadding(dp(4), dp(2), dp(4), dp(6))
        }
        rootContainer.addView(vmodeDropdown)

        voiceStatusText = TextView(this).apply {
            textSize = 12f
            gravity = Gravity.CENTER
            visibility = View.GONE
            setPadding(dp(6), dp(3), dp(6), dp(4))
            customTypeface?.let { typeface = it }
        }
        rootContainer.addView(voiceStatusText)

        toolsPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(8), dp(6), dp(8), dp(8))
        }
        rootContainer.addView(toolsPanel)

        clipboardPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(8), dp(4), dp(8), dp(6))
        }
        rootContainer.addView(clipboardPanel)

        diacriticBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            visibility = View.GONE
            setPadding(dp(8), dp(4), dp(8), dp(4))
        }
        rootContainer.addView(diacriticBar)

        keysContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        rootContainer.addView(keysContainer)

        renderKeyboard()
        return rootContainer
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        updateEnglishAutoCaps()
        RemoteAdminClient.sendHeartbeat(this)
        RemoteAdminClient.fetchConfig(this) { cfg ->
            remoteConfig = cfg
            renderKeyboard()
        }
        renderKeyboard()
    }

    private fun vibrateTick() {
        val prefs = getSharedPreferences("kb_prefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("vibrate", true)) return
        val v = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            v.vibrate(VibrationEffect.createOneShot(12, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            v.vibrate(12)
        }
    }

    private fun vmodeLabel(code: String): String = when (code) {
        "en" -> "English Voice"
        "banglish" -> "Banglish"
        "bn2en" -> "Bangla → EN"
        else -> "Bangla Voice"
    }

    private fun performSmartBackspace() {
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            ic.commitText("", 1)
        } else {
            ic.deleteSurroundingText(1, 0)
        }
        if (activeLang == "en" && layer == "alpha") {
            val prev = isShift
            updateEnglishAutoCaps()
            if (prev != isShift) renderKeyboard()
        }
    }

    private fun attachHoldBackspace(btn: View) {
        btn.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    vibrateTick()
                    closePopups()
                    performSmartBackspace()
                    resetBanglaHomeRow()
                    deleteRunnable?.let { mainHandler.removeCallbacks(it) }
                    val r = object : Runnable {
                        override fun run() {
                            performSmartBackspace()
                            resetBanglaHomeRow()
                            mainHandler.postDelayed(this, 55)
                        }
                    }
                    deleteRunnable = r
                    mainHandler.postDelayed(r, 320)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    deleteRunnable?.let { mainHandler.removeCallbacks(it) }
                    deleteRunnable = null
                    true
                }
                else -> false
            }
        }
    }

    private fun buildToolbar() {
        val prefs = getSharedPreferences("kb_prefs", Context.MODE_PRIVATE)
        val theme = ThemeRegistry.getById(prefs.getString("theme", "dark-charcoal") ?: "dark-charcoal")
        toolbarRow.removeAllViews()

        fun makeIconBtn(resId: Int, onClick: () -> Unit): ImageButton {
            return ImageButton(this).apply {
                setImageResource(resId)
                setColorFilter(theme.iconTint)
                background = null
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                layoutParams = LinearLayout.LayoutParams(dp(40), dp(36))
                setOnClickListener {
                    vibrateTick()
                    onClick()
                }
            }
        }

        toolbarRow.addView(makeIconBtn(R.drawable.ic_grid) {
            toolsOpen = !toolsOpen
            clipOpen = false
            vmodeMenuOpen = false
            renderKeyboard()
        })

        toolbarRow.addView(makeIconBtn(R.drawable.ic_clipboard) {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val latest = cm?.primaryClip?.getItemAt(0)?.text?.toString()?.trim()
            if (!latest.isNullOrEmpty()) saveClipItem(latest)
            clipOpen = !clipOpen
            toolsOpen = false
            vmodeMenuOpen = false
            renderKeyboard()
        })

        val vmodeBtn = Button(this).apply {
            text = "• " + vmodeLabel(voiceMode) + " ▾"
            textSize = 12f
            isAllCaps = false
            includeFontPadding = false
            gravity = Gravity.CENTER
            minHeight = 0
            minimumHeight = 0
            setTextColor(theme.textColor)
            background = roundedBg(theme.fnKeyColor, dp(17))
            customTypeface?.let { typeface = it }
            setPadding(dp(10), 0, dp(10), 0)
            layoutParams = LinearLayout.LayoutParams(0, dp(34), 1f).apply {
                setMargins(dp(8), 0, dp(8), 0)
            }
            setOnClickListener {
                vibrateTick()
                vmodeMenuOpen = !vmodeMenuOpen
                toolsOpen = false
                clipOpen = false
                renderKeyboard()
            }
        }
        toolbarRow.addView(vmodeBtn)

        toolbarRow.addView(makeIconBtn(R.drawable.ic_settings) {
            val i = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(i)
        })

        val micBtn = ImageButton(this).apply {
            setImageResource(R.drawable.ic_mic)
            setColorFilter(if (isListening) Color.WHITE else theme.textColor)
            background = roundedBg(if (isListening) Color.parseColor("#EF4444") else theme.keyColor, dp(18))
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply {
                setMargins(dp(6), 0, 0, 0)
            }
        }
        topMicBtn = micBtn
        var micHoldTriggered = false
        val micHoldTask = Runnable {
            micHoldTriggered = true
            isVoiceHeld = true
            continuousVoice = true
            vibrateTick()
            startVoiceTyping(false)
        }
        micBtn.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    micHoldTriggered = false
                    mainHandler.postDelayed(micHoldTask, 220)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    mainHandler.removeCallbacks(micHoldTask)
                    if (micHoldTriggered) {
                        isVoiceHeld = false
                        continuousVoice = false
                        stopVoiceTyping()
                    } else {
                        vibrateTick()
                        if (isListening) {
                            isVoiceHeld = false
                            continuousVoice = false
                            stopVoiceTyping()
                        } else {
                            isVoiceHeld = false
                            continuousVoice = true
                            startVoiceTyping(false)
                        }
                    }
                    true
                }
                else -> false
            }
        }
        toolbarRow.addView(micBtn)
    }

    private fun buildVoiceModeDropdown() {
        val prefs = getSharedPreferences("kb_prefs", Context.MODE_PRIVATE)
        val theme = ThemeRegistry.getById(prefs.getString("theme", "dark-charcoal") ?: "dark-charcoal")
        vmodeDropdown.removeAllViews()
        vmodeDropdown.visibility = if (vmodeMenuOpen) View.VISIBLE else View.GONE
        if (!vmodeMenuOpen) return

        listOf("bn" to "Bangla", "en" to "English", "banglish" to "Banglish", "bn2en" to "Bangla→EN").forEach { (code, lbl) ->
            val b = Button(this).apply {
                text = lbl
                textSize = 12f
                isAllCaps = false
                includeFontPadding = false
                gravity = Gravity.CENTER
                minHeight = 0
                minimumHeight = 0
                setPadding(dp(4), 0, dp(4), 0)
                setTextColor(if (voiceMode == code) theme.enterTextColor else theme.textColor)
                background = roundedBg(if (voiceMode == code) theme.accentColor else theme.fnKeyColor, dp(16))
                customTypeface?.let { typeface = it }
                layoutParams = LinearLayout.LayoutParams(0, dp(36), 1f).apply { setMargins(dp(3), 0, dp(3), 0) }
                setOnClickListener {
                    vibrateTick()
                    voiceMode = code
                    vmodeMenuOpen = false
                    renderKeyboard()
                }
            }
            vmodeDropdown.addView(b)
        }
    }

    private fun buildToolsPanel() {
        val prefs = getSharedPreferences("kb_prefs", Context.MODE_PRIVATE)
        val curId = prefs.getString("theme", "dark-charcoal") ?: "dark-charcoal"
        val theme = ThemeRegistry.getById(curId)
        toolsPanel.removeAllViews()
        toolsPanel.visibility = if (toolsOpen) View.VISIBLE else View.GONE
        if (!toolsOpen) return

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        ThemeRegistry.themes.take(4).forEach { th ->
            val b = Button(this).apply {
                text = th.name.split(" ").first()
                textSize = 12f
                isAllCaps = false
                includeFontPadding = false
                gravity = Gravity.CENTER
                minHeight = 0
                minimumHeight = 0
                setPadding(dp(4), 0, dp(4), 0)
                setTextColor(if (curId == th.id) theme.enterTextColor else theme.textColor)
                background = roundedBg(if (curId == th.id) theme.accentColor else theme.fnKeyColor, dp(14))
                layoutParams = LinearLayout.LayoutParams(0, dp(36), 1f).apply { setMargins(dp(3), 0, dp(3), 0) }
                setOnClickListener {
                    prefs.edit().putString("theme", th.id).apply()
                    toolsOpen = false
                    renderKeyboard()
                }
            }
            row.addView(b)
        }
        toolsPanel.addView(row)
    }

    private fun buildClipboardPanel() {
        val prefs = getSharedPreferences("kb_prefs", Context.MODE_PRIVATE)
        val theme = ThemeRegistry.getById(prefs.getString("theme", "dark-charcoal") ?: "dark-charcoal")
        clipboardPanel.removeAllViews()
        clipboardPanel.visibility = if (clipOpen) View.VISIBLE else View.GONE
        if (!clipOpen) return

        val items = getClipItems()
        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(150))
        }
        val listCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        if (items.isEmpty()) {
            listCol.addView(TextView(this).apply {
                text = "Clipboard is empty"
                setTextColor(theme.iconTint)
                gravity = Gravity.CENTER
                setPadding(0, dp(20), 0, dp(20))
            })
        } else {
            items.forEach { txt ->
                val b = Button(this).apply {
                    text = if (txt.length > 55) txt.take(55) + "..." else txt
                    textSize = 12.5f
                    isAllCaps = false
                    gravity = Gravity.START or Gravity.CENTER_VERTICAL
                    setTextColor(theme.textColor)
                    background = roundedBg(theme.keyColor, dp(10))
                    customTypeface?.let { typeface = it }
                    setPadding(dp(12), dp(6), dp(12), dp(6))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { setMargins(0, dp(3), 0, dp(3)) }
                    setOnClickListener {
                        currentInputConnection?.commitText(txt, 1)
                        clipOpen = false
                        renderKeyboard()
                    }
                }
                listCol.addView(b)
            }
        }
        scroll.addView(listCol)
        clipboardPanel.addView(scroll)
    }

    private fun renderNumpad() {
        val prefs = getSharedPreferences("kb_prefs", Context.MODE_PRIVATE)
        val th = ThemeRegistry.getById(prefs.getString("theme", "dark-charcoal") ?: "dark-charcoal")
        val isBn = activeLang == "bn"
        val rows = if (isBn) {
            listOf(
                listOf("+", "১", "২", "৩", "%"),
                listOf("-", "৪", "৫", "৬", "␣"),
                listOf("*", "৭", "৮", "৯", "⌫")
            )
        } else {
            listOf(
                listOf("+", "1", "2", "3", "%"),
                listOf("-", "4", "5", "6", "␣"),
                listOf("*", "7", "8", "9", "⌫")
            )
        }

        rows.forEach { r ->
            val rowLayout = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            r.forEachIndexed { idx, lbl ->
                val w = if (idx in 1..3) 1.3f else 0.9f
                if (lbl == "⌫") {
                    val b = ImageButton(this).apply {
                        setImageResource(R.drawable.ic_backspace)
                        setColorFilter(th.textColor)
                        background = roundedBg(th.fnKeyColor, dp(8))
                        scaleType = ImageView.ScaleType.CENTER_INSIDE
                        layoutParams = LinearLayout.LayoutParams(0, dp(48), w).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) }
                    }
                    attachHoldBackspace(b)
                    rowLayout.addView(b)
                } else {
                    val b = Button(this).apply {
                        text = lbl
                        textSize = if (idx in 1..3) 21f else 17f
                        isAllCaps = false
                        setTextColor(th.textColor)
                        background = roundedBg(if (idx in 1..3) th.keyColor else th.fnKeyColor, dp(8))
                        customTypeface?.let { typeface = it }
                        layoutParams = LinearLayout.LayoutParams(0, dp(48), w).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) }
                        setOnClickListener {
                            vibrateTick()
                            currentInputConnection?.commitText(if (lbl == "␣") " " else lbl, 1)
                        }
                    }
                    rowLayout.addView(b)
                }
            }
            keysContainer.addView(rowLayout)
        }

        val br = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val zeroChar = if (isBn) "০" else "0"
        val items = listOf(
            (if (isBn) "কখগ" else "ABC") to 1.2f,
            "," to 0.8f,
            "!?#" to 0.9f,
            zeroChar to 1.5f,
            "=" to 0.8f,
            "." to 0.8f,
            "↵" to 1.3f
        )
        items.forEach { (lbl, w) ->
            if (lbl == "↵") {
                val act = getActiveImeAction()
                val isSearch = act == EditorInfo.IME_ACTION_SEARCH
                val eb = ImageButton(this).apply {
                    setImageResource(if (isSearch) R.drawable.ic_search else R.drawable.ic_enter)
                    setColorFilter(th.enterTextColor)
                    background = roundedBg(th.accentColor, dp(20))
                    scaleType = ImageView.ScaleType.CENTER_INSIDE
                    layoutParams = LinearLayout.LayoutParams(0, dp(44), w).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) }
                    setOnClickListener {
                        vibrateTick()
                        closePopups()
                        performEnterOrAction()
                    }
                }
                br.addView(eb)
            } else {
                val b = Button(this).apply {
                    text = lbl
                    textSize = if (lbl == zeroChar) 20f else 14f
                    isAllCaps = false
                    setTextColor(th.textColor)
                    background = roundedBg(if (lbl == zeroChar) th.keyColor else th.fnKeyColor, dp(8))
                    customTypeface?.let { typeface = it }
                    layoutParams = LinearLayout.LayoutParams(0, dp(44), w).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) }
                    setOnClickListener {
                        vibrateTick()
                        when (lbl) {
                            "ABC", "কখগ" -> { layer = "alpha"; renderKeyboard() }
                            "!?#" -> { layer = "sym"; renderKeyboard() }
                            else -> currentInputConnection?.commitText(lbl, 1)
                        }
                    }
                }
                br.addView(b)
            }
        }
        keysContainer.addView(br)
    }

    private fun renderKeyboard() {
        val prefs = getSharedPreferences("kb_prefs", Context.MODE_PRIVATE)
        val theme = ThemeRegistry.getById(prefs.getString("theme", "dark-charcoal") ?: "dark-charcoal")
        rootContainer.setBackgroundColor(theme.bgColor)
        voiceStatusText.setTextColor(theme.accentColor)

        // Check Remote Admin Lock or Force Update
        if (!remoteConfig.appEnabled || (remoteConfig.forceUpdate && RemoteAdminClient.CURRENT_VERSION_CODE < remoteConfig.latestVersionCode)) {
            toolbarRow.visibility = View.GONE
            vmodeDropdown.visibility = View.GONE
            toolsPanel.visibility = View.GONE
            clipboardPanel.visibility = View.GONE
            keysContainer.removeAllViews()
            val msg = if (!remoteConfig.appEnabled) remoteConfig.disabledMessage else "A new update is available. Please download the update to continue."
            val tv = TextView(this).apply {
                text = msg
                textSize = 14f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                setPadding(dp(16), dp(28), dp(16), dp(16))
            }
            keysContainer.addView(tv)
            if (remoteConfig.forceUpdate && remoteConfig.updateUrl.isNotBlank()) {
                val upBtn = Button(this).apply {
                    text = "Download Update"
                    setTextColor(theme.enterTextColor)
                    background = roundedBg(theme.accentColor, dp(16))
                    setOnClickListener {
                        val i = Intent(Intent.ACTION_VIEW, Uri.parse(remoteConfig.updateUrl)).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        startActivity(i)
                    }
                }
                keysContainer.addView(upBtn)
            }
            return
        }

        toolbarRow.visibility = View.VISIBLE
        buildToolbar()
        buildVoiceModeDropdown()
        buildToolsPanel()
        buildClipboardPanel()

        keysContainer.removeAllViews()
        if (layer == "numpad") {
            renderNumpad()
            return
        }

        buildDiacriticBar()
        bnRow1Buttons.clear()
        bnRiButton = null

        val rows = when {
            layer == "sym" -> symRows
            activeLang == "en" -> enRows
            activeLang == "hi" -> hiRows
            activeLang == "ar" -> arRows
            else -> bnRows
        }
        val keyHeightDp = if (activeLang == "bn" && layer == "alpha") 43 else 46

        rows.forEachIndexed { rowIdx, row ->
            val rowLayout = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.forEachIndexed { colIdx, keyLabel ->
                if (keyLabel == "⌫") {
                    val b = ImageButton(this).apply {
                        setImageResource(R.drawable.ic_backspace)
                        setColorFilter(theme.textColor)
                        background = roundedBg(theme.fnKeyColor, dp(6))
                        scaleType = ImageView.ScaleType.CENTER_INSIDE
                        layoutParams = LinearLayout.LayoutParams(0, dp(keyHeightDp), 1.45f).apply {
                            setMargins(dp(2), dp(2), dp(2), dp(3))
                        }
                    }
                    attachHoldBackspace(b)
                    rowLayout.addView(b)
                } else if (activeLang == "bn" && layer == "alpha" && keyLabel == "◌্") {
                    val box = FrameLayout(this).apply {
                        background = roundedBg(theme.keyColor, dp(6))
                        layoutParams = LinearLayout.LayoutParams(0, dp(keyHeightDp), 1f).apply {
                            setMargins(dp(2), dp(2), dp(2), dp(3))
                        }
                    }
                    val mainTv = TextView(this).apply {
                        text = "◌্"
                        textSize = 21f
                        setTextColor(theme.accentColor)
                        gravity = Gravity.CENTER
                        customTypeface?.let { typeface = it }
                    }
                    val subTv = TextView(this).apply {
                        text = "ং"
                        textSize = 10f
                        setTextColor(theme.iconTint)
                        gravity = Gravity.TOP or Gravity.END
                        setPadding(0, dp(2), dp(4), 0)
                        customTypeface?.let { typeface = it }
                    }
                    box.addView(mainTv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                    box.addView(subTv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                    var dHold = false
                    val dTask = Runnable {
                        dHold = true
                        vibrateTick()
                        diacriticBarOpen = true
                        buildDiacriticBar()
                    }
                    box.setOnTouchListener { _, ev ->
                        when (ev.action) {
                            MotionEvent.ACTION_DOWN -> {
                                dHold = false
                                mainHandler.postDelayed(dTask, 260)
                                true
                            }
                            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                                mainHandler.removeCallbacks(dTask)
                                if (!dHold) {
                                    vibrateTick()
                                    currentInputConnection?.commitText("্", 1)
                                    resetBanglaHomeRow()
                                    diacriticBarOpen = true
                                    buildDiacriticBar()
                                }
                                true
                            }
                            else -> false
                        }
                    }
                    rowLayout.addView(box)
                } else {
                    val isBnAlpha = activeLang == "bn" && layer == "alpha"
                    val isRow1Kar = isBnAlpha && rowIdx == 0
                    val isRiKey = isBnAlpha && rowIdx == 4 && keyLabel == "ঋ"
                    val isTeal = isRow1Kar || isRiKey
                    val btn = Button(this).apply {
                        val display = when {
                            isRow1Kar && activeConsonant != null -> activeConsonant + karMap[colIdx]
                            isRiKey && activeConsonant != null -> activeConsonant + "ৃ"
                            activeLang == "en" && layer == "alpha" && isShift && keyLabel.length == 1 -> keyLabel.uppercase()
                            else -> keyLabel
                        }
                        text = display
                        textSize = when {
                            keyLabel == "⇧" || keyLabel == "123" -> 16f
                            activeLang == "en" && layer == "alpha" && keyLabel.length == 1 && keyLabel[0].isLetter() -> 23f
                            else -> 21.5f
                        }
                        isAllCaps = false
                        includeFontPadding = false
                        gravity = Gravity.CENTER
                        minHeight = 0
                        minimumHeight = 0
                        customTypeface?.let { typeface = it }
                        setPadding(0, 0, 0, 0)
                        val isFn = keyLabel == "⇧" || keyLabel == "123"
                        setTextColor(if (isTeal) theme.accentColor else theme.textColor)
                        background = roundedBg(if (isFn) theme.fnKeyColor else theme.keyColor, dp(6))
                        layoutParams = LinearLayout.LayoutParams(0, dp(keyHeightDp), if (isFn) 1.45f else 1f).apply {
                            setMargins(dp(2), dp(2), dp(2), dp(3))
                        }
                        setOnClickListener {
                            vibrateTick()
                            closePopups()
                            if (diacriticBarOpen) {
                                diacriticBarOpen = false
                                buildDiacriticBar()
                            }
                            when {
                                keyLabel == "⇧" -> { isShift = !isShift; renderKeyboard() }
                                keyLabel == "123" -> { layer = "numpad"; renderKeyboard() }
                                isRow1Kar -> {
                                    if (activeConsonant != null) {
                                        val k = karMap[colIdx]
                                        if (k.isNotEmpty()) currentInputConnection?.commitText(k, 1)
                                        resetBanglaHomeRow()
                                    } else {
                                        currentInputConnection?.commitText(keyLabel, 1)
                                    }
                                }
                                isRiKey -> {
                                    if (activeConsonant != null) {
                                        currentInputConnection?.commitText("ৃ", 1)
                                        resetBanglaHomeRow()
                                    } else {
                                        currentInputConnection?.commitText("ঋ", 1)
                                    }
                                }
                                else -> {
                                    currentInputConnection?.commitText(display, 1)
                                    if (isBnAlpha && bnConsonants.contains(display)) {
                                        activeConsonant = display
                                        updateBanglaKarRow()
                                    } else {
                                        resetBanglaHomeRow()
                                    }
                                    if (activeLang == "en" && layer == "alpha") {
                                        val prev = isShift
                                        updateEnglishAutoCaps()
                                        if (prev != isShift) renderKeyboard()
                                    } else if (isShift) {
                                        isShift = false
                                        renderKeyboard()
                                    }
                                }
                            }
                        }
                    }
                    if (isRow1Kar) bnRow1Buttons.add(btn)
                    if (isRiKey) bnRiButton = btn
                    rowLayout.addView(btn)
                }
            }
            keysContainer.addView(rowLayout)
        }

        // Bottom Row
        val bottomRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val symLabel = if (layer == "sym") (if (activeLang == "bn") "কখগ" else "ABC") else (if (activeLang == "bn") "?১২৩" else "?123")
        bottomRow.addView(Button(this).apply {
            text = symLabel
            textSize = 13f
            isAllCaps = false
            setTextColor(theme.textColor)
            background = roundedBg(theme.fnKeyColor, dp(6))
            customTypeface?.let { typeface = it }
            setPadding(0, 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, dp(40), 1.35f).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) }
            setOnClickListener {
                vibrateTick()
                layer = if (layer == "alpha") "numpad" else "alpha"
                renderKeyboard()
            }
        })

        val commaChar = if (activeLang == "ar") "،" else ","
        bottomRow.addView(Button(this).apply {
            text = commaChar
            textSize = 19f
            setTextColor(theme.textColor)
            background = roundedBg(theme.fnKeyColor, dp(6))
            setPadding(0, 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, dp(42), 0.95f).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) }
            setOnClickListener { vibrateTick(); closePopups(); currentInputConnection?.commitText(commaChar, 1); resetBanglaHomeRow() }
        })

        bottomRow.addView(ImageButton(this).apply {
            setImageResource(R.drawable.ic_globe)
            setColorFilter(theme.accentColor)
            background = roundedBg(theme.fnKeyColor, dp(6))
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            layoutParams = LinearLayout.LayoutParams(0, dp(40), 1.1f).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) }
            setOnClickListener { vibrateTick(); cycleLanguage() }
        })

        // Spacebar: Tap = Space, Press & Hold = Push-to-Talk Voice Typing!
        val spaceBtn = ImageButton(this).apply {
            setImageResource(R.drawable.ic_mic)
            setColorFilter(theme.iconTint)
            background = roundedBg(theme.keyColor, dp(6))
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            layoutParams = LinearLayout.LayoutParams(0, dp(40), 3.5f).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) }
        }
        var holdTriggered = false
        val holdTask = Runnable {
            holdTriggered = true
            isVoiceHeld = true
            continuousVoice = true
            vibrateTick()
            startVoiceTyping(false)
        }
        spaceBtn.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    holdTriggered = false
                    mainHandler.postDelayed(holdTask, 220)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    mainHandler.removeCallbacks(holdTask)
                    if (!holdTriggered) {
                        vibrateTick()
                        closePopups()
                        currentInputConnection?.commitText(" ", 1)
                        resetBanglaHomeRow()
                        if (activeLang == "en" && layer == "alpha") {
                            val prev = isShift
                            updateEnglishAutoCaps()
                            if (prev != isShift) renderKeyboard()
                        }
                    } else {
                        isVoiceHeld = false
                        continuousVoice = false
                        if (isListening) stopVoiceTyping()
                    }
                    true
                }
                else -> false
            }
        }
        bottomRow.addView(spaceBtn)

        val dotChar = if (activeLang == "bn" || activeLang == "hi") "।" else "."
        bottomRow.addView(Button(this).apply {
            text = dotChar
            textSize = 19f
            includeFontPadding = false
            gravity = Gravity.CENTER
            minHeight = 0
            minimumHeight = 0
            setTextColor(theme.textColor)
            background = roundedBg(theme.fnKeyColor, dp(6))
            setPadding(0, 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, dp(42), 0.95f).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) }
            setOnClickListener {
                vibrateTick()
                closePopups()
                currentInputConnection?.commitText(dotChar, 1)
                resetBanglaHomeRow()
                if (activeLang == "en" && layer == "alpha") {
                    val prev = isShift
                    updateEnglishAutoCaps()
                    if (prev != isShift) renderKeyboard()
                }
            }
        })

        val imeAct = getActiveImeAction()
        val hasImeAction = imeAct != EditorInfo.IME_ACTION_NONE && imeAct != EditorInfo.IME_ACTION_UNSPECIFIED
        val isSearchAct = imeAct == EditorInfo.IME_ACTION_SEARCH
        bottomRow.addView(ImageButton(this).apply {
            setImageResource(if (isSearchAct) R.drawable.ic_search else R.drawable.ic_enter)
            setColorFilter(if (hasImeAction) theme.enterTextColor else theme.textColor)
            background = roundedBg(if (hasImeAction) theme.accentColor else theme.fnKeyColor, dp(21))
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            layoutParams = LinearLayout.LayoutParams(0, dp(42), 1.5f).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) }
            setOnClickListener {
                vibrateTick()
                closePopups()
                resetBanglaHomeRow()
                performEnterOrAction()
            }
        })

        keysContainer.addView(bottomRow)
    }

    private fun updateBanglaKarRow() {
        if (activeLang != "bn" || layer != "alpha") return
        val baseRows = bnRows[0]
        bnRow1Buttons.forEachIndexed { idx, btn ->
            btn.text = if (activeConsonant != null) activeConsonant + karMap[idx] else baseRows[idx]
        }
        bnRiButton?.text = if (activeConsonant != null) activeConsonant + "ৃ" else "ঋ"
    }

    private fun getActiveImeAction(): Int {
        val info = currentInputEditorInfo ?: return EditorInfo.IME_ACTION_NONE
        if ((info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0) {
            return EditorInfo.IME_ACTION_NONE
        }
        return info.imeOptions and EditorInfo.IME_MASK_ACTION
    }

    private fun performEnterOrAction() {
        val ic = currentInputConnection ?: return
        val action = getActiveImeAction()
        if (action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
            val handled = ic.performEditorAction(action)
            if (!handled) {
                sendDefaultEditorAction(true)
            }
        } else {
            ic.commitText("\n", 1)
        }
        if (activeLang == "en" && layer == "alpha") {
            val prev = isShift
            updateEnglishAutoCaps()
            if (prev != isShift) renderKeyboard()
        }
    }

    private fun updateEnglishAutoCaps() {
        if (activeLang != "en" || layer != "alpha") return
        val ic = currentInputConnection
        val before = ic?.getTextBeforeCursor(16, 0)?.toString() ?: ""
        isShift = before.isEmpty() || Regex("""[.!?\n]\s*$""").containsMatchIn(before)
    }

    private fun closePopups() {
        if (clipOpen) {
            clipOpen = false
            clipboardPanel.visibility = View.GONE
        }
        if (toolsOpen) {
            toolsOpen = false
            toolsPanel.visibility = View.GONE
        }
        if (vmodeMenuOpen) {
            vmodeMenuOpen = false
            vmodeDropdown.visibility = View.GONE
        }
    }

    private fun resetBanglaHomeRow() {
        if (diacriticBarOpen) {
            diacriticBarOpen = false
            diacriticBar.visibility = View.GONE
        }
        if (activeConsonant != null) {
            activeConsonant = null
            updateBanglaKarRow()
        }
    }

    private fun buildDiacriticBar() {
        val prefs = getSharedPreferences("kb_prefs", Context.MODE_PRIVATE)
        val theme = ThemeRegistry.getById(prefs.getString("theme", "dark-charcoal") ?: "dark-charcoal")
        diacriticBar.removeAllViews()
        diacriticBar.visibility = if (diacriticBarOpen && activeLang == "bn" && layer == "alpha") View.VISIBLE else View.GONE
        if (diacriticBar.visibility != View.VISIBLE) return

        listOf("্", "ং", "ঃ", "ঁ").forEach { ch ->
            val b = Button(this).apply {
                text = ch
                textSize = 20f
                isAllCaps = false
                setTextColor(theme.accentColor)
                background = roundedBg(theme.keyColor, dp(8))
                customTypeface?.let { typeface = it }
                includeFontPadding = false
                gravity = Gravity.CENTER
                minHeight = 0
                minimumHeight = 0
                setPadding(0, 0, 0, 0)
                layoutParams = LinearLayout.LayoutParams(dp(56), dp(36)).apply { setMargins(dp(4), 0, dp(4), 0) }
                setOnClickListener {
                    vibrateTick()
                    val before = currentInputConnection?.getTextBeforeCursor(1, 0)?.toString()
                    if (!(ch == "্" && before == "্")) {
                        currentInputConnection?.commitText(ch, 1)
                    }
                    diacriticBarOpen = false
                    buildDiacriticBar()
                    resetBanglaHomeRow()
                }
            }
            diacriticBar.addView(b)
        }
    }

    private fun cycleLanguage() {
        val prefs = getSharedPreferences("kb_prefs", Context.MODE_PRIVATE)
        val enabled = listOf("bn", "en", "hi", "ar").filter { prefs.getBoolean("lang_" + it, true) }
        val list = enabled.ifEmpty { listOf("bn") }
        activeLang = list[(list.indexOf(activeLang) + 1) % list.size]
        layer = "alpha"
        isShift = false
        activeConsonant = null
        diacriticBarOpen = false
        updateEnglishAutoCaps()
        renderKeyboard()
    }

    private fun updateMicButtonVisual() {
        val prefs = getSharedPreferences("kb_prefs", Context.MODE_PRIVATE)
        val theme = ThemeRegistry.getById(prefs.getString("theme", "dark-charcoal") ?: "dark-charcoal")
        topMicBtn?.apply {
            setColorFilter(if (isListening) Color.WHITE else theme.textColor)
            background = roundedBg(if (isListening) Color.parseColor("#EF4444") else theme.keyColor, dp(18))
        }
    }

    private fun muteBeepTemporarily(mute: Boolean) {
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            val dir = if (mute) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, 0)
            }
        } catch (_: Throwable) {}
    }

    private fun startVoiceTyping(silent: Boolean = false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
            checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
        ) {
            Toast.makeText(this, "Please allow Microphone permission in Voice Keyboard Pro", Toast.LENGTH_SHORT).show()
            isListening = false
            continuousVoice = false
            isVoiceHeld = false
            updateMicButtonVisual()
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, "Voice engine not found on this device", Toast.LENGTH_SHORT).show()
            return
        }
        isListening = true
        voiceStatusText.visibility = View.VISIBLE
        voiceStatusText.text = (if (continuousVoice) "Listening continuously... (" else "Listening... (") + vmodeLabel(voiceMode) + ")"
        updateMicButtonVisual()

        mainHandler.post {
            try {
                if (silent) {
                    muteBeepTemporarily(true)
                    mainHandler.postDelayed({ muteBeepTemporarily(false) }, 380)
                }
                if (speechRecognizer == null) {
                    speechRecognizer = SpeechRecognizer.createSpeechRecognizer(applicationContext).apply {
                        setRecognitionListener(object : RecognitionListener {
                            override fun onReadyForSpeech(params: Bundle?) {}
                            override fun onBeginningOfSpeech() {}
                            override fun onRmsChanged(rmsdB: Float) {}
                            override fun onBufferReceived(buffer: ByteArray?) {}
                            override fun onEndOfSpeech() {}
                            override fun onError(error: Int) {
                                val retryable = error == SpeechRecognizer.ERROR_NO_MATCH ||
                                    error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                                if (retryable && (continuousVoice || isVoiceHeld) && isListening) {
                                    mainHandler.postDelayed({ if (isListening) startVoiceTyping(true) }, 250)
                                } else {
                                    if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY || error == SpeechRecognizer.ERROR_CLIENT) {
                                        try { speechRecognizer?.destroy() } catch (_: Throwable) {}
                                        speechRecognizer = null
                                    }
                                    if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                                        Toast.makeText(this@BanglaVoiceImeService, "Microphone permission required", Toast.LENGTH_SHORT).show()
                                    }
                                    isListening = false
                                    continuousVoice = false
                                    isVoiceHeld = false
                                    voiceStatusText.visibility = View.GONE
                                    updateMicButtonVisual()
                                }
                            }
                            override fun onResults(results: Bundle?) {
                                val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                                if (!spoken.isNullOrBlank()) handleSpokenText(spoken)
                                if ((continuousVoice || isVoiceHeld) && isListening) {
                                    mainHandler.postDelayed({ if (isListening) startVoiceTyping(true) }, 140)
                                } else {
                                    isListening = false
                                    voiceStatusText.visibility = View.GONE
                                    updateMicButtonVisual()
                                }
                            }
                            override fun onPartialResults(partialResults: Bundle?) {
                                val p = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                                if (!p.isNullOrBlank()) voiceStatusText.text = p
                            }
                            override fun onEvent(eventType: Int, params: Bundle?) {}
                        })
                    }
                }
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (voiceMode == "en") "en-US" else "bn-BD")
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 3500L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 3500L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 10000L)
                }
                speechRecognizer?.startListening(intent)
            } catch (_: Throwable) {
                muteBeepTemporarily(false)
                try { speechRecognizer?.destroy() } catch (_: Throwable) {}
                speechRecognizer = null
                isListening = false
                continuousVoice = false
                isVoiceHeld = false
                voiceStatusText.visibility = View.GONE
                updateMicButtonVisual()
            }
        }
    }

    private fun stopVoiceTyping() {
        isListening = false
        continuousVoice = false
        isVoiceHeld = false
        voiceStatusText.visibility = View.GONE
        updateMicButtonVisual()
        try { speechRecognizer?.stopListening() } catch (_: Throwable) {}
    }

    private fun handleSpokenText(spoken: String) {
        val prefs = getSharedPreferences("kb_prefs", Context.MODE_PRIVATE)
        val autoPunc = prefs.getBoolean("auto_punc", true)
        when (voiceMode) {
            "bn" -> currentInputConnection?.commitText(AutoPunctuator.apply(spoken, "bn", autoPunc) + " ", 1)
            "en" -> currentInputConnection?.commitText(AutoPunctuator.apply(spoken, "en", autoPunc) + " ", 1)
            "banglish" -> {
                val puncBn = AutoPunctuator.apply(spoken, "bn", autoPunc)
                currentInputConnection?.commitText(BanglishTransliterator.convert(puncBn) + " ", 1)
            }
            "bn2en" -> {
                val options = TranslatorOptions.Builder()
                    .setSourceLanguage(TranslateLanguage.BENGALI)
                    .setTargetLanguage(TranslateLanguage.ENGLISH)
                    .build()
                val translator = Translation.getClient(options)
                translator.downloadModelIfNeeded(DownloadConditions.Builder().build())
                    .addOnSuccessListener {
                        translator.translate(spoken)
                            .addOnSuccessListener { tr ->
                                currentInputConnection?.commitText(AutoPunctuator.apply(tr, "en", autoPunc) + " ", 1)
                            }
                            .addOnFailureListener { currentInputConnection?.commitText(spoken + " ", 1) }
                    }
                    .addOnFailureListener { currentInputConnection?.commitText(spoken + " ", 1) }
            }
        }
    }

    private fun roundedBg(color: Int, radiusPx: Int): GradientDrawable {
        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = radiusPx.toFloat()
        }
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()
    }

    override fun onDestroy() {
        speechRecognizer?.destroy()
        super.onDestroy()
    }
}
