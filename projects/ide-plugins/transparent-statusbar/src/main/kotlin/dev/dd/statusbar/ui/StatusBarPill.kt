package dev.dd.statusbar.ui

import java.awt.Color
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.geom.RoundRectangle2D
import javax.swing.JPanel

/** Цвет сплошной «пилюли» позади виджетов статус-бара. */
val STATUS_BAR_PILL_COLOR: Color = Color(0x1a1c20)

/**
 * Скруглённый непрозрачный фон под виджетами статус-бара.
 */
internal class StatusBarPill : JPanel() {
    init {
        isOpaque = false
        isFocusable = false
    }

    override fun paintComponent(g: Graphics) {
        val g2 = g.create() as Graphics2D
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g2.color = STATUS_BAR_PILL_COLOR
            g2.fill(RoundRectangle2D.Float(0f, 0f, width.toFloat(), height.toFloat(), 10f, 10f))
        } finally {
            g2.dispose()
        }
    }

    companion object {
        private const val serialVersionUID: Long = 1L
    }
}
