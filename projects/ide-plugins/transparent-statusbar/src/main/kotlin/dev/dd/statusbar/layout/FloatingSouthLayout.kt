package dev.dd.statusbar.layout

import dev.dd.statusbar.session.StatusBarSession
import java.awt.BorderLayout
import java.awt.Component
import java.awt.Container
import java.awt.Rectangle

internal const val PILL_CONSTRAINT: String = "dd-pill"

/**
 * BorderLayout, который после обычной раскладки продлевает контент под бар
 * и вручную ставит бар и «пилюлю» внизу справа.
 */
internal class FloatingSouthLayout(
    private val session: StatusBarSession,
    old: BorderLayout,
) : BorderLayout(old.hgap, old.vgap) {
    override fun addLayoutComponent(
        comp: Component,
        constraints: Any?,
    ) {
        if (constraints == PILL_CONSTRAINT) {
            return
        }
        super.addLayoutComponent(comp, constraints)
    }

    override fun layoutContainer(parent: Container) {
        synchronized(parent.treeLock) {
            super.layoutContainer(parent)
            val bar = session.bar
            val barBounds = bar.bounds
            val barHeight = if (barBounds.height > 0) barBounds.height else bar.preferredSize.height
            val syntheticBar = Rectangle(barBounds.x, barBounds.y, barBounds.width, barHeight)
            parent.components
                .filter { child -> child !== bar && child !== session.pill && child.isVisible }
                .forEach { child ->
                    val next = StatusBarLayoutMath.extendBoundsUnderBar(child.bounds, syntheticBar)
                    child.setBounds(next.x, next.y, next.width, next.height)
                }
            val width = bar.preferredSize.width
            val y = maxOf(0, parent.height - barHeight)
            val x = maxOf(0, parent.width - width - session.rightInset)
            bar.setBounds(x, y, width, barHeight)
            bar.doLayout()
            val box = widgetBox(bar, parent)
            if (box != null) {
                val placement =
                    StatusBarLayoutMath.alignPill(
                        barX = x,
                        barY = y,
                        barWidth = width,
                        barHeight = barHeight,
                        widgetBox = box,
                        parentWidth = parent.width,
                        rightInset = session.rightInset,
                    )
                bar.setBounds(placement.bar.x, placement.bar.y, placement.bar.width, placement.bar.height)
                session.pill.setBounds(placement.pill.x, placement.pill.y, placement.pill.width, placement.pill.height)
                session.pill.isVisible = true
            } else {
                session.pill.isVisible = false
            }
        }
    }

    companion object {
        private const val serialVersionUID: Long = 1L
    }
}
