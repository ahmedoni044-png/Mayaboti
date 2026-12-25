package com.amartwin.assistant

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.util.Patterns
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.material.textfield.TextInputEditText
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID

class LoginActivity : AppCompatActivity() {

    companion object {
        const val PREFS_NAME = "amar_twin_prefs"
        const val KEY_USER_UID = "user_uid"
        const val KEY_USER_EMAIL = "user_email"
        const val KEY_USER_NAME = "user_name"
        const val KEY_USER_PHONE = "user_phone"
        const val KEY_USER_DISTRICT = "user_district"
        const val KEY_IS_GUEST = "is_guest"
        private const val KEY_PHONE_INDEX = "phone_email_index"
        private const val KEY_LOCAL_ACCOUNTS = "local_accounts_json"
    }

    private lateinit var btnTabRegister: Button
    private lateinit var btnTabLogin: Button
    private lateinit var registerFormContainer: LinearLayout
    private lateinit var loginFormContainer: LinearLayout
    private lateinit var tvLoginNotice: TextView
    private lateinit var btnRegisterSubmit: Button
    private lateinit var btnLoginSubmit: Button
    private lateinit var btnGoogleSignIn: Button

    private lateinit var etRegName: TextInputEditText
    private lateinit var etRegEmail: TextInputEditText
    private lateinit var etRegPhone: TextInputEditText
    private lateinit var etRegVillage: TextInputEditText
    private lateinit var etRegPost: TextInputEditText
    private lateinit var etRegPostCode: TextInputEditText
    private lateinit var etRegThana: TextInputEditText
    private lateinit var etRegDistrict: TextInputEditText
    private lateinit var etRegPassword: TextInputEditText
    private lateinit var etRegConfirmPassword: TextInputEditText

    private lateinit var etLoginIdentifier: TextInputEditText
    private lateinit var etLoginPassword: TextInputEditText

