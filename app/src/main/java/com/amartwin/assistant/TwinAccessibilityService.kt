package com.amartwin.assistant

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent

class TwinAccessibilityService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val pkg = event.packageName?.toString().orEmpty()
            if (pkg.isNotBlank() &&
                pkg != "com.android.systemui" &&
                !pkg.contains("inputmethod", ignoreCase = true)
            ) {
                lastTopPackage = pkg
            }
        }
    }

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        if (instance === this) {
            instance = null
        }
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        if (instance === this) {
            instance = null
        }
        super.onDestroy()
    }

    private fun swipeUpCenterCard() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return
        val metrics = resources.displayMetrics
        val x = metrics.widthPixels * 0.5f
        val startY = metrics.heightPixels * 0.56f
        val endY = metrics.heightPixels * 0.12f

        val path = Path().apply {
            moveTo(x, startY)
            lineTo(x, endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 220L)
        val gesture = GestureDescription.Builder()
            .addStroke(stroke)
            .build()
        dispatchGesture(gesture, null, null)
    }

    private fun closeRecentTopApp() {
        performGlobalAction(GLOBAL_ACTION_RECENTS)
        mainHandler.postDelayed({
            swipeUpCenterCard()
            mainHandler.postDelayed({
                performGlobalAction(GLOBAL_ACTION_HOME)
            }, 550L)
        }, 480L)
    }

    companion object {
        @Volatile
        private var instance: TwinAccessibilityService? = null

        @Volatile
        private var lastTopPackage: String = ""

        fun isServiceConnected(): Boolean = instance != null

        fun openAccessibilitySettings(context: Context) {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(intent)
            } catch (_: Exception) {}
        }

        private fun sendHomeFallback(context: Context) {
            try {
                val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_HOME)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(homeIntent)
            } catch (_: Exception) {}
        }

        fun performControl(
            context: Context,
            rawAction: String,
            displayName: String,
            isInPip: Boolean
        ): Pair<Boolean, String> {
            val action = rawAction.trim().lowercase()
            val label = displayName.trim().ifEmpty { "অ্যাপ" }
            val service = instance

            return when (action) {
                "bring_twin" -> {
                    try {
                        val intent = Intent(context, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(intent)
                        true to "আমার টুইন সামনে আনা হয়েছে।"
                    } catch (_: Exception) {
                        false to "আমার টুইন সামনে আনা যায়নি।"
                    }
                }
                "go_home" -> {
                    if (service != null) {
                        service.performGlobalAction(GLOBAL_ACTION_HOME)
                    } else {
                        sendHomeFallback(context)
                    }
                    true to "হোম স্ক্রিনে যাওয়া হয়েছে।"
                }
                "go_back" -> {
                    if (service != null) {
                        service.performGlobalAction(GLOBAL_ACTION_BACK)
                        true to "এক ধাপ পিছনে যাওয়া হয়েছে।"
                    } else {
                        false to "ব্যাক করার জন্য সেটিংস → Accessibility চালু করুন।"
                    }
                }
                "open_recents" -> {
                    if (service != null) {
                        service.performGlobalAction(GLOBAL_ACTION_RECENTS)
                        true to "রিসেন্ট অ্যাপ তালিকা খোলা হয়েছে।"
                    } else {
                        false to "রিসেন্ট দেখার জন্য সেটিংস → Accessibility চালু করুন।"
                    }
                }
                "close_app" -> {
                    if (service == null) {
                        sendHomeFallback(context)
                        false to "অ্যাপ পুরোপুরি বন্ধ করতে সেটিংস → Accessibility চালু করুন।"
                    } else if (!isInPip && lastTopPackage == context.packageName) {
                        service.performGlobalAction(GLOBAL_ACTION_HOME)
                        true to "অন্য কোনো অ্যাপ সামনে খোলা নেই—হোমে যাওয়া হয়েছে।"
                    } else {
                        service.closeRecentTopApp()
                        true to "$label বন্ধ করা হচ্ছে..."
                    }
                }
                else -> false to "এই কন্ট্রোল কমান্ডটি সমর্থিত নয়।"
            }
        }
    }
}
