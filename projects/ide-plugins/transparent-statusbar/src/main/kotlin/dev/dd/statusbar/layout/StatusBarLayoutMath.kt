package dev.dd.statusbar.layout

import java.awt.Rectangle

/**
 * Чистая геометрия прозрачной нижней панели (подход v8 / раскладка v6.1):
 * контент продлевается под бар, «пилюля» прижимается к правому stripe.
 */
object StatusBarLayoutMath {
    /** Горизонтальный запас вокруг виджетов внутри «пилюли». */
    const val PAD_X: Int = 6

    /** Запас справа, если ширину stripe измерить не удалось. */
    const val FALLBACK_RIGHT_INSET: Int = 40

    /**
     * Если нижний край дочернего компонента совпадает с верхним краем бара,
     * высота увеличивается на высоту бара — контент заходит под панель.
     */
    fun extendBoundsUnderBar(
        child: Rectangle,
        bar: Rectangle,
    ): Rectangle {
        val barHeight = if (bar.height > 0) bar.height else 0
        return if (child.y + child.height == bar.y) {
            Rectangle(child.x, child.y, child.width, child.height + barHeight)
        } else {
            Rectangle(child)
        }
    }

    /**
     * Сдвигает бар так, чтобы правый край бокса виджетов плюс PAD_X совпал
     * с (parentWidth - rightInset), и считает прямоугольник «пилюли».
     */
    fun alignPill(
        barX: Int,
        barY: Int,
        barWidth: Int,
        barHeight: Int,
        widgetBox: Rectangle,
        parentWidth: Int,
        rightInset: Int,
        padX: Int = PAD_X,
    ): PillPlacement {
        val target = parentWidth - rightInset
        val shift = target - (widgetBox.x + widgetBox.width + padX)
        val movedBar = Rectangle(barX + shift, barY, barWidth, barHeight)
        val movedBox = Rectangle(widgetBox.x + shift, widgetBox.y, widgetBox.width, widgetBox.height)
        val pill = Rectangle(movedBox.x - padX, barY, movedBox.width + 2 * padX, barHeight)
        return PillPlacement(movedBar, pill)
    }

    /** Объединяет прямоугольники видимых виджетов (нулевой размер пропускается). */
    fun unionVisible(boxes: List<Rectangle>): Rectangle? {
        var result: Rectangle? = null
        for (box in boxes) {
            if (box.width <= 2 || box.height <= 2) {
                continue
            }
            result = if (result == null) Rectangle(box) else result.union(box)
        }
        return result
    }

    /** Общие границы бара и видимой «пилюли» — зона, куда перенаправляются dirty-регионы. */
    fun overlayBounds(
        bar: Rectangle,
        pill: Rectangle?,
    ): Rectangle {
        if (pill == null) {
            return Rectangle(bar)
        }
        return bar.union(pill)
    }
}

/** Положение бара и «пилюли» после выравнивания по правому stripe. */
data class PillPlacement(
    val bar: Rectangle,
    val pill: Rectangle,
)
