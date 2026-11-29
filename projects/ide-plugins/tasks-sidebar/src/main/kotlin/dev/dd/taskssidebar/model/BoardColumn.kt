package dev.dd.taskssidebar.model

/**
 * Колонка канбана, построенная из реального статуса списка, а не из зашитого набора.
 */
data class BoardColumn(
    val key: String,
    val label: String,
    val mapped: Status,
)
