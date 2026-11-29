package dev.dd.statusbar.repaint

import dev.dd.statusbar.layout.StatusBarLayoutMath
import dev.dd.statusbar.session.StatusBarSession
import java.awt.Component
import java.awt.Image
import java.awt.Rectangle
import javax.swing.JComponent
import javax.swing.JViewport
import javax.swing.RepaintManager
import javax.swing.SwingUtilities

/**
 * Делегат для поддерева контента. Грязные области, пересекающие бар/пилюлю,
 * переназначаются родителю (один проход отрисовки, оверлей сверху).
 * Остальное уходит в настоящий RepaintManager IDE при временно снятом делегате.
 * Вызовы не с EDT переносятся на EDT.
 *
 * Методы getDirtyRegion / getOffscreenBuffer / getVolatileOffscreenBuffer —
 * это переопределения Java API RepaintManager, их нельзя заменить свойствами.
 */
internal class OverlayRepaintManager(
    private val session: StatusBarSession,
    private val content: JComponent,
) : RepaintManager() {
    override fun addDirtyRegion(
        component: JComponent,
        x: Int,
        y: Int,
        width: Int,
        height: Int,
    ) {
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater { addDirtyRegion(component, x, y, width, height) }
            return
        }
        if (isActive() && width > 0 && height > 0) {
            val region = SwingUtilities.convertRectangle(component, Rectangle(x, y, width, height), session.parent)
            if (region.intersects(overlayBounds())) {
                session.redirected++
                real(component).addDirtyRegion(session.parent as JComponent, region.x, region.y, region.width, region.height)
                return
            }
        }
        session.passed++
        bypassRun { real(component).addDirtyRegion(component, x, y, width, height) }
    }

    override fun markCompletelyDirty(component: JComponent) {
        if (SwingUtilities.isEventDispatchThread() && isActive()) {
            val region =
                SwingUtilities.convertRectangle(
                    component,
                    Rectangle(0, 0, component.width, component.height),
                    session.parent,
                )
            if (region.intersects(overlayBounds())) {
                session.redirected++
                real(component).addDirtyRegion(session.parent as JComponent, region.x, region.y, region.width, region.height)
                return
            }
        }
        bypassRun { real(component).markCompletelyDirty(component) }
    }

    /**
     * Если viewport лежит под оверлеем, даже крошечная грязная область запрещает blit:
     * иначе пиксели оверлея уедут вместе с текстом.
     */
    override fun getDirtyRegion(component: JComponent): Rectangle {
        val dirty = bypass { real(component).getDirtyRegion(component) }
        if (isActive() && SwingUtilities.isEventDispatchThread()) {
            val underOverlay =
                component.components
                    .filterIsInstance<JViewport>()
                    .filter { it.isShowing }
                    .any { viewport ->
                        SwingUtilities.convertRectangle(component, viewport.bounds, session.parent).intersects(overlayBounds())
                    }
            if (underOverlay && (dirty == null || dirty.isEmpty)) {
                session.blitBlocked++
                return Rectangle(0, 0, 1, 1)
            }
        }
        return dirty
    }

    override fun addInvalidComponent(component: JComponent) {
        bypassRun { real(component).addInvalidComponent(component) }
    }

    override fun removeInvalidComponent(component: JComponent) {
        bypassRun { real(component).removeInvalidComponent(component) }
    }

    override fun markCompletelyClean(component: JComponent) {
        bypassRun { real(component).markCompletelyClean(component) }
    }

    override fun isCompletelyDirty(component: JComponent): Boolean = bypass { real(component).isCompletelyDirty(component) }

    override fun getOffscreenBuffer(
        component: Component,
        width: Int,
        height: Int,
    ): Image = bypass { real(component).getOffscreenBuffer(component, width, height) }

    override fun getVolatileOffscreenBuffer(
        component: Component,
        width: Int,
        height: Int,
    ): Image = bypass { real(component).getVolatileOffscreenBuffer(component, width, height) }

    private fun real(component: Component): RepaintManager = currentManager(component)

    private fun <T> bypass(block: () -> T): T {
        try {
            SwingRepaintDelegation.bind(content, null)
        } catch (_: ReflectiveOperationException) {
            return block()
        }
        return try {
            block()
        } finally {
            try {
                SwingRepaintDelegation.bind(content, this)
            } catch (_: ReflectiveOperationException) {
            }
        }
    }

    private fun bypassRun(block: () -> Unit) {
        bypass {
            block()
            null
        }
    }

    private fun isActive(): Boolean = session.applied && session.parent is JComponent && content.parent === session.parent

    private fun overlayBounds(): Rectangle {
        val pill = session.pill.bounds.takeIf { session.pill.isVisible }
        return StatusBarLayoutMath.overlayBounds(session.bar.bounds, pill)
    }
}
