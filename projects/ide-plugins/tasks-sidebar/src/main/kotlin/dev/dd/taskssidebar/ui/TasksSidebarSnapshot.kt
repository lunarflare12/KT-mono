package dev.dd.taskssidebar.ui

import com.intellij.openapi.application.ApplicationNamesInfo
import com.intellij.openapi.diagnostic.Logger
import java.awt.image.BufferedImage
import java.io.File
import java.lang.ref.WeakReference
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import javax.imageio.ImageIO
import javax.swing.SwingUtilities
import javax.swing.Timer

/**
 * Снимок панели без системного скриншота: файл
 * ~/.config/dd-tasks-sidebar/snapshot-&lt;IDE&gt;.request (содержимое — префикс пути)
 * сохраняет PNG панели.
 */
object TasksSidebarSnapshot {
    private val LOG = Logger.getInstance(TasksSidebarSnapshot::class.java)

    @Volatile
    private var installed = false

    @Volatile
    private var panelRef: WeakReference<TasksSidebarPanel>? = null

    fun install(panel: TasksSidebarPanel) {
        panelRef = WeakReference(panel)
        if (installed) {
            return
        }
        installed = true
        SwingUtilities.invokeLater {
            Timer(2000) { checkRequest() }.start()
        }
    }

    private fun checkRequest() {
        val ide =
            try {
                ApplicationNamesInfo.getInstance().productName
            } catch (_: Throwable) {
                "CLion"
            }
        val request = File(System.getProperty("user.home"), ".config/dd-tasks-sidebar/snapshot-$ide.request")
        if (!request.isFile) {
            return
        }
        val prefix =
            try {
                val text = String(Files.readAllBytes(request.toPath()), StandardCharsets.UTF_8).trim()
                Files.delete(request.toPath())
                text
            } catch (_: Exception) {
                return
            }
        if (prefix.isEmpty()) {
            return
        }
        val panel = panelRef?.get() ?: return
        runCatching { render(panel, "$prefix-sidebar.png") }
            .onFailure { error -> LOG.warn("Tasks Sidebar snapshot failed", error) }
    }

    private fun render(
        panel: TasksSidebarPanel,
        path: String,
    ) {
        val width = panel.width.coerceAtLeast(panel.preferredSize.width).coerceAtLeast(800)
        val height = panel.height.coerceAtLeast(panel.preferredSize.height).coerceAtLeast(600)
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        val graphics = image.createGraphics()
        panel.paint(graphics)
        graphics.dispose()
        val file = File(path)
        file.parentFile?.mkdirs()
        ImageIO.write(image, "PNG", file)
        LOG.info("Tasks Sidebar snapshot written to ${file.absolutePath}")
    }
}
