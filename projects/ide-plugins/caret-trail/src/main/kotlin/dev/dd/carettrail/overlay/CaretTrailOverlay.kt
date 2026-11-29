package dev.dd.carettrail.overlay

import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.colors.EditorColors
import com.intellij.openapi.editor.colors.EditorFontType
import com.intellij.openapi.editor.event.CaretEvent
import com.intellij.openapi.editor.event.CaretListener
import dev.dd.carettrail.CaretTrail
import dev.dd.carettrail.config.CaretTrailSettingsStore
import dev.dd.carettrail.math.CaretTrailMath
import dev.dd.carettrail.math.TrailPoint
import dev.dd.carettrail.math.withAlphaFraction
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.RadialGradientPaint
import java.awt.Rectangle
import java.awt.RenderingHints
import java.awt.geom.Ellipse2D
import java.awt.geom.Path2D
import java.awt.geom.Point2D
import java.awt.geom.Rectangle2D
import java.lang.ref.WeakReference
import javax.swing.JComponent
import javax.swing.Timer

/**
 * Неинтерактивный оверлей на компоненте редактора: растянутый четырёхугольник,
 * искры, свечение и «голова» курсора. При ошибке отключается только для этого редактора.
 */
class CaretTrailOverlay(
    editor: Editor,
) : JComponent(),
    CaretListener {
    private val editorRef = WeakReference(editor)
    private val motion = TrailMotion()
    private var animating = false
    private var failed = false
    private var timer: Timer? = null
    private var lastDirty: Rectangle? = null

    init {
        isOpaque = false
        isFocusable = false
        isEnabled = false
    }

    override fun contains(
        x: Int,
        y: Int,
    ): Boolean = false

    override fun caretPositionChanged(event: CaretEvent) {
        if (failed) {
            return
        }
        try {
            val editor = editorRef.get()
            if (editor == null || editor.isDisposed) {
                return
            }
            val settings = CaretTrailSettingsStore.current()
            if (!settings.enabled) {
                stop()
                return
            }
            val point = editor.logicalPositionToXY(event.newPosition)
            val lineHeight = editor.lineHeight.toDouble()
            val charWidthValue = (charWidth(editor) * settings.cursorWidth).coerceAtLeast(2.0)
            val box =
                TrailPoint.cursorBox(
                    originX = point.x.toDouble(),
                    originY = point.y.toDouble(),
                    width = charWidthValue,
                    height = lineHeight,
                )
            val shouldAnimate =
                motion.prepareMove(
                    box = box,
                    charWidth = charWidth(editor),
                    lineHeight = lineHeight,
                    settings = settings,
                    now = System.currentTimeMillis(),
                )
            if (shouldAnimate) {
                start()
            }
        } catch (error: Throwable) {
            fail(error)
        }
    }

    override fun paintComponent(g: Graphics) {
        if (failed || !animating) {
            return
        }
        try {
            val editor = editorRef.get()
            if (editor == null || editor.isDisposed) {
                return
            }
            val settings = CaretTrailSettingsStore.current()
            val base =
                settings.color
                    ?: editor.colorsScheme.getColor(EditorColors.CARET_COLOR)
                    ?: editor.colorsScheme.defaultForeground
            val now = System.currentTimeMillis()
            val age = (now - motion.lastMove) / (settings.animationLength * 1000 * 2.2)
            val fade = (1 - age).coerceIn(0.0, 1.0)
            val spread = motion.spread()
            val stretch = (spread / maxOf(1.0, editor.lineHeight.toDouble())).coerceIn(0.0, 1.0)
            val g2 = g.create() as Graphics2D
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_SPEED)
                paintParticles(g2, base, settings.particleLife, now)
                if (spread > 0.6 || fade > 0) {
                    paintTrail(
                        g2,
                        editor,
                        base,
                        settings.trailAlpha,
                        settings.blur,
                        settings.glow,
                        settings.glowAlpha,
                        settings.glowRadius,
                        settings.head,
                        stretch,
                        fade,
                    )
                }
            } finally {
                g2.dispose()
            }
        } catch (error: Throwable) {
            fail(error)
        }
    }

    /** Останавливает анимацию и снимает компонент с родителя. */
    fun detach() {
        stop()
        parent?.remove(this)
    }

    private fun start() {
        animating = true
        motion.lastTick = System.nanoTime()
        if (timer == null) {
            val created = Timer(12) { tick() }
            timer = created
            created.start()
        }
    }

    private fun stop() {
        animating = false
        timer?.stop()
        timer = null
        motion.clearParticles()
        repaintVisible()
    }

    private fun tick() {
        try {
            val nowNanos = System.nanoTime()
            val dt = ((nowNanos - motion.lastTick) / 1e9).coerceAtMost(0.05)
            motion.lastTick = nowNanos
            val settings = CaretTrailSettingsStore.current()
            val frame = motion.advance(dt, settings, System.currentTimeMillis())
            repaintTrail()
            if (frame.canStop) {
                animating = false
                timer?.stop()
                timer = null
                repaintTrail()
                lastDirty = null
            }
        } catch (error: Throwable) {
            fail(error)
        }
    }

    /**
     * Перерисовывает только область следа и предыдущий кадр, а не весь редактор.
     * Искры разлетаются куда угодно — для них берётся видимый прямоугольник.
     */
    private fun repaintTrail() {
        if (parent == null) {
            return
        }
        if (motion.particles.isNotEmpty()) {
            repaintVisible()
            lastDirty = null
            return
        }
        val settings = CaretTrailSettingsStore.current()
        val area =
            CaretTrailMath.dirtyRectangle(
                motion.positions.toList(),
                motion.targets.toList(),
                lastDirty,
                visibleRect,
                settings.glowRadius,
                settings.glow,
                settings.blur,
            )
        lastDirty =
            CaretTrailMath.dirtyRectangle(
                motion.positions.toList(),
                motion.targets.toList(),
                previous = null,
                visible = Rectangle(Int.MIN_VALUE / 4, Int.MIN_VALUE / 4, Int.MAX_VALUE / 2, Int.MAX_VALUE / 2),
                glowRadius = settings.glowRadius,
                glowEnabled = settings.glow,
                blurEnabled = settings.blur,
            )
        if (area != null) {
            repaint(area)
        }
    }

    private fun repaintVisible() {
        if (parent == null) {
            return
        }
        val visible = visibleRect
        repaint(if (visible.isEmpty) bounds else visible)
    }

    private fun paintParticles(
        g2: Graphics2D,
        base: Color,
        particleLife: Double,
        now: Long,
    ) {
        motion.particles.forEach { particle ->
            val particleAlpha = 1 - (now - particle.born) / (particleLife * 1000.0)
            if (particleAlpha <= 0) {
                return@forEach
            }
            g2.color = base.withAlphaFraction(0.6 * particleAlpha * particleAlpha)
            val radius = 1.2 + 1.3 * particleAlpha
            g2.fill(Ellipse2D.Double(particle.x - radius, particle.y - radius, 2 * radius, 2 * radius))
        }
    }

    private fun paintTrail(
        g2: Graphics2D,
        editor: Editor,
        base: Color,
        trailAlpha: Double,
        blur: Boolean,
        glow: Boolean,
        glowAlphaSetting: Double,
        glowRadius: Double,
        head: Boolean,
        stretch: Double,
        fade: Double,
    ) {
        val vis = motion.visScale
        val quad = Path2D.Double()
        val first = motion.positions.first()
        quad.moveTo(first.x, first.y)
        motion.positions.drop(1).forEach { point -> quad.lineTo(point.x, point.y) }
        quad.closePath()
        val quadAlpha = trailAlpha * vis * maxOf(stretch, 0.0)
        if (quadAlpha > 0.01) {
            if (blur) {
                (3 downTo 1).forEach { k ->
                    g2.stroke = BasicStroke((k * 3.0).toFloat(), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
                    g2.color = base.withAlphaFraction(quadAlpha * 0.18 / k)
                    g2.draw(quad)
                }
            }
            g2.color = base.withAlphaFraction(quadAlpha)
            g2.fill(quad)
        }
        val leadA = motion.positions[motion.leadA]
        val leadB = motion.positions[motion.leadB]
        val headX = (leadA.x + leadB.x) / 2
        val headY = (leadA.y + leadB.y) / 2
        val glowAlpha = glowAlphaSetting * vis * fade
        val glowR = maxOf(1.0, glowRadius * (0.6 + 0.4 * stretch)).toFloat()
        if (glow && glowAlpha > 0.01 && glowR > 1) {
            g2.paint =
                RadialGradientPaint(
                    Point2D.Double(headX, headY),
                    glowR,
                    floatArrayOf(0f, 0.45f, 1f),
                    arrayOf(
                        base.withAlphaFraction(glowAlpha),
                        base.withAlphaFraction(glowAlpha * 0.35),
                        base.withAlphaFraction(0.0),
                    ),
                )
            g2.fill(Ellipse2D.Double(headX - glowR, headY - glowR, 2.0 * glowR, 2.0 * glowR))
        }
        if (head && stretch > 0.05) {
            val minX = minOf(leadA.x, leadB.x)
            val maxX = maxOf(leadA.x, leadB.x)
            var minY = minOf(leadA.y, leadB.y)
            val maxY = maxOf(leadA.y, leadB.y)
            val width = maxOf(2.0, minOf(3.0, maxX - minX))
            var height = maxOf(editor.lineHeight * 0.8, maxY - minY)
            if (maxY - minY < 2) {
                height = editor.lineHeight.toDouble()
                minY = headY - height / 2
            }
            g2.color = base.withAlphaFraction(0.85 * vis * stretch)
            g2.fill(
                Rectangle2D.Double(
                    headX - width / 2,
                    minOf(minY, headY - height / 2),
                    width,
                    height,
                ),
            )
        }
    }

    private fun fail(error: Throwable) {
        if (failed) {
            return
        }
        failed = true
        LOG.warn("CaretTrail: disabled for this editor", error)
        stop()
    }

    companion object {
        private val LOG = Logger.getInstance(CaretTrail::class.java)
        private const val serialVersionUID: Long = 1L

        private fun charWidth(editor: Editor): Double =
            try {
                val font = editor.colorsScheme.getFont(EditorFontType.PLAIN)
                editor.contentComponent
                    .getFontMetrics(font)
                    .charWidth('m')
                    .toDouble()
            } catch (_: Throwable) {
                8.0
            }
    }
}
