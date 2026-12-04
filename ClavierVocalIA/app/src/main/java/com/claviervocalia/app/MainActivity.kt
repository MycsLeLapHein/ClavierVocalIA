package com.claviervocalia.app

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: PrefsManager

    private lateinit var tvMicStatus: TextView
    private lateinit var btnRequestMic: MaterialButton

    private lateinit var etApiKey: EditText
    private lateinit var btnToggleVisibility: MaterialButton
    private lateinit var btnPasteSave: MaterialButton
    private lateinit var btnTestKey: MaterialButton
    private lateinit var tvApiStatus: TextView

    private lateinit var tvImeStatus: TextView
    private lateinit var btnOpenImeSettings: MaterialButton

    private var isKeyVisible = false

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

        tvMicStatus = findViewById(R.id.tvMicStatus)
        btnRequestMic = findViewById(R.id.btnRequestMic)

        etApiKey = findViewById(R.id.etApiKey)
        btnToggleVisibility = findViewById(R.id.btnToggleVisibility)
        btnPasteSave = findViewById(R.id.btnPasteSave)
        btnTestKey = findViewById(R.id.btnTestKey)
        tvApiStatus = findViewById(R.id.tvApiStatus)

        tvImeStatus = findViewById(R.id.tvImeStatus)
        btnOpenImeSettings = findViewById(R.id.btnOpenImeSettings)

        val savedKey = prefs.getApiKey()
        if (savedKey.isNotEmpty()) {
            etApiKey.setText(savedKey)
            tvApiStatus.text = getString(R.string.api_status_saved)
            tvApiStatus.setTextColor(ContextCompat.getColor(this, R.color.status_ok))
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
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }
    }

    override fun onResume() {
        super.onResume()
        updateMicPermissionStatus()
        updateImeEnabledStatus()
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
}
