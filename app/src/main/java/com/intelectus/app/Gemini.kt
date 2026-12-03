package com.intelectus.app

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class ChatMessage(val text: String, val incoming: Boolean)

data class ChatSnapshot(val contact: String, val messages: List<ChatMessage>)

/** Fala com a API gratuita do Google Gemini. Chamar sempre fora da thread principal. */
object Gemini {

    fun generateReply(prefs: Prefs, chat: ChatSnapshot, tone: Tone): String {
        val apiKey = prefs.apiKey
        if (apiKey.isBlank()) {
            throw IOException("Cole sua chave do Gemini no app INTELECTUS.")
        }
        return call(apiKey, prefs.model, systemPrompt(prefs.style, tone), userPrompt(chat))
    }

    private fun systemPrompt(style: String, tone: Tone): String {
        val styleText = style.trim().ifEmpty { "Não informado. Escreva de forma educada e simpática." }
        return """
            Você é o INTELECTUS. Você escreve respostas de WhatsApp em nome do usuário, como se fosse ele mesmo digitando.

            TOM DESTA RESPOSTA: {TOM}

            JEITO DE ESCREVER DO USUÁRIO (respeite sempre):
            {ESTILO}

            REGRAS:
            - Escreva uma única resposta para a(s) última(s) mensagem(ns) do contato.
            - Use o mesmo idioma da conversa (normalmente português do Brasil).
            - Tamanho de mensagem de WhatsApp: de 1 a 3 frases, a não ser que a conversa peça mais.
            - Não invente fatos, horários, compromissos, valores ou promessas que o usuário não fez. Se faltar informação, responda sem se comprometer.
            - Devolva só o texto da mensagem: sem aspas, sem "Eu:", sem explicações e sem opções alternativas.
            - Emojis apenas se combinarem com o tom e com o jeito do usuário.
        """.trimIndent()
            .replace("{TOM}", tone.instruction)
            .replace("{ESTILO}", styleText)
    }

    private fun userPrompt(chat: ChatSnapshot): String {
        val who = chat.contact.ifBlank { "Contato" }
        val lines = chat.messages.takeLast(15).joinToString("\n") { m ->
            (if (m.incoming) "$who: " else "Eu: ") + m.text
        }
        return "Conversa com $who (da mais antiga para a mais recente):\n$lines\n\n" +
            "Escreva agora a minha próxima mensagem para $who."
    }

    private fun call(apiKey: String, model: String, system: String, user: String): String {
        val safeModel = URLEncoder.encode(model.trim(), "UTF-8")
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$safeModel:generateContent")

        val body = JSONObject()
            .put(
                "system_instruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system)))
            )
            .put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", user)))
                )
            )
            .put(
                "generationConfig",
                JSONObject()
                    .put("temperature", 0.9)
                    .put("maxOutputTokens", 2048)
            )

        val conn = url.openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 15_000
            conn.readTimeout = 45_000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.setRequestProperty("x-goog-api-key", apiKey)
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""

            if (code !in 200..299) {
                throw IOException(friendlyError(code, raw))
            }
            return parseText(raw)
        } finally {
            conn.disconnect()
        }
    }

    private fun parseText(raw: String): String {
        val json = JSONObject(raw)
        val candidates = json.optJSONArray("candidates")
        if (candidates == null || candidates.length() == 0) {
            throw IOException("A IA não devolveu resposta (talvez tenha bloqueado o conteúdo). Tente outro tom.")
        }
        val parts = candidates.getJSONObject(0).optJSONObject("content")?.optJSONArray("parts")
        val sb = StringBuilder()
        if (parts != null) {
            for (i in 0 until parts.length()) {
                val p = parts.getJSONObject(i)
                if (p.optBoolean("thought", false)) continue
                sb.append(p.optString("text", ""))
            }
        }
        val text = clean(sb.toString())
        if (text.isEmpty()) throw IOException("A IA devolveu uma resposta vazia. Tente de novo.")
        return text
    }

    private fun clean(s: String): String {
        var t = s.trim()
        if (t.startsWith("Eu:", ignoreCase = true)) t = t.substring(3).trim()
        val quotes = listOf('"' to '"', '“' to '”', '\'' to '\'')
        for ((open, close) in quotes) {
            if (t.length >= 2 && t.first() == open && t.last() == close) {
                t = t.substring(1, t.length - 1).trim()
            }
        }
        return t
    }

    private fun friendlyError(code: Int, raw: String): String {
        val apiMsg = try {
            JSONObject(raw).optJSONObject("error")?.optString("message").orEmpty()
        } catch (e: Exception) {
            ""
        }
        val lower = apiMsg.lowercase()
        return when {
            code == 400 && (lower.contains("api key") || lower.contains("api_key")) ->
                "Chave do Gemini inválida. Confira se copiou a chave inteira."
            code == 401 || code == 403 ->
                "A chave do Gemini foi recusada. Gere uma nova no Google AI Studio."
            code == 404 ->
                "Modelo não encontrado. No app, deixe o campo Modelo como \"${Prefs.DEFAULT_MODEL}\"."
            code == 429 ->
                "Limite gratuito da IA atingido por agora. Espere um pouco e tente de novo."
            code >= 500 ->
                "O servidor da IA está instável. Tente de novo em instantes."
            else -> "Erro $code da IA: ${apiMsg.ifBlank { "sem detalhes" }}"
        }
    }
}
