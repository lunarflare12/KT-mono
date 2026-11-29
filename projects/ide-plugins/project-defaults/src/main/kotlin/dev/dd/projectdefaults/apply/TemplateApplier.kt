package dev.dd.projectdefaults.apply

import com.intellij.ide.ui.customization.ActionUrl
import com.intellij.ide.ui.customization.CustomActionsSchema
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.DefaultActionGroup
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Key
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowAnchor
import com.intellij.openapi.wm.ToolWindowManager
import com.intellij.openapi.wm.ex.ToolWindowManagerListener
import com.intellij.util.concurrency.AppExecutorUtil
import dev.dd.projectdefaults.config.PluginSettings
import dev.dd.projectdefaults.config.ProjectTemplate
import dev.dd.projectdefaults.config.TemplateMapper
import dev.dd.projectdefaults.config.TemplateStore
import dev.dd.projectdefaults.config.ToolWindowSpec
import dev.dd.projectdefaults.config.ToolbarRemoval
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

/**
 * Применяет шаблон к открытому проекту. Все позиции окон, сторона кнопки «ещё»
 * и идентификаторы действий читаются из [ProjectTemplate], не из констант в коде.
 */
object TemplateApplier {
    private val log = Logger.getInstance(TemplateApplier::class.java)

    fun applyDefaultTo(project: Project): Boolean {
        val settings = TemplateStore.loadSettings()
        val path = project.basePath
        if (path != null && TemplateMapper.isExcluded(path, settings.exclusions)) {
            log.info("ProjectDefaults: skipped excluded project $path")
            return false
        }
        val template = TemplateStore.defaultTemplate()
        if (template == null) {
            log.warn("ProjectDefaults: no default template is configured")
            return false
        }
        return apply(project, template, settings)
    }

    fun apply(
        project: Project,
        template: ProjectTemplate,
        settings: PluginSettings = TemplateStore.loadSettings(),
    ): Boolean {
        val path = project.basePath ?: project.name
        if (project.basePath != null && TemplateMapper.isExcluded(project.basePath!!, settings.exclusions)) {
            log.info("ProjectDefaults: skipped excluded project $path")
            return false
        }
        log.info("ProjectDefaults: applying template '${template.name}' to $path")
        ApplicationManager.getApplication().invokeLater {
            if (project.isDisposed) {
                return@invokeLater
            }
            applyNow(project, template)
        }
        return true
    }

    fun capture(
        project: Project,
        name: String,
    ): ProjectTemplate {
        val manager = ToolWindowManager.getInstance(project)
        val ids = toolWindowIds(manager)
        val windows =
            ids.map { id: String ->
                val window = manager.getToolWindow(id)
                ToolWindowSpec(
                    id = id,
                    anchor = window?.anchor?.toString()?.lowercase(),
                    showStripeButton = window?.isShowStripeButton,
                    split = window?.isSplitMode,
                )
            }
        val moreSide = moreButtonSide(manager)?.toString()?.lowercase()
        return ProjectTemplate(
            name = name,
            toolWindows = windows,
            moreToolWindowsSide = moreSide,
        )
    }

    private fun applyNow(
        project: Project,
        template: ProjectTemplate,
    ) {
        applyToolWindows(project, template)
        installStripeListener(project, template)
        applyMoreButton(project, template)
        applyToolbar(template)
        applyEditorconfig(project, template)
        applyFormatOnSave(project, template)
        log.info("ProjectDefaults: template '${template.name}' applied to ${project.basePath ?: project.name}")
    }

