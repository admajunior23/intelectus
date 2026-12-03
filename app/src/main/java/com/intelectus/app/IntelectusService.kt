package com.intelectus.app

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Coração do app. Quando você abre uma conversa no WhatsApp:
 * 1. lê as últimas mensagens da tela;
 * 2. se a última for do contato (e ele estiver na sua lista), pede uma resposta à IA;
 * 3. escreve a resposta no campo "Mensagem". Quem envia é sempre você.
 */
class IntelectusService : AccessibilityService(), Bubble.Listener {

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var executor: ExecutorService
    private lateinit var prefs: Prefs
    private lateinit var bubble: Bubble

    private val scanRunnable = Runnable { scan() }
    private val leaveCheckRunnable = Runnable { checkStillInWhatsApp() }

    /** Mensagens já respondidas automaticamente (para não repetir). */
    private val handledKeys = LinkedHashSet<String>()

    private var requestId = 0
    private var lastFilledText: String? = null
    private var lastTone: Tone = Tone.INTELECTUAL

    override fun onServiceConnected() {
        super.onServiceConnected()
        prefs = Prefs(this)
        executor = Executors.newSingleThreadExecutor()
        bubble = Bubble(this, this)
        lastTone = prefs.defaultTone
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || !::bubble.isInitialized) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return // eventos do próprio botão flutuante

        if (pkg in WhatsAppReader.PACKAGES) {
            handler.removeCallbacks(scanRunnable)
            handler.postDelayed(scanRunnable, SCAN_DELAY_MS)
        } else if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            // Outro app (ou o teclado) apareceu. Confere se ainda estamos no WhatsApp.
            handler.removeCallbacks(leaveCheckRunnable)
            handler.postDelayed(leaveCheckRunnable, 300)
        }
        // Qualquer outro app é ignorado: nada é lido fora do WhatsApp.
    }

    private fun checkStillInWhatsApp() {
        val pkg = rootInActiveWindow?.packageName?.toString()
        if (pkg == null || pkg !in WhatsAppReader.PACKAGES) {
            bubble.hide()
        }
    }

    private fun readScreen(): ChatScreen? {
        val root = rootInActiveWindow ?: return null
        val dm = resources.displayMetrics
        return try {
            WhatsAppReader.read(root, dm.widthPixels, dm.heightPixels)
        } catch (e: Exception) {
            null
        }
    }

    private fun scan() {
        val screen = readScreen()
        if (screen == null) {
            // Lista de conversas, status, chamadas... nada a fazer.
            val root = rootInActiveWindow
            val pkg = root?.packageName?.toString()
            if (root == null || pkg == null || pkg !in WhatsAppReader.PACKAGES || WhatsAppReader.findEntry(root) == null) {
                bubble.hide()
            }
            return
        }
        bubble.show()

        if (!prefs.autoEnabled) return
        val chat = screen.snapshot
        if (!prefs.isContactAllowed(chat.contact)) return
        if (!screen.atBottom) return // você está lendo mensagens antigas

        val last = chat.messages.lastOrNull() ?: return
        if (!last.incoming) return // a última mensagem é sua: nada a responder

        // Você já está digitando algo seu? Não mexe.
        if (screen.entryText.isNotEmpty() && screen.entryText != lastFilledText?.trim()) return

        val key = chat.contact + "\u0000" + last.text
        if (key in handledKeys) return
        remember(key)

        generate(chat, prefs.defaultTone)
    }

    private fun remember(key: String) {
        handledKeys.add(key)
        while (handledKeys.size > 300) {
            handledKeys.remove(handledKeys.first())
        }
    }

    // ---- Botão flutuante ----

    override fun onToneSelected(tone: Tone) {
        val screen = readScreen()
        if (screen == null || screen.snapshot.messages.isEmpty()) {
            toast("Abra uma conversa com mensagens para eu responder.")
            return
        }
        generate(screen.snapshot, tone)
    }

    override fun onRegenerate() {
        onToneSelected(lastTone)
    }

    // ---- IA ----

    private fun generate(chat: ChatSnapshot, tone: Tone) {
        if (prefs.apiKey.isBlank()) {
            toast("INTELECTUS: abra o app e cole sua chave gratuita do Gemini.")
            return
        }
        lastTone = tone
        val id = ++requestId
        bubble.setBusy(true)

        executor.execute {
            val result = runCatching { Gemini.generateReply(prefs, chat, tone) }
            handler.post {
                if (id != requestId) return@post // chegou uma resposta mais nova
                bubble.setBusy(false)
                result
                    .onSuccess { text -> fillEntry(chat.contact, text) }
                    .onFailure { e -> toast("INTELECTUS: ${e.message ?: "erro ao gerar resposta"}") }
            }
        }
    }

    private fun fillEntry(contact: String, text: String) {
        val root = rootInActiveWindow ?: return
        val pkg = root.packageName?.toString() ?: return
        if (pkg !in WhatsAppReader.PACKAGES) return
        // Só escreve se você ainda estiver na mesma conversa.
        if (WhatsAppReader.contactName(root) != contact) return
        val entry = WhatsAppReader.findEntry(root) ?: return

        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        lastFilledText = text
        val ok = entry.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (!ok) {
            toast("Não consegui escrever no campo. Toque no campo de mensagem e tente pelo botão ✦.")
        }
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
    }

    override fun onInterrupt() {}

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        cleanup()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        cleanup()
        super.onDestroy()
    }

    private fun cleanup() {
        handler.removeCallbacksAndMessages(null)
        if (::bubble.isInitialized) bubble.hide()
        if (::executor.isInitialized) executor.shutdownNow()
    }

    companion object {
        private const val SCAN_DELAY_MS = 700L
    }
}
