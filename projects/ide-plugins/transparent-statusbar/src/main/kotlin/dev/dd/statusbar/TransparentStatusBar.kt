package dev.dd.statusbar

import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.ProjectManagerListener
import com.intellij.openapi.wm.WindowManager
import dev.dd.statusbar.layout.FloatingSouthLayout
import dev.dd.statusbar.layout.PILL_CONSTRAINT
import dev.dd.statusbar.layout.StatusBarLayoutMath
import dev.dd.statusbar.repaint.OverlayRepaintManager
import dev.dd.statusbar.repaint.SwingRepaintDelegation
import dev.dd.statusbar.session.StatusBarSession
import dev.dd.statusbar.snapshot.StatusBarDiagnostics
import dev.dd.statusbar.ui.StatusBarPill
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Component
import java.awt.Container
import java.util.IdentityHashMap
import javax.swing.JComponent
import javax.swing.JViewport
import javax.swing.SwingUtilities
import javax.swing.Timer
import javax.swing.UIManager

/**
 * v8. Раскладка как в v6.1: статус-бар IDE парит прозрачно над нижним краем контента
 * (контент заходит под него, ничего не поднимается), за видимыми виджетами
 * (MCP, замок, память) рисуется тёмная скруглённая «пилюля», прижатая к правому stripe.
 * Антимерцание — синхронная композиция через делегат RepaintManager.
 * Таймера непрерывной перерисовки нет, глобальный SIMPLE_SCROLL_MODE не включается.
 */
class TransparentStatusBar : ProjectManagerListener {
    override fun projectClosed(project: Project) {
        val session = SESSIONS.remove(project)
        if (session != null) {
            session.slowTimer?.stop()
            unhookContent(session)
        }
    }

