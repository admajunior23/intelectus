package com.intelectus.app

import android.content.Context

/** Configurações do usuário, guardadas só no celular (armazenamento privado do app). */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("intelectus", Context.MODE_PRIVATE)

    var apiKey: String
        get() = sp.getString("apiKey", "") ?: ""
        set(v) = sp.edit().putString("apiKey", v.trim()).apply()

    var model: String
        get() = (sp.getString("model", DEFAULT_MODEL) ?: DEFAULT_MODEL).ifBlank { DEFAULT_MODEL }
        set(v) = sp.edit().putString("model", v.trim()).apply()

    var defaultTone: Tone
        get() = Tone.fromName(sp.getString("tone", null))
        set(v) = sp.edit().putString("tone", v.name).apply()

    var style: String
        get() = sp.getString("style", "") ?: ""
        set(v) = sp.edit().putString("style", v).apply()

    /** Preparar respostas sozinho ao abrir a conversa. */
    var autoEnabled: Boolean
        get() = sp.getBoolean("auto", true)
        set(v) = sp.edit().putBoolean("auto", v).apply()

    /** Se verdadeiro, prepara respostas para todos os contatos; senão, só para a lista. */
    var allContacts: Boolean
        get() = sp.getBoolean("allContacts", false)
        set(v) = sp.edit().putBoolean("allContacts", v).apply()

    var contacts: String
        get() = sp.getString("contacts", "") ?: ""
        set(v) = sp.edit().putString("contacts", v).apply()

    fun isContactAllowed(contact: String): Boolean {
        if (allContacts) return true
        val name = contact.trim().lowercase()
        if (name.isEmpty()) return false
        return contacts.lines()
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .any { name.contains(it) }
    }

    companion object {
        const val DEFAULT_MODEL = "gemini-flash-lite-latest"
    }
}
