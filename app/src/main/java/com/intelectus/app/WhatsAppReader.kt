package com.intelectus.app

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

/** O que está na tela de uma conversa aberta do WhatsApp. */
class ChatScreen(
    val snapshot: ChatSnapshot,
    val entry: AccessibilityNodeInfo,
    val entryText: String,
    /** Verdadeiro quando a conversa está rolada até o fim (mensagens mais recentes visíveis). */
    val atBottom: Boolean
)

object WhatsAppReader {

    val PACKAGES = setOf("com.whatsapp", "com.whatsapp.w4b")

    /** Lê a conversa aberta. Devolve null se a tela não for uma conversa. */
    fun read(root: AccessibilityNodeInfo, screenWidth: Int, screenHeight: Int): ChatScreen? {
        val pkg = root.packageName?.toString() ?: return null
        if (pkg !in PACKAGES) return null

        val entry = firstById(root, pkg, "entry") ?: return null
        val contact = firstById(root, pkg, "conversation_contact_name")
            ?.text?.toString()?.trim().orEmpty()

        val nodes = root.findAccessibilityNodeInfosByViewId("$pkg:id/message_text")
            .filter { !it.text.isNullOrBlank() }
            .map { node ->
                val r = Rect()
                node.getBoundsInScreen(r)
                node to r
            }
            .sortedBy { it.second.top }

        // Se o WhatsApp mostra os "tiques" de enviado/lido com o id "status",
        // usamos isso para saber quais mensagens são suas. Senão, usamos a posição do balão.
        val statusIdWorks = root.findAccessibilityNodeInfosByViewId("$pkg:id/status").isNotEmpty()

        val messages = nodes.map { (node, rect) ->
            val outgoing = isOutgoing(node, rect, pkg, screenWidth, statusIdWorks)
            ChatMessage(node.text.toString().trim(), incoming = !outgoing)
        }

        val entryRect = Rect()
        entry.getBoundsInScreen(entryRect)
        val lastBottom = nodes.lastOrNull()?.second?.bottom ?: 0
        val atBottom = nodes.isNotEmpty() && lastBottom > entryRect.top - (screenHeight * 0.30).toInt()

        val entryText = if (entry.isShowingHintText) "" else entry.text?.toString().orEmpty()

        return ChatScreen(ChatSnapshot(contact, messages), entry, entryText.trim(), atBottom)
    }

    fun findEntry(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val pkg = root.packageName?.toString() ?: return null
        if (pkg !in PACKAGES) return null
        return firstById(root, pkg, "entry")
    }

    fun contactName(root: AccessibilityNodeInfo): String {
        val pkg = root.packageName?.toString() ?: return ""
        return firstById(root, pkg, "conversation_contact_name")?.text?.toString()?.trim().orEmpty()
    }

    private fun firstById(root: AccessibilityNodeInfo, pkg: String, id: String): AccessibilityNodeInfo? =
        root.findAccessibilityNodeInfosByViewId("$pkg:id/$id").firstOrNull()

    private fun isOutgoing(
        node: AccessibilityNodeInfo,
        rect: Rect,
        pkg: String,
        screenWidth: Int,
        statusIdWorks: Boolean
    ): Boolean {
        if (statusIdWorks) {
            val row = rowOf(node)
            if (row != null) {
                return row.findAccessibilityNodeInfosByViewId("$pkg:id/status").isNotEmpty()
            }
        }
        // Plano B: balões seus ficam encostados à direita, os do contato à esquerda.
        val leftGap = rect.left
        val rightGap = screenWidth - rect.right
        return rightGap < leftGap
    }

    /** Sobe na árvore até achar a "linha" da mensagem dentro da lista da conversa. */
    private fun rowOf(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var current = node
        repeat(8) {
            val parent = current.parent ?: return null
            val cls = parent.className?.toString().orEmpty()
            if (cls.endsWith("ListView") || cls.endsWith("RecyclerView")) return current
            current = parent
        }
        return null
    }
}