    companion object {
        private val LOG = Logger.getInstance(TransparentStatusBar::class.java)
        private val CLEAR = Color(0, 0, 0, 0)
        private val SLOTS =
            listOf(BorderLayout.NORTH, BorderLayout.SOUTH, BorderLayout.EAST, BorderLayout.WEST, BorderLayout.CENTER)
        private val SESSIONS: MutableMap<Project, StatusBarSession> = IdentityHashMap()
        private const val HOOK_KEY = "dd-overlay-rm"

        /** Вызывается из [TransparentStatusBarStartup] для каждого открытого проекта. */
        fun projectStarted(project: Project) {
            SwingUtilities.invokeLater {
                intArrayOf(2000, 5000, 10000).forEach { delay ->
                    Timer(delay) { safeApply(project) }.apply {
                        isRepeats = false
                        start()
                    }
                }
            }
        }

        private fun safeApply(project: Project) {
            try {
                apply(project)
            } catch (error: Throwable) {
                LOG.warn("TransparentStatusBar: failed, restoring", error)
                try {
                    restore(project)
                } catch (restoreError: Throwable) {
                    LOG.warn("TransparentStatusBar: restore failed", restoreError)
                }
            }
        }

        private fun apply(project: Project) {
            val previous = SESSIONS[project]
            if (previous != null && previous.applied) {
                return
            }
            val frame = WindowManager.getInstance().getIdeFrame(project)
            if (frame == null) {
                LOG.info("TransparentStatusBar: no frame yet")
                return
            }
            val statusBar = frame.statusBar
            if (statusBar !is JComponent) {
                LOG.info("TransparentStatusBar: status bar is not a JComponent: $statusBar")
                return
            }
            val parent = statusBar.parent
            if (parent == null) {
                LOG.info("TransparentStatusBar: bar not attached yet")
                return
            }
            val layout = parent.layout
            if (layout !is BorderLayout || layout.getLayoutComponent(BorderLayout.SOUTH) !== statusBar) {
                LOG.info("TransparentStatusBar: bar is not in a BorderLayout SOUTH slot, leaving UI unchanged")
                return
            }
            val session =
                StatusBarSession(
                    bar = statusBar,
                    pill = StatusBarPill(),
                    parent = parent,
                    oldLayout = layout,
                    oldZ = parent.getComponentZOrder(statusBar),
                    rightInset = measureRightStripe(parent),
                )
            SESSIONS[project] = session

            val nextLayout = FloatingSouthLayout(session, layout)
            SLOTS
                .mapNotNull { slot -> layout.getLayoutComponent(slot)?.let { component -> slot to component } }
                .forEach { (slot, component) -> nextLayout.addLayoutComponent(component, slot) }
            // Подменяет старую тему clion-statusbar-clean, чтобы бар оставался прозрачным
            // в Abris Dark без отдельной цветовой схемы. Ошибка UIManager игнорируется.
            try {
                UIManager.put("StatusBar.background", CLEAR)
                UIManager.put("StatusBar.borderColor", CLEAR)
            } catch (error: Throwable) {
                LOG.warn("TransparentStatusBar: cannot set StatusBar UI keys", error)
            }
            statusBar.isOpaque = false
            statusBar.background = CLEAR
            parent.layout = nextLayout
            parent.add(session.pill, PILL_CONSTRAINT)
            raise(session)
            session.applied = true
            parent.revalidate()
            parent.repaint()
            hookContent(session)
            LOG.info("TransparentStatusBar: v8 applied, rightInset=${session.rightInset} | ${StatusBarDiagnostics.describe(session)}")

            val slow =
                Timer(2000) {
                    try {
                        StatusBarDiagnostics.maybeSnapshot(session)
                        if (!session.parent.isShowing) {
                            return@Timer
                        }
                        raise(session)
                        hookContent(session)
                        val inset = measureRightStripe(session.parent)
                        if (inset != session.rightInset) {
                            session.rightInset = inset
                            session.parent.revalidate()
                        }
                    } catch (error: Throwable) {
                        LOG.warn("TransparentStatusBar: slow timer", error)
                        session.slowTimer?.stop()
                    }
                }
            slow.initialDelay = 0
            session.slowTimer = slow
            slow.start()
        }

        private fun raise(session: StatusBarSession) {
            if (session.parent.getComponentZOrder(session.bar) != 0) {
                session.parent.setComponentZOrder(session.bar, 0)
            }
            if (session.parent.getComponentZOrder(session.pill) != 1) {
                session.parent.setComponentZOrder(session.pill, 1)
            }
        }

        /** Ширина правого stripe панелей инструментов, по компоненту у правого края родителя. */
        private fun measureRightStripe(parent: Container): Int {
            val parentWidth = parent.width
            val best =
                collectComponents(parent)
                    .filter { component ->
                        component.isShowing &&
                            component.height >= 200 &&
                            component.javaClass.name.let { name ->
                                name.contains("Stripe") || name.contains("ToolWindowToolbar") || name.contains("RightToolbar")
                            }
                    }.mapNotNull { component ->
                        val point = SwingUtilities.convertPoint(component.parent, component.location, parent)
                        val width = component.width
                        width.takeIf { point.x + width >= parentWidth - 3 && width > 10 && width < 120 }
                    }.maxOrNull()
            return best ?: StatusBarLayoutMath.FALLBACK_RIGHT_INSET
        }

        private fun collectComponents(
            container: Container,
            depth: Int = 0,
        ): List<Component> {
            if (depth > 12) {
                return emptyList()
            }
            return container.components.flatMap { child ->
                val nested =
                    if (child is Container && child !is JViewport) {
                        collectComponents(child, depth + 1)
                    } else {
                        emptyList()
                    }
                listOf(child) + nested
            }
        }

        private fun restore(project: Project) {
            val session = SESSIONS.remove(project) ?: return
            session.slowTimer?.stop()
            unhookContent(session)
            session.parent.remove(session.pill)
            session.parent.layout = session.oldLayout
            session.parent.setComponentZOrder(session.bar, minOf(session.oldZ, session.parent.componentCount - 1))
            session.parent.revalidate()
            session.parent.repaint()
        }

        private fun hookContent(session: StatusBarSession) {
            try {
                session.parent.components
                    .filterIsInstance<JComponent>()
                    .filter { child -> child !== session.bar && child !== session.pill && child.getClientProperty(HOOK_KEY) == null }
                    .forEach { child ->
                        val manager = OverlayRepaintManager(session, child)
                        child.putClientProperty(HOOK_KEY, manager)
                        SwingRepaintDelegation.bind(child, manager)
                        session.hooked += child
                    }
            } catch (error: Throwable) {
                LOG.warn("TransparentStatusBar: cannot install overlay repaint manager", error)
            }
        }

        private fun unhookContent(session: StatusBarSession) {
            session.hooked.forEach { component ->
                try {
                    SwingRepaintDelegation.bind(component, null)
                    component.putClientProperty(HOOK_KEY, null)
                } catch (_: Throwable) {
                }
            }
            session.hooked.clear()
        }
    }
}
