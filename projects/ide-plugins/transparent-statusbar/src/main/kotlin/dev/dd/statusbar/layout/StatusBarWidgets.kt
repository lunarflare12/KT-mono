package dev.dd.statusbar.layout

import java.awt.Container
import java.awt.Rectangle
import javax.swing.JComponent
import javax.swing.SwingUtilities

/**
 * Бокс видимых виджетов (дети правых панелей; панель 0 — info/progress слева, пропускается).
 */
internal fun widgetBox(
    bar: JComponent,
    parent: Container,
): Rectangle? =
    bar.components
        .drop(1)
        .filter { panel -> panel.isVisible && panel is Container }
        .flatMap { panel ->
            (panel as Container)
                .components
                .filter { widget -> widget.isVisible && widget.width > 2 && widget.height > 2 }
                .map { widget -> SwingUtilities.convertRectangle(panel, widget.bounds, parent) }
        }.reduceOrNull { acc, region -> acc.union(region) }
