package com.amartwin.assistant

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import androidx.core.content.ContextCompat

data class LaunchResult(
    val opened: Boolean,
    val message: String,
    val needsContactPermission: Boolean = false
)

object AppLauncherHelper {

    private val PACKAGE_MAP = mapOf(
        "youtube" to listOf("com.google.android.youtube"),
        "whatsapp" to listOf("com.whatsapp", "com.whatsapp.w4b"),
        "facebook" to listOf("com.facebook.katana", "com.facebook.lite"),
        "messenger" to listOf("com.facebook.orca"),
        "instagram" to listOf("com.instagram.android"),
        "telegram" to listOf("org.telegram.messenger"),
        "google_maps" to listOf("com.google.android.apps.maps"),
        "maps" to listOf("com.google.android.apps.maps"),
        "gmail" to listOf("com.google.android.gm"),
        "spotify" to listOf("com.spotify.music"),
        "chrome" to listOf("com.android.chrome"),
        "play_store" to listOf("com.android.vending"),
        "playstore" to listOf("com.android.vending"),
        "calendar" to listOf("com.google.android.calendar")
    )

    private val CONTACT_ALIAS_GROUPS = listOf(
        listOf("আম্মু", "আম্মা", "মা", "মামনি", "ammu", "amma", "ammi", "mom", "mother", "ma"),
        listOf("আব্বু", "আব্বা", "বাবা", "abbu", "abba", "abbi", "dad", "father", "baba"),
        listOf("ভাই", "ভাইয়া", "ভাইয়া", "vai", "bhai", "brother"),
        listOf("আপু", "আপা", "বোন", "apu", "apa", "sister"),
        listOf("দাদা", "dada"),
        listOf("দাদি", "dadi"),
        listOf("নানা", "nana"),
        listOf("নানি", "nani"),
        listOf("মামা", "mama"),
        listOf("মামি", "mami"),
        listOf("খালা", "khala"),
        listOf("খালু", "khalu"),
        listOf("চাচা", "chacha"),
        listOf("চাচি", "chachi"),
        listOf("ফুফা", "fufa"),
        listOf("ফুফু", "fufu"),
        listOf("বউ", "স্ত্রী", "গিন্নী", "wife", "bou"),
        listOf("দোস্ত", "বন্ধু", "dost", "bondhu", "friend")
    )

