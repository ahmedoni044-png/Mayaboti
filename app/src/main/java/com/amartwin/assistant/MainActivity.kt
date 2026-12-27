package com.amartwin.assistant

import android.Manifest
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Rational
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private data class VoicePreset(
        val id: Int,
        val voiceName: String,
        val label: String,
        val mp3Pitch: Float,
        val mp3Speed: Float,
        val fallbackPitch: Float,
        val fallbackRate: Float,
        val previewText: String
    )

    private data class FetchTtsResult(
        val file: File,
        val source: String
    )

    companion object {
        private const val KEY_SERVER_URL = "server_url"
        private const val KEY_AUTO_LISTEN = "auto_listen"
        private const val KEY_AUTO_PIP = "auto_pip"
        private const val KEY_THEME_ID = "app_theme_id"
        private const val KEY_VOICE_PRESET_ID = "voice_preset_id"
        private const val ACTION_PIP_TOGGLE_VOICE = "com.amartwin.assistant.ACTION_PIP_TOGGLE_VOICE"
        private const val DEFAULT_SERVER_URL = "https://amar-twin-server.onrender.com"
        private const val DEFAULT_PERSONA_NAME = "Mostakim Ahamed"
        private const val PERSONA_NICKNAME = ""
        private const val PERSONA_TONE = "আন্তরিক ও ঘরোয়া"
        private const val PERSONA_STYLE = "স্বাভাবিক চলিত বাংলা"
        private const val PERSONA_PHRASES = "আসসালামু আলাইকুম, ইনশাআল্লাহ, ঠিক আছে, একটু পরে দেখছি"
        private const val WELCOME_TEXT =
            "আসসালামু আলাইকুম! আমি মায়াবতী। বলুন: “আমার হোয়াটসঅ্যাপ চেক করো”, “আমার মতো করে একটা ইমেইল ড্রাফট করো”, “আম্মুকে কল দাও” অথবা “ইউটিউব খুলে দাও”!"

        private val VOICE_PRESETS = listOf(
            VoicePreset(0, "Kore", "কোরে (নারী)", 0.96f, 1.05f, 1.02f, 1.04f, "আসসালামু আলাইকুম, আমি মায়াবতী। আমি স্পষ্ট ও স্মার্ট তরুণী কণ্ঠে কথা বলবো।"),
            VoicePreset(1, "Aoede", "আয়োড (নারী)", 0.90f, 0.98f, 0.95f, 0.98f, "হ্যালো, আমি মায়াবতী। আমি শান্ত ও পরিপক্ব নারী কণ্ঠে কথা বলছি।"),
            VoicePreset(2, "Zephyr", "জেফির (নারী)", 1.00f, 1.09f, 1.08f, 1.06f, "হ্যালো! আমি মায়াবতী, সতেজ ও চটপটে কণ্ঠে বলছি।"),
            VoicePreset(3, "Puck", "পাক (পুরুষ)", 0.80f, 1.03f, 0.98f, 1.04f, "আসসালামু আলাইকুম, আমি পাক। আমি চটপটে পুরুষ কণ্ঠে কথা বলবো।"),
            VoicePreset(4, "Charon", "ক্যারন (পুরুষ)", 0.68f, 0.94f, 0.80f, 0.94f, "আসসালামু আলাইকুম, আমি ক্যারন। আমি গম্ভীর পুরুষ কণ্ঠে কথা বলছি।")
        )
    }

    private lateinit var mainRootLayout: LinearLayout
    private lateinit var headerBar: LinearLayout
    private lateinit var inputRow: LinearLayout
    private lateinit var tvAppTitle: TextView
    private lateinit var tvAccount: TextView
    private lateinit var tvStatus: TextView
    private lateinit var tvConversation: TextView
    private lateinit var scrollChat: ScrollView
    private lateinit var etMessage: EditText
    private lateinit var btnSend: Button
    private lateinit var btnSpeak: Button
    private lateinit var btnEnterPip: Button
    private lateinit var btnAccessibilitySettings: Button
    private lateinit var btnNotificationSettings: Button
    private lateinit var settingsPanel: ScrollView
    private lateinit var etServerUrl: EditText
    private lateinit var cbAutoListen: CheckBox
    private lateinit var cbAutoPip: CheckBox
    private lateinit var voiceButtons: List<Button>

    private val executor = Executors.newSingleThreadExecutor()
    private val ttsExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val history = mutableListOf<Pair<String, String>>()
    private val playbackSeq = AtomicInteger(0)

    private var speechRecognizer: SpeechRecognizer? = null
    private var needsRecognizerReset = false
    private var consecutiveMicErrors = 0
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var mediaPlayer: MediaPlayer? = null
    private var selectedVoicePresetId = 0

    private var isListening = false
    private var isVoiceSessionActive = false
    private var isWaitingForReply = false
    private var isHttpInFlight = false

    private var serverUrl = DEFAULT_SERVER_URL
    private var autoPipEnabled = true
    private var suppressAutoPipOnce = false

    private var pendingCallQuery = ""
    private var pendingCallLabel = ""
    private var pendingCallFallbackUrl = ""

    private var userUid = "guest"
    private var userEmail = ""
    private var userName = DEFAULT_PERSONA_NAME
    private var isGuest = true

    private var initialLeft = 0
    private var initialTop = 0
    private var initialRight = 0
    private var initialBottom = 0

    private val restartListenRunnable = Runnable {
        if (isVoiceSessionActive && !isWaitingForReply && !isListening && !isFinishing && !isDestroyed) {
            if (needsRecognizerReset || speechRecognizer == null) {
                needsRecognizerReset = false
                recreateSpeechRecognizer()
            }
            startListeningInternal()
        }
    }

    private val replyWatchdogRunnable = Runnable {
        if (isVoiceSessionActive && isWaitingForReply && !isFinishing && !isDestroyed) {
            stopAllAudioPlayback()
            isWaitingForReply = false
            isHttpInFlight = false
            needsRecognizerReset = true
            tvStatus.text = "সরাসরি ভয়েস আলাপ চালু — আবার শুনছি..."
            scheduleRestartListening(450)
        }
    }

    private val pipActionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == ACTION_PIP_TOGGLE_VOICE) {
                runOnUiThread {
                    if (isVoiceSessionActive) {
                        stopVoiceSession("ভয়েস আলাপ বন্ধ করা হয়েছে")
                    } else {
                        requestMicAndStartVoiceSession()
                    }
                }
            }
        }
    }

    private val micPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                startVoiceSession()
            } else {
                stopVoiceSession("মাইক্রোফোনের অনুমতি না দিলে কথা শোনা যাবে না")
                Toast.makeText(this, "অনুগ্রহ করে মাইক্রোফোনের অনুমতি দিন।", Toast.LENGTH_SHORT).show()
            }
        }

    private val callPermissionsLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
            val contactsGranted = results[Manifest.permission.READ_CONTACTS] == true ||
                ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
            val query = pendingCallQuery
            val label = pendingCallLabel
            val fallback = pendingCallFallbackUrl
            pendingCallQuery = ""
            pendingCallLabel = ""
            pendingCallFallbackUrl = ""
            if (contactsGranted && query.isNotEmpty()) {
                val res = AppLauncherHelper.openAppAutomatically(
                    context = this,
                    rawAppKey = "dialer",
                    displayName = label,
                    query = query,
                    fallbackUrl = fallback
                )
                tvStatus.text = res.message
                Toast.makeText(this, res.message, Toast.LENGTH_SHORT).show()
            } else {
                tvStatus.text = "নাম ধরে কল করতে Contacts ও Phone অনুমতি দিন।"
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        mainRootLayout = findViewById(R.id.mainRootLayout)
        headerBar = findViewById(R.id.headerBar)
        inputRow = findViewById(R.id.inputRow)

        initialLeft = mainRootLayout.paddingLeft
        initialTop = mainRootLayout.paddingTop
        initialRight = mainRootLayout.paddingRight
        initialBottom = mainRootLayout.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(mainRootLayout) { view, insets ->
            val inPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode
            if (inPip) {
                val p = dp(6)
                view.setPadding(p, p, p, p)
            } else {
                val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
                val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
                val imeVisible = insets.isVisible(WindowInsetsCompat.Type.ime())
                val bottomInset = maxOf(bars.bottom, ime.bottom)
                view.setPadding(
                    initialLeft + bars.left,
                    initialTop + bars.top,
                    initialRight + bars.right,
                    initialBottom + bottomInset
                )
                if (::btnSpeak.isInitialized) {
                    btnSpeak.visibility = if (imeVisible) View.GONE else View.VISIBLE
                }
                if (imeVisible && ::scrollChat.isInitialized) {
                    scrollChat.post { scrollChat.fullScroll(View.FOCUS_DOWN) }
                }
            }
            insets
        }

        tvAppTitle = findViewById(R.id.tvAppTitle)
        tvAccount = findViewById(R.id.tvAccount)
        tvStatus = findViewById(R.id.tvStatus)
        tvConversation = findViewById(R.id.tvConversation)
        scrollChat = findViewById(R.id.scrollChat)
        etMessage = findViewById(R.id.etMessage)
        btnSend = findViewById(R.id.btnSend)
        btnSpeak = findViewById(R.id.btnSpeak)
        btnEnterPip = findViewById(R.id.btnEnterPip)
        btnAccessibilitySettings = findViewById(R.id.btnAccessibilitySettings)
        btnNotificationSettings = findViewById(R.id.btnNotificationSettings)
        settingsPanel = findViewById(R.id.settingsPanel)
        etServerUrl = findViewById(R.id.etServerUrl)
        cbAutoListen = findViewById(R.id.cbAutoListen)
        cbAutoPip = findViewById(R.id.cbAutoPip)

        val btnToggleSettings = findViewById<Button>(R.id.btnToggleSettings)
        val btnClearChat = findViewById<Button>(R.id.btnClearChat)
        val btnSaveServer = findViewById<Button>(R.id.btnSaveServer)
        val btnSignOut = findViewById<Button>(R.id.btnSignOut)
        val btnThemeSea = findViewById<Button>(R.id.btnThemeSea)
        val btnThemeAurora = findViewById<Button>(R.id.btnThemeAurora)
        val btnThemeRose = findViewById<Button>(R.id.btnThemeRose)
        val btnThemeGolden = findViewById<Button>(R.id.btnThemeGolden)
        val btnThemeMidnight = findViewById<Button>(R.id.btnThemeMidnight)

        voiceButtons = listOf(
            findViewById(R.id.btnVoice1),
            findViewById(R.id.btnVoice2),
            findViewById(R.id.btnVoice3),
            findViewById(R.id.btnVoice4),
            findViewById(R.id.btnVoice5)
        )

        val prefs = getSharedPreferences(LoginActivity.PREFS_NAME, MODE_PRIVATE)
        userUid = prefs.getString(LoginActivity.KEY_USER_UID, "guest") ?: "guest"
        userEmail = prefs.getString(LoginActivity.KEY_USER_EMAIL, "").orEmpty()
        userName = prefs.getString(LoginActivity.KEY_USER_NAME, DEFAULT_PERSONA_NAME)
            ?.ifBlank { DEFAULT_PERSONA_NAME } ?: DEFAULT_PERSONA_NAME
        isGuest = prefs.getBoolean(LoginActivity.KEY_IS_GUEST, true)
        val userPhone = prefs.getString(LoginActivity.KEY_USER_PHONE, "").orEmpty()
        val userDistrict = prefs.getString(LoginActivity.KEY_USER_DISTRICT, "").orEmpty()

        tvAccount.text = if (!isGuest && userEmail.isNotEmpty()) {
            val extra = listOf(userPhone, userDistrict).filter { it.isNotBlank() }.joinToString(", ")
            if (extra.isNotEmpty()) "$userName · $userEmail ($extra)" else "$userName · $userEmail"
        } else {
            "গেস্ট মোড"
        }

        val savedUrl = prefs.getString(KEY_SERVER_URL, DEFAULT_SERVER_URL) ?: DEFAULT_SERVER_URL
        serverUrl = if (savedUrl.contains("ais-dev-")) DEFAULT_SERVER_URL else savedUrl
        autoPipEnabled = prefs.getBoolean(KEY_AUTO_PIP, true)
        selectedVoicePresetId = prefs.getInt(KEY_VOICE_PRESET_ID, 0).coerceIn(0, VOICE_PRESETS.lastIndex)
        prefs.edit().putBoolean(KEY_AUTO_LISTEN, true).apply()

        etServerUrl.setText(serverUrl)
        cbAutoListen.isChecked = true
        cbAutoPip.isChecked = autoPipEnabled
        highlightVoiceButtons(selectedVoicePresetId)
        updatePermissionButtonLabels()
        loadUserHistory()

        btnToggleSettings.setOnClickListener {
            updatePermissionButtonLabels()
            settingsPanel.visibility =
                if (settingsPanel.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }

        btnEnterPip.setOnClickListener {
            enterMiniWindow()
        }

        btnAccessibilitySettings.setOnClickListener {
            suppressAutoPipOnce = true
            updatePipParams()
            TwinAccessibilityService.openAccessibilitySettings(this)
            Toast.makeText(
                this,
                "Downloaded Apps / Installed Services → 'আমার টুইন' চালু করুন।",
                Toast.LENGTH_LONG
            ).show()
        }

        btnNotificationSettings.setOnClickListener {
            suppressAutoPipOnce = true
            updatePipParams()
            TwinNotificationListener.openNotificationSettings(this)
            Toast.makeText(
                this,
                "তালিকা থেকে 'আমার টুইন' চালু করে দিন (WhatsApp/Gmail পড়ার জন্য)।",
                Toast.LENGTH_LONG
            ).show()
        }

        btnClearChat.setOnClickListener {
            history.clear()
            prefs.edit().remove(historyPrefKey()).apply()
            tvConversation.text = WELCOME_TEXT
            tvStatus.text = "চ্যাট মুছে ফেলা হয়েছে"
            settingsPanel.visibility = View.GONE
            Toast.makeText(this, "চ্যাট হিস্ট্রি মুছে ফেলা হয়েছে।", Toast.LENGTH_SHORT).show()
        }

        btnSaveServer.setOnClickListener {
            val cleaned = etServerUrl.text.toString().trim().trimEnd('/')
            if (!isSafeServerUrl(cleaned)) {
                Toast.makeText(this, "সঠিক https:// সার্ভার লিংক দিন।", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            serverUrl = cleaned
            autoPipEnabled = cbAutoPip.isChecked
            prefs.edit()
                .putString(KEY_SERVER_URL, serverUrl)
                .putBoolean(KEY_AUTO_LISTEN, true)
                .putBoolean(KEY_AUTO_PIP, autoPipEnabled)
                .putInt(KEY_VOICE_PRESET_ID, selectedVoicePresetId)
                .apply()
            cbAutoListen.isChecked = true
            updatePipParams()
            settingsPanel.visibility = View.GONE
            Toast.makeText(this, "সেটিংস সেভ হয়েছে।", Toast.LENGTH_SHORT).show()
        }

        btnSignOut.setOnClickListener {
            suppressAutoPipOnce = true
            updatePipParams()
            stopVoiceSession("সাইন আউট করা হয়েছে")
            performSignOut()
        }

        cbAutoListen.setOnCheckedChangeListener { _, checked ->
            prefs.edit().putBoolean(KEY_AUTO_LISTEN, checked).apply()
        }

        cbAutoPip.setOnCheckedChangeListener { _, checked ->
            autoPipEnabled = checked
            prefs.edit().putBoolean(KEY_AUTO_PIP, checked).apply()
            updatePipParams()
        }

        voiceButtons.forEachIndexed { index, button ->
            button.setOnClickListener {
                selectedVoicePresetId = index
                prefs.edit().putInt(KEY_VOICE_PRESET_ID, index).apply()
                highlightVoiceButtons(index)
                val preset = VOICE_PRESETS[index]
                cancelReplyWatchdog()
                isWaitingForReply = false
                try {
                    speechRecognizer?.cancel()
                } catch (_: Exception) {}
                isListening = false
                speakWithServerVoice(preset.previewText, preset, isPreview = true)
            }
        }

        btnSend.setOnClickListener {
            val text = etMessage.text.toString().trim()
            if (text.isNotEmpty()) {
                etMessage.setText("")
                sendToAssistant(text)
            }
        }

        btnSpeak.setOnClickListener {
            if (isVoiceSessionActive) {
                stopVoiceSession("ভয়েস আলাপ বন্ধ করা হয়েছে")
            } else {
                requestMicAndStartVoiceSession()
            }
        }

        val savedTheme = prefs.getString(KEY_THEME_ID, "sea-glass") ?: "sea-glass"
        applySelectedTheme(savedTheme)

        val themeButtons = listOf(
            "sea-glass" to btnThemeSea,
            "aurora-twilight" to btnThemeAurora,
            "rose-quartz" to btnThemeRose,
            "golden-dew" to btnThemeGolden,
            "midnight-glass" to btnThemeMidnight
        )
        themeButtons.forEach { (themeId, button) ->
            button.setOnClickListener {
                prefs.edit().putString(KEY_THEME_ID, themeId).apply()
                applySelectedTheme(themeId)
            }
        }

        ContextCompat.registerReceiver(
            this,
            pipActionReceiver,
            IntentFilter(ACTION_PIP_TOGGLE_VOICE),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        tts = TextToSpeech(this, this)
        initSpeechRecognizer()
        updatePipParams()
    }

    private fun updatePermissionButtonLabels() {
        val accEnabled = TwinAccessibilityService.isServiceConnected()
        btnAccessibilitySettings.text = if (accEnabled) {
            "Accessibility চালু আছে (অ্যাপ বন্ধ সক্রিয়)"
        } else {
            "Accessibility চালু করুন (অ্যাপ বন্ধ করার অনুমতি)"
        }
        val notifEnabled = TwinNotificationListener.isEnabled(this)
        btnNotificationSettings.text = if (notifEnabled) {
            "নোটিফিকেশন রিডার চালু আছে (WhatsApp/Gmail)"
        } else {
            "নোটিফিকেশন অনুমতি (WhatsApp/Gmail পড়া)"
        }
    }

    private fun shouldAttachNotifications(message: String): Boolean {
        val lower = message.lowercase()
        val keywords = listOf(
            "whatsapp", "হোয়াটসঅ্যাপ", "হোয়াটসঅ্যাপ", "ওয়াটসঅ্যাপ",
            "gmail", "জিমেইল", "ইমেইল", "মেইল", "email", "mail", "inbox",
            "sms", "মেসেজ", "বার্তা", "message", "notification", "নোটিফিকেশন",
            "গুরুত্বপূর্ণ", "সামারি", "summary", "check", "চেক", "অপঠিত", "unread"
        )
        return keywords.any { lower.contains(it) }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun scheduleReplyWatchdog(timeoutMs: Long) {
        mainHandler.removeCallbacks(replyWatchdogRunnable)
        if (isVoiceSessionActive) {
            mainHandler.postDelayed(replyWatchdogRunnable, timeoutMs)
        }
    }

    private fun cancelReplyWatchdog() {
        mainHandler.removeCallbacks(replyWatchdogRunnable)
    }

    private fun highlightVoiceButtons(activeIndex: Int) {
        voiceButtons.forEachIndexed { index, button ->
            if (index == activeIndex) {
                button.setBackgroundResource(R.drawable.bg_glass_primary)
                button.setTextColor(Color.WHITE)
            } else {
                button.setBackgroundResource(R.drawable.bg_glass_outline)
                button.setTextColor(Color.parseColor("#0F172A"))
            }
        }
    }

    private fun stopAllAudioPlayback() {
        playbackSeq.incrementAndGet()
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {}
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {}
        mediaPlayer = null
        try {
            tts?.stop()
        } catch (_: Exception) {}
    }

    private fun resumeListeningIfSessionActive(delayMs: Long = 350L) {
        cancelReplyWatchdog()
        isWaitingForReply = false
        if (isVoiceSessionActive) {
            tvStatus.text = "সরাসরি ভয়েস আলাপ চালু — বাংলায় বলুন..."
            scheduleRestartListening(delayMs)
        }
    }

    private fun speakWithServerVoice(text: String, preset: VoicePreset, isPreview: Boolean) {
        stopAllAudioPlayback()
        val mySeq = playbackSeq.get()
        val endpoint = "$serverUrl/api/twin/tts"
        val previewMp3 = File(cacheDir, "tts_v3_preview_${preset.voiceName}.mp3")
        val previewWav = File(cacheDir, "tts_v3_preview_${preset.voiceName}.wav")

        if (isPreview) {
            tvStatus.text = "ভয়েস লোড হচ্ছে: ${preset.label}..."
        } else {
            scheduleReplyWatchdog(45000L)
        }

        ttsExecutor.execute {
            val fetched = if (isPreview && previewWav.exists() && previewWav.length() > 1000L) {
                FetchTtsResult(previewWav, "gemini")
            } else if (isPreview && previewMp3.exists() && previewMp3.length() > 500L) {
                FetchTtsResult(previewMp3, if (preset.id <= 2) "fallback-bn-female" else "fallback-bn-male")
            } else {
                fetchServerTtsAudio(endpoint, text, preset.voiceName, mySeq, isPreview)
            }

            runOnUiThread {
                if (mySeq != playbackSeq.get() || isFinishing || isDestroyed) {
                    return@runOnUiThread
                }
                if (fetched != null && fetched.file.exists() && fetched.file.length() > 100L) {
                    if (isPreview) {
                        tvStatus.text = "ভয়েস চালু: ${preset.label}"
                    }
                    playAudioFile(fetched.file, fetched.source, mySeq, preset, text, isPreview)
                } else {
                    if (isPreview) {
                        tvStatus.text = "সার্ভার ভয়েস পাওয়া যায়নি—লোকাল ভয়েস চলছে"
                    }
                    fallbackLocalTts(text, preset, isPreview)
                }
            }
        }
    }

    private fun fetchServerTtsAudio(
        endpoint: String,
        text: String,
        voiceName: String,
        mySeq: Int,
        isPreview: Boolean
    ): FetchTtsResult? {
        var conn: HttpURLConnection? = null
        return try {
            val payload = JSONObject().apply {
                put("text", text)
                put("voice", voiceName)
            }
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15000
                readTimeout = 15000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                null
            } else {
                val contentType = conn.getHeaderField("Content-Type").orEmpty().lowercase()
                val source = conn.getHeaderField("X-TTS-Source").orEmpty().lowercase()
                val ext = if (contentType.contains("mpeg") || contentType.contains("mp3")) "mp3" else "wav"
                val targetFile = if (isPreview) {
                    File(cacheDir, "tts_v3_preview_${voiceName}.$ext")
                } else {
                    File(cacheDir, "tts_v3_reply_${mySeq % 4}.$ext")
                }
                val bytes = conn.inputStream.use { it.readBytes() }
                if (bytes.size < 100) {
                    null
                } else {
                    FileOutputStream(targetFile).use { it.write(bytes) }
                    FetchTtsResult(targetFile, source)
                }
            }
        } catch (_: Exception) {
            null
        } finally {
            try {
                conn?.disconnect()
            } catch (_: Exception) {}
        }
    }

    private fun playAudioFile(
        file: File,
        source: String,
        mySeq: Int,
        preset: VoicePreset,
        originalText: String,
        isPreview: Boolean
    ) {
        try {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(file.absolutePath)
                setOnCompletionListener { mp ->
                    try {
                        mp.release()
                    } catch (_: Exception) {}
                    if (mediaPlayer === mp) {
                        mediaPlayer = null
                    }
                    if (mySeq == playbackSeq.get()) {
                        resumeListeningIfSessionActive(350L)
                    }
                }
                setOnErrorListener { mp, _, _ ->
                    try {
                        mp.release()
                    } catch (_: Exception) {}
                    if (mediaPlayer === mp) {
                        mediaPlayer = null
                    }
                    if (mySeq == playbackSeq.get()) {
                        fallbackLocalTts(originalText, preset, isPreview)
                    }
                    true
                }
                prepare()
                if (source != "gemini") {
                    try {
                        playbackParams = PlaybackParams()
                            .setPitch(preset.mp3Pitch)
                            .setSpeed(preset.mp3Speed)
                    } catch (_: Exception) {}
                }
                if (!isPreview) {
                    val safeWait = duration.toLong().coerceAtLeast(4000L) + 4000L
                    scheduleReplyWatchdog(safeWait)
                }
                start()
            }
            mediaPlayer = player
        } catch (_: Exception) {
            fallbackLocalTts(originalText, preset, isPreview)
        }
    }

    private fun fallbackLocalTts(text: String, preset: VoicePreset, isPreview: Boolean) {
        if (!ttsReady) {
            if (!isPreview) {
                resumeListeningIfSessionActive(900L)
            } else if (isVoiceSessionActive) {
                resumeListeningIfSessionActive(600L)
            }
            return
        }
        try {
            if (!isPreview) {
                scheduleReplyWatchdog(25000L)
            }
            tts?.setPitch(preset.fallbackPitch)
            tts?.setSpeechRate(preset.fallbackRate)
            val utteranceId = if (isPreview) "voice_preview" else "reply"
            val result = tts?.speak(text, TextToSpeech.QUEUE_FLUSH, Bundle(), utteranceId)
            if (result != TextToSpeech.SUCCESS) {
                resumeListeningIfSessionActive(800L)
            }
        } catch (_: Exception) {
            resumeListeningIfSessionActive(800L)
        }
    }

    private fun buildPipParams(): PictureInPictureParams? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(4, 5))

        val toggleIntent = Intent(ACTION_PIP_TOGGLE_VOICE).setPackage(packageName)
        val pendingIntent = PendingIntent.getBroadcast(
            this,
            1001,
            toggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val title = if (isVoiceSessionActive) "বন্ধ করুন" else "কথা বলুন"
        val iconRes = if (isVoiceSessionActive) {
            android.R.drawable.ic_media_pause
        } else {
            android.R.drawable.ic_btn_speak_now
        }
        val action = RemoteAction(
            Icon.createWithResource(this, iconRes),
            title,
            title,
            pendingIntent
        )
        builder.setActions(listOf(action))

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(autoPipEnabled && !suppressAutoPipOnce)
            builder.setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }

    private fun updatePipParams() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                buildPipParams()?.let { setPictureInPictureParams(it) }
            } catch (_: Exception) {}
        }
    }

    private fun enterMiniWindow() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            Toast.makeText(this, "এই ফোনে ছোট পর্দা (PiP) সুবিধা সমর্থিত নয়।", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            settingsPanel.visibility = View.GONE
            val params = buildPipParams() ?: return
            enterPictureInPictureMode(params)
        } catch (_: Exception) {
            Toast.makeText(this, "ফোনের সেটিংস থেকে Picture-in-Picture চালু করুন।", Toast.LENGTH_SHORT).show()
        }
    }

    private fun applyPipUi(inPip: Boolean) {
        if (inPip) {
            headerBar.visibility = View.GONE
            settingsPanel.visibility = View.GONE
            inputRow.visibility = View.GONE
            btnSpeak.visibility = View.VISIBLE
            tvStatus.textSize = 10f
            tvConversation.textSize = 11f
            scrollChat.setPadding(dp(8), dp(8), dp(8), dp(8))
            btnSpeak.layoutParams.height = dp(36)
            btnSpeak.textSize = 11f
        } else {
            headerBar.visibility = View.VISIBLE
            inputRow.visibility = View.VISIBLE
            btnSpeak.visibility = View.VISIBLE
            tvStatus.textSize = 12f
            tvConversation.textSize = 15f
            scrollChat.setPadding(dp(16), dp(16), dp(16), dp(16))
            btnSpeak.layoutParams.height = dp(54)
            btnSpeak.textSize = 16f
        }
        btnSpeak.requestLayout()
        updateVoiceButtonLabel()
        ViewCompat.requestApplyInsets(mainRootLayout)
        scrollChat.post { scrollChat.fullScroll(View.FOCUS_DOWN) }
    }

    private fun updateVoiceButtonLabel() {
        val inPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode
        btnSpeak.text = if (isVoiceSessionActive) {
            if (inPip) "বন্ধ করুন" else "ভয়েস আলাপ বন্ধ করুন"
        } else {
            if (inPip) "মাইক চালু" else "মাইকে কথা বলুন"
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (autoPipEnabled && !suppressAutoPipOnce &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S
        ) {
            enterMiniWindow()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        applyPipUi(isInPictureInPictureMode)
    }

    private fun applySelectedTheme(themeId: String) {
        when (themeId) {
            "aurora-twilight" -> {
                mainRootLayout.setBackgroundResource(R.drawable.bg_theme_aurora)
                window.statusBarColor = Color.parseColor("#E3ECFC")
                tvAppTitle.setTextColor(Color.parseColor("#0F172A"))
                tvAccount.setTextColor(Color.parseColor("#475569"))
                tvStatus.setTextColor(Color.parseColor("#0369A1"))
            }
            "rose-quartz" -> {
                mainRootLayout.setBackgroundResource(R.drawable.bg_theme_rose)
                window.statusBarColor = Color.parseColor("#F9E9F2")
                tvAppTitle.setTextColor(Color.parseColor("#0F172A"))
                tvAccount.setTextColor(Color.parseColor("#475569"))
                tvStatus.setTextColor(Color.parseColor("#BE185D"))
            }
            "golden-dew" -> {
                mainRootLayout.setBackgroundResource(R.drawable.bg_theme_golden)
                window.statusBarColor = Color.parseColor("#F1F6EA")
                tvAppTitle.setTextColor(Color.parseColor("#0F172A"))
                tvAccount.setTextColor(Color.parseColor("#475569"))
                tvStatus.setTextColor(Color.parseColor("#B45309"))
            }
            "midnight-glass" -> {
                mainRootLayout.setBackgroundResource(R.drawable.bg_theme_midnight)
                window.statusBarColor = Color.parseColor("#06121D")
                tvAppTitle.setTextColor(Color.parseColor("#F1F5F9"))
                tvAccount.setTextColor(Color.parseColor("#CBD5E1"))
                tvStatus.setTextColor(Color.parseColor("#5EEAD4"))
            }
            else -> {
                mainRootLayout.setBackgroundResource(R.drawable.bg_glass_background)
                window.statusBarColor = Color.parseColor("#EAF3F8")
                tvAppTitle.setTextColor(Color.parseColor("#0F172A"))
                tvAccount.setTextColor(Color.parseColor("#64748B"))
                tvStatus.setTextColor(Color.parseColor("#0F766E"))
            }
        }
    }

    private fun performSignOut() {
        try {
            if (FirebaseApp.getApps(this).isNotEmpty()) {
                FirebaseAuth.getInstance().signOut()
                val webClientIdRes = resources.getIdentifier("default_web_client_id", "string", packageName)
                if (webClientIdRes != 0) {
                    val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                        .requestIdToken(getString(webClientIdRes))
                        .requestEmail()
                        .build()
                    GoogleSignIn.getClient(this, gso).signOut()
                }
            }
        } catch (_: Exception) {}
        getSharedPreferences(LoginActivity.PREFS_NAME, MODE_PRIVATE)
            .edit()
            .remove(LoginActivity.KEY_USER_UID)
            .remove(LoginActivity.KEY_USER_EMAIL)
            .remove(LoginActivity.KEY_USER_NAME)
            .remove(LoginActivity.KEY_USER_PHONE)
            .remove(LoginActivity.KEY_USER_DISTRICT)
            .remove(LoginActivity.KEY_IS_GUEST)
            .apply()
        startActivity(Intent(this, LoginActivity::class.java))
        finish()
    }

    private fun historyPrefKey(): String = "chat_history_$userUid"

    private fun loadUserHistory() {
        val prefs = getSharedPreferences(LoginActivity.PREFS_NAME, MODE_PRIVATE)
        val raw = prefs.getString(historyPrefKey(), null) ?: return
        try {
            val arr = JSONArray(raw)
            history.clear()
            val sb = StringBuilder()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val role = obj.optString("role")
                val content = obj.optString("content")
                if (content.isNotBlank()) {
                    history.add(role to content)
                    val label = if (role == "user") "আপনি" else "মায়াবতী"
                    if (sb.isNotEmpty()) sb.append("\n\n")
                    sb.append("$label: $content")
                }
            }
            if (sb.isNotEmpty()) {
                tvConversation.text = sb.toString()
                scrollChat.post { scrollChat.fullScroll(View.FOCUS_DOWN) }
            }
        } catch (_: Exception) {}
    }

    private fun saveUserHistory() {
        val arr = JSONArray()
        history.takeLast(30).forEach { (role, content) ->
            arr.put(JSONObject().apply {
                put("role", role)
                put("content", content)
            })
        }
        getSharedPreferences(LoginActivity.PREFS_NAME, MODE_PRIVATE)
            .edit()
            .putString(historyPrefKey(), arr.toString())
            .apply()
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val bnBdResult = tts?.setLanguage(Locale("bn", "BD"))
            var ready = bnBdResult != TextToSpeech.LANG_MISSING_DATA &&
                bnBdResult != TextToSpeech.LANG_NOT_SUPPORTED
            if (!ready) {
                val bnInResult = tts?.setLanguage(Locale("bn", "IN"))
                ready = bnInResult != TextToSpeech.LANG_MISSING_DATA &&
                    bnInResult != TextToSpeech.LANG_NOT_SUPPORTED
            }
            ttsReady = ready
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    if (utteranceId == "reply" || utteranceId == "voice_preview") {
                        runOnUiThread {
                            resumeListeningIfSessionActive(400L)
                        }
                    }
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    if (utteranceId == "reply" || utteranceId == "voice_preview") {
                        runOnUiThread {
                            resumeListeningIfSessionActive(500L)
                        }
                    }
                }
            })
        } else {
            ttsReady = false
        }
    }

    private fun isSafeServerUrl(url: String): Boolean {
        return url.startsWith("https://") ||
            url.startsWith("http://10.0.2.2") ||
            url.startsWith("http://localhost")
    }

    private fun recreateSpeechRecognizer() {
        try {
            speechRecognizer?.cancel()
        } catch (_: Exception) {}
        try {
            speechRecognizer?.destroy()
        } catch (_: Exception) {}
        speechRecognizer = null
        initSpeechRecognizer()
    }

    private fun initSpeechRecognizer() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            tvStatus.text = "এই ফোনে স্পিচ রিকগনিশন পাওয়া যায়নি—লিখে ব্যবহার করুন"
            return
        }
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    isListening = true
                    consecutiveMicErrors = 0
                    updateVoiceButtonLabel()
                    tvStatus.text = "সরাসরি ভয়েস আলাপ চালু — বাংলায় বলুন..."
                }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    tvStatus.text = "কথা বোঝা হচ্ছে..."
                }
                override fun onError(error: Int) {
                    isListening = false
                    if (!isVoiceSessionActive) {
                        updateVoiceButtonLabel()
                        return
                    }
                    if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                        stopVoiceSession("মাইক্রোফোনের অনুমতি দিন")
                        return
                    }
                    if (isWaitingForReply) return
                    consecutiveMicErrors++
                    val hardError = error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                        error == SpeechRecognizer.ERROR_CLIENT ||
                        error == SpeechRecognizer.ERROR_AUDIO ||
                        error == SpeechRecognizer.ERROR_SERVER
                    if (hardError || consecutiveMicErrors >= 2) {
                        needsRecognizerReset = true
                        consecutiveMicErrors = 0
                    }
                    val delay = when (error) {
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 900L
                        SpeechRecognizer.ERROR_AUDIO, SpeechRecognizer.ERROR_SERVER -> 1000L
                        SpeechRecognizer.ERROR_CLIENT -> 700L
                        else -> 400L
                    }
                    tvStatus.text = "সরাসরি ভয়েস আলাপ চালু — শুনছি..."
                    scheduleRestartListening(delay)
                }
                override fun onResults(results: Bundle?) {
                    isListening = false
                    consecutiveMicErrors = 0
                    val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val spoken = list?.firstOrNull()?.trim().orEmpty()
                    if (spoken.isNotEmpty()) {
                        sendToAssistant(spoken)
                    } else if (isVoiceSessionActive) {
                        tvStatus.text = "সরাসরি ভয়েস আলাপ চালু — আবার বলুন..."
                        scheduleRestartListening(450L)
                    } else {
                        updateVoiceButtonLabel()
                        tvStatus.text = "কথা স্পষ্ট শোনা যায়নি, আবার বলুন"
                    }
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }
    }

    private fun requestMicAndStartVoiceSession() {
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            startVoiceSession()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun startVoiceSession() {
        isVoiceSessionActive = true
        isWaitingForReply = false
        consecutiveMicErrors = 0
        needsRecognizerReset = false
        cbAutoListen.isChecked = true
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        cancelReplyWatchdog()
        mainHandler.removeCallbacks(restartListenRunnable)
        stopAllAudioPlayback()
        updateVoiceButtonLabel()
        updatePipParams()
        tvStatus.text = "সরাসরি ভয়েস আলাপ চালু — বাংলায় বলুন..."
        startListeningInternal()
    }

    private fun stopVoiceSession(statusText: String) {
        isVoiceSessionActive = false
        isListening = false
        isWaitingForReply = false
        isHttpInFlight = false
        consecutiveMicErrors = 0
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        cancelReplyWatchdog()
        mainHandler.removeCallbacks(restartListenRunnable)
        try {
            speechRecognizer?.cancel()
        } catch (_: Exception) {}
        stopAllAudioPlayback()
        updateVoiceButtonLabel()
        updatePipParams()
        tvStatus.text = statusText
    }

    private fun scheduleRestartListening(delayMs: Long) {
        mainHandler.removeCallbacks(restartListenRunnable)
        if (isVoiceSessionActive && !isWaitingForReply) {
            mainHandler.postDelayed(restartListenRunnable, delayMs)
        }
    }

    private fun startListeningInternal() {
        if (!isVoiceSessionActive || isWaitingForReply || isFinishing || isDestroyed) return
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "bn-BD")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "বাংলায় বলুন...")
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 3000L)
        }
        try {
            if (speechRecognizer == null) {
                initSpeechRecognizer()
            }
            speechRecognizer?.startListening(intent)
        } catch (_: Exception) {
            needsRecognizerReset = true
            scheduleRestartListening(900L)
        }
    }

    private fun appendMessage(sender: String, text: String) {
        val current = tvConversation.text.toString()
        tvConversation.text = "$current\n\n$sender: $text"
        scrollChat.post { scrollChat.fullScroll(View.FOCUS_DOWN) }
    }

    private fun speakReply(text: String) {
        val preset = VOICE_PRESETS.getOrElse(selectedVoicePresetId) { VOICE_PRESETS[0] }
        speakWithServerVoice(text, preset, isPreview = false)
    }

    private fun sendToAssistant(message: String) {
        isWaitingForReply = true
        isHttpInFlight = true
        mainHandler.removeCallbacks(restartListenRunnable)
        stopAllAudioPlayback()
        try {
            speechRecognizer?.cancel()
        } catch (_: Exception) {}
        isListening = false
        scheduleReplyWatchdog(70000L)
        appendMessage("আপনি", message)
        tvStatus.text = "মায়াবতী ভাবছে..."
        btnSend.isEnabled = false

        val endpoint = "$serverUrl/api/twin/chat"
        val snapshotHistory = history.takeLast(4).toList()
        val recentNotifications = if (shouldAttachNotifications(message)) {
            TwinNotificationListener.getRecentNotificationsJson(this, 20)
        } else {
            null
        }

        if (!isGuest && FirebaseApp.getApps(this).isNotEmpty()) {
            val currentUser = FirebaseAuth.getInstance().currentUser
            if (currentUser != null) {
                currentUser.getIdToken(false).addOnCompleteListener { tokenTask ->
                    val idToken = if (tokenTask.isSuccessful) tokenTask.result?.token else null
                    dispatchChatRequest(endpoint, message, snapshotHistory, recentNotifications, idToken)
                }
                return
            }
        }
        dispatchChatRequest(endpoint, message, snapshotHistory, recentNotifications, null)
    }

    private fun dispatchChatRequest(
        endpoint: String,
        message: String,
        snapshotHistory: List<Pair<String, String>>,
        recentNotifications: JSONArray?,
        idToken: String?
    ) {
        executor.execute {
            try {
                val payload = JSONObject().apply {
                    put("message", message)
                    put("persona", JSONObject().apply {
                        put("displayName", userName)
                        put("nickname", if (isGuest) PERSONA_NICKNAME else "")
                        put("tone", PERSONA_TONE)
                        put("languageStyle", PERSONA_STYLE)
                        put("favoritePhrases", PERSONA_PHRASES)
                    })
                    val historyArr = JSONArray()
                    snapshotHistory.forEach { (role, content) ->
                        historyArr.put(JSONObject().apply {
                            put("role", role)
                            put("content", content)
                        })
                    }
                    put("history", historyArr)
                    if (recentNotifications != null && recentNotifications.length() > 0) {
                        put("notifications", recentNotifications)
                    }
                }
                val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 60000
                    readTimeout = 60000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    if (!idToken.isNullOrEmpty()) {
                        setRequestProperty("Authorization", "Bearer $idToken")
                    }
                }
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                    writer.write(payload.toString())
                }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val rawResponse = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use {
                    it.readText()
                }
                conn.disconnect()

                if (code !in 200..299) {
                    runOnUiThread {
                        isHttpInFlight = false
                        btnSend.isEnabled = true
                        tvStatus.text = "সার্ভার থেকে উত্তর পাওয়া যায়নি ($code)"
                        resumeListeningIfSessionActive(1500L)
                    }
                    return@execute
                }

                val json = JSONObject(rawResponse)
                val reply = json.optString("reply", "কাজটি সম্পন্ন হয়েছে।")
                val actions = json.optJSONArray("actions")

                runOnUiThread {
                    isHttpInFlight = false
                    history.add("user" to message)
                    history.add("assistant" to reply)
                    saveUserHistory()
                    btnSend.isEnabled = true
                    appendMessage("মায়াবতী", reply)

                    val inPipNow = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode
                    var hasLaunchAction = false
                    if (actions != null) {
                        for (i in 0 until actions.length()) {
                            val act = actions.optJSONObject(i) ?: continue
                            val type = act.optString("type")
                            val data = act.optJSONObject("data") ?: continue
                            if (type == "app_launch") {
                                hasLaunchAction = true
                            } else if (type == "app_control") {
                                val controlAction = data.optString("controlAction")
                                val displayName = data.optString("displayName")
                                val (_, msg) = TwinAccessibilityService.performControl(
                                    context = this@MainActivity,
                                    rawAction = controlAction,
                                    displayName = displayName,
                                    isInPip = inPipNow
                                )
                                tvStatus.text = msg
                            }
                        }
                    }

                    if (hasLaunchAction) {
                        var isDialerNameNeedingPerm = false
                        if (actions != null) {
                            for (i in 0 until actions.length()) {
                                val act = actions.optJSONObject(i) ?: continue
                                if (act.optString("type") == "app_launch") {
                                    val data = act.optJSONObject("data") ?: continue
                                    val key = data.optString("appKey").lowercase()
                                    val q = data.optString("query").trim()
                                    val hasDigits = q.replace(Regex("[^\\d+]"), "").length >= 3
                                    val hasContacts = ContextCompat.checkSelfPermission(
                                        this@MainActivity,
                                        Manifest.permission.READ_CONTACTS
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if ((key == "dialer" || key == "phone") && q.isNotEmpty() && !hasDigits && !hasContacts) {
                                        isDialerNameNeedingPerm = true
                                        pendingCallQuery = q
                                        pendingCallLabel = data.optString("displayName")
                                        pendingCallFallbackUrl = data.optString("url")
                                        suppressAutoPipOnce = true
                                        updatePipParams()
                                        callPermissionsLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.READ_CONTACTS,
                                                Manifest.permission.CALL_PHONE
                                            )
                                        )
                                        break
                                    }
                                }
                            }
                        }
                        if (!isDialerNameNeedingPerm) {
                            val shouldEnterPip = isVoiceSessionActive &&
                                autoPipEnabled &&
                                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                                !inPipNow
                            if (shouldEnterPip) {
                                suppressAutoPipOnce = false
                                updatePipParams()
                                enterMiniWindow()
                            } else if (!isVoiceSessionActive) {
                                suppressAutoPipOnce = true
                                updatePipParams()
                            }
                            val delayMs = if (shouldEnterPip) 250L else 0L
                            mainHandler.postDelayed({
                                if (isFinishing || isDestroyed) return@postDelayed
                                var launchedAnyApp = false
                                if (actions != null) {
                                    for (i in 0 until actions.length()) {
                                        val act = actions.optJSONObject(i) ?: continue
                                        if (act.optString("type") == "app_launch") {
                                            val data = act.optJSONObject("data") ?: continue
                                            val result = AppLauncherHelper.openAppAutomatically(
                                                context = this@MainActivity,
                                                rawAppKey = data.optString("appKey"),
                                                displayName = data.optString("displayName"),
                                                query = data.optString("query"),
                                                fallbackUrl = data.optString("url")
                                            )
                                            launchedAnyApp = launchedAnyApp || result.opened
                                            tvStatus.text = result.message
                                        }
                                    }
                                }
                                if (launchedAnyApp) {
                                    Toast.makeText(this@MainActivity, "কাজটি চালু করা হচ্ছে...", Toast.LENGTH_SHORT).show()
                                }
                                speakReply(reply)
                            }, delayMs)
                        } else {
                            tvStatus.text = "নাম ধরে কল করতে অনুমতি দিন..."
                            speakReply(reply)
                        }
                    } else {
                        tvStatus.text = if (isVoiceSessionActive) {
                            "মায়াবতী বলছে... শেষ হলেই আবার শুনবে"
                        } else {
                            "প্রস্তুত — মাইকে চাপ দিয়ে বাংলায় বলুন"
                        }
                        speakReply(reply)
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    isHttpInFlight = false
                    btnSend.isEnabled = true
                    tvStatus.text = "ইন্টারনেট বা সার্ভার সংযোগ পরীক্ষা করুন"
                    appendMessage("সতর্কতা", "সার্ভারে যুক্ত হওয়া যায়নি (${e.javaClass.simpleName})। একটু পর আবার চেষ্টা করুন।")
                    resumeListeningIfSessionActive(2000L)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        suppressAutoPipOnce = false
        updatePipParams()
        updatePermissionButtonLabels()
        if (isVoiceSessionActive) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            updateVoiceButtonLabel()
            val audioPlaying = try {
                mediaPlayer?.isPlaying == true || tts?.isSpeaking == true
            } catch (_: Exception) {
                false
            }
            if (!audioPlaying && !isHttpInFlight && !isListening) {
                isWaitingForReply = false
                tvStatus.text = "সরাসরি ভয়েস আলাপ চালু — বাংলায় বলুন..."
                needsRecognizerReset = true
                scheduleRestartListening(450L)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        val inPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode
        if (!inPip && isVoiceSessionActive) {
            mainHandler.removeCallbacks(restartListenRunnable)
            cancelReplyWatchdog()
            try {
                speechRecognizer?.cancel()
            } catch (_: Exception) {}
            isListening = false
        }
    }

    override fun onDestroy() {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        cancelReplyWatchdog()
        mainHandler.removeCallbacks(restartListenRunnable)
        try {
            unregisterReceiver(pipActionReceiver)
        } catch (_: Exception) {}
        stopAllAudioPlayback()
        try {
            speechRecognizer?.destroy()
        } catch (_: Exception) {}
        tts?.shutdown()
        executor.shutdown()
        ttsExecutor.shutdown()
        super.onDestroy()
    }
}
