package com.royalecoach.live

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import java.util.Locale
import kotlin.math.abs

/**
 * Burbuja flotante que se dibuja encima de Clash Royale.
 *  - Cerrada: un círculo con el elixir estimado del rival.
 *  - Abierta: reloj, elixir, mano probable, siguiente carta, consejos y botones para marcar
 *    las cartas que juega el rival.
 * Se puede arrastrar a cualquier lado (en la tablet, a los costados del juego).
 */
class OverlayController(
    private val context: Context,
    /** Todas las cartas del juego (nombre, coste) para el selector. */
    private val allCards: List<Pair<String, Int?>>,
    private val onClose: () -> Unit,
) {
    private val wm = context.getSystemService(WindowManager::class.java)
    private val density = context.resources.displayMetrics.density
    private fun dp(v: Int) = (v * density).toInt()

    private val params = WindowManager.LayoutParams(
        WRAP_CONTENT, WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        x = dp(12)
        y = dp(160)
    }

    private val root = FrameLayout(context)
    private val bubble = TextView(context)
    private val panel = LinearLayout(context)

    private val clockText = label(13, bold = true)
    private val elixirText = label(15, bold = true, color = PURPLE_LIGHT)
    private val elixirBar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal)
    private val phaseText = label(11, color = GREY)
    private val handText = label(12)
    private val nextText = label(11, color = GREY)
    private val tipsText = label(12, color = ORANGE)
    private val seenGrid = GridLayout(context)
    private val picker = ScrollView(context)

    // Aviso del río: franja en medio del campo, no recibe toques (no estorba al jugar).
    private val riverView = TextView(context)
    private val riverParams = WindowManager.LayoutParams(
        WRAP_CONTENT, WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
        PixelFormat.TRANSLUCENT,
    ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL }
    private val riverHandler = Handler(Looper.getMainLooper())
    private val hideRiver = Runnable { riverView.visibility = View.GONE; refreshRiver() }
    private var riverAttached = false
    private var lastSeq = 0
    /** Altura del río como fracción de la pantalla (Clash Royale en vertical). */
    var riverPosition = 0.47f

    private var expanded = true
    private var lastDeck: List<String> = emptyList()
    private var attached = false

    companion object {
        private val BG = Color.argb(225, 18, 22, 30)
        private val PURPLE = Color.rgb(157, 78, 221)
        private val PURPLE_LIGHT = Color.rgb(204, 153, 255)
        private val ORANGE = Color.rgb(255, 176, 32)
        private val GREY = Color.rgb(170, 175, 185)
        private val BUTTON = Color.rgb(45, 52, 66)
    }

    init {
        riverView.apply {
            textSize = 15f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            maxLines = 4
            setPadding(dp(16), dp(10), dp(16), dp(10))
            maxWidth = (context.resources.displayMetrics.widthPixels * 0.8f).toInt()
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(Color.argb(215, 20, 16, 34))
                setStroke(dp(2), ORANGE)
            }
            visibility = View.GONE
        }
        buildBubble()
        buildPanel()
        root.addView(bubble)
        root.addView(panel)
        applyExpanded()
    }

    fun show() {
        if (attached) return
        wm.addView(root, params)
        attached = true
        wm.addView(riverView, riverParams)
        riverAttached = true
    }

    fun remove() {
        if (!attached) return
        runCatching { wm.removeView(root) }
        attached = false
        riverHandler.removeCallbacks(hideRiver)
        if (riverAttached) runCatching { wm.removeView(riverView) }
        riverAttached = false
    }

    /** Muestra en el río cómo responder a la carta que acaba de jugar el rival. */
    private fun showRiver(s: LiveSnapshot) {
        val card = s.lastPlayed ?: return
        val cost = s.lastPlayedCost?.let { " ($it)" } ?: ""
        riverView.text = "⚔ Rival: $card$cost\n${s.lastPlayedTip.orEmpty()}"
        riverView.visibility = View.VISIBLE
        refreshRiver()
        riverHandler.removeCallbacks(hideRiver)
        riverHandler.postDelayed(hideRiver, 5_000)
    }

    private fun refreshRiver() {
        if (!riverAttached) return
        val height = wm.currentWindowMetrics.bounds.height()
        riverParams.y = (height * riverPosition).toInt() - dp(40)
        runCatching { wm.updateViewLayout(riverView, riverParams) }
    }

    fun update(s: LiveSnapshot) {
        val e = String.format(Locale.US, "%.1f", s.elixir)
        bubble.text = String.format(Locale.US, "%.0f", s.elixir)
        elixirText.text = "Elixir rival ≈ $e" +
            (s.opponentAverage?.let { "   ·   mazo ${String.format(Locale.US, "%.1f", it)}" } ?: "")
        elixirBar.progress = (s.elixir * 10).toInt()
        clockText.text = s.timerText ?: formatClock(s.clock)
        phaseText.text = s.phase + if (s.capturing) " · leyendo pantalla" else " · modo manual"
        val hand = s.knownHand + List(s.unknownSlots) { "?" }
        handText.text = "Mano: " + hand.joinToString(" · ")
        nextText.text = s.next?.let { "Siguiente: $it" } ?: "Cartas vistas: ${s.knownDeck.size}/8"
        tipsText.text = s.tips.take(2).joinToString("\n") { "• $it" }
        tipsText.visibility = if (s.tips.isEmpty()) View.GONE else View.VISIBLE
        if (s.playSeq != lastSeq) {
            lastSeq = s.playSeq
            if (s.lastPlayed != null) showRiver(s)
        }
        if (s.knownDeck != lastDeck) {
            lastDeck = s.knownDeck
            rebuildSeenGrid()
        }
    }

    // MARK: - Construcción de la vista

    private fun buildBubble() {
        bubble.apply {
            layoutParams = FrameLayout.LayoutParams(dp(52), dp(52))
            gravity = Gravity.CENTER
            textSize = 18f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(PURPLE)
                setStroke(dp(2), Color.WHITE)
            }
            text = "5"
        }
        makeDraggable(bubble) { expanded = true; applyExpanded() }
    }

    private fun buildPanel() {
        panel.apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(dp(290), WRAP_CONTENT)
            setPadding(dp(10), dp(8), dp(10), dp(10))
            background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setColor(BG) }
        }

        // Encabezado: se arrastra desde aquí
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = label(13, bold = true, color = ORANGE).apply { text = "⠿ Royale Coach" }
        header.addView(title, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        header.addView(clockText)
        header.addView(smallButton("—") { expanded = false; applyExpanded() }.apply {
            (layoutParams as? LinearLayout.LayoutParams)?.marginStart = dp(8)
        })
        header.addView(smallButton("✕") { onClose() })
        makeDraggable(header, onTap = null)
        panel.addView(header)

        panel.addView(elixirText)
        elixirBar.max = 100
        elixirBar.progressTintList = android.content.res.ColorStateList.valueOf(PURPLE)
        panel.addView(elixirBar, LinearLayout.LayoutParams(MATCH_PARENT, dp(10)))
        panel.addView(phaseText)
        panel.addView(handText)
        panel.addView(nextText)
        panel.addView(tipsText)

        // Botones de acción
        val actions = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(actionButton("+ Carta") {
            picker.visibility = if (picker.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        actions.addView(actionButton("Deshacer") { LiveEngine.undo() }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        actions.addView(actionButton("Nueva") { LiveEngine.newMatch() }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        panel.addView(actions)

        // Cartas ya vistas: tocar = el rival la volvió a jugar
        panel.addView(label(10, color = GREY).apply { text = "Toca la carta que jugó el rival:" })
        seenGrid.columnCount = 2
        panel.addView(seenGrid)

        // Selector con todas las cartas (para cartas nuevas)
        val all = GridLayout(context).apply { columnCount = 2 }
        allCards.sortedWith(compareBy({ it.second ?: 99 }, { it.first })).forEach { (name, cost) ->
            all.addView(cardButton(name, cost) {
                LiveEngine.recordCard(name)
                picker.visibility = View.GONE
            })
        }
        picker.addView(all)
        picker.visibility = View.GONE
        panel.addView(picker, LinearLayout.LayoutParams(MATCH_PARENT, dp(260)))
    }

    private fun rebuildSeenGrid() {
        seenGrid.removeAllViews()
        lastDeck.forEach { name ->
            seenGrid.addView(cardButton(name, null) { LiveEngine.recordCard(name) })
        }
    }

    private fun applyExpanded() {
        bubble.visibility = if (expanded) View.GONE else View.VISIBLE
        panel.visibility = if (expanded) View.VISIBLE else View.GONE
        if (attached) wm.updateViewLayout(root, params)
    }

    // MARK: - Utilidades de vista

    private fun label(sizeSp: Int, bold: Boolean = false, color: Int = Color.WHITE) = TextView(context).apply {
        textSize = sizeSp.toFloat()
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
        setPadding(0, dp(2), 0, dp(2))
    }

    private fun smallButton(text: String, onClick: () -> Unit) = TextView(context).apply {
        this.text = text
        textSize = 14f
        setTextColor(Color.WHITE)
        setPadding(dp(10), dp(4), dp(10), dp(4))
        setOnClickListener { onClick() }
    }

    private fun actionButton(text: String, onClick: () -> Unit) = TextView(context).apply {
        this.text = text
        textSize = 12f
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        setPadding(dp(4), dp(8), dp(4), dp(8))
        background = GradientDrawable().apply { cornerRadius = dp(8).toFloat(); setColor(BUTTON) }
        layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { setMargins(dp(2), dp(6), dp(2), dp(4)) }
        setOnClickListener { onClick() }
    }

    private fun cardButton(name: String, cost: Int?, onClick: () -> Unit) = TextView(context).apply {
        text = if (cost != null) "$cost · $name" else name
        textSize = 11f
        maxLines = 1
        setTextColor(Color.WHITE)
        setPadding(dp(6), dp(6), dp(6), dp(6))
        background = GradientDrawable().apply { cornerRadius = dp(6).toFloat(); setColor(BUTTON) }
        layoutParams = GridLayout.LayoutParams().apply {
            width = dp(130)
            setMargins(dp(2), dp(2), dp(2), dp(2))
        }
        setOnClickListener { onClick() }
    }

    /** Permite arrastrar la ventana flotante; si fue un toque sin mover, llama a [onTap]. */
    private fun makeDraggable(view: View, onTap: (() -> Unit)?) {
        val slop = ViewConfiguration.get(context).scaledTouchSlop
        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false
        view.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x; startY = params.y
                    touchX = event.rawX; touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - touchX
                    val dy = event.rawY - touchY
                    if (abs(dx) > slop || abs(dy) > slop) moved = true
                    if (moved) {
                        params.x = startX + dx.toInt()
                        params.y = startY + dy.toInt()
                        if (attached) wm.updateViewLayout(root, params)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) { onTap?.invoke(); v.performClick() }
                    true
                }
                else -> false
            }
        }
    }

    private fun formatClock(elapsed: Double): String {
        val s = elapsed.toInt()
        return String.format(Locale.US, "%d:%02d", s / 60, s % 60)
    }
}
