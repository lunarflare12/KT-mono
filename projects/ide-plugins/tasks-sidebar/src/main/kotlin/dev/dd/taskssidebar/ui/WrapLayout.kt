package dev.dd.taskssidebar.ui

import java.awt.Container
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Insets
import kotlin.math.max

/**
 * FlowLayout, который переносит компоненты на следующую строку
 * и правильно считает высоту. Нужен, чтобы фильтры и тулбар
 * не наезжали друг на друга в узкой панели.
 */
internal class WrapLayout(
  align: Int = LEFT,
  hgap: Int = 8,
  vgap: Int = 4,
) : FlowLayout(align, hgap, vgap) {
  override fun preferredLayoutSize(target: Container): Dimension = layoutSize(target, preferred = true)

  override fun minimumLayoutSize(target: Container): Dimension = layoutSize(target, preferred = false)

  private fun layoutSize(
    target: Container,
    preferred: Boolean,
  ): Dimension {
    synchronized(target.treeLock) {
      val insets: Insets = target.insets
      val maxWidth = availableWidth(target, insets)
      var rowWidth = 0
      var rowHeight = 0
      var totalHeight = 0
      var maxRowWidth = 0
      val hgap = hgap
      val vgap = vgap
      target.components.filter { it.isVisible }.forEach { child ->
        val size = if (preferred) child.preferredSize else child.minimumSize
        if (rowWidth > 0 && rowWidth + hgap + size.width > maxWidth) {
          totalHeight += rowHeight + vgap
          maxRowWidth = max(maxRowWidth, rowWidth)
          rowWidth = 0
          rowHeight = 0
        }
        rowWidth += if (rowWidth > 0) hgap + size.width else size.width
        rowHeight = max(rowHeight, size.height)
      }
      if (rowHeight > 0) {
        totalHeight += rowHeight
        maxRowWidth = max(maxRowWidth, rowWidth)
      }
      return Dimension(
        maxRowWidth + insets.left + insets.right,
        totalHeight + insets.top + insets.bottom,
      )
    }
  }

  private fun availableWidth(
    target: Container,
    insets: Insets,
  ): Int {
    val width =
      when {
        target.width > 0 -> target.width
        target.parent != null && target.parent.width > 0 -> target.parent.width
        else -> 0
      }
    return if (width > 0) {
      (width - insets.left - insets.right).coerceAtLeast(1)
    } else {
      Integer.MAX_VALUE
    }
  }
}
