package dev.dd.statusbar.snapshot

import com.intellij.openapi.application.ApplicationNamesInfo
import com.intellij.openapi.diagnostic.Logger
import dev.dd.statusbar.TransparentStatusBar
import dev.dd.statusbar.session.StatusBarSession
import java.awt.image.BufferedImage
import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import javax.imageio.ImageIO
import javax.swing.JComponent
import javax.swing.SwingUtilities

/**
 * Диагностика и снимок окна по request-файлу (без OS-скриншота).
 * Категория логгера остаётся TransparentStatusBar, как в исходном плагине.
 */
internal object StatusBarDiagnostics {
    private val log = Logger.getInstance(TransparentStatusBar::class.java)
    private val snapDir = File(System.getProperty("user.home"), ".config/dd-statusbar-transparent")

    /**
     * Если в каталоге лежит snapshot-&lt;product&gt;.request, рисует root pane кадра
     * в PNG, путь к которому записан в этом файле.
     */
    fun maybeSnapshot(session: StatusBarSession) {
        try {
            val product = ApplicationNamesInfo.getInstance().productName
            val request = File(snapDir, "snapshot-$product.request")
            if (!request.isFile) {
                return
            }
            val target = String(Files.readAllBytes(request.toPath()), StandardCharsets.UTF_8).trim()
            if (!request.delete()) {
                log.info("TransparentStatusBar: cannot delete $request")
            }
            val root = SwingUtilities.getRootPane(session.parent)
            if (root == null || target.isEmpty()) {
                return
            }
            val width = root.width
            val height = root.height
            val scale = 2.0
            val image =
                BufferedImage(
                    (width * scale).toInt(),
                    (height * scale).toInt(),
                    BufferedImage.TYPE_INT_RGB,
                )
            val graphics = image.createGraphics()
            try {
                graphics.scale(scale, scale)
                root.paint(graphics)
            } finally {
                graphics.dispose()
            }
            ImageIO.write(image, "png", File(target))
            log.info("TransparentStatusBar: snapshot $target ${width}x$height | ${describe(session)}")
        } catch (error: Throwable) {
            log.info("TransparentStatusBar: snapshot failed: $error")
        }
    }

    fun describe(session: StatusBarSession): String =
        buildString {
            val root = SwingUtilities.getRootPane(session.parent)
            if (root != null) {
                append("root.optimized=").append(root.isOptimizedDrawingEnabled)
                append(" glass.visible=").append(root.glassPane.isVisible)
            }
            append(" parent=").append(session.parent.javaClass.name)
            val parentComponent = session.parent
            if (parentComponent is JComponent) {
                append(" parent.optimized=").append(parentComponent.isOptimizedDrawingEnabled)
            }
            append(" redirected=").append(session.redirected)
            append(" passed=").append(session.passed)
            append(" blitBlocked=").append(session.blitBlocked)
            append(" bar=").append(session.bar.bounds)
            append(" pill=").append(session.pill.bounds)
            session.parent.components
                .filter { child -> child !== session.bar && child !== session.pill }
                .forEach { child -> append(" child=").append(child.javaClass.simpleName).append(child.bounds) }
        }
}
