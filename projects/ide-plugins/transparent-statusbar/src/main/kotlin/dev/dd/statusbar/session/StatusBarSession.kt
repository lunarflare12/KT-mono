package dev.dd.statusbar.session

import dev.dd.statusbar.layout.StatusBarLayoutMath
import dev.dd.statusbar.ui.StatusBarPill
import java.awt.BorderLayout
import java.awt.Container
import javax.swing.JComponent
import javax.swing.Timer

/**
 * Состояние оверлея для одного проекта.
 * Поля, которые меняются после установки (таймер, inset, счётчики, список хуков) —
 * это живой Swing-сеанс, поэтому они остаются var.
 */
internal class StatusBarSession(
    val bar: JComponent,
    val pill: StatusBarPill,
    val parent: Container,
    val oldLayout: BorderLayout,
    val oldZ: Int,
    var applied: Boolean = false,
    var rightInset: Int = StatusBarLayoutMath.FALLBACK_RIGHT_INSET,
    var slowTimer: Timer? = null,
    val hooked: MutableList<JComponent> = mutableListOf(),
    var redirected: Long = 0,
    var passed: Long = 0,
    var blitBlocked: Long = 0,
)
