package dev.dd.carettrail

import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.editor.event.EditorFactoryEvent
import com.intellij.openapi.editor.event.EditorFactoryListener
import com.intellij.openapi.util.Key
import dev.dd.carettrail.config.CaretTrailSettingsStore
import dev.dd.carettrail.overlay.CaretTrailOverlay
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent

/**
 * Анимация курсора в стиле Neovide: вешает неинтерактивный оверлей на компонент редактора.
 * Не трогает прокрутку, раскладку и статус-бар.
 */
class CaretTrail : EditorFactoryListener {
    override fun editorCreated(event: EditorFactoryEvent) {
        CaretTrailProof.install()
        try {
            val editor = event.editor
            if (editor.getUserData(OVERLAY_KEY) != null) {
                return
            }
            val host = editor.contentComponent
            val overlay = CaretTrailOverlay(editor)
            host.add(overlay)
            host.addComponentListener(
                object : ComponentAdapter() {
                    override fun componentResized(e: ComponentEvent) {
                        overlay.setBounds(0, 0, host.width, host.height)
                    }
                },
            )
            overlay.setBounds(0, 0, host.width, host.height)
            editor.caretModel.addCaretListener(overlay)
            editor.putUserData(OVERLAY_KEY, overlay)
            CaretTrailSettingsStore.current()
        } catch (error: Throwable) {
            LOG.warn("CaretTrail: cannot attach", error)
        }
    }

    override fun editorReleased(event: EditorFactoryEvent) {
        try {
            val overlay = event.editor.getUserData(OVERLAY_KEY)
            if (overlay != null) {
                try {
                    event.editor.caretModel.removeCaretListener(overlay)
                } catch (_: Throwable) {
                }
                overlay.detach()
            }
        } catch (error: Throwable) {
            LOG.warn("CaretTrail: detach", error)
        }
    }

    companion object {
        private val LOG = Logger.getInstance(CaretTrail::class.java)
        private val OVERLAY_KEY = Key.create<CaretTrailOverlay>("dd.caret.trail.overlay")
    }
}
