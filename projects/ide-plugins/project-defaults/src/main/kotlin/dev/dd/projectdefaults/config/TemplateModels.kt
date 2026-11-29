package dev.dd.projectdefaults.config

/**
 * Глобальные настройки плагина: какой шаблон считать основным
 * и какие проекты не трогать. Всё читается из YAML, не из кода.
 */
data class PluginSettings(
    val defaultTemplate: String = "dd-minimal",
    val exclusions: List<String> = emptyList(),
)

/**
 * Шаблон проекта: окна, кнопка «ещё», тулбар и опциональные настройки редактора.
 */
data class ProjectTemplate(
    val name: String,
    val toolWindows: List<ToolWindowSpec> = emptyList(),
    val moreToolWindowsSide: String? = null,
    val toolbarRemovals: List<ToolbarRemoval> = emptyList(),
    val editorconfig: EditorconfigSpec? = null,
    val formatOnSave: Boolean? = null,
)

data class ToolWindowSpec(
    val id: String,
    val anchor: String? = null,
    val showStripeButton: Boolean? = null,
    val split: Boolean? = null,
)

data class ToolbarRemoval(
    val actionId: String,
    val groupId: String? = null,
    val groupPath: List<String> = emptyList(),
)

data class EditorconfigSpec(
    val createIfMissing: Boolean = false,
    val content: String? = null,
)