    private fun applyToolWindows(
        project: Project,
        template: ProjectTemplate,
    ) {
        val manager = ToolWindowManager.getInstance(project)
        for (spec in template.toolWindows) {
            val window = manager.getToolWindow(spec.id)
            if (window == null) {
                log.info("ProjectDefaults: tool window '${spec.id}' is not registered yet")
                continue
            }
            spec.anchor?.let { raw ->
                val anchor = parseAnchor(raw)
                if (anchor != null && window.anchor != anchor) {
                    window.setAnchor(anchor, null)
                }
                log.info("ProjectDefaults: ${spec.id} anchor=${raw.lowercase()}")
            }
            spec.split?.let { split ->
                if (window.isSplitMode != split) {
                    window.setSplitMode(split, null)
                }
            }
            spec.showStripeButton?.let { show ->
                applyStripeButton(
                    manager,
                    window,
                    spec.id,
                    show,
                    hideWindow = show.not() && shouldHideWindowOnEnforce(project),
                )
            }
        }
    }

    /**
     * В новом UI 2026.x `ToolWindow.setShowStripeButton(false)` игнорируется
     * (`Ignore setShowStripeButton ... not applicable for a new UI`).
     * Скрытие кнопки на полосе делается так же, как пункт меню
     * «Remove from Sidebar»: `hideToolWindow(id, hideSide=false, moveFocus=false,
     * removeFromStripe=true)`.
     */
    private fun applyStripeButton(
        manager: ToolWindowManager,
        window: ToolWindow,
        id: String,
        show: Boolean,
        hideWindow: Boolean,
    ) {
        if (show) {
            window.setShowStripeButton(true)
            if (window.isShowStripeButton) {
                log.info("ProjectDefaults: $id showStripeButton=true")
            } else {
                log.warn(
                    "ProjectDefaults: $id showStripeButton=true was ignored " +
                        "by the new UI and could not be forced",
                )
            }
            return
        }
        // Do not trust isShowStripeButton alone: a later auto-open (for example
        // the "Cannot update plugins" balloon) can put the stripe button back
        // while the flag stays false.
        val removed =
            if (hideWindow) {
                hideAndRemoveFromStripe(manager, id)
            } else {
                removeStripeButtonOnly(manager, id)
            }
        val actual = manager.getToolWindow(id)?.isShowStripeButton
        log.info(
            "ProjectDefaults: $id showStripeButton=false " +
                "hideWindow=$hideWindow removed=$removed isShowStripeButton=$actual",
        )
    }

    /**
     * Вызывает `ToolWindowManagerImpl.hideToolWindow(id, false, false, true, source)`
     * через reflection: сигнатура есть на реализации, не на публичном интерфейсе.
     */
    internal fun hideAndRemoveFromStripe(
        manager: ToolWindowManager,
        id: String,
    ): Boolean {
        val method =
            manager.javaClass.methods.firstOrNull { candidate ->
                candidate.name == "hideToolWindow" &&
                    candidate.parameterCount == 5 &&
                    candidate.parameterTypes[0] == String::class.java &&
                    candidate.parameterTypes[1] == java.lang.Boolean.TYPE &&
                    candidate.parameterTypes[2] == java.lang.Boolean.TYPE &&
                    candidate.parameterTypes[3] == java.lang.Boolean.TYPE
            }
        if (method == null) {
            log.warn("ProjectDefaults: hideToolWindow(removeFromStripe) is unavailable")
            return false
        }
        method.invoke(manager, id, java.lang.Boolean.FALSE, java.lang.Boolean.FALSE, java.lang.Boolean.TRUE, null)
        return true
    }

