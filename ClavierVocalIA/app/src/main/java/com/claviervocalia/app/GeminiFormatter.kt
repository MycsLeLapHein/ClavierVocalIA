package com.claviervocalia.app

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import java.util.Locale
import java.util.concurrent.TimeUnit

object GeminiFormatter {

    private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"

    private val CANDIDATE_MODELS = listOf(
        "gemini-3.5-flash-lite",
        "gemini-3.1-flash-lite",
        "gemini-2.5-flash-lite"
    )

    @Volatile
    private var preferredModel: String = CANDIDATE_MODELS.first()

    const val SYSTEM_PROMPT =
        "Tu es un correcteur de dictée vocale pour SMS en français. Corrige l'orthographe et la grammaire, ajoute toute la ponctuation nécessaire (majuscules, virgules, points, points d'interrogation et d'exclamation). Structure le message en sautant une ligne (\\n) à chaque fois que le propos change d'idée ou de sujet distinct pour rendre le SMS aéré et lisible. Commande vocale d'émojis : uniquement lorsque l'utilisateur dit explicitement « ajoute émoji » (ou « ajouter émoji », « ajoute un émoji », « ajoute des émojis ») suivi d'une ou plusieurs descriptions d'émojis (n'importe quel émoji existant), remplace uniquement cette commande et les descriptions qui la suivent par le ou les vrais émojis correspondants (ex : « ajoute émoji cœur violet, reine, bague » -> « 💜👑💍 ») sans écrire les mots de la commande. Si le mot « émoji » est utilisé normalement dans une phrase sans la commande « ajoute émoji » (ex : « j'ai vu ton émoji »), garde le texte tel quel et n'ajoute aucun émoji. Garde exactement le sens, le ton et les autres mots de l'utilisateur. Renvoie uniquement le texte final corrigé, sans guillemets ni commentaire."

