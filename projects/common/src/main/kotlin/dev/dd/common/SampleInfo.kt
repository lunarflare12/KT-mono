package dev.dd.common

/**
 * Общие сведения о монорепозитории плагинов, без зависимости от IntelliJ Platform.
 */
public object SampleInfo {
    public const val MONOREPO_NAME: String = "intellij-plugins-mono"

    /**
     * Возвращает текст, который плагин показывает в уведомлении IDE.
     */
    public fun greeting(): String = "Монорепозиторий $MONOREPO_NAME: общее API подключено."
}