    private fun installStripeListener(
        project: Project,
        template: ProjectTemplate,
    ) {
        if (project.getUserData(STRIPE_LISTENER_KEY) == true) {
            return
        }
        project.putUserData(STRIPE_LISTENER_KEY, true)
        project.putUserData(APPLY_STARTED_AT_KEY, System.currentTimeMillis())
        project.messageBus.connect(project).subscribe(
            ToolWindowManagerListener.TOPIC,
            object : ToolWindowManagerListener {
                override fun toolWindowsRegistered(
                    ids: List<String>,
                    toolWindowManager: ToolWindowManager,
                ) {
                    val hidden =
                        template.toolWindows.filter { it.showStripeButton == false }.map { it.id }
                    if (ids.any { it in hidden }) {
                        enforceHiddenStripes(project, template, "registered:$ids")
                    }
                }

                override fun toolWindowShown(toolWindow: ToolWindow) {
                    enforceHiddenStripes(
                        project,
                        template,
                        "shown:${toolWindow.id}",
                        onlyId = toolWindow.id,
                    )
                }

                override fun stateChanged(
                    toolWindowManager: ToolWindowManager,
                    toolWindow: ToolWindow,
                    changeType: ToolWindowManagerListener.ToolWindowManagerEventType,
                ) {
                    if (changeType.name in WATCHED_STATE_CHANGES) {
                        enforceHiddenStripes(
                            project,
                            template,
                            "state:${changeType.name}:${toolWindow.id}",
                            onlyId = toolWindow.id,
                        )
                    }
                }
            },
        )
        for (delay in RETRY_DELAYS_MS) {
            AppExecutorUtil.getAppScheduledExecutorService().schedule(
                {
                    ApplicationManager.getApplication().invokeLater {
                        if (!project.isDisposed) {
                            enforceHiddenStripes(project, template, "retry:${delay}ms")
                        }
                    }
                },
                delay,
                TimeUnit.MILLISECONDS,
            )
        }
    }

    /**
     * Повторно снимает кнопку с полосы, если окно из шаблона со
     * `show_stripe_button: false` снова показали (в том числе автооткрытие
     * Notifications из «Cannot update plugins»). В первые
     * [STARTUP_GRACE_MS] после apply окно ещё и прячется; позже, если
     * пользователь открыл его сам, прячется только кнопка на полосе.
     */
    private fun enforceHiddenStripes(
        project: Project,
        template: ProjectTemplate,
        trigger: String,
        onlyId: String? = null,
    ) {
        if (project.isDisposed || project.getUserData(ENFORCING_KEY) == true) {
            return
        }
        val hiddenIds =
            template.toolWindows
                .filter { spec -> spec.showStripeButton == false }
                .map { it.id }
                .filter { onlyId == null || it == onlyId }
        if (hiddenIds.isEmpty()) {
            return
        }
        ApplicationManager.getApplication().invokeLater {
            if (project.isDisposed || project.getUserData(ENFORCING_KEY) == true) {
                return@invokeLater
            }
            project.putUserData(ENFORCING_KEY, true)
            try {
                val manager = ToolWindowManager.getInstance(project)
                val hideWindow = shouldHideWindowOnEnforce(project)
                log.info(
                    "ProjectDefaults: enforce hidden stripes trigger=$trigger " +
                        "ids=$hiddenIds hideWindow=$hideWindow",
                )
                for (id in hiddenIds) {
                    val window = manager.getToolWindow(id) ?: continue
                    applyStripeButton(manager, window, id, show = false, hideWindow = hideWindow)
                }
            } finally {
                project.putUserData(ENFORCING_KEY, false)
            }
        }
    }

    private fun shouldHideWindowOnEnforce(project: Project): Boolean {
        val started = project.getUserData(APPLY_STARTED_AT_KEY) ?: return true
        return System.currentTimeMillis() - started < STARTUP_GRACE_MS
    }

