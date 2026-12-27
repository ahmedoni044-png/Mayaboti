package com.amartwin.assistant

import android.app.Notification
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import org.json.JSONArray
import org.json.JSONObject

class TwinNotificationListener : NotificationListenerService() {

    companion object {
        private const val PREFS_NAME = "twin_notifications_prefs"
        private const val KEY_ITEMS = "recent_items"
        private const val MAX_ITEMS = 30

        private val WATCHED_PACKAGES = mapOf(
            "com.whatsapp" to "WhatsApp",
            "com.whatsapp.w4b" to "WhatsApp Business",
            "com.google.android.gm" to "Gmail",
            "com.facebook.orca" to "Messenger",
            "com.google.android.apps.messaging" to "SMS",
            "com.android.mms" to "SMS",
            "com.samsung.android.messaging" to "SMS"
        )

        fun isEnabled(context: Context): Boolean {
            return NotificationManagerCompat.getEnabledListenerPackages(context)
                .contains(context.packageName)
        }

        fun openNotificationSettings(context: Context) {
            val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(intent)
            } catch (_: Exception) {}
        }

        fun getRecentNotificationsJson(context: Context, maxItems: Int = 20): JSONArray {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_ITEMS, "[]") ?: "[]"
            return try {
                val arr = JSONArray(raw)
                val out = JSONArray()
                val limit = minOf(arr.length(), maxItems)
                for (i in 0 until limit) {
                    out.put(arr.getJSONObject(i))
                }
                out
            } catch (_: Exception) {
                JSONArray()
            }
        }

        fun clearAll(context: Context) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_ITEMS)
                .apply()
        }

        private fun saveNotification(
            context: Context,
            appName: String,
            sender: String,
            text: String
        ) {
            val cleanSender = sender.trim().take(80).ifEmpty { "অজানা" }
            val cleanText = text.trim().take(220)
            if (cleanText.isEmpty()) return

            val lower = cleanText.lowercase()
            if (lower.contains("checking for new messages") ||
                lower.contains("whatsapp web is currently active") ||
                lower.matches(Regex("^\\d+\\s+new messages?$"))
            ) {
                return
            }

            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val existing = try {
                JSONArray(prefs.getString(KEY_ITEMS, "[]") ?: "[]")
            } catch (_: Exception) {
                JSONArray()
            }

            // Avoid duplicate latest message from same app + sender
            if (existing.length() > 0) {
                val first = existing.optJSONObject(0)
                if (first != null &&
                    first.optString("app") == appName &&
                    first.optString("sender") == cleanSender &&
                    first.optString("text") == cleanText
                ) {
                    return
                }
            }

            val updated = JSONArray()
            updated.put(JSONObject().apply {
                put("app", appName)
                put("sender", cleanSender)
                put("text", cleanText)
                put("time", System.currentTimeMillis())
            })
            val keepCount = minOf(existing.length(), MAX_ITEMS - 1)
            for (i in 0 until keepCount) {
                val item = existing.optJSONObject(i) ?: continue
                if (item.optString("app") == appName &&
                    item.optString("sender") == cleanSender &&
                    item.optString("text") == cleanText
                ) {
                    continue
                }
                updated.put(item)
            }

            prefs.edit().putString(KEY_ITEMS, updated.toString()).apply()
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        val appName = WATCHED_PACKAGES[sbn.packageName] ?: return
        val notification = sbn.notification ?: return

        // Skip group summary headers like "3 messages from 2 chats"
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val extras = notification.extras ?: return
        val sender = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val normalText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()

        val messageText = when {
            bigText.isNotBlank() -> bigText
            normalText.isNotBlank() -> normalText
            else -> ""
        }

        if (messageText.isNotBlank()) {
            saveNotification(this, appName, sender, messageText)
        }
    }
}
