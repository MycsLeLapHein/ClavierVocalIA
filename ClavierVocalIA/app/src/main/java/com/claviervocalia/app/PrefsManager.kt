package com.claviervocalia.app

import android.content.Context
import android.content.SharedPreferences

class PrefsManager(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveApiKey(apiKey: String) {
        prefs.edit().putString(KEY_GEMINI_API_KEY, apiKey.trim()).apply()
    }

    fun getApiKey(): String {
        return prefs.getString(KEY_GEMINI_API_KEY, "")?.trim().orEmpty()
    }

    fun hasApiKey(): Boolean {
        return getApiKey().isNotEmpty()
    }

    companion object {
        private const val PREFS_NAME = "clavier_vocal_ia_prefs"
        private const val KEY_GEMINI_API_KEY = "gemini_api_key"
    }
}
