package dev.dd.taskssidebar.ui

import com.intellij.ui.JBColor
import com.intellij.ui.components.JBLabel
import com.intellij.util.ui.JBUI
import dev.dd.taskssidebar.config.TrackerKind
import dev.dd.taskssidebar.model.Priority
import dev.dd.taskssidebar.model.Status
import dev.dd.taskssidebar.model.User
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Component
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Font
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.GridLayout
import java.awt.RenderingHints
import java.awt.geom.Path2D
import javax.swing.Box
import javax.swing.Icon
import javax.swing.JButton
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.SwingConstants

internal fun hint(g: Graphics): Graphics2D {
    val g2 = g.create() as Graphics2D
    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
    g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
    return g2
}

internal fun applyFont(
    component: Component,
    style: Int = Font.PLAIN,
    delta: Int = 0,
) {
    val base = component.font ?: JBUI.Fonts.label()
    component.font = base.deriveFont(style, (base.size + delta).toFloat())
}

internal open class PillLabel(
    text: String,
    private val foregroundColor: Color,
    private val backgroundColor: Color,
) : JLabel(text, SwingConstants.CENTER) {
    init {
        isOpaque = false
        foreground = foregroundColor
        border = JBUI.Borders.empty(2, 8)
        applyFont(this, Font.PLAIN, -1)
    }

    override fun paintComponent(g: Graphics) {
        val g2 = hint(g)
        g2.color = backgroundColor
        g2.fillRoundRect(0, 0, width, height, height, height)
        g2.dispose()
        super.paintComponent(g)
    }
}

internal fun statusPill(status: Status): PillLabel =
    PillLabel(status.listLabel(), TasksSidebarColors.statusForeground(status), TasksSidebarColors.statusBackground(status))

internal class TagChip(
    text: String,
    index: Int,
) : PillLabel(text, TasksSidebarColors.tagForeground(index), TasksSidebarColors.tagBackground(index))

internal class AvatarLabel(
    user: User,
    currentUser: User,
    showName: Boolean = true,
) : JPanel(FlowLayout(FlowLayout.LEFT, 6, 0)) {
    init {
        isOpaque = false
        add(AvatarIconLabel(user))
        if (showName) {
            val name = if (user.id == currentUser.id) "Me" else user.displayName
            val label = JBLabel(name)
            label.foreground = TasksSidebarColors.text
            add(label)
        }
    }
}

internal class AvatarIconLabel(
    user: User,
) : JLabel(user.initials(), SwingConstants.CENTER) {
    init {
        isOpaque = false
        foreground = Color.WHITE
        preferredSize = Dimension(JBUI.scale(22), JBUI.scale(22))
        applyFont(this, Font.BOLD, -2)
    }

    override fun paintComponent(g: Graphics) {
        val g2 = hint(g)
        g2.color = TasksSidebarColors.avatar
        g2.fillOval(0, 0, width - 1, height - 1)
        g2.dispose()
        super.paintComponent(g)
    }
}

internal class PriorityBadge(
    priority: Priority,
    showLabel: Boolean = true,
) : JPanel(FlowLayout(FlowLayout.LEFT, 4, 0)) {
    init {
        isOpaque = false
        val color = TasksSidebarColors.priorityColor(priority)
        add(JLabel(PriorityIcon(color, priority)))
        if (showLabel) {
            val label = JBLabel(priority.name)
            label.foreground = color
            add(label)
        }
    }
}

internal class PriorityIcon(
    private val color: Color,
    private val priority: Priority,
) : Icon {
    override fun getIconWidth(): Int = 10

    override fun getIconHeight(): Int = 10

    override fun paintIcon(
        c: Component?,
        g: Graphics,
        x: Int,
        y: Int,
    ) {
        val g2 = hint(g)
        g2.color = color
        g2.translate(x, y)
        when (priority) {
            Priority.High -> {
                val path = Path2D.Float()
                path.moveTo(5f, 1f)
                path.lineTo(9f, 9f)
                path.lineTo(1f, 9f)
                path.closePath()
                g2.fill(path)
            }

            Priority.Low -> {
                val path = Path2D.Float()
                path.moveTo(1f, 1f)
                path.lineTo(9f, 1f)
                path.lineTo(5f, 9f)
                path.closePath()
                g2.fill(path)
            }

            Priority.Medium -> {
                g2.fillRoundRect(1, 4, 8, 3, 2, 2)
            }
        }
        g2.dispose()
    }
}

internal class TrackerMark(
    kind: TrackerKind,
) : JPanel() {
    private val fill: Color = if (kind == TrackerKind.CLICKUP) TasksSidebarColors.accent else JBColor(Color(0x2563EB), Color(0x60A5FA))

    init {
        isOpaque = false
        preferredSize = Dimension(JBUI.scale(14), JBUI.scale(14))
        minimumSize = preferredSize
        maximumSize = preferredSize
        toolTipText = kind.label()
    }

    override fun paintComponent(g: Graphics) {
        val g2 = hint(g)
        g2.color = fill
        val size = minOf(width, height) - 2
        g2.fillRoundRect((width - size) / 2, (height - size) / 2, size, size, 4, 4)
        g2.dispose()
    }
}