    private const val AUDIO_SYSTEM_PROMPT =
        "$SYSTEM_PROMPT Tu reçois directement l'enregistrement audio de l'utilisateur en français : transcris fidèlement ce qu'il dit en appliquant exactement ces règles. Si l'enregistrement ne contient aucune parole compréhensible ou uniquement du silence/bruit de fond, renvoie exactement une chaîne vide."

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val client: OkHttpClient = OkHttpClient.Builder()
        // L'envoi de l'audio (base64) sur réseau mobile et son traitement par Gemini
        // peuvent dépasser 25 s : des délais trop courts étaient affichés à tort
        // comme « Hors connexion ».
        .connectTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .callTimeout(90, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    /**
     * Traduit une erreur réseau en message précis. Avant, toute IOException
     * (délai dépassé, erreur SSL, coupure pendant l'envoi...) affichait
     * « Hors connexion », même avec Internet.
     */
    private fun networkErrorNote(e: IOException): String = when (e) {
        is UnknownHostException -> "Hors connexion (serveur Gemini introuvable)"
        is SocketTimeoutException -> "Délai dépassé : Gemini a mis trop de temps à répondre, réessayez"
        is InterruptedIOException -> "Délai dépassé : Gemini a mis trop de temps à répondre, réessayez"
        is ConnectException, is NoRouteToHostException -> "Connexion à Gemini impossible, réessayez"
        is SSLException -> "Erreur de connexion sécurisée (SSL) : vérifiez la date/heure du téléphone"
        else -> "Erreur réseau : ${e.javaClass.simpleName}"
    }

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

    private fun orderedModels(): List<String> {
        val current = preferredModel
        return listOf(current) + CANDIDATE_MODELS.filter { it != current }
    }

    private fun endpointFor(model: String): String = "$BASE_URL/$model:generateContent"

    private fun buildSystemPrompt(basePrompt: String, customDictionary: List<String>): String {
        if (customDictionary.isEmpty()) return basePrompt
        val wordsList = customDictionary.joinToString(", ")
        return "$basePrompt Dictionnaire personnel de l'utilisateur (orthographe prioritaire à respecter exactement si l'un de ces prénoms, noms ou mots est prononcé) : $wordsList."
    }

    suspend fun transcribeAndFormatAudio(
        apiKey: String,
        audioBytes: ByteArray,
        mimeType: String = "audio/aac",
        customDictionary: List<String> = emptyList()
    ): FormatResult = withContext(Dispatchers.IO) {
        if (audioBytes.isEmpty()) {
            return@withContext FormatResult("", formattedByAi = false, note = "Audio vide")
        }

        val trimmedKey = apiKey.trim()
        if (trimmedKey.isEmpty()) {
            return@withContext FormatResult("", formattedByAi = false, note = "Clé API non configurée")
        }

        val base64Audio = Base64.encodeToString(audioBytes, Base64.NO_WRAP)
        val effectivePrompt = buildSystemPrompt(AUDIO_SYSTEM_PROMPT, customDictionary)
        val payloadStr = buildAudioRequestPayload(effectivePrompt, base64Audio, mimeType).toString()
        var lastErrorCode: Int? = null

        try {
            for (model in orderedModels()) {
                val request = Request.Builder()
                    .url(endpointFor(model))
                    .addHeader("Content-Type", "application/json")
                    .addHeader("x-goog-api-key", trimmedKey)
                    .post(payloadStr.toRequestBody(jsonMediaType))
                    .build()

                client.newCall(request).execute().use { response ->
                    val bodyStr = response.body?.string().orEmpty()
                    if (response.isSuccessful) {
                        preferredModel = model
                        val parsed = extractTextFromResponse(bodyStr).orEmpty().trim()
                        return@withContext FormatResult(
                            text = parsed,
                            formattedByAi = true
                        )
                    }

                    lastErrorCode = response.code
                    if (response.code != 404) {
                        return@withContext FormatResult(
                            text = "",
                            formattedByAi = false,
                            note = "Erreur API (${response.code})"
                        )
                    }
                }
            }

            FormatResult(
                text = "",
                formattedByAi = false,
                note = "Modèle indisponible (${lastErrorCode ?: 404})"
            )
        } catch (e: IOException) {
            FormatResult(
                text = "",
                formattedByAi = false,
                note = networkErrorNote(e)
            )
        } catch (_: Exception) {
            FormatResult(
                text = "",
                formattedByAi = false,
                note = "Erreur de traitement"
            )
        }
    }

    suspend fun formatDictation(
        apiKey: String,
        rawText: String,
        customDictionary: List<String> = emptyList()
    ): FormatResult =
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

            val effectivePrompt = buildSystemPrompt(SYSTEM_PROMPT, customDictionary)
            val payloadStr = buildRequestPayload(effectivePrompt, cleanedRaw).toString()
            var lastErrorCode: Int? = null

            try {
                for (model in orderedModels()) {
                    val request = Request.Builder()
                        .url(endpointFor(model))
                        .addHeader("Content-Type", "application/json")
                        .addHeader("x-goog-api-key", trimmedKey)
                        .post(payloadStr.toRequestBody(jsonMediaType))
                        .build()

                    client.newCall(request).execute().use { response ->
                        val bodyStr = response.body?.string().orEmpty()
                        if (response.isSuccessful) {
                            preferredModel = model
                            val parsed = extractTextFromResponse(bodyStr)
                            if (!parsed.isNullOrBlank()) {
                                return@withContext FormatResult(
                                    text = parsed.trim(),
                                    formattedByAi = true
                                )
                            }
                            return@withContext FormatResult(
                                text = capitalizeFallback(cleanedRaw),
                                formattedByAi = false,
                                note = "Réponse vide"
                            )
                        }

                        lastErrorCode = response.code
                        if (response.code != 404) {
                            return@withContext FormatResult(
                                text = capitalizeFallback(cleanedRaw),
                                formattedByAi = false,
                                note = "Erreur API (${response.code})"
                            )
                        }
                    }
                }

                FormatResult(
                    text = capitalizeFallback(cleanedRaw),
                    formattedByAi = false,
                    note = "Modèle indisponible (${lastErrorCode ?: 404})"
                )
            } catch (e: IOException) {
                FormatResult(
                    text = capitalizeFallback(cleanedRaw),
                    formattedByAi = false,
                    note = networkErrorNote(e)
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

            val payloadStr = buildRequestPayload(
                systemInstruction = SYSTEM_PROMPT,
                userText = "salut ca va on se voit ce soir"
            ).toString()

            var lastCode = 0
            var lastDetail: String? = null

            try {
                for (model in orderedModels()) {
                    val request = Request.Builder()
                        .url(endpointFor(model))
                        .addHeader("Content-Type", "application/json")
                        .addHeader("x-goog-api-key", trimmedKey)
                        .post(payloadStr.toRequestBody(jsonMediaType))
                        .build()

                    client.newCall(request).execute().use { response ->
                        val bodyStr = response.body?.string().orEmpty()
                        if (response.isSuccessful) {
                            preferredModel = model
                            val sample = extractTextFromResponse(bodyStr).orEmpty().trim()
                            val preview = if (sample.isNotEmpty()) " Réponse test : « $sample »" else ""
                            return@withContext ApiTestResult(
                                success = true,
                                message = "Clé API valide avec $model.$preview"
                            )
                        }

                        lastCode = response.code
                        lastDetail = extractErrorMessage(bodyStr)

                        if (response.code != 404) {
                            val friendlyError = when (response.code) {
                                400 -> "Clé API refusée (erreur 400). Vérifiez qu'il n'y a pas d'espace ou de caractère manquant."
                                401, 403 -> "Accès refusé (erreur ${response.code}). Cette clé API est invalide ou désactivée."
                                429 -> "Quota temporairement dépassé (erreur 429). Réessayez dans une minute."
                                else -> "Erreur HTTP ${response.code}${if (lastDetail != null) " : $lastDetail" else ""}."
                            }
                            return@withContext ApiTestResult(success = false, message = friendlyError)
                        }
                    }
                }

                ApiTestResult(
                    success = false,
                    message = "Erreur HTTP $lastCode${if (lastDetail != null) " : $lastDetail" else ""}."
                )
            } catch (e: IOException) {
                ApiTestResult(
                    success = false,
                    message = "Impossible de joindre Google Gemini : ${networkErrorNote(e)}."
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

        return JSONObject()
            .put("systemInstruction", systemObj)
            .put("contents", JSONArray().put(contentObj))
    }

    private fun buildAudioRequestPayload(
        systemInstruction: String,
        base64Audio: String,
        mimeType: String
    ): JSONObject {
        val systemPart = JSONObject().put("text", systemInstruction)
        val systemObj = JSONObject().put("parts", JSONArray().put(systemPart))

        val inlineData = JSONObject()
            .put("mimeType", mimeType)
            .put("data", base64Audio)
        val audioPart = JSONObject().put("inlineData", inlineData)
        val instructionPart = JSONObject().put(
            "text",
            "Transcris fidèlement cet audio en français et renvoie uniquement le SMS final mis en forme."
        )

        val parts = JSONArray()
            .put(audioPart)
            .put(instructionPart)

        val contentObj = JSONObject()
            .put("role", "user")
            .put("parts", parts)

        return JSONObject()
            .put("systemInstruction", systemObj)
            .put("contents", JSONArray().put(contentObj))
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
