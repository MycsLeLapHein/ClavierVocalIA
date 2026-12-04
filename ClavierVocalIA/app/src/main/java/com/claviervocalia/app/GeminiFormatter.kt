package com.claviervocalia.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

object GeminiFormatter {

    private const val MODEL_ENDPOINT =
        "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent"

    const val SYSTEM_PROMPT =
        "Tu es un correcteur de dictée vocale pour SMS en français. Corrige l'orthographe et la grammaire, ajoute toute la ponctuation nécessaire (majuscules, virgules, points, points d'interrogation et d'exclamation). Structure le message en sautant une ligne (\\n) à chaque fois que le propos change d'idée ou de sujet distinct pour rendre le SMS aéré et lisible. Garde exactement le sens, le ton et les mots de l'utilisateur. Renvoie uniquement le texte final corrigé, sans guillemets ni commentaire."

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()

    data class FormatResult(
        val text: String,
        val formattedByAi: Boolean,
        val note: String? = null
    )

    data class ApiTestResult(
        val success: Boolean,
        val message: String
    )

    fun capitalizeFallback(rawText: String): String {
        val cleaned = rawText.trim()
        if (cleaned.isEmpty()) return ""
        return cleaned.replaceFirstChar { ch ->
            if (ch.isLowerCase()) ch.titlecase(Locale.FRENCH) else ch.toString()
        }
    }

    suspend fun formatDictation(apiKey: String, rawText: String): FormatResult =
        withContext(Dispatchers.IO) {
            val cleanedRaw = rawText.trim()
            if (cleanedRaw.isEmpty()) {
                return@withContext FormatResult("", formattedByAi = false)
            }

            val trimmedKey = apiKey.trim()
            if (trimmedKey.isEmpty()) {
                return@withContext FormatResult(
                    text = capitalizeFallback(cleanedRaw),
                    formattedByAi = false,
                    note = "Clé API non configurée"
                )
            }

            try {
                val payload = buildRequestPayload(SYSTEM_PROMPT, cleanedRaw)
                val request = Request.Builder()
                    .url(MODEL_ENDPOINT)
                    .addHeader("Content-Type", "application/json")
                    .addHeader("x-goog-api-key", trimmedKey)
                    .post(payload.toString().toRequestBody(jsonMediaType))
                    .build()

                client.newCall(request).execute().use { response ->
                    val bodyStr = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        return@withContext FormatResult(
                            text = capitalizeFallback(cleanedRaw),
                            formattedByAi = false,
                            note = "Erreur API (${response.code})"
                        )
                    }

                    val parsed = extractTextFromResponse(bodyStr)
                    if (parsed.isNullOrBlank()) {
                        return@withContext FormatResult(
                            text = capitalizeFallback(cleanedRaw),
                            formattedByAi = false,
                            note = "Réponse vide"
                        )
                    }

                    FormatResult(
                        text = parsed.trim(),
                        formattedByAi = true
                    )
                }
            } catch (_: IOException) {
                FormatResult(
                    text = capitalizeFallback(cleanedRaw),
                    formattedByAi = false,
                    note = "Hors connexion"
                )
            } catch (_: Exception) {
                FormatResult(
                    text = capitalizeFallback(cleanedRaw),
                    formattedByAi = false,
                    note = "Erreur de traitement"
                )
            }
        }

    suspend fun testApiKey(apiKey: String): ApiTestResult =
        withContext(Dispatchers.IO) {
            val trimmedKey = apiKey.trim()
            if (trimmedKey.isEmpty()) {
                return@withContext ApiTestResult(
                    success = false,
                    message = "Veuillez d'abord saisir ou coller votre clé API Gemini."
                )
            }

            try {
                val payload = buildRequestPayload(
                    systemInstruction = SYSTEM_PROMPT,
                    userText = "salut ca va on se voit ce soir"
                )
                val request = Request.Builder()
                    .url(MODEL_ENDPOINT)
                    .addHeader("Content-Type", "application/json")
                    .addHeader("x-goog-api-key", trimmedKey)
                    .post(payload.toString().toRequestBody(jsonMediaType))
                    .build()

                client.newCall(request).execute().use { response ->
                    val bodyStr = response.body?.string().orEmpty()
                    if (response.isSuccessful) {
                        val sample = extractTextFromResponse(bodyStr).orEmpty().trim()
                        val preview = if (sample.isNotEmpty()) " Réponse test : « $sample »" else ""
                        return@withContext ApiTestResult(
                            success = true,
                            message = "Clé API valide avec Gemini 2.5 Flash.$preview"
                        )
                    }

                    val errorDetail = extractErrorMessage(bodyStr)
                    val friendlyError = when (response.code) {
                        400 -> "Clé API refusée (erreur 400). Vérifiez qu'il n'y a pas d'espace ou de caractère manquant."
                        401, 403 -> "Accès refusé (erreur ${response.code}). Cette clé API est invalide ou désactivée."
                        429 -> "Quota temporairement dépassé (erreur 429). Réessayez dans une minute."
                        else -> "Erreur HTTP ${response.code}${if (errorDetail != null) " : $errorDetail" else ""}."
                    }
                    ApiTestResult(success = false, message = friendlyError)
                }
            } catch (_: IOException) {
                ApiTestResult(
                    success = false,
                    message = "Impossible de joindre Google Gemini. Vérifiez votre connexion Internet."
                )
            } catch (e: Exception) {
                ApiTestResult(
                    success = false,
                    message = "Erreur inattendue : ${e.localizedMessage ?: "échec du test"}"
                )
            }
        }

    private fun buildRequestPayload(systemInstruction: String, userText: String): JSONObject {
        val systemPart = JSONObject().put("text", systemInstruction)
        val systemObj = JSONObject().put("parts", JSONArray().put(systemPart))

        val userPart = JSONObject().put("text", userText)
        val contentObj = JSONObject()
            .put("role", "user")
            .put("parts", JSONArray().put(userPart))

        val generationConfig = JSONObject()
            .put("temperature", 0.2)

        return JSONObject()
            .put("systemInstruction", systemObj)
            .put("contents", JSONArray().put(contentObj))
            .put("generationConfig", generationConfig)
    }

    private fun extractTextFromResponse(jsonString: String): String? {
        if (jsonString.isBlank()) return null
        val root = JSONObject(jsonString)
        val candidates = root.optJSONArray("candidates") ?: return null
        if (candidates.length() == 0) return null
        val firstCandidate = candidates.optJSONObject(0) ?: return null
        val content = firstCandidate.optJSONObject("content") ?: return null
        val parts = content.optJSONArray("parts") ?: return null
        if (parts.length() == 0) return null

        val builder = StringBuilder()
        for (i in 0 until parts.length()) {
            val partText = parts.optJSONObject(i)?.optString("text").orEmpty()
            if (partText.isNotEmpty()) {
                builder.append(partText)
            }
        }
        return builder.toString().trim().ifEmpty { null }
    }

    private fun extractErrorMessage(jsonString: String): String? {
        return try {
            val root = JSONObject(jsonString)
            root.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }
}
