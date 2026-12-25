package com.amartwin.assistant

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.View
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
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    companion object {
        private const val KEY_SERVER_URL = "server_url"
        private const val KEY_AUTO_LISTEN = "auto_listen"
        private const val KEY_THEME_ID = "app_theme_id"
        private const val DEFAULT_SERVER_URL = "https://amar-twin-server.onrender.com"
        private const val DEFAULT_PERSONA_NAME = "Mostakim Ahamed"
        private const val PERSONA_NICKNAME = ""
        private const val PERSONA_TONE = "আন্তরিক ও ঘরোয়া"
        private const val PERSONA_STYLE = "স্বাভাবিক চলিত বাংলা"
        private const val PERSONA_PHRASES = "আসসালামু আলাইকুম, ইনশাআল্লাহ, ঠিক আছে ভাই, একটু পরে দেখছি"
    }

    private lateinit var mainRootLayout: LinearLayout
    private lateinit var tvAppTitle: TextView
    private lateinit var tvAccount: TextView
    private lateinit var tvStatus: TextView
    private lateinit var tvConversation: TextView
    private lateinit var scrollChat: ScrollView
    private lateinit var etMessage: EditText
    private lateinit var btnSend: Button
    private lateinit var btnSpeak: Button
    private lateinit var settingsPanel: LinearLayout
    private lateinit var etServerUrl: EditText
    private lateinit var cbAutoListen: CheckBox

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val history = mutableListOf<Pair<String, String>>()

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var isListening = false
    private var isVoiceSessionActive = false
    private var isWaitingForReply = false
    private var serverUrl = DEFAULT_SERVER_URL
    private var autoListenAfterReply = true

    private var userUid = "guest"
    private var userEmail = ""
    private var userName = DEFAULT_PERSONA_NAME
    private var isGuest = true

    private val restartListenRunnable = Runnable {
        if (isVoiceSessionActive && !isWaitingForReply && !isListening) {
            startListeningInternal()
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        mainRootLayout = findViewById(R.id.mainRootLayout)
        val initialLeft = mainRootLayout.paddingLeft
        val initialTop = mainRootLayout.paddingTop
        val initialRight = mainRootLayout.paddingRight
        val initialBottom = mainRootLayout.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(mainRootLayout) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(
                initialLeft + bars.left,
                initialTop + bars.top,
                initialRight + bars.right,
                initialBottom + bars.bottom
            )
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
        settingsPanel = findViewById(R.id.settingsPanel)
        etServerUrl = findViewById(R.id.etServerUrl)
        cbAutoListen = findViewById(R.id.cbAutoListen)

        val btnToggleSettings = findViewById<Button>(R.id.btnToggleSettings)
        val btnSaveServer = findViewById<Button>(R.id.btnSaveServer)
        val btnSignOut = findViewById<Button>(R.id.btnSignOut)
        val btnThemeSea = findViewById<Button>(R.id.btnThemeSea)
        val btnThemeAurora = findViewById<Button>(R.id.btnThemeAurora)
        val btnThemeRose = findViewById<Button>(R.id.btnThemeRose)
        val btnThemeGolden = findViewById<Button>(R.id.btnThemeGolden)
        val btnThemeMidnight = findViewById<Button>(R.id.btnThemeMidnight)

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
        autoListenAfterReply = prefs.getBoolean(KEY_AUTO_LISTEN, true)
        etServerUrl.setText(serverUrl)
        cbAutoListen.isChecked = autoListenAfterReply

        loadUserHistory()

        btnToggleSettings.setOnClickListener {
            settingsPanel.visibility =
                if (settingsPanel.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }

        btnSaveServer.setOnClickListener {
            val cleaned = etServerUrl.text.toString().trim().trimEnd('/')
            if (!isSafeServerUrl(cleaned)) {
                Toast.makeText(this, "সঠিক https:// সার্ভার লিংক দিন।", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            serverUrl = cleaned
            autoListenAfterReply = cbAutoListen.isChecked
            prefs.edit()
                .putString(KEY_SERVER_URL, serverUrl)
                .putBoolean(KEY_AUTO_LISTEN, autoListenAfterReply)
                .apply()
            settingsPanel.visibility = View.GONE
            Toast.makeText(this, "সেটিংস সেভ হয়েছে।", Toast.LENGTH_SHORT).show()
        }

        btnSignOut.setOnClickListener {
            stopVoiceSession("সাইন আউট করা হয়েছে")
            performSignOut()
        }

        cbAutoListen.setOnCheckedChangeListener { _, checked ->
            autoListenAfterReply = checked
            prefs.edit().putBoolean(KEY_AUTO_LISTEN, checked).apply()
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

        tts = TextToSpeech(this, this)
        initSpeechRecognizer()
    }

    private fun applySelectedTheme(themeId: String) {
        when (themeId) {
            "aurora-twilight" -> {
                mainRootLayout.setBackgroundResource(R.drawable.bg_theme_aurora)
                window.statusBarColor = android.graphics.Color.parseColor("#E3ECFC")
                tvAppTitle.setTextColor(android.graphics.Color.parseColor("#0F172A"))
                tvAccount.setTextColor(android.graphics.Color.parseColor("#475569"))
                tvStatus.setTextColor(android.graphics.Color.parseColor("#0369A1"))
            }
            "rose-quartz" -> {
                mainRootLayout.setBackgroundResource(R.drawable.bg_theme_rose)
                window.statusBarColor = android.graphics.Color.parseColor("#F9E9F2")
                tvAppTitle.setTextColor(android.graphics.Color.parseColor("#0F172A"))
                tvAccount.setTextColor(android.graphics.Color.parseColor("#475569"))
                tvStatus.setTextColor(android.graphics.Color.parseColor("#BE185D"))
            }
            "golden-dew" -> {
                mainRootLayout.setBackgroundResource(R.drawable.bg_theme_golden)
                window.statusBarColor = android.graphics.Color.parseColor("#F1F6EA")
                tvAppTitle.setTextColor(android.graphics.Color.parseColor("#0F172A"))
                tvAccount.setTextColor(android.graphics.Color.parseColor("#475569"))
                tvStatus.setTextColor(android.graphics.Color.parseColor("#B45309"))
            }
            "midnight-glass" -> {
                mainRootLayout.setBackgroundResource(R.drawable.bg_theme_midnight)
                window.statusBarColor = android.graphics.Color.parseColor("#06121D")
                tvAppTitle.setTextColor(android.graphics.Color.parseColor("#F1F5F9"))
                tvAccount.setTextColor(android.graphics.Color.parseColor("#CBD5E1"))
                tvStatus.setTextColor(android.graphics.Color.parseColor("#5EEAD4"))
            }
            else -> {
                mainRootLayout.setBackgroundResource(R.drawable.bg_glass_background)
                window.statusBarColor = android.graphics.Color.parseColor("#EAF3F8")
                tvAppTitle.setTextColor(android.graphics.Color.parseColor("#0F172A"))
                tvAccount.setTextColor(android.graphics.Color.parseColor("#64748B"))
                tvStatus.setTextColor(android.graphics.Color.parseColor("#0F766E"))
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
        } catch (_: Exception) {
            // ignore sign-out edge cases
        }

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
                    val label = if (role == "user") "আপনি" else "টুইন"
                    if (sb.isNotEmpty()) sb.append("\n\n")
                    sb.append("$label: $content")
                }
            }
            if (sb.isNotEmpty()) {
                tvConversation.text = sb.toString()
                scrollChat.post { scrollChat.fullScroll(View.FOCUS_DOWN) }
            }
        } catch (_: Exception) {
            // ignore corrupt local history
        }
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
            if (!ttsReady) {
                runOnUiThread {
                    tvStatus.text = "ফোনের TTS সেটিংস থেকে বাংলা ভয়েস ডাউনলোড করুন"
                }
            }
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    if (utteranceId == "reply") {
                        runOnUiThread {
                            isWaitingForReply = false
                            if (isVoiceSessionActive) {
                                scheduleRestartListening(400)
                            }
                        }
                    }
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    if (utteranceId == "reply") {
                        runOnUiThread {
                            isWaitingForReply = false
                            if (isVoiceSessionActive) {
                                scheduleRestartListening(500)
                            }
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

    private fun initSpeechRecognizer() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            tvStatus.text = "এই ফোনে স্পিচ রিকগনিশন পাওয়া যায়নি—লিখে ব্যবহার করুন"
            return
        }
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    isListening = true
                    btnSpeak.text = "ভয়েস আলাপ বন্ধ করুন"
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
                        btnSpeak.text = "মাইকে কথা বলুন"
                        return
                    }
                    if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                        stopVoiceSession("মাইক্রোফোনের অনুমতি দিন")
                        return
                    }
                    if (isWaitingForReply) return

                    val delay = when (error) {
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 900L
                        SpeechRecognizer.ERROR_AUDIO, SpeechRecognizer.ERROR_SERVER -> 1000L
                        else -> 450L
                    }
                    tvStatus.text = "সরাসরি ভয়েস আলাপ চালু — শুনছি..."
                    scheduleRestartListening(delay)
                }
                override fun onResults(results: Bundle?) {
                    isListening = false
                    val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val spoken = list?.firstOrNull()?.trim().orEmpty()
                    if (spoken.isNotEmpty()) {
                        sendToAssistant(spoken)
                    } else if (isVoiceSessionActive) {
                        tvStatus.text = "সরাসরি ভয়েস আলাপ চালু — আবার বলুন..."
                        scheduleRestartListening(450)
                    } else {
                        btnSpeak.text = "মাইকে কথা বলুন"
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
        mainHandler.removeCallbacks(restartListenRunnable)
        tts?.stop()
        btnSpeak.text = "ভয়েস আলাপ বন্ধ করুন"
        tvStatus.text = "সরাসরি ভয়েস আলাপ চালু — বাংলায় বলুন..."
        startListeningInternal()
    }

    private fun stopVoiceSession(statusText: String) {
        isVoiceSessionActive = false
        isListening = false
        isWaitingForReply = false
        mainHandler.removeCallbacks(restartListenRunnable)
        try {
            speechRecognizer?.cancel()
        } catch (_: Exception) {}
        try {
            tts?.stop()
        } catch (_: Exception) {}
        btnSpeak.text = "মাইকে কথা বলুন"
        tvStatus.text = statusText
    }

    private fun scheduleRestartListening(delayMs: Long) {
        mainHandler.removeCallbacks(restartListenRunnable)
        if (isVoiceSessionActive && !isWaitingForReply) {
            mainHandler.postDelayed(restartListenRunnable, delayMs)
        }
    }

    private fun startListeningInternal() {
        if (!isVoiceSessionActive || isWaitingForReply) return
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "bn-BD")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "বাংলায় বলুন...")
        }
        try {
            speechRecognizer?.startListening(intent)
        } catch (_: Exception) {
            scheduleRestartListening(1000)
        }
    }

    private fun appendMessage(sender: String, text: String) {
        val current = tvConversation.text.toString()
        tvConversation.text = "$current\n\n$sender: $text"
        scrollChat.post { scrollChat.fullScroll(View.FOCUS_DOWN) }
    }

    private fun speakReply(text: String) {
        if (!ttsReady) {
            isWaitingForReply = false
            if (isVoiceSessionActive) {
                scheduleRestartListening(1200)
            }
            return
        }
        val params = Bundle()
        val result = tts?.speak(text, TextToSpeech.QUEUE_FLUSH, params, "reply")
        if (result != TextToSpeech.SUCCESS) {
            isWaitingForReply = false
            if (isVoiceSessionActive) {
                scheduleRestartListening(800)
            }
        }
    }

    private fun sendToAssistant(message: String) {
        isWaitingForReply = true
        mainHandler.removeCallbacks(restartListenRunnable)
        try {
            speechRecognizer?.cancel()
        } catch (_: Exception) {}
        isListening = false

        appendMessage("আপনি", message)
        tvStatus.text = "টুইন ভাবছে..."
        btnSend.isEnabled = false

        val endpoint = "$serverUrl/api/twin/chat"
        val snapshotHistory = history.takeLast(8).toList()

        if (!isGuest && FirebaseApp.getApps(this).isNotEmpty()) {
            val currentUser = FirebaseAuth.getInstance().currentUser
            if (currentUser != null) {
                currentUser.getIdToken(false).addOnCompleteListener { tokenTask ->
                    val idToken = if (tokenTask.isSuccessful) tokenTask.result?.token else null
                    dispatchChatRequest(endpoint, message, snapshotHistory, idToken)
                }
                return
            }
        }
        dispatchChatRequest(endpoint, message, snapshotHistory, null)
    }

    private fun dispatchChatRequest(
        endpoint: String,
        message: String,
        snapshotHistory: List<Pair<String, String>>,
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
                        btnSend.isEnabled = true
                        isWaitingForReply = false
                        tvStatus.text = "সার্ভার থেকে উত্তর পাওয়া যায়নি ($code)"
                        if (isVoiceSessionActive) {
                            scheduleRestartListening(1500)
                        }
                    }
                    return@execute
                }

                val json = JSONObject(rawResponse)
                val reply = json.optString("reply", "কাজটি সম্পন্ন হয়েছে।")
                val actions = json.optJSONArray("actions")

                runOnUiThread {
                    history.add("user" to message)
                    history.add("assistant" to reply)
                    saveUserHistory()

                    btnSend.isEnabled = true
                    appendMessage("টুইন", reply)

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
                        stopVoiceSession("অ্যাপ চালু করা হচ্ছে...")
                        speakReply(reply)
                        Toast.makeText(this@MainActivity, "অ্যাপ চালু করা হচ্ছে...", Toast.LENGTH_SHORT).show()
                    } else {
                        tvStatus.text = if (isVoiceSessionActive) {
                            "টুইন বলছে... শেষ হলেই আবার শুনবে"
                        } else {
                            "প্রস্তুত — মাইকে চাপ দিয়ে বাংলায় বলুন"
                        }
                        speakReply(reply)
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    btnSend.isEnabled = true
                    isWaitingForReply = false
                    tvStatus.text = "ইন্টারনেট বা সার্ভার সংযোগ পরীক্ষা করুন"
                    appendMessage("সতর্কতা", "সার্ভারে যুক্ত হওয়া যায়নি (${e.javaClass.simpleName})। একটু পর আবার চেষ্টা করুন।")
                    if (isVoiceSessionActive) {
                        scheduleRestartListening(2000)
                    }
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        if (isVoiceSessionActive) {
            stopVoiceSession("অ্যাপ ব্যাকগ্রাউন্ডে যাওয়ায় ভয়েস আলাপ থামানো হয়েছে")
        }
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(restartListenRunnable)
        speechRecognizer?.destroy()
        tts?.stop()
        tts?.shutdown()
        executor.shutdown()
        super.onDestroy()
    }
}