    fun openAppAutomatically(
        context: Context,
        rawAppKey: String,
        displayName: String,
        query: String,
        fallbackUrl: String
    ): LaunchResult {
        val key = rawAppKey.trim().lowercase().replace(Regex("[\\s-]+"), "_")
        val cleanQuery = query.trim()
        val label = displayName.trim().ifEmpty { key }

        // 1) Native System Apps & Actions
        when (key) {
            "camera", "ক্যামেরা" -> {
                val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (tryStart(context, intent)) {
                    return LaunchResult(true, "ক্যামেরা খুলে দেওয়া হয়েছে।")
                }
            }
            "settings", "setting", "সেটিংস" -> {
                val intent = Intent(Settings.ACTION_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (tryStart(context, intent)) {
                    return LaunchResult(true, "ফোনের সেটিংস খুলে দেওয়া হয়েছে।")
                }
            }
            "wifi", "wifi_settings" -> {
                val intent = Intent(Settings.ACTION_WIFI_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (tryStart(context, intent)) {
                    return LaunchResult(true, "Wi-Fi সেটিংস খুলে দেওয়া হয়েছে।")
                }
            }
            "bluetooth", "bluetooth_settings" -> {
                val intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (tryStart(context, intent)) {
                    return LaunchResult(true, "Bluetooth সেটিংস খুলে দেওয়া হয়েছে।")
                }
            }
            "alarm", "clock", "অ্যালার্ম", "ঘড়ি" -> {
                val intent = Intent(AlarmClock.ACTION_SHOW_ALARMS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (tryStart(context, intent)) {
                    return LaunchResult(true, "অ্যালার্ম অ্যাপ খুলে দেওয়া হয়েছে।")
                }
            }
            "calculator", "ক্যালকুলেটর" -> {
                val intent = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (tryStart(context, intent)) {
                    return LaunchResult(true, "ক্যালকুলেটর খুলে দেওয়া হয়েছে।")
                }
            }
            "calendar", "ক্যালেন্ডার" -> {
                val intent = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (tryStart(context, intent)) {
                    return LaunchResult(true, "ক্যালেন্ডার খুলে দেওয়া হয়েছে।")
                }
            }
            "phone", "dialer", "ফোন" -> {
                return handleDialOrContactCall(context, cleanQuery)
            }
            "sms", "message", "মেসেজ" -> {
                val uri = if (cleanQuery.isNotEmpty()) {
                    Uri.parse("sms:?body=${Uri.encode(cleanQuery)}")
                } else {
                    Uri.parse("sms:")
                }
                val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (tryStart(context, intent)) {
                    return LaunchResult(true, "মেসেজ অ্যাপ খুলে দেওয়া হয়েছে।")
                }
            }
            "email", "gmail", "ইমেইল", "জিমেইল" -> {
                if (cleanQuery.isNotEmpty()) {
                    val parts = cleanQuery.split("|||", limit = 2)
                    val subject = if (parts.size == 2) parts[0].trim() else ""
                    val body = if (parts.size == 2) parts[1].trim() else cleanQuery

                    val gmailCompose = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
                        if (subject.isNotEmpty()) putExtra(Intent.EXTRA_SUBJECT, subject)
                        putExtra(Intent.EXTRA_TEXT, body)
                        setPackage("com.google.android.gm")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    if (tryStart(context, gmailCompose)) {
                        return LaunchResult(true, "Gmail-এ ইমেইল ড্রাফট খুলে দেওয়া হয়েছে।")
                    }
                    val anyMailCompose = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
                        if (subject.isNotEmpty()) putExtra(Intent.EXTRA_SUBJECT, subject)
                        putExtra(Intent.EXTRA_TEXT, body)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    if (tryStart(context, anyMailCompose)) {
                        return LaunchResult(true, "ইমেইল ড্রাফট খুলে দেওয়া হয়েছে।")
                    }
                }
            }
        }

        // 2) Query-aware Deep Links
        if (cleanQuery.isNotEmpty()) {
            val deepLinkUrl = when (key) {
                "youtube" -> "https://www.youtube.com/results?search_query=${Uri.encode(cleanQuery)}"
                "google_maps", "maps" -> "https://www.google.com/maps/search/?api=1&query=${Uri.encode(cleanQuery)}"
                "whatsapp" -> "https://wa.me/?text=${Uri.encode(cleanQuery)}"
                "google_search" -> "https://www.google.com/search?q=${Uri.encode(cleanQuery)}"
                "spotify" -> "https://open.spotify.com/search/${Uri.encode(cleanQuery)}"
                "play_store", "playstore" -> "https://play.google.com/store/search?q=${Uri.encode(cleanQuery)}&c=apps"
                "facebook" -> "https://www.facebook.com/search/top?q=${Uri.encode(cleanQuery)}"
                else -> ""
            }
            if (deepLinkUrl.isNotEmpty() && tryOpenUrl(context, deepLinkUrl)) {
                return LaunchResult(true, "$label খুলে দেওয়া হয়েছে।")
            }
        }

        // 3) Installed App Package Match
        val pm = context.packageManager
        val knownPackages = PACKAGE_MAP[key].orEmpty()
        for (pkg in knownPackages) {
            val launchIntent = pm.getLaunchIntentForPackage(pkg)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (tryStart(context, launchIntent)) {
                    return LaunchResult(true, "$label খুলে দেওয়া হয়েছে।")
                }
            }
        }

        // 4) Dynamic match by app display name among all installed launcher apps
        if (launchByAppLabel(context, pm, label, key)) {
            return LaunchResult(true, "$label খুলে দেওয়া হয়েছে।")
        }

        // 5) Safe HTTPS fallback URL
        if (fallbackUrl.startsWith("https://") && tryOpenUrl(context, fallbackUrl)) {
            return LaunchResult(true, "$label ওয়েবে খুলে দেওয়া হয়েছে।")
        }

        return LaunchResult(false, "ফোনে $label অ্যাপটি খুঁজে পাওয়া যায়নি।")
    }

    private fun handleDialOrContactCall(context: Context, query: String): LaunchResult {
        val digits = query.replace(Regex("[^\\d+]"), "")
        if (digits.length >= 3) {
            return placeCallOrDial(context, digits, digits)
        }
        if (query.isEmpty()) {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return if (tryStart(context, intent)) {
                LaunchResult(true, "ফোন ডায়ালার খুলে দেওয়া হয়েছে।")
            } else {
                LaunchResult(false, "ফোন ডায়ালার খোলা যায়নি।")
            }
        }
        val hasContacts = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasContacts) {
            return LaunchResult(
                opened = false,
                message = "নাম ধরে কল করতে কন্টাক্ট অনুমতি দিন।",
                needsContactPermission = true
            )
        }
        val match = findContactNumberByName(context, query)
        if (match != null) {
            return placeCallOrDial(context, match.second, match.first)
        }
        return LaunchResult(false, "কন্টাক্টে '$query' নামটি খুঁজে পাওয়া যায়নি।")
    }

    private fun placeCallOrDial(context: Context, number: String, displayName: String): LaunchResult {
        val cleanNum = number.replace(Regex("[^\\d+]"), "")
        val hasCallPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED
        if (hasCallPermission) {
            val callIntent = Intent(Intent.ACTION_CALL, Uri.parse("tel:$cleanNum")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (tryStart(context, callIntent)) {
                return LaunchResult(true, "$displayName-কে কল করা হচ্ছে...")
            }
        }
        val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$cleanNum")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (tryStart(context, dialIntent)) {
            LaunchResult(true, "$displayName-এর নম্বর ডায়ালারে বসানো হয়েছে।")
        } else {
            LaunchResult(false, "কল করা যায়নি।")
        }
    }

    private fun aliasesFor(rawName: String): List<String> {
        val cleaned = rawName.trim()
            .replace(Regex("(কে|এর|ভাইকে|আপুর|আপুরকে|ডায়াল|কল|ফোন)"), "")
            .trim()
            .ifEmpty { rawName.trim() }
            .lowercase()
        val result = linkedSetOf(cleaned, rawName.trim().lowercase())
        for (group in CONTACT_ALIAS_GROUPS) {
            if (group.any { alias -> cleaned == alias || cleaned.contains(alias) }) {
                result.addAll(group)
            }
        }
        return result.filter { it.isNotBlank() }
    }

    private fun findContactNumberByName(context: Context, rawName: String): Pair<String, String>? {
        val aliases = aliasesFor(rawName)
        var containsMatch: Pair<String, String>? = null
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        return try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                null
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                if (nameIdx == -1 || numIdx == -1) return null
                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameIdx)?.trim().orEmpty()
                    val num = cursor.getString(numIdx)?.trim().orEmpty()
                    if (name.isEmpty() || num.isEmpty()) continue
                    val lower = name.lowercase()
                    if (aliases.any { lower == it }) {
                        return name to num
                    }
                    if (containsMatch == null && aliases.any { it.length >= 2 && lower.contains(it) }) {
                        containsMatch = name to num
                    }
                }
            }
            containsMatch
        } catch (_: Exception) {
            null
        }
    }

    private fun launchByAppLabel(
        context: Context,
        pm: PackageManager,
        label: String,
        key: String
    ): Boolean {
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val candidates = pm.queryIntentActivities(mainIntent, 0)
        val normalizedLabel = label.lowercase()
        val normalizedKey = key.replace("_", " ")
        val match = candidates.firstOrNull { info ->
            val appLabel = info.loadLabel(pm).toString().lowercase()
            appLabel == normalizedLabel ||
                appLabel == normalizedKey ||
                (normalizedLabel.length >= 3 && appLabel.contains(normalizedLabel)) ||
                (normalizedKey.length >= 3 && appLabel.contains(normalizedKey))
        } ?: return false
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            setClassName(match.activityInfo.packageName, match.activityInfo.name)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return tryStart(context, intent)
    }

    private fun tryOpenUrl(context: Context, url: String): Boolean {
        return tryStart(
            context,
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
    }

    private fun tryStart(context: Context, intent: Intent): Boolean {
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }
}
