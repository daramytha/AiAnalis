package com.forexai.analyzer.utils

import android.content.Context

class ApiKeyPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("forex_ai_prefs", Context.MODE_PRIVATE)

    var twelveDataKey: String
        get() = prefs.getString("twelve_key", "") ?: ""
        set(value) = prefs.edit().putString("twelve_key", value.trim()).apply()

    var geminiKey: String
        get() = prefs.getString("gemini_key", "") ?: ""
        set(value) = prefs.edit().putString("gemini_key", value.trim()).apply()
}
