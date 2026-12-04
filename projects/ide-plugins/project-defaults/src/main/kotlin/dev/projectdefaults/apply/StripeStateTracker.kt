package dev.projectdefaults.apply

import java.util.concurrent.ConcurrentHashMap

/**
 * Снимок состояния окна, которое шаблон прячет с полосы: видимо ли окно,
 * показана ли кнопка на полосе и доступно ли окно.
 */
data class StripeSnapshot(
  val visible: Boolean,
  val showStripeButton: Boolean,
  val available: Boolean,
)

/**
 * Запоминает последний снимок по id окна. Публичный
 * `ToolWindowManagerListener.stateChanged(ToolWindowManager)` не сообщает,
 * какое окно и что именно изменилось, поэтому реагируем только на окна,
 * у которых снимок отличается от прошлого. Так повторное скрытие
 * не зацикливается на собственных событиях.
 */
class StripeStateTracker {
  private val last = ConcurrentHashMap<String, StripeSnapshot>()

  /** Записывает снимок и возвращает true, если он отличается от прошлого. */
  fun update(
    id: String,
    snapshot: StripeSnapshot,
  ): Boolean = last.put(id, snapshot) != snapshot

  /** Записывает снимок после собственного вмешательства, не считая его изменением. */
  fun remember(
    id: String,
    snapshot: StripeSnapshot,
  ) {
    last[id] = snapshot
  }
}
