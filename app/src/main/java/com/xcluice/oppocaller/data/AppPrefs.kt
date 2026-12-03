package com.xcluice.oppocaller.data

import android.content.Context
import android.content.SharedPreferences

class AppPrefs(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("oppo_caller_prefs", Context.MODE_PRIVATE)

    var identifyUnknownNumbers: Boolean
        get() = prefs.getBoolean("identify_unknown", true)
        set(value) = prefs.edit().putBoolean("identify_unknown", value).apply()

    var incomingCallStyle: String
        get() = prefs.getString("incoming_style", "Full screen") ?: "Full screen"
        set(value) = prefs.edit().putString("incoming_style", value).apply()

    var vibrateOnAnswer: Boolean
        get() = prefs.getBoolean("vibrate_answer", true)
        set(value) = prefs.edit().putBoolean("vibrate_answer", value).apply()

    var powerButtonEndsCall: Boolean
        get() = prefs.getBoolean("power_ends_call", false)
        set(value) = prefs.edit().putBoolean("power_ends_call", value).apply()

    var autoRecordUnknown: Boolean
        get() = prefs.getBoolean("auto_record_unknown", false)
        set(value) = prefs.edit().putBoolean("auto_record_unknown", value).apply()

    var autoRecordAll: Boolean
        get() = prefs.getBoolean("auto_record_all", false)
        set(value) = prefs.edit().putBoolean("auto_record_all", value).apply()

    fun getRejectSmsTemplates(): List<String> {
        val raw = prefs.getString("reject_sms_templates", null)
        if (raw.isNullOrBlank()) {
            return listOf(
                "Can't talk now. What's up?",
                "I'll call you right back.",
                "I'm in a meeting. Will call later.",
                "Please send me a text message."
            )
        }
        return raw.split("|||").filter { it.isNotBlank() }
    }

    fun saveRejectSmsTemplates(templates: List<String>) {
        prefs.edit().putString("reject_sms_templates", templates.joinToString("|||")).apply()
    }

    fun getSpeedDial(digit: Int): Pair<String, String>? {
        val num = prefs.getString("speed_dial_num_$digit", null) ?: return null
        val name = prefs.getString("speed_dial_name_$digit", num) ?: num
        return name to num
    }

    fun setSpeedDial(digit: Int, name: String, number: String) {
        prefs.edit()
            .putString("speed_dial_num_$digit", number)
            .putString("speed_dial_name_$digit", name)
            .apply()
    }

    fun clearSpeedDial(digit: Int) {
        prefs.edit()
            .remove("speed_dial_num_$digit")
            .remove("speed_dial_name_$digit")
            .apply()
    }

    fun getBlockedNumbers(): Set<String> =
        prefs.getStringSet("blocked_numbers", emptySet())?.toSet() ?: emptySet()

    fun addBlockedNumber(number: String) {
        val set = getBlockedNumbers().toMutableSet()
        set.add(number.trim())
        prefs.edit().putStringSet("blocked_numbers", set).apply()
    }

    fun removeBlockedNumber(number: String) {
        val set = getBlockedNumbers().toMutableSet()
        set.remove(number)
        prefs.edit().putStringSet("blocked_numbers", set).apply()
    }
}
