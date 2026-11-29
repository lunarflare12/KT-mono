package dev.dd.taskssidebar.ui

import com.intellij.ui.JBColor
import dev.dd.taskssidebar.model.Priority
import dev.dd.taskssidebar.model.Status
import java.awt.Color

/**
 * Цвета сайдбара. Светлая и тёмная пары, чтобы следовать теме IDE (в том числе Aurbis).
 * Фиолетовый акцент — как на макете, без привязки к данным задач.
 */
object TasksSidebarColors {
    val accent = JBColor(Color(0x6D28D9), Color(0x8B5CF6))
    val accentSoft = JBColor(Color(0xEDE9FE), Color(0x3B2A63))
    val accentText = JBColor(Color(0x5B21B6), Color(0xEDE9FE))
    val panel = JBColor.namedColor("ToolWindow.background", JBColor(Color(0xF5F5F7), Color(0x1E1F22)))
    val sidebar = JBColor(Color(0xEEEEF2), Color(0x191A1D))
    val raised = JBColor(Color(0xFFFFFF), Color(0x2B2D31))
    val field = JBColor(Color(0xFFFFFF), Color(0x2B2D31))
    val border = JBColor(Color(0xD8D8DE), Color(0x3A3C42))
    val text = JBColor.namedColor("Label.foreground", JBColor(Color(0x2B2D33), Color(0xDFE1E5)))
    val muted = JBColor(Color(0x6F737A), Color(0x9B9EA6))
    val toDoBg = JBColor(Color(0xECECEF), Color(0x3A3C42))
    val toDoFg = JBColor(Color(0x4B4F57), Color(0xC8CAD0))
    val inProgressBg = JBColor(Color(0xDBEAFE), Color(0x1E3A5F))
    val inProgressFg = JBColor(Color(0x1D4ED8), Color(0x93C5FD))
    val reviewBg = JBColor(Color(0xEDE9FE), Color(0x3B2A63))
    val reviewFg = JBColor(Color(0x6D28D9), Color(0xC4B5FD))
    val doneBg = JBColor(Color(0xDCFCE7), Color(0x14532D))
    val doneFg = JBColor(Color(0x15803D), Color(0x86EFAC))
    val high = JBColor(Color(0xDC2626), Color(0xF87171))
    val medium = JBColor(Color(0xCA8A04), Color(0xFBBF24))
    val low = JBColor(Color(0x6B7280), Color(0x9CA3AF))
    val tagVioletBg = JBColor(Color(0xEDE9FE), Color(0x3B2A63))
    val tagVioletFg = JBColor(Color(0x6D28D9), Color(0xC4B5FD))
    val tagBlueBg = JBColor(Color(0xDBEAFE), Color(0x1E3A5F))
    val tagBlueFg = JBColor(Color(0x1D4ED8), Color(0x93C5FD))
    val avatar = JBColor(Color(0x7C3AED), Color(0x8B5CF6))
    val selectedRow = JBColor(Color(0xEDE9FE), Color(0x2A2140))
    val columnDot =
        mapOf(
            Status.ToDo to toDoFg,
            Status.InProgress to inProgressFg,
            Status.Review to reviewFg,
            Status.Done to doneFg,
        )

    fun statusBackground(status: Status): JBColor =
        when (status) {
            Status.ToDo -> toDoBg
            Status.InProgress -> inProgressBg
            Status.Review -> reviewBg
            Status.Done -> doneBg
        }

    fun statusForeground(status: Status): JBColor =
        when (status) {
            Status.ToDo -> toDoFg
            Status.InProgress -> inProgressFg
            Status.Review -> reviewFg
            Status.Done -> doneFg
        }

    fun priorityColor(priority: Priority): JBColor =
        when (priority) {
            Priority.High -> high
            Priority.Medium -> medium
            Priority.Low -> low
        }

    fun tagBackground(index: Int): JBColor = if (index % 2 == 0) tagVioletBg else tagBlueBg

    fun tagForeground(index: Int): JBColor = if (index % 2 == 0) tagVioletFg else tagBlueFg
}
