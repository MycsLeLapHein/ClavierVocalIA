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

    fun saveGithubRepo(repo: String) {
        val cleaned = repo.trim().removePrefix("https://github.com/").removeSuffix("/")
        prefs.edit().putString(KEY_GITHUB_REPO, cleaned).apply()
    }

    fun getGithubRepo(): String {
        val saved = prefs.getString(KEY_GITHUB_REPO, "")?.trim().orEmpty()
        return saved.ifEmpty { DEFAULT_GITHUB_REPO }
    }

    fun saveGithubToken(token: String) {
        prefs.edit().putString(KEY_GITHUB_TOKEN, token.trim()).apply()
    }

    fun getGithubToken(): String {
        return prefs.getString(KEY_GITHUB_TOKEN, "")?.trim().orEmpty()
    }

    fun saveCustomDictionary(rawWords: String) {
        prefs.edit().putString(KEY_CUSTOM_DICTIONARY, rawWords.trim()).apply()
    }

    fun getCustomDictionary(): String {
        return prefs.getString(KEY_CUSTOM_DICTIONARY, "")?.trim().orEmpty()
    }

    fun getCustomDictionaryList(): List<String> {
        val raw = getCustomDictionary()
        if (raw.isEmpty()) return emptyList()
        return raw.split(',', ';', '\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    companion object {
        private const val PREFS_NAME = "clavier_vocal_ia_prefs"
        private const val KEY_GEMINI_API_KEY = "gemini_api_key"
        private const val KEY_GITHUB_REPO = "github_repo"
        private const val KEY_GITHUB_TOKEN = "github_token"
        private const val KEY_CUSTOM_DICTIONARY = "custom_dictionary"
        const val DEFAULT_GITHUB_REPO = "MycsLeLapHein/ClavierVocalIA"
    }
}
