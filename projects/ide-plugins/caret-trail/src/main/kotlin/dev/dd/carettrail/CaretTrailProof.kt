package dev.dd.carettrail

import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.DefaultActionGroup
import com.intellij.openapi.actionSystem.Separator
import com.intellij.openapi.application.ApplicationNamesInfo
import com.intellij.openapi.diagnostic.Logger
import com.intellij.util.ui.JBUI
import java.awt.BorderLayout
import java.awt.Component
import java.awt.Container
import java.awt.Graphics2D
import java.awt.image.BufferedImage
import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import javax.imageio.ImageIO
import javax.swing.BoxLayout
import javax.swing.JComponent
import javax.swing.JLabel
import javax.swing.JMenuItem
import javax.swing.JPanel
import javax.swing.JSeparator
import javax.swing.SwingUtilities
import javax.swing.Timer
import javax.swing.UIManager

/**
 * Снимки без показа окна: если появляется файл
 * ~/.config/dd-caret-trail/snapshot-&lt;IDE&gt;.request (содержимое — префикс пути),
 * страница настроек и содержимое меню Tools сохраняются в PNG.
 * Настройки не применяются и не сбрасываются.
 */
object CaretTrailProof {
    private val LOG = Logger.getInstance(CaretTrailProof::class.java)

    @Volatile
    private var installed = false

    /** Подключает периодическую проверку файла-запроса и пишет в журнал факт регистрации действия. */
    fun install() {
        if (installed) {
            return
        }
        installed = true
        SwingUtilities.invokeLater {
            Timer(2000) { checkRequest() }.start()
        }
        val action = ActionManager.getInstance().getAction("dd.caret.CursorTrailSettings")
        LOG.info(
            "CaretTrail: v0.0.1-beta menu action " +
                if (action == null) {
                    "MISSING"
                } else {
                    "registered: " + action.templatePresentation.text
                },
        )
    }

    private fun checkRequest() {
        val ide =
            try {
                ApplicationNamesInfo.getInstance().productName
            } catch (_: Throwable) {
                "CLion"
            }
        val request = File(System.getProperty("user.home"), ".config/dd-caret-trail/snapshot-$ide.request")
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
        renderSettings("$prefix-settings.png")
        renderMenu("$prefix-menu.png")
    }

    private fun renderSettings(output: String) {
        val configurable = CaretTrailConfigurable()
        try {
            val page = configurable.createComponent()
            val host = JPanel(BorderLayout())
            host.border = JBUI.Borders.empty(10, 14)
            val title = JLabel("Appearance & Behavior  \u203a  Appearance  \u203a  " + configurable.displayName)
            title.border = JBUI.Borders.emptyBottom(8)
            host.add(title, BorderLayout.NORTH)
            host.add(page, BorderLayout.CENTER)
            paintComponent(host, JBUI.scale(760), output)
            LOG.info("CaretTrail: settings snapshot $output modified=${configurable.isModified}")
        } catch (error: Throwable) {
            LOG.warn("CaretTrail: settings snapshot failed", error)
        } finally {
            configurable.disposeUIResources()
        }
    }

    private fun renderMenu(output: String) {
        try {
            val tools = ActionManager.getInstance().getAction("ToolsMenu")
            if (tools !is DefaultActionGroup) {
                LOG.warn("CaretTrail: ToolsMenu is $tools")
                return
            }
            val list = JPanel()
            list.layout = BoxLayout(list, BoxLayout.Y_AXIS)
            list.border = JBUI.Borders.empty(6)
            val head = JLabel("Tools menu (registered actions)")
            head.border = JBUI.Borders.empty(2, 8, 6, 8)
            list.add(head)
            var count = 0
            var found = "no"
            for (action: AnAction in tools.getChildActionsOrStubs()) {
                if (action is Separator) {
                    list.add(JSeparator())
                    continue
                }
                val text = action.templatePresentation.text
                if (text.isNullOrEmpty()) {
                    continue
                }
                val item = JMenuItem(text)
                val id = ActionManager.getInstance().getId(action)
                if (id == "dd.caret.CursorTrailSettings") {
                    item.isArmed = true
                    found = "yes, position $count"
                }
                item.alignmentX = 0f
                list.add(item)
                count++
            }
            paintComponent(list, JBUI.scale(320), output)
            LOG.info("CaretTrail: menu snapshot $output items=$count cursorTrail=$found")
        } catch (error: Throwable) {
            LOG.warn("CaretTrail: menu snapshot failed", error)
        }
    }

    /** Рисует компонент во внеэкранное изображение и сохраняет PNG. */
    fun paintComponent(
        host: JComponent,
        width: Int,
        output: String,
    ) {
        host.setSize(width, 10)
        layoutAll(host)
        val height = host.preferredSize.height
        host.setSize(width, height)
        layoutAll(host)
        val image = BufferedImage(width * 2, height * 2, BufferedImage.TYPE_INT_RGB)
        val graphics = image.createGraphics()
        graphics.scale(2.0, 2.0)
        graphics.color = UIManager.getColor("Panel.background")
        graphics.fillRect(0, 0, width, height)
        host.printAll(graphics)
        graphics.dispose()
        ImageIO.write(image, "png", File(output))
    }

    private fun layoutAll(container: Container) {
        container.doLayout()
        for (child: Component in container.components) {
            if (child is Container) {
                layoutAll(child)
            }
        }
    }
}