    /**
     * Снимает кнопку с полосы, не закрывая само окно — чтобы не мешать
     * пользователю, который открыл его через действие.
     */
    private fun removeStripeButtonOnly(
        manager: ToolWindowManager,
        id: String,
    ): Boolean {
        return try {
            val entry = toolWindowEntry(manager, id)
            if (entry == null) {
                return hideAndRemoveFromStripe(manager, id)
            }
            val mutableInfo =
                manager.javaClass.declaredMethods
                    .firstOrNull { method ->
                        method.name.contains("getRegisteredMutableInfo") &&
                            method.parameterCount == 1 &&
                            method.parameterTypes[0] == String::class.java
                    }?.also { it.isAccessible = true }
                    ?.invoke(manager, id)
            mutableInfo
                ?.javaClass
                ?.methods
                ?.firstOrNull { method ->
                    method.name == "setShowStripeButton" && method.parameterCount == 1
                }?.invoke(mutableInfo, java.lang.Boolean.FALSE)
            val removed =
                entry.javaClass.methods.firstOrNull { method ->
                    method.name == "removeStripeButton" && method.parameterCount == 0
                } != null
            entry.javaClass.methods
                .firstOrNull { method ->
                    method.name == "removeStripeButton" && method.parameterCount == 0
                }?.invoke(entry)
            if (mutableInfo != null) {
                val copy =
                    mutableInfo.javaClass.methods
                        .firstOrNull { method ->
                            method.name == "copy" && method.parameterCount == 0
                        }?.invoke(mutableInfo)
                entry.javaClass.methods
                    .firstOrNull { method ->
                        method.name == "applyWindowInfo" && method.parameterCount == 1
                    }?.invoke(entry, copy ?: mutableInfo)
            }
            manager.javaClass.methods
                .firstOrNull { method ->
                    method.name.startsWith("revalidateStripeButtons") && method.parameterCount == 0
                }?.invoke(manager)
            removed
        } catch (error: Throwable) {
            log.warn("ProjectDefaults: removeStripeButtonOnly failed for $id, falling back", error)
            hideAndRemoveFromStripe(manager, id)
        }
    }

    private fun toolWindowEntry(
        manager: ToolWindowManager,
        id: String,
    ): Any? {
        val field =
            generateSequence(manager.javaClass as Class<*>?) { it.superclass }
                .mapNotNull { type ->
                    type.declaredFields.firstOrNull { field -> field.name == "idToEntry" }
                }.firstOrNull() ?: return null
        field.isAccessible = true
        val map = field.get(manager) as? Map<*, *> ?: return null
        return map[id]
    }

    private fun applyMoreButton(
        project: Project,
        template: ProjectTemplate,
    ) {
        val side = template.moreToolWindowsSide ?: return
        val anchor = parseAnchor(side)
        if (anchor == null) {
            log.warn("ProjectDefaults: unknown more_tool_windows.side='$side'")
            return
        }
        val manager = ToolWindowManager.getInstance(project)
        if (setMoreButtonSide(manager, anchor)) {
            log.info("ProjectDefaults: more button side=${side.lowercase()}")
        } else {
            log.warn("ProjectDefaults: cannot move the more button (setMoreButtonSide is unavailable)")
        }
    }

    private fun applyToolbar(template: ProjectTemplate) {
        for (removal in template.toolbarRemovals) {
            removeFromActionGroup(removal)
            rememberInSchema(removal)
        }
    }

    private fun removeFromActionGroup(removal: ToolbarRemoval) {
        val groupId = removal.groupId
        if (groupId.isNullOrBlank()) {
            return
        }
        val actionManager = ActionManager.getInstance()
        val group = actionManager.getAction(groupId)
        val action = actionManager.getAction(removal.actionId)
        if (group is DefaultActionGroup && action != null) {
            group.remove(action)
            log.info("ProjectDefaults: removed toolbar action ${removal.actionId} from $groupId")
        } else {
            log.info(
                "ProjectDefaults: toolbar action ${removal.actionId} or group $groupId is not registered " +
                    "(group=${group?.javaClass?.simpleName}, action=${action != null})",
            )
        }
    }

    private fun rememberInSchema(removal: ToolbarRemoval) {
        if (removal.groupPath.isEmpty()) {
            return
        }
        val schema = CustomActionsSchema.getInstance()
        val already =
            schema.getActions().any { url ->
                url.componentId == removal.actionId && url.actionType == ActionUrl.DELETED
            }
        if (already) {
            return
        }
        val path = ArrayList(removal.groupPath)
        schema.addAction(ActionUrl(path, removal.actionId, ActionUrl.DELETED, 0))
        schema.setCustomizationSchemaForCurrentProjects()
        log.info("ProjectDefaults: recorded CustomActionsSchema delete for ${removal.actionId}")
    }

