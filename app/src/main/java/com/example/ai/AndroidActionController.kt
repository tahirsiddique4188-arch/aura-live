package com.example.ai

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.Settings
import android.util.Log
import java.net.URLEncoder

private const val TAG = "AndroidActionController"

data class ActionResult(
    val success: Boolean,
    val message: String,
)

class AndroidActionController(private val context: Context) {

    private val commonPackages = mapOf(
        "whatsapp" to "com.whatsapp",
        "instagram" to "com.instagram.android",
        "insta" to "com.instagram.android",
        "facebook" to "com.facebook.katana",
        "fb" to "com.facebook.katana",
        "youtube" to "com.google.android.youtube",
        "yt" to "com.google.android.youtube",
        "chrome" to "com.android.chrome",
        "telegram" to "org.telegram.messenger",
        "spotify" to "com.spotify.music",
        "maps" to "com.google.android.apps.maps",
        "google maps" to "com.google.android.apps.maps",
        "gmail" to "com.google.android.gm",
        "tiktok" to "com.zhiliaoapp.musically",
        "camera" to "com.android.camera",
        "calculator" to "com.google.android.calculator",
        "clock" to "com.google.android.deskclock",
        "play store" to "com.android.vending",
        "termux" to "com.termux",
    )

    fun openApp(appName: String): ActionResult {
        val cleaned = appName.trim().lowercase()
        if (cleaned.isEmpty()) return ActionResult(false, "No app name specified.")

        if (cleaned.contains("setting")) {
            return runCatching {
                val intent = Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                ActionResult(true, "Opened Android Settings.")
            }.getOrElse { ActionResult(false, "Could not open Settings: ${it.message}") }
        }

        val pm = context.packageManager

        // 1. Try known package alias first
        val knownPkg = commonPackages.entries.firstOrNull { cleaned.contains(it.key) }?.value
        if (knownPkg != null) {
            pm.getLaunchIntentForPackage(knownPkg)?.let { launchIntent ->
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                return runCatching {
                    context.startActivity(launchIntent)
                    ActionResult(true, "Opened $appName.")
                }.getOrElse { ActionResult(false, "Failed to launch $appName: ${it.message}") }
            }
        }

        // 2. Fuzzy match across all installed launchable apps
        val mainIntent = Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(mainIntent, 0)
        val match = apps.firstOrNull { resolveInfo ->
            val label = resolveInfo.loadLabel(pm).toString().lowercase()
            label == cleaned || label.contains(cleaned) || cleaned.contains(label)
        }

        if (match != null) {
            val pkg = match.activityInfo.packageName
            val label = match.loadLabel(pm).toString()
            val launchIntent = pm.getLaunchIntentForPackage(pkg)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                return runCatching {
                    context.startActivity(launchIntent)
                    ActionResult(true, "Opened $label.")
                }.getOrElse { ActionResult(false, "Could not launch $label: ${it.message}") }
            }
        }

        return ActionResult(false, "App '$appName' is not installed on this phone.")
    }

    fun playYouTube(query: String): ActionResult {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return openApp("YouTube")
        return runCatching {
            val encoded = URLEncoder.encode(trimmed, "UTF-8")
            val ytIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://www.youtube.com/results?search_query=$encoded"),
            ).apply {
                setPackage("com.google.android.youtube")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (ytIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(ytIntent)
            } else {
                val webIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.youtube.com/results?search_query=$encoded"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(webIntent)
            }
            ActionResult(true, "Opened YouTube for '$trimmed'.")
        }.getOrElse {
            Log.e(TAG, "Failed to open YouTube", it)
            ActionResult(false, "Could not open YouTube: ${it.message}")
        }
    }

    fun sendWhatsApp(phoneOrQuery: String, message: String): ActionResult {
        return runCatching {
            val digits = phoneOrQuery.filter { it.isDigit() }
            val encodedMsg = URLEncoder.encode(message.trim(), "UTF-8")
            if (digits.length >= 8) {
                val uri = Uri.parse("https://wa.me/$digits?text=$encodedMsg")
                val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                ActionResult(true, "Opened WhatsApp chat for $digits with your message ready.")
            } else {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    setPackage("com.whatsapp")
                    putExtra(Intent.EXTRA_TEXT, message.trim())
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(shareIntent)
                ActionResult(true, "Opened WhatsApp with your message ready to pick $phoneOrQuery.")
            }
        }.getOrElse {
            Log.e(TAG, "Failed to open WhatsApp", it)
            ActionResult(false, "Could not open WhatsApp: ${it.message}")
        }
    }

    fun makePhoneCall(phoneNumber: String): ActionResult {
        val cleaned = phoneNumber.filter { it.isDigit() || it == '+' }
        if (cleaned.isEmpty()) return ActionResult(false, "No valid phone number provided.")
        return runCatching {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$cleaned"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            ActionResult(true, "Opened phone dialer for $cleaned.")
        }.getOrElse {
            ActionResult(false, "Could not open dialer: ${it.message}")
        }
    }

    fun setAlarm(hour: Int, minute: Int, label: String): ActionResult {
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        return runCatching {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, safeHour)
                putExtra(AlarmClock.EXTRA_MINUTES, safeMinute)
                putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "Aura Alarm" })
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            val alarmLabel = label.ifBlank { "Aura Alarm" }
            val timeStr = String.format("%02d:%02d", safeHour, safeMinute)
            ActionResult(true, "Alarm set for $timeStr ($alarmLabel).")
        }.getOrElse {
            ActionResult(false, "Could not set alarm: ${it.message}")
        }
    }

    fun webSearch(query: String): ActionResult {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return ActionResult(false, "Empty search query.")
        return runCatching {
            val encoded = URLEncoder.encode(trimmed, "UTF-8")
            val intent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://www.google.com/search?q=$encoded"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            ActionResult(true, "Opened Google search for '$trimmed'.")
        }.getOrElse {
            ActionResult(false, "Could not open web search: ${it.message}")
        }
    }

    fun goHome(): ActionResult {
        return runCatching {
            val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(homeIntent)
            ActionResult(true, "Navigated to Android home screen.")
        }.getOrElse {
            ActionResult(false, "Could not go to home screen: ${it.message}")
        }
    }
}