internal class DotIcon(
    private val color: Color,
) : Icon {
    override fun getIconWidth(): Int = 8

    override fun getIconHeight(): Int = 8

    override fun paintIcon(
        c: Component?,
        g: Graphics,
        x: Int,
        y: Int,
    ) {
        val g2 = hint(g)
        g2.color = color
        g2.fillOval(x, y, 8, 8)
        g2.dispose()
    }
}

internal class GlyphButton(
    glyph: String,
    tooltip: String,
    private val action: () -> Unit,
) : JButton(glyph) {
    init {
        isOpaque = false
        isBorderPainted = false
        isContentAreaFilled = false
        toolTipText = tooltip
        foreground = TasksSidebarColors.muted
        border = JBUI.Borders.empty(2, 4)
        addActionListener { action() }
    }
}

internal class AccentLink(
    text: String,
    private val action: () -> Unit,
) : JButton(text) {
    init {
        isOpaque = false
        isBorderPainted = false
        isContentAreaFilled = false
        foreground = TasksSidebarColors.accent
        border = JBUI.Borders.empty()
        applyFont(this, Font.PLAIN, 0)
        addActionListener { action() }
    }
}

internal class SegmentedToggle(
    left: String,
    right: String,
    initialLeft: Boolean,
    private val onChange: (Boolean) -> Unit,
) : JPanel(GridLayout(1, 2, 0, 0)) {
    private var listSelected = initialLeft
    private val listButton = segment(left)
    private val boardButton = segment(right)

    init {
        border = JBUI.Borders.customLine(TasksSidebarColors.border, 1)
        background = TasksSidebarColors.raised
        add(listButton)
        add(boardButton)
        refresh()
    }

    fun setListSelected(selected: Boolean) {
        listSelected = selected
        refresh()
    }

    private fun segment(title: String): JButton {
        val button = JButton(title)
        button.isBorderPainted = false
        button.isFocusPainted = false
        button.border = JBUI.Borders.empty(4, 12)
        button.addActionListener {
            val wantList = title == listButton.text
            if (listSelected != wantList) {
                listSelected = wantList
                refresh()
                onChange(listSelected)
            }
        }
        return button
    }

    private fun refresh() {
        style(listButton, listSelected)
        style(boardButton, !listSelected)
    }

    private fun style(
        button: JButton,
        selected: Boolean,
    ) {
        button.isOpaque = true
        button.isContentAreaFilled = true
        if (selected) {
            button.background = TasksSidebarColors.accent
            button.foreground = Color.WHITE
        } else {
            button.background = TasksSidebarColors.raised
            button.foreground = TasksSidebarColors.text
        }
    }
}

internal class FilterBadge(
    private val label: String,
) : JPanel() {
    private var count: Int = 0
    private val title = JBLabel(label)
    private val badge = JBLabel()

    init {
        layout = FlowLayout(FlowLayout.LEFT, 6, 0)
        isOpaque = true
        background = TasksSidebarColors.raised
        border = JBUI.Borders.compound(JBUI.Borders.customLine(TasksSidebarColors.border, 1), JBUI.Borders.empty(3, 8))
        title.foreground = TasksSidebarColors.text
        badge.foreground = Color.WHITE
        badge.isOpaque = false
        add(title)
        add(badge)
        setCount(0)
    }

    fun setCount(value: Int) {
        count = value
        badge.text = if (value > 0) value.toString() else ""
        badge.isVisible = value > 0
        revalidate()
        repaint()
    }

    override fun paintComponent(g: Graphics) {
        super.paintComponent(g)
        if (count <= 0 || !badge.isVisible) {
            return
        }
        val g2 = hint(g)
        val b = badge.bounds
        g2.color = TasksSidebarColors.accent
        val pad = 8
        g2.fillRoundRect(b.x - 4, b.y, b.width + pad, b.height, b.height + 2, b.height + 2)
        g2.dispose()
    }
}

internal fun hgap(px: Int): Component = Box.createHorizontalStrut(JBUI.scale(px))

internal fun vgap(px: Int): Component = Box.createVerticalStrut(JBUI.scale(px))

internal class CalendarMark : JPanel() {
    init {
        isOpaque = false
        preferredSize = Dimension(JBUI.scale(14), JBUI.scale(14))
        minimumSize = preferredSize
        maximumSize = preferredSize
    }

    override fun paintComponent(g: Graphics) {
        val g2 = hint(g)
        g2.color = TasksSidebarColors.muted
        g2.stroke = BasicStroke(1.2f)
        g2.drawRoundRect(1, 3, width - 3, height - 5, 3, 3)
        g2.drawLine(1, 7, width - 2, 7)
        g2.drawLine(4, 1, 4, 5)
        g2.drawLine(width - 5, 1, width - 5, 5)
        g2.dispose()
    }
}