    private val googleSignInLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
            try {
                val account = task.getResult(ApiException::class.java)
                val idToken = account?.idToken
                if (idToken.isNullOrEmpty()) {
                    showNotice("Google টোকেন পাওয়া যায়নি। Firebase Console-এ SHA-1 যুক্ত আছে কি না যাচাই করুন।")
                    return@registerForActivityResult
                }
                signInToFirebaseWithGoogle(idToken)
            } catch (e: ApiException) {
                showNotice("Google লগইন সম্পন্ন হয়নি (Code: ${e.statusCode})। SHA-1 ও google-services.json যাচাই করুন।")
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
            val savedUid = prefs.getString(KEY_USER_UID, null)
            if (!savedUid.isNullOrEmpty()) {
                goToMain()
                return
            }

            if (isFirebaseConfigured()) {
                val currentUser = FirebaseAuth.getInstance().currentUser
                if (currentUser != null && currentUser.isEmailVerified) {
                    saveSession(
                        uid = currentUser.uid,
                        email = currentUser.email.orEmpty(),
                        name = currentUser.displayName.orEmpty(),
                        phone = "",
                        district = "",
                        isGuest = false
                    )
                    goToMain()
                    return
                }
            }

            setContentView(R.layout.activity_login)
            bindViews()
            setupListeners()
            showMode(isRegister = true)
        } catch (e: Throwable) {
            val tv = TextView(this).apply {
                text = "CRASH ERROR:\n\n" + android.util.Log.getStackTraceString(e)
                setTextColor(Color.RED)
                setBackgroundColor(Color.WHITE)
                setPadding(40, 80, 40, 80)
                textSize = 12f
                setTextIsSelectable(true)
            }
            val sv = android.widget.ScrollView(this).apply {
                addView(tv)
            }
            setContentView(sv)
        }
    }

    private fun bindViews() {
        btnTabRegister = findViewById(R.id.btnTabRegister)
        btnTabLogin = findViewById(R.id.btnTabLogin)
        registerFormContainer = findViewById(R.id.registerFormContainer)
        loginFormContainer = findViewById(R.id.loginFormContainer)
        tvLoginNotice = findViewById(R.id.tvLoginNotice)
        btnRegisterSubmit = findViewById(R.id.btnRegisterSubmit)
        btnLoginSubmit = findViewById(R.id.btnLoginSubmit)
        btnGoogleSignIn = findViewById(R.id.btnGoogleSignIn)

        etRegName = findViewById(R.id.etRegName)
        etRegEmail = findViewById(R.id.etRegEmail)
        etRegPhone = findViewById(R.id.etRegPhone)
        etRegVillage = findViewById(R.id.etRegVillage)
        etRegPost = findViewById(R.id.etRegPost)
        etRegPostCode = findViewById(R.id.etRegPostCode)
        etRegThana = findViewById(R.id.etRegThana)
        etRegDistrict = findViewById(R.id.etRegDistrict)
        etRegPassword = findViewById(R.id.etRegPassword)
        etRegConfirmPassword = findViewById(R.id.etRegConfirmPassword)

        etLoginIdentifier = findViewById(R.id.etLoginIdentifier)
        etLoginPassword = findViewById(R.id.etLoginPassword)
    }

    private fun setupListeners() {
        btnTabRegister.setOnClickListener { showMode(isRegister = true) }
        btnTabLogin.setOnClickListener { showMode(isRegister = false) }
        btnRegisterSubmit.setOnClickListener { handleRegister() }
        btnLoginSubmit.setOnClickListener { handleLogin() }

        btnGoogleSignIn.setOnClickListener {
            if (!isFirebaseConfigured()) {
                showNotice("Google লগইন চালু করতে app/google-services.json যুক্ত করুন। এখন উপরের রেজিস্ট্রেশন ও লগইন ফর্ম দিয়েই ব্যবহার করতে পারবেন।")
                return@setOnClickListener
            }
            launchGoogleSignIn()
        }
    }

    private fun showMode(isRegister: Boolean) {
        tvLoginNotice.visibility = View.GONE
        registerFormContainer.visibility = if (isRegister) View.VISIBLE else View.GONE
        loginFormContainer.visibility = if (isRegister) View.GONE else View.VISIBLE

        val slate = Color.parseColor("#334155")
        val white = Color.WHITE

        if (isRegister) {
            btnTabRegister.setBackgroundResource(R.drawable.bg_glass_primary)
            btnTabRegister.setTextColor(white)
            btnTabLogin.setBackgroundResource(R.drawable.bg_glass_outline)
            btnTabLogin.setTextColor(slate)
        } else {
            btnTabLogin.setBackgroundResource(R.drawable.bg_glass_primary)
            btnTabLogin.setTextColor(white)
            btnTabRegister.setBackgroundResource(R.drawable.bg_glass_outline)
            btnTabRegister.setTextColor(slate)
        }
    }

    private fun handleRegister() {
        val name = etRegName.text?.toString()?.trim().orEmpty()
        val email = etRegEmail.text?.toString()?.trim()?.lowercase().orEmpty()
        val phone = normalizeDigits(etRegPhone.text?.toString()?.trim().orEmpty())
        val village = etRegVillage.text?.toString()?.trim().orEmpty()
        val post = etRegPost.text?.toString()?.trim().orEmpty()
        val postCode = normalizeDigits(etRegPostCode.text?.toString()?.trim().orEmpty()).replace(Regex("[^0-9]"), "")
        val thana = etRegThana.text?.toString()?.trim().orEmpty()
        val district = etRegDistrict.text?.toString()?.trim().orEmpty()
        val password = etRegPassword.text?.toString().orEmpty()
        val confirmPassword = etRegConfirmPassword.text?.toString().orEmpty()

        if (name.isEmpty()) return showNotice("অনুগ্রহ করে আপনার নাম লিখুন।")
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) return showNotice("সঠিক জিমেইল / ইমেইল ঠিকানা লিখুন।")
        if (phone.replace(Regex("[^0-9]"), "").length < 7) return showNotice("সঠিক ফোন নাম্বার লিখুন।")
        if (village.isEmpty()) return showNotice("অনুগ্রহ করে ভিলেজ লিখুন।")
        if (post.isEmpty()) return showNotice("অনুগ্রহ করে পোস্ট লিখুন।")
        if (postCode.length < 3) return showNotice("সঠিক পোস্ট কোড লিখুন।")
        if (thana.isEmpty()) return showNotice("অনুগ্রহ করে থানা লিখুন।")
        if (district.isEmpty()) return showNotice("অনুগ্রহ করে জেলা লিখুন।")
        if (password.length < 6) return showNotice("পাসওয়ার্ড কমপক্ষে ৬ অক্ষরের হতে হবে।")
        if (password != confirmPassword) return showNotice("পাসওয়ার্ড এবং এগেন পাসওয়ার্ড মেলেনি।")

        if (isFirebaseConfigured()) {
            btnRegisterSubmit.isEnabled = false
            FirebaseAuth.getInstance()
                .createUserWithEmailAndPassword(email, password)
                .addOnCompleteListener { task ->
                    btnRegisterSubmit.isEnabled = true
                    if (!task.isSuccessful) {
                        showNotice("রেজিস্ট্রেশন ব্যর্থ হয়েছে: ${task.exception?.localizedMessage ?: "আবার চেষ্টা করুন"}")
                        return@addOnCompleteListener
                    }
                    val user = FirebaseAuth.getInstance().currentUser ?: return@addOnCompleteListener
                    user.updateProfile(
                        UserProfileChangeRequest.Builder().setDisplayName(name).build()
                    )
                    savePhoneIndex(phone, email)
                    saveUserProfileDetails(user.uid, name, email, phone, village, post, postCode, thana, district)
                    user.sendEmailVerification()
                    saveSession(user.uid, email, name, phone, district, isGuest = false)
                    Toast.makeText(this, "রেজিস্ট্রেশন সফল হয়েছে! জিমেইলে ভেরিফিকেশন লিংক পাঠানো হয়েছে।", Toast.LENGTH_LONG).show()
                    goToMain()
                }
        } else {
            // Firebase google-services.json না থাকলে নিরাপদ salted SHA-256 লোকাল অ্যাকাউন্ট
            val accounts = loadLocalAccounts()
            if (accounts.has(email)) {
                return showNotice("এই জিমেইল দিয়ে আগেই রেজিস্ট্রেশন করা আছে। লগইন ট্যাবে যান।")
            }
            val uid = "local_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val salt = generateSalt()
            val hash = sha256Hex("$salt:$password")
            accounts.put(email, JSONObject().apply {
                put("uid", uid)
                put("name", name)
                put("email", email)
                put("phone", phone)
                put("village", village)
                put("post", post)
                put("postCode", postCode)
                put("thana", thana)
                put("district", district)
                put("salt", salt)
                put("hash", hash)
            })
            saveLocalAccounts(accounts)
            savePhoneIndex(phone, email)
            saveUserProfileDetails(uid, name, email, phone, village, post, postCode, thana, district)
            saveSession(uid, email, name, phone, district, isGuest = false)
            Toast.makeText(this, "রেজিস্ট্রেশন সফল হয়েছে!", Toast.LENGTH_SHORT).show()
            goToMain()
        }
    }

    private fun handleLogin() {
        val identifier = etLoginIdentifier.text?.toString()?.trim().orEmpty()
        val password = etLoginPassword.text?.toString().orEmpty()

        if (identifier.isEmpty()) return showNotice("অনুগ্রহ করে জিমেইল অথবা ফোন নাম্বার লিখুন।")
        if (password.isEmpty()) return showNotice("অনুগ্রহ করে পাসওয়ার্ড লিখুন।")

        val resolvedEmail = if (identifier.contains("@")) {
            identifier.lowercase()
        } else {
            resolveEmailByPhone(identifier)
                ?: return showNotice("এই ফোনে এই নাম্বারটি রেজিস্ট্রেশন করা নেই। প্রথমবার জিমেইল দিয়ে লগইন করুন।")
        }

        if (isFirebaseConfigured()) {
            btnLoginSubmit.isEnabled = false
            FirebaseAuth.getInstance()
                .signInWithEmailAndPassword(resolvedEmail, password)
                .addOnCompleteListener { task ->
                    btnLoginSubmit.isEnabled = true
                    if (!task.isSuccessful) {
                        showNotice("জিমেইল/ফোন নাম্বার অথবা পাসওয়ার্ড সঠিক নয়।")
                        return@addOnCompleteListener
                    }
                    val user = FirebaseAuth.getInstance().currentUser ?: return@addOnCompleteListener
                    val profile = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                        .getString("account_profile_${user.uid}", null)
                        ?.let { runCatching { JSONObject(it) }.getOrNull() }
                    saveSession(
                        uid = user.uid,
                        email = user.email ?: resolvedEmail,
                        name = profile?.optString("name").orEmpty().ifBlank { user.displayName.orEmpty() },
                        phone = profile?.optString("phone").orEmpty(),
                        district = profile?.optString("district").orEmpty(),
                        isGuest = false
                    )
                    goToMain()
                }
        } else {
            val accounts = loadLocalAccounts()
            val obj = accounts.optJSONObject(resolvedEmail)
                ?: return showNotice("জিমেইল/ফোন নাম্বার অথবা পাসওয়ার্ড সঠিক নয়।")
            val salt = obj.optString("salt")
            val expectedHash = obj.optString("hash")
            if (sha256Hex("$salt:$password") != expectedHash) {
                return showNotice("জিমেইল/ফোন নাম্বার অথবা পাসওয়ার্ড সঠিক নয়।")
            }
            saveSession(
                uid = obj.optString("uid"),
                email = resolvedEmail,
                name = obj.optString("name"),
                phone = obj.optString("phone"),
                district = obj.optString("district"),
                isGuest = false
            )
            goToMain()
        }
    }

    private fun isFirebaseConfigured(): Boolean {
        return try {
            val webClientIdRes = resources.getIdentifier("default_web_client_id", "string", packageName)
            webClientIdRes != 0 && FirebaseApp.getApps(this).isNotEmpty()
        } catch (_: Exception) {
            false
        }
    }

    private fun launchGoogleSignIn() {
        val webClientIdRes = resources.getIdentifier("default_web_client_id", "string", packageName)
        if (webClientIdRes == 0) {
            showNotice("default_web_client_id পাওয়া যায়নি। Firebase-এ Google Sign-In চালু করে নতুন google-services.json নিন।")
            return
        }
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(getString(webClientIdRes))
            .requestEmail()
            .build()
        val client = GoogleSignIn.getClient(this, gso)
        client.signOut().addOnCompleteListener {
            googleSignInLauncher.launch(client.signInIntent)
        }
    }

    private fun signInToFirebaseWithGoogle(idToken: String) {
        btnGoogleSignIn.isEnabled = false
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        FirebaseAuth.getInstance()
            .signInWithCredential(credential)
            .addOnCompleteListener { task ->
                btnGoogleSignIn.isEnabled = true
                if (task.isSuccessful) {
                    val user = FirebaseAuth.getInstance().currentUser
                    if (user != null) {
                        saveSession(
                            uid = user.uid,
                            email = user.email.orEmpty(),
                            name = user.displayName.orEmpty(),
                            phone = "",
                            district = "",
                            isGuest = false
                        )
                        goToMain()
                    }
                } else {
                    showNotice("Firebase লগইন ব্যর্থ হয়েছে। আবার চেষ্টা করুন।")
                }
            }
    }

    private fun normalizeDigits(input: String): String {
        val bn = "০১২৩৪৫৬৭৮৯"
        val sb = StringBuilder()
        for (ch in input) {
            val idx = bn.indexOf(ch)
            sb.append(if (idx >= 0) idx.toString() else ch)
        }
        return sb.toString()
    }

    private fun phoneKey(raw: String): String {
        val digits = normalizeDigits(raw).replace(Regex("[^0-9]"), "")
        return if (digits.startsWith("880") && digits.length == 13) digits.substring(2) else digits
    }

    private fun savePhoneIndex(phone: String, email: String) {
        val key = phoneKey(phone)
        if (key.length < 7) return
        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        val map = runCatching { JSONObject(prefs.getString(KEY_PHONE_INDEX, "{}") ?: "{}") }
            .getOrDefault(JSONObject())
        map.put(key, email.lowercase())
        prefs.edit().putString(KEY_PHONE_INDEX, map.toString()).apply()
    }

    private fun resolveEmailByPhone(phone: String): String? {
        val key = phoneKey(phone)
        if (key.length < 7) return null
        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        val map = runCatching { JSONObject(prefs.getString(KEY_PHONE_INDEX, "{}") ?: "{}") }
            .getOrDefault(JSONObject())
        val found = map.optString(key, "")
        return found.ifBlank { null }
    }

    private fun loadLocalAccounts(): JSONObject {
        val raw = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getString(KEY_LOCAL_ACCOUNTS, "{}")
        return runCatching { JSONObject(raw ?: "{}") }.getOrDefault(JSONObject())
    }

    private fun saveLocalAccounts(obj: JSONObject) {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
            .edit()
            .putString(KEY_LOCAL_ACCOUNTS, obj.toString())
            .apply()
    }

    private fun saveUserProfileDetails(
        uid: String,
        name: String,
        email: String,
        phone: String,
        village: String,
        post: String,
        postCode: String,
        thana: String,
        district: String
    ) {
        val obj = JSONObject().apply {
            put("name", name)
            put("email", email)
            put("phone", phone)
            put("village", village)
            put("post", post)
            put("postCode", postCode)
            put("thana", thana)
            put("district", district)
        }
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
            .edit()
            .putString("account_profile_$uid", obj.toString())
            .apply()
    }

    private fun generateSalt(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun sha256Hex(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun saveSession(
        uid: String,
        email: String,
        name: String,
        phone: String,
        district: String,
        isGuest: Boolean
    ) {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
            .edit()
            .putString(KEY_USER_UID, uid)
            .putString(KEY_USER_EMAIL, email)
            .putString(KEY_USER_NAME, name)
            .putString(KEY_USER_PHONE, phone)
            .putString(KEY_USER_DISTRICT, district)
            .putBoolean(KEY_IS_GUEST, isGuest)
            .apply()
    }

    private fun showNotice(message: String) {
        tvLoginNotice.text = message
        tvLoginNotice.visibility = View.VISIBLE
    }

    private fun goToMain() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}
