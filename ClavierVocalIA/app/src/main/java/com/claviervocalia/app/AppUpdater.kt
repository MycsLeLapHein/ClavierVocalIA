package com.claviervocalia.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

object AppUpdater {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    sealed class CheckResult {
        data class UpToDate(val currentVersion: String, val currentCode: Long) : CheckResult()
        data class UpdateAvailable(
            val versionName: String,
            val versionCode: Long,
            val downloadUrl: String,
            val useApiAssetHeader: Boolean
        ) : CheckResult()

        data class NeedsRepoSetup(val message: String) : CheckResult()
        data class Error(val message: String) : CheckResult()
    }

    fun getCurrentVersionInfo(context: Context): Pair<String, Long> {
        return try {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            val name = info.versionName ?: "1.0.0"
            val code = PackageInfoCompat.getLongVersionCode(info)
            name to code
        } catch (_: Exception) {
            "1.0.0" to 1L
        }
    }

    suspend fun checkForUpdate(
        context: Context,
        githubRepo: String,
        githubToken: String
    ): CheckResult = withContext(Dispatchers.IO) {
        val (currentName, currentCode) = getCurrentVersionInfo(context)
        val cleanRepo = githubRepo.trim()
        if (!cleanRepo.contains("/")) {
            return@withContext CheckResult.Error("Format du dépôt invalide (attendu : pseudo/repo).")
        }

        val url = "https://api.github.com/repos/$cleanRepo/releases/latest"
        val reqBuilder = Request.Builder()
            .url(url)
            .addHeader("Accept", "application/vnd.github+json")
            .addHeader("User-Agent", "ClavierVocalIA-Android")

        val token = githubToken.trim()
        if (token.isNotEmpty()) {
            reqBuilder.addHeader("Authorization", "Bearer $token")
        }

        try {
            client.newCall(reqBuilder.build()).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.code == 404) {
                    val hint = if (token.isEmpty()) {
                        "Aucune release publique trouvée sur $cleanRepo. Passez le dépôt en Public ou ajoutez un token GitHub ci-dessous."
                    } else {
                        "Aucune Release publiée sur $cleanRepo (vérifiez que le workflow GitHub publie bien la Release)."
                    }
                    return@withContext CheckResult.NeedsRepoSetup(hint)
                }
                if (response.code == 401 || response.code == 403) {
                    return@withContext CheckResult.Error(
                        "Accès GitHub refusé (${response.code}). Vérifiez votre token GitHub."
                    )
                }
                if (!response.isSuccessful) {
                    return@withContext CheckResult.Error("Erreur GitHub (${response.code}).")
                }

                val json = JSONObject(body)
                val tagName = json.optString("tag_name").trim()
                val assets = json.optJSONArray("assets")

                var apkBrowserUrl = ""
                var apkApiUrl = ""
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkBrowserUrl = asset.optString("browser_download_url")
                            apkApiUrl = asset.optString("url")
                            break
                        }
                    }
                }

                if (apkBrowserUrl.isEmpty() && apkApiUrl.isEmpty()) {
                    return@withContext CheckResult.NeedsRepoSetup(
                        "Release $tagName trouvée mais aucun fichier .apk n'y est attaché."
                    )
                }

                val remoteCode = extractBuildCode(tagName)
                val remoteName = extractVersionName(tagName)

                val isNewer = if (remoteCode > 0L) {
                    remoteCode > currentCode
                } else {
                    remoteName.isNotEmpty() && remoteName != currentName
                }

                if (!isNewer) {
                    return@withContext CheckResult.UpToDate(currentName, currentCode)
                }

                val useApiAsset = token.isNotEmpty() && apkApiUrl.isNotEmpty()
                val downloadUrl = if (useApiAsset) apkApiUrl else apkBrowserUrl

                CheckResult.UpdateAvailable(
                    versionName = remoteName.ifEmpty { tagName },
                    versionCode = remoteCode,
                    downloadUrl = downloadUrl,
                    useApiAssetHeader = useApiAsset
                )
            }
        } catch (_: IOException) {
            CheckResult.Error("Hors ligne : impossible de vérifier les mises à jour.")
        } catch (e: Exception) {
            CheckResult.Error("Erreur de vérification : ${e.localizedMessage ?: "inconnue"}")
        }
    }

    suspend fun downloadApk(
        context: Context,
        downloadUrl: String,
        githubToken: String,
        useApiAssetHeader: Boolean,
        onProgress: (Int) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val targetFile = File(updatesDir, "ClavierVocalIA-update.apk")
        if (targetFile.exists()) {
            targetFile.delete()
        }

        val reqBuilder = Request.Builder()
            .url(downloadUrl)
            .addHeader("User-Agent", "ClavierVocalIA-Android")

        if (useApiAssetHeader) {
            reqBuilder.addHeader("Accept", "application/octet-stream")
        }
        val token = githubToken.trim()
        if (token.isNotEmpty()) {
            reqBuilder.addHeader("Authorization", "Bearer $token")
        }

        client.newCall(reqBuilder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Échec du téléchargement (HTTP ${response.code})")
            }

            val body = response.body ?: throw IOException("Réponse vide")
            val totalBytes = body.contentLength()
            var downloadedBytes = 0L
            var lastReportedPercent = -1

            body.byteStream().use { input ->
                FileOutputStream(targetFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloadedBytes += read
                        if (totalBytes > 0L) {
                            val percent = ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            if (percent != lastReportedPercent) {
                                lastReportedPercent = percent
                                withContext(Dispatchers.Main) {
                                    onProgress(percent)
                                }
                            }
                        }
                    }
                    output.flush()
                }
            }
        }

        withContext(Dispatchers.Main) {
            onProgress(100)
        }
        targetFile
    }

    fun canInstallPackages(context: Context): Boolean {
        return context.packageManager.canRequestPackageInstalls()
    }

    fun openInstallPermissionSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun launchApkInstaller(context: Context, apkFile: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    private fun extractBuildCode(tag: String): Long {
        val match = Regex("-b(\\d+)$").find(tag)
        return match?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
    }

    private fun extractVersionName(tag: String): String {
        return tag.removePrefix("v").substringBefore("-b").trim()
    }
}
