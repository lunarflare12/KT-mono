package dev.dd.taskssidebar.provider

/**
 * Очередь мутаций: для одной задачи в сети одновременно только одно изменение.
 * Повторные запросы на ту же задачу схлопываются до последнего.
 */
class TaskMutationGate {
    private val lock = Any()
    private val running = mutableSetOf<String>()
    private val pending = mutableMapOf<String, () -> Unit>()

    fun submit(
        taskId: String,
        action: (done: () -> Unit) -> Unit,
    ) {
        val runNow =
            synchronized(lock) {
                if (taskId in running) {
                    pending[taskId] = { submit(taskId, action) }
                    false
                } else {
                    running += taskId
                    true
                }
            }
        if (runNow) {
            action { onDone(taskId) }
        }
    }

    fun isRunning(taskId: String): Boolean = synchronized(lock) { taskId in running }

    fun pendingCount(): Int = synchronized(lock) { pending.size }

    private fun onDone(taskId: String) {
        val next =
            synchronized(lock) {
                running.remove(taskId)
                pending.remove(taskId)
            }
        next?.invoke()
    }
}
