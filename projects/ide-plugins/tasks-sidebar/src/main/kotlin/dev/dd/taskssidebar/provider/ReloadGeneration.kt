package dev.dd.taskssidebar.provider

import java.util.concurrent.atomic.AtomicLong

/**
 * Счётчик загрузок: результат устаревшего фонового запроса отбрасывается.
 */
class ReloadGeneration {
    private val current = AtomicLong(0)

    fun next(): Long = current.incrementAndGet()

    fun isCurrent(generation: Long): Boolean = generation == current.get()
}
