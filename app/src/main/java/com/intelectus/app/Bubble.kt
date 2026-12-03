package com.intelectus.app

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

/**
 * Botãozinho flutuante "✦" que aparece só dentro das conversas do WhatsApp.
 * Toque: abre a lista de tons. Arraste: muda de lugar.
 */
class Bubble(private val service: AccessibilityService, private val listener: Listener) {

    interface Listener {
        fun onToneSelected(tone: Tone)
        fun onRegenerate()
    }

    private val wm = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val density = service.resources.displayMetrics.density
    private val slop = ViewConfiguration.get(service).scaledTouchSlop

    private var container: LinearLayout? = null
    private var mainButton: TextView? = null
    private var menu: LinearLayout? = null
    private var busy = false

    private val params = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.END
        x = dp(6)
        y = (service.resources.displayMetrics.heightPixels * 0.28).toInt()
    }

    val isShowing: Boolean get() = container != null

    fun show() {
        if (container != null) return
        val view = build()
        try {
            wm.addView(view, params)
            container = view
        } catch (e: Exception) {
            container = null
            mainButton = null
            menu = null
        }
    }

    fun hide() {
        container?.let {
            try {
                wm.removeView(it)
            } catch (_: Exception) {
            }
        }
        container = null
        mainButton = null
        menu = null
    }

    fun setBusy(value: Boolean) {
        busy = value
        mainButton?.text = if (value) "…" else "✦"
    }

    private fun build(): LinearLayout {
        val root = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
        }

        val button = TextView(service).apply {
            text = if (busy) "…" else "✦"
            textSize = 22f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            contentDescription = "INTELECTUS"
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(PURPLE)
            }
            elevation = dp(4).toFloat()
        }
        root.addView(button, LinearLayout.LayoutParams(dp(48), dp(48)))

        val list = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(4), dp(6), dp(4), dp(6))
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(Color.WHITE)
                setStroke(dp(1), 0xFFDDD6EE.toInt())
            }
            elevation = dp(6).toFloat()
        }
        Tone.values().forEach { tone ->
            list.addView(item(tone.label) {
                collapse()
                listener.onToneSelected(tone)
            })
        }
        list.addView(item("↻  Gerar outra") {
            collapse()
            listener.onRegenerate()
        })
        list.addView(item("✕  Fechar") { collapse() })

        root.addView(
            list,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
        )

        button.setOnTouchListener(DragListener { toggleMenu() })

        mainButton = button
        menu = list
        return root
    }

    private fun item(label: String, onClick: () -> Unit): TextView =
        TextView(service).apply {
            text = label
            textSize = 15f
            setTextColor(0xFF2A1F45.toInt())
            setPadding(dp(16), dp(10), dp(20), dp(10))
            setOnClickListener { onClick() }
        }

    private fun toggleMenu() {
        val m = menu ?: return
        m.visibility = if (m.visibility == View.VISIBLE) View.GONE else View.VISIBLE
    }

    private fun collapse() {
        menu?.visibility = View.GONE
    }

    private inner class DragListener(private val onTap: () -> Unit) : View.OnTouchListener {
        private var startX = 0
        private var startY = 0
        private var touchX = 0f
        private var touchY = 0f
        private var moved = false

        override fun onTouch(v: View, e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchX = e.rawX
                    touchY = e.rawY
                    moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - touchX
                    val dy = e.rawY - touchY
                    if (!moved && (abs(dx) > slop || abs(dy) > slop)) moved = true
                    if (moved) {
                        // Gravidade END: x conta a partir da borda direita.
                        params.x = (startX - dx).toInt().coerceAtLeast(0)
                        params.y = (startY + dy).toInt().coerceAtLeast(0)
                        container?.let {
                            try {
                                wm.updateViewLayout(it, params)
                            } catch (_: Exception) {
                            }
                        }
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        v.performClick()
                        onTap()
                    }
                }
            }
            return true
        }
    }

    private fun dp(v: Int): Int = (v * density).toInt()

    companion object {
        private val PURPLE: Int = Color.rgb(0x4B, 0x2E, 0x83)
    }
}
