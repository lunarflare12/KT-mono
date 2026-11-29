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
 * ~/.config/dd-tasks-sidebar/snapshot-<IDE>.request (содержимое — префикс пути)
 * сохраняет PNG панели в её текущем размере, без увеличения холста.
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

  /**
   * Рисует панель в PNG по фактическим width/height компонента.
   * Фиксированный холст больше панели не используется — иначе справа появляется пустая область.
   * Если панель ещё не разложена, снимок не пишется.
   */
  fun render(
    panel: TasksSidebarPanel,
    path: String,
  ): Boolean {
    panel.validate()
    val width = panel.width
    val height = panel.height
    if (width <= 0 || height <= 0) {
      LOG.warn("Tasks Sidebar snapshot skipped: panel is not laid out yet")
      return false
    }
    val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
    val graphics = image.createGraphics()
    panel.paint(graphics)
    graphics.dispose()
    val file = File(path)
    file.parentFile?.mkdirs()
    ImageIO.write(image, "PNG", file)
    LOG.info("Tasks Sidebar snapshot written to ${file.absolutePath} (${width}x$height)")
    return true
  }
}
