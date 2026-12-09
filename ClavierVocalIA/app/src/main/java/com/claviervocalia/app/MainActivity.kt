package com.claviervocalia.app

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: PrefsManager

    private lateinit var tvVersionLabel: TextView
    private lateinit var tvUpdateStatus: TextView
    private lateinit var btnCheckUpdate: MaterialButton
    private lateinit var btnToggleGithubOptions: MaterialButton
    private lateinit var layoutGithubOptions: LinearLayout
    private lateinit var etGithubRepo: EditText
    private lateinit var etGithubToken: EditText
    private lateinit var btnSaveGithub: MaterialButton

    private lateinit var tvMicStatus: TextView
    private lateinit var btnRequestMic: MaterialButton

    private lateinit var etApiKey: EditText
    private lateinit var btnToggleVisibility: MaterialButton
    private lateinit var btnPasteSave: MaterialButton
    private lateinit var btnTestKey: MaterialButton
    private lateinit var tvApiStatus: TextView

    private lateinit var tvImeStatus: TextView
    private lateinit var btnOpenImeSettings: MaterialButton

    private lateinit var etCustomDictionary: EditText
    private lateinit var btnSaveDictionary: MaterialButton
    private lateinit var tvDictionaryStatus: TextView

    private var isKeyVisible = false
    private var isUpdating = false
    private var pendingApkFile: File? = null

    private val requestAudioPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
            updateMicPermissionStatus()
            if (isGranted) {
                Toast.makeText(this, "Permission microphone accordée.", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(
                    this,
                    "Le microphone est requis pour dicter vos SMS.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        prefs = PrefsManager(this)

        tvVersionLabel = findViewById(R.id.tvVersionLabel)
        tvUpdateStatus = findViewById(R.id.tvUpdateStatus)
        btnCheckUpdate = findViewById(R.id.btnCheckUpdate)
        btnToggleGithubOptions = findViewById(R.id.btnToggleGithubOptions)
        layoutGithubOptions = findViewById(R.id.layoutGithubOptions)
        etGithubRepo = findViewById(R.id.etGithubRepo)
        etGithubToken = findViewById(R.id.etGithubToken)
        btnSaveGithub = findViewById(R.id.btnSaveGithub)

        tvMicStatus = findViewById(R.id.tvMicStatus)
        btnRequestMic = findViewById(R.id.btnRequestMic)

        etApiKey = findViewById(R.id.etApiKey)
        btnToggleVisibility = findViewById(R.id.btnToggleVisibility)
        btnPasteSave = findViewById(R.id.btnPasteSave)
        btnTestKey = findViewById(R.id.btnTestKey)
        tvApiStatus = findViewById(R.id.tvApiStatus)

        tvImeStatus = findViewById(R.id.tvImeStatus)
        btnOpenImeSettings = findViewById(R.id.btnOpenImeSettings)

        etCustomDictionary = findViewById(R.id.etCustomDictionary)
        btnSaveDictionary = findViewById(R.id.btnSaveDictionary)
        tvDictionaryStatus = findViewById(R.id.tvDictionaryStatus)

        val (currentVersion, currentCode) = AppUpdater.getCurrentVersionInfo(this)
        tvVersionLabel.text = "Mises à jour · v$currentVersion (build $currentCode)"

        etGithubRepo.setText(prefs.getGithubRepo())
        etGithubToken.setText(prefs.getGithubToken())

        val savedKey = prefs.getApiKey()
        if (savedKey.isNotEmpty()) {
            etApiKey.setText(savedKey)
            tvApiStatus.text = getString(R.string.api_status_saved)
            tvApiStatus.setTextColor(ContextCompat.getColor(this, R.color.status_ok))
        }

        etCustomDictionary.setText(prefs.getCustomDictionary())
        updateDictionaryStatus()

        btnToggleGithubOptions.setOnClickListener {
            layoutGithubOptions.visibility =
                if (layoutGithubOptions.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }

        btnSaveGithub.setOnClickListener {
            val repo = etGithubRepo.text?.toString()?.trim().orEmpty()
            val token = etGithubToken.text?.toString()?.trim().orEmpty()
            if (repo.isNotEmpty()) {
                prefs.saveGithubRepo(repo)
            }
            prefs.saveGithubToken(token)
            layoutGithubOptions.visibility = View.GONE
            Toast.makeText(this, "Paramètres GitHub enregistrés.", Toast.LENGTH_SHORT).show()
            checkAndInstallUpdateAutomatically()
        }

        btnCheckUpdate.setOnClickListener {
            checkAndInstallUpdateAutomatically()
        }

        btnRequestMic.setOnClickListener {
            if (hasRecordAudioPermission()) {
                Toast.makeText(this, "Le microphone est déjà autorisé.", Toast.LENGTH_SHORT).show()
            } else {
                requestAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }

        btnToggleVisibility.setOnClickListener {
            toggleApiKeyVisibility()
        }

        btnPasteSave.setOnClickListener {
            handlePasteOrSaveKey()
        }

        btnTestKey.setOnClickListener {
            testCurrentApiKey()
        }

        btnOpenImeSettings.setOnClickListener {
            try {
                startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
            } catch (_: Exception) {
                Toast.makeText(
                    this,
                    "Ouvrez Paramètres → Langues et saisie → Clavier.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

        btnSaveDictionary.setOnClickListener {
            val rawWords = etCustomDictionary.text?.toString().orEmpty()
            prefs.saveCustomDictionary(rawWords)
            updateDictionaryStatus()
            Toast.makeText(this, "Dictionnaire personnel enregistré localement.", Toast.LENGTH_SHORT).show()
        }

        // Vérification et téléchargement automatique dès l'ouverture de l'app
        checkAndInstallUpdateAutomatically()
    }

    override fun onResume() {
        super.onResume()
        updateMicPermissionStatus()
        updateImeEnabledStatus()

        // Si l'utilisateur revient juste après avoir autorisé "Sources inconnues", lancer l'installation
        val apkToInstall = pendingApkFile
        if (apkToInstall != null && apkToInstall.exists() && AppUpdater.canInstallPackages(this)) {
            pendingApkFile = null
            tvUpdateStatus.text = "Installation de la mise à jour en cours..."
            tvUpdateStatus.setTextColor(ContextCompat.getColor(this, R.color.gboard_accent))
            try {
                AppUpdater.launchApkInstaller(this, apkToInstall)
            } catch (e: Exception) {
                tvUpdateStatus.text = "Impossible d'ouvrir l'installeur : ${e.localizedMessage}"
                tvUpdateStatus.setTextColor(ContextCompat.getColor(this, R.color.status_error))
            }
        }
    }

    private fun checkAndInstallUpdateAutomatically() {
        if (isUpdating) return
        isUpdating = true
        btnCheckUpdate.isEnabled = false
        tvUpdateStatus.text = getString(R.string.update_checking)
        tvUpdateStatus.setTextColor(ContextCompat.getColor(this, R.color.gboard_text_secondary))

        val repo = prefs.getGithubRepo()
        val token = prefs.getGithubToken()

        lifecycleScope.launch {
            try {
                when (val result = AppUpdater.checkForUpdate(this@MainActivity, repo, token)) {
                    is AppUpdater.CheckResult.UpToDate -> {
                        tvUpdateStatus.text =
                            "Application à jour (v${result.currentVersion}, build ${result.currentCode})."
                        tvUpdateStatus.setTextColor(
                            ContextCompat.getColor(this@MainActivity, R.color.status_ok)
                        )
                    }

                    is AppUpdater.CheckResult.UpdateAvailable -> {
                        tvUpdateStatus.text =
                            "Nouvelle version v${result.versionName} trouvée : téléchargement automatique..."
                        tvUpdateStatus.setTextColor(
                            ContextCompat.getColor(this@MainActivity, R.color.gboard_accent)
                        )

                        val apkFile = AppUpdater.downloadApk(
                            context = this@MainActivity,
                            downloadUrl = result.downloadUrl,
                            githubToken = token,
                            useApiAssetHeader = result.useApiAssetHeader
                        ) { percent ->
                            tvUpdateStatus.text =
                                "Téléchargement de v${result.versionName} : $percent %..."
                        }

                        if (!AppUpdater.canInstallPackages(this@MainActivity)) {
                            pendingApkFile = apkFile
                            tvUpdateStatus.text =
                                "Mise à jour téléchargée. Autorisez « Installer des applis inconnues » pour ClavierVocalIA puis revenez ici."
                            tvUpdateStatus.setTextColor(
                                ContextCompat.getColor(this@MainActivity, R.color.status_warn)
                            )
                            AppUpdater.openInstallPermissionSettings(this@MainActivity)
                        } else {
                            tvUpdateStatus.text =
                                "v${result.versionName} téléchargée — ouverture de la mise à jour..."
                            tvUpdateStatus.setTextColor(
                                ContextCompat.getColor(this@MainActivity, R.color.status_ok)
                            )
                            AppUpdater.launchApkInstaller(this@MainActivity, apkFile)
                        }
                    }

                    is AppUpdater.CheckResult.NeedsRepoSetup -> {
                        tvUpdateStatus.text = result.message
                        tvUpdateStatus.setTextColor(
                            ContextCompat.getColor(this@MainActivity, R.color.status_warn)
                        )
                    }

                    is AppUpdater.CheckResult.Error -> {
                        tvUpdateStatus.text = result.message
                        tvUpdateStatus.setTextColor(
                            ContextCompat.getColor(this@MainActivity, R.color.gboard_text_secondary)
                        )
                    }
                }
            } catch (e: Exception) {
                tvUpdateStatus.text =
                    "Erreur mise à jour : ${e.localizedMessage ?: "téléchargement interrompu"}"
                tvUpdateStatus.setTextColor(
                    ContextCompat.getColor(this@MainActivity, R.color.status_error)
                )
            } finally {
                isUpdating = false
                btnCheckUpdate.isEnabled = true
            }
        }
    }

    private fun hasRecordAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun updateMicPermissionStatus() {
        if (hasRecordAudioPermission()) {
            tvMicStatus.text = getString(R.string.mic_status_granted)
            tvMicStatus.setTextColor(ContextCompat.getColor(this, R.color.status_ok))
            btnRequestMic.text = getString(R.string.btn_mic_granted)
            btnRequestMic.isEnabled = false
        } else {
            tvMicStatus.text = getString(R.string.mic_status_missing)
            tvMicStatus.setTextColor(ContextCompat.getColor(this, R.color.status_warn))
            btnRequestMic.text = getString(R.string.btn_mic_request)
            btnRequestMic.isEnabled = true
        }
    }

    private fun updateImeEnabledStatus() {
        val isEnabled = try {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.enabledInputMethodList?.any { it.packageName == packageName } == true
        } catch (_: Exception) {
            false
        }

        if (isEnabled) {
            tvImeStatus.text = getString(R.string.ime_status_enabled)
            tvImeStatus.setTextColor(ContextCompat.getColor(this, R.color.status_ok))
        } else {
            tvImeStatus.text = getString(R.string.ime_status_disabled)
            tvImeStatus.setTextColor(ContextCompat.getColor(this, R.color.status_warn))
        }
    }

    private fun toggleApiKeyVisibility() {
        val cursorPosition = etApiKey.selectionEnd.coerceAtLeast(0)
        isKeyVisible = !isKeyVisible
        if (isKeyVisible) {
            etApiKey.inputType =
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            btnToggleVisibility.text = getString(R.string.btn_hide)
        } else {
            etApiKey.inputType =
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            btnToggleVisibility.text = getString(R.string.btn_show)
        }
        etApiKey.setSelection(cursorPosition.coerceAtMost(etApiKey.text.length))
    }

    private fun handlePasteOrSaveKey() {
        val currentFieldValue = etApiKey.text?.toString()?.trim().orEmpty()
        val clipText = try {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.primaryClip?.takeIf { it.itemCount > 0 }
                ?.getItemAt(0)?.coerceToText(this)?.toString()?.trim().orEmpty()
        } catch (_: Exception) {
            ""
        }

        val keyToSave = when {
            currentFieldValue.isEmpty() && clipText.isNotEmpty() -> {
                etApiKey.setText(clipText)
                clipText
            }
            currentFieldValue.isNotEmpty() -> currentFieldValue
            else -> ""
        }

        if (keyToSave.isEmpty()) {
            tvApiStatus.text = getString(R.string.api_status_empty)
            tvApiStatus.setTextColor(ContextCompat.getColor(this, R.color.status_error))
            return
        }

        prefs.saveApiKey(keyToSave)
        tvApiStatus.text = getString(R.string.api_status_saved)
        tvApiStatus.setTextColor(ContextCompat.getColor(this, R.color.status_ok))
        Toast.makeText(this, "Clé API enregistrée.", Toast.LENGTH_SHORT).show()
    }

    private fun testCurrentApiKey() {
        val candidateKey = etApiKey.text?.toString()?.trim().orEmpty().ifEmpty { prefs.getApiKey() }
        if (candidateKey.isEmpty()) {
            tvApiStatus.text = getString(R.string.api_status_empty)
            tvApiStatus.setTextColor(ContextCompat.getColor(this, R.color.status_error))
            return
        }

        prefs.saveApiKey(candidateKey)
        btnTestKey.isEnabled = false
        tvApiStatus.text = getString(R.string.api_status_testing)
        tvApiStatus.setTextColor(ContextCompat.getColor(this, R.color.gboard_accent))

        lifecycleScope.launch {
            val result = GeminiFormatter.testApiKey(candidateKey)
            btnTestKey.isEnabled = true
            tvApiStatus.text = result.message
            tvApiStatus.setTextColor(
                ContextCompat.getColor(
                    this@MainActivity,
                    if (result.success) R.color.status_ok else R.color.status_error
                )
            )
        }
    }

    private fun updateDictionaryStatus() {
        val words = prefs.getCustomDictionaryList()
        if (words.isEmpty()) {
            tvDictionaryStatus.text = getString(R.string.dict_status_empty)
            tvDictionaryStatus.setTextColor(ContextCompat.getColor(this, R.color.gboard_text_secondary))
        } else {
            val suffix = if (words.size > 1) "mots enregistrés" else "mot enregistré"
            tvDictionaryStatus.text = "${words.size} $suffix uniquement sur ce téléphone."
            tvDictionaryStatus.setTextColor(ContextCompat.getColor(this, R.color.status_ok))
        }
    }
}