    private fun applyEditorconfig(
        project: Project,
        template: ProjectTemplate,
    ) {
        val spec = template.editorconfig ?: return
        if (!spec.createIfMissing) {
            return
        }
        val base = project.basePath ?: return
        val file = Path.of(base, ".editorconfig")
        if (Files.exists(file)) {
            return
        }
        val content = spec.content ?: return
        Files.writeString(file, content, StandardCharsets.UTF_8)
        log.info("ProjectDefaults: created $file")
    }

    private fun applyFormatOnSave(
        project: Project,
        template: ProjectTemplate,
    ) {
        if (template.formatOnSave != true) {
            return
        }
        try {
            val optionsClass = Class.forName("com.intellij.codeInsight.actions.onSave.FormatOnSaveOptions")
            val instance = optionsClass.getMethod("getInstance", Project::class.java).invoke(null, project)
            val setter =
                optionsClass.methods.firstOrNull { method ->
                    method.name in setOf("setRunOnSave", "setFormattingFromAllEnabled") &&
                        method.parameterCount == 1 &&
                        method.parameterTypes[0] == java.lang.Boolean.TYPE
                }
            if (instance != null && setter != null) {
                setter.invoke(instance, java.lang.Boolean.TRUE)
                log.info("ProjectDefaults: format-on-save enabled for ${project.basePath ?: project.name}")
            } else {
                log.info("ProjectDefaults: format-on-save API is unavailable, skipped")
            }
        } catch (error: Throwable) {
            log.warn("ProjectDefaults: could not enable format-on-save", error)
        }
    }

    private fun toolWindowIds(manager: ToolWindowManager): List<String> {
        val method =
            manager.javaClass.methods.firstOrNull { candidate ->
                candidate.name in setOf("getToolWindowIds", "getToolWindowIdSet") && candidate.parameterCount == 0
            }
        val result = method?.invoke(manager)
        return when (result) {
            is Array<*> -> result.mapNotNull { it as? String }
            is Collection<*> -> result.mapNotNull { it as? String }
            else -> emptyList()
        }
    }

    private fun moreButtonSide(manager: ToolWindowManager): ToolWindowAnchor? {
        val method =
            manager.javaClass.methods.firstOrNull { candidate ->
                candidate.name == "getMoreButtonSide" && candidate.parameterCount == 0
            }
        return method?.invoke(manager) as? ToolWindowAnchor
    }

    private fun setMoreButtonSide(
        manager: ToolWindowManager,
        anchor: ToolWindowAnchor,
    ): Boolean {
        val method =
            manager.javaClass.methods.firstOrNull { candidate ->
                candidate.name == "setMoreButtonSide" &&
                    candidate.parameterCount == 1 &&
                    candidate.parameterTypes[0] == ToolWindowAnchor::class.java
            }
        if (method == null) {
            return false
        }
        method.invoke(manager, anchor)
        return true
    }

    fun parseAnchor(raw: String): ToolWindowAnchor? =
        when (raw.trim().lowercase()) {
            "left" -> ToolWindowAnchor.LEFT
            "right" -> ToolWindowAnchor.RIGHT
            "top" -> ToolWindowAnchor.TOP
            "bottom" -> ToolWindowAnchor.BOTTOM
            else -> null
        }

    private val STRIPE_LISTENER_KEY = Key.create<Boolean>("dd.projectdefaults.stripeListener")
    private val APPLY_STARTED_AT_KEY = Key.create<Long>("dd.projectdefaults.applyStartedAt")
    private val ENFORCING_KEY = Key.create<Boolean>("dd.projectdefaults.enforcingStripe")
    private val RETRY_DELAYS_MS = longArrayOf(1_500L, 5_000L, 15_000L)
    private const val STARTUP_GRACE_MS = 30_000L
    private val WATCHED_STATE_CHANGES =
        setOf(
            "ShowToolWindow",
            "SetShowStripeButton",
            "SetVisibleOnLargeStripe",
            "ToolWindowAvailable",
        )
}
