package dev.dd.statusbar.repaint

import java.lang.reflect.Method
import javax.swing.JComponent
import javax.swing.RepaintManager

/**
 * Установка делегата RepaintManager через внутренний SwingUtilities3.
 * Class.forName идёт с загрузчиком JComponent: классовый загрузчик плагина скрывает JDK internals.
 */
internal object SwingRepaintDelegation {
    private var setDelegateMethod: Method? = null

    fun bind(
        component: JComponent,
        manager: RepaintManager?,
    ) {
        val method = setDelegateMethod ?: lookupMethod().also { setDelegateMethod = it }
        method.invoke(null, component, manager)
    }

    private fun lookupMethod(): Method {
        val utilities =
            Class.forName(
                "com.sun.java.swing.SwingUtilities3",
                true,
                JComponent::class.java.classLoader,
            )
        return utilities.getMethod("setDelegateRepaintManager", JComponent::class.java, RepaintManager::class.java).apply {
            isAccessible = true
        }
    }
}
