package com.intelectus.app

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var prefs: Prefs

    private lateinit var statusText: TextView
    private lateinit var apiKey: EditText
    private lateinit var model: EditText
    private lateinit var toneGroup: RadioGroup
    private lateinit var style: EditText
    private lateinit var autoSwitch: Switch
    private lateinit var allSwitch: Switch
    private lateinit var contacts: EditText
    private lateinit var testResult: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = Prefs(this)

        statusText = findViewById(R.id.statusText)
        apiKey = findViewById(R.id.apiKey)
        model = findViewById(R.id.model)
        toneGroup = findViewById(R.id.toneGroup)
        style = findViewById(R.id.style)
        autoSwitch = findViewById(R.id.autoSwitch)
        allSwitch = findViewById(R.id.allSwitch)
        contacts = findViewById(R.id.contacts)
        testResult = findViewById(R.id.testResult)

        loadValues()

        findViewById<Button>(R.id.btnAccessibility).setOnClickListener {
            open(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        findViewById<Button>(R.id.btnRestricted).setOnClickListener {
            open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
        findViewById<Button>(R.id.btnBattery).setOnClickListener {
            open(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
        findViewById<Button>(R.id.btnGetKey).setOnClickListener {
            open(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey")))
        }
        findViewById<Button>(R.id.btnSave).setOnClickListener {
            save()
            Toast.makeText(this, "Salvo!", Toast.LENGTH_SHORT).show()
        }
        findViewById<Button>(R.id.btnTest).setOnClickListener { runTest() }

        allSwitch.setOnCheckedChangeListener { _, checked ->
            contacts.isEnabled = !checked
        }
    }

    override fun onResume() {
        super.onResume()
        updateStatus()
    }

    override fun onPause() {
        save()
        super.onPause()
    }

    private fun loadValues() {
        apiKey.setText(prefs.apiKey)
        model.setText(prefs.model)
        style.setText(prefs.style)
        autoSwitch.isChecked = prefs.autoEnabled
        allSwitch.isChecked = prefs.allContacts
        contacts.setText(prefs.contacts)
        contacts.isEnabled = !prefs.allContacts

        val current = prefs.defaultTone
        Tone.values().forEach { tone ->
            val rb = RadioButton(this).apply {
                id = View.generateViewId()
                text = tone.label
                tag = tone.name
                textSize = 16f
            }
            toneGroup.addView(rb)
            if (tone == current) rb.isChecked = true
        }
    }

    private fun save() {
        prefs.apiKey = apiKey.text.toString()
        prefs.model = model.text.toString()
        prefs.style = style.text.toString()
        prefs.autoEnabled = autoSwitch.isChecked
        prefs.allContacts = allSwitch.isChecked
        prefs.contacts = contacts.text.toString()
        val checked = toneGroup.findViewById<RadioButton>(toneGroup.checkedRadioButtonId)
        if (checked != null) prefs.defaultTone = Tone.fromName(checked.tag as? String)
    }

    private fun updateStatus() {
        if (isServiceEnabled()) {
            statusText.text = "✅ Ativado. Abra uma conversa no WhatsApp e veja o botão ✦."
            statusText.setTextColor(Color.rgb(0x1B, 0x7A, 0x3E))
        } else {
            statusText.text = "⚠️ Desativado. Toque em \"Abrir Acessibilidade\", entre em INTELECTUS (às vezes em \"Apps instalados\") e ative."
            statusText.setTextColor(Color.rgb(0xB0, 0x3A, 0x2E))
        }
    }

    private fun isServiceEnabled(): Boolean {
        val enabled = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val component = ComponentName(this, IntelectusService::class.java)
        val full = component.flattenToString()
        val short = component.flattenToShortString()
        return enabled.split(':').any { it.equals(full, ignoreCase = true) || it.equals(short, ignoreCase = true) }
    }

    private fun runTest() {
        save()
        testResult.text = "Gerando uma resposta de teste…"
        val sample = ChatSnapshot(
            "Ana",
            listOf(ChatMessage("Acho que preciso treinar meu vocabulário. Que Deus abençoe seu dia!", incoming = true))
        )
        val tone = prefs.defaultTone
        Thread {
            val result = runCatching { Gemini.generateReply(prefs, sample, tone) }
            runOnUiThread {
                testResult.text = result.fold(
                    onSuccess = { "✅ Funcionando! Exemplo no tom ${tone.label}:\n\n$it" },
                    onFailure = { "⚠️ ${it.message}" }
                )
            }
        }.start()
    }

    private fun open(intent: Intent) {
        try {
            startActivity(intent)
        } catch (e: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            } catch (_: Exception) {
                Toast.makeText(this, "Abra as Configurações do celular manualmente.", Toast.LENGTH_LONG).show()
            }
        }
    }
}
