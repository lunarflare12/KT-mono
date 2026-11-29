package dev.projectdefaults.apply

import com.intellij.codeInsight.actions.onSave.FormatOnSaveOptions
import com.intellij.ide.ActivityTracker
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.DefaultActionGroup
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Key
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowAnchor
import com.intellij.openapi.wm.ToolWindowManager
import com.intellij.openapi.wm.ex.ToolWindowManagerEx
import com.intellij.openapi.wm.ex.ToolWindowManagerListener
import com.intellij.util.concurrency.AppExecutorUtil
import dev.projectdefaults.config.PluginSettings
import dev.projectdefaults.config.ProjectTemplate
import dev.projectdefaults.config.TemplateMapper
import dev.projectdefaults.config.TemplateStore
import dev.projectdefaults.config.ToolWindowSpec
import dev.projectdefaults.config.ToolbarRemoval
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
    val ids = manager.toolWindowIds.toList()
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
    val moreSide =
      ToolWindowManagerEx
        .getInstanceEx(project)
        .getMoreButtonSide()
        .toString()
        .lowercase()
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
    applyListedToolWindows(project, template, onlyIds = null)
  }

  /**
   * Ставит якорь и split из шаблона. Вызывается и при поздней регистрации
   * окна, потому что Tasks Sidebar может появиться после первого apply.
   * [ToolWindow.setAnchor] и [ToolWindow.setSplitMode] — публичный API:
   * split=true это нижняя группа той же полосы.
   */
  private fun applyListedToolWindows(
    project: Project,
    template: ProjectTemplate,
    onlyIds: Collection<String>?,
  ) {
    val manager = ToolWindowManager.getInstance(project)
    val specs =
      template.toolWindows.filter { spec ->
        onlyIds == null || spec.id in onlyIds
      }
    for (spec in specs) {
      applyToolWindowSpec(project, manager, spec)
    }
  }

  private fun applyToolWindowSpec(
    project: Project,
    manager: ToolWindowManager,
    spec: ToolWindowSpec,
  ) {
    val window = manager.getToolWindow(spec.id)
    if (window == null) {
      log.info("ProjectDefaults: tool window '${spec.id}' is not registered yet")
      return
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
      log.info("ProjectDefaults: ${spec.id} split=$split")
    }
    spec.showStripeButton?.let { show ->
      applyStripeButton(
        window,
        spec.id,
        show,
        hideWindow = show.not() && shouldHideWindowOnEnforce(project),
      )
    }
  }

  /**
   * В новом UI 2026.x `ToolWindow.setShowStripeButton(false)` игнорируется
   * (`Ignore setShowStripeButton ... not applicable for a new UI`), а снять
   * кнопку с полосы, как пункт «Remove from Sidebar», можно только через
   * внутренний API `ToolWindowManagerImpl`/`DesktopLayout`. Публичного API
   * для этого нет, поэтому здесь только публичные вызовы: кнопка снимается
   * в классическом UI, а в первые [STARTUP_GRACE_MS] после apply окно
   * ещё и прячется через `ToolWindow.hide()`. Если кнопку уже убрали
   * вручную, IDE хранит это в раскладке проекта.
   */
  private fun applyStripeButton(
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
    if (window.isShowStripeButton) {
      window.setShowStripeButton(false)
    }
    val hidden = hideWindow && window.isVisible
    if (hidden) {
      window.hide()
    }
    val actual = window.isShowStripeButton
    log.info(
      "ProjectDefaults: $id showStripeButton=false " +
        "hideWindow=$hideWindow hidden=$hidden isShowStripeButton=$actual",
    )
    if (actual) {
      log.info(
        "ProjectDefaults: $id stripe button stays in the new UI: " +
          "the platform has no public API to remove it from the sidebar",
      )
    }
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
    val tracker = StripeStateTracker()
    project.putUserData(STRIPE_TRACKER_KEY, tracker)
    project.messageBus.connect(project).subscribe(
      ToolWindowManagerListener.TOPIC,
      object : ToolWindowManagerListener {
        override fun toolWindowsRegistered(
          ids: List<String>,
          toolWindowManager: ToolWindowManager,
        ) {
          val listed = template.toolWindows.map { it.id }
          if (ids.any { it in listed }) {
            applyListedToolWindows(project, template, onlyIds = ids)
          }
          if (ids.any { it in hiddenIds(template) }) {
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

        // Публичный вариант без типа события: сами сравниваем снимки
        // окон (показ, кнопка на полосе, доступность) с прошлыми.
        override fun stateChanged(toolWindowManager: ToolWindowManager) {
          if (project.isDisposed || project.getUserData(ENFORCING_KEY) == true) {
            return
          }
          for (id in hiddenIds(template)) {
            val window = toolWindowManager.getToolWindow(id) ?: continue
            if (tracker.update(id, snapshotOf(window))) {
              enforceHiddenStripes(project, template, "state:$id", onlyId = id)
            }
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

  private fun hiddenIds(template: ProjectTemplate): List<String> =
    template.toolWindows
      .filter { spec -> spec.showStripeButton == false }
      .map { it.id }

  private fun snapshotOf(window: ToolWindow): StripeSnapshot =
    StripeSnapshot(
      visible = window.isVisible,
      showStripeButton = window.isShowStripeButton,
      available = window.isAvailable,
    )

  /**
   * Повторно применяет `show_stripe_button: false`, если окно из шаблона
   * снова показали (в том числе автооткрытие Notifications из «Cannot
   * update plugins»). В первые [STARTUP_GRACE_MS] после apply окно ещё и
   * прячется; позже, если пользователь открыл его сам, окно не трогаем.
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
    val ids = hiddenIds(template).filter { onlyId == null || it == onlyId }
    if (ids.isEmpty()) {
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
            "ids=$ids hideWindow=$hideWindow",
        )
        val tracker = project.getUserData(STRIPE_TRACKER_KEY)
        for (id in ids) {
          val window = manager.getToolWindow(id) ?: continue
          applyStripeButton(window, id, show = false, hideWindow = hideWindow)
          tracker?.remember(id, snapshotOf(window))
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
    val manager = ToolWindowManagerEx.getInstanceEx(project)
    if (manager.getMoreButtonSide() != anchor) {
      manager.setMoreButtonSide(anchor)
    }
    log.info("ProjectDefaults: more button side=${side.lowercase()}")
  }

  /**
   * Убирает действия из групп тулбара по `group_id` публичным
   * `DefaultActionGroup.remove`. Шаблон применяется при каждом открытии
   * проекта, поэтому удаление повторяется после перезапуска IDE.
   * Запись в Customize Toolbar (`CustomActionsSchema.addAction`/`ActionUrl`)
   * — внутренний API, её больше не делаем; `group_path` без `group_id`
   * поэтому не поддерживается.
   */
  private fun applyToolbar(template: ProjectTemplate) {
    var changed = false
    for (removal in template.toolbarRemovals) {
      if (removeFromActionGroup(removal)) {
        changed = true
      }
    }
    if (changed) {
      ActivityTracker.getInstance().inc()
    }
  }

  private fun removeFromActionGroup(removal: ToolbarRemoval): Boolean {
    val groupId = removal.groupId
    if (groupId.isNullOrBlank()) {
      log.warn(
        "ProjectDefaults: toolbar removal ${removal.actionId} has no group_id; " +
          "group_path=${removal.groupPath} alone is not supported without internal API",
      )
      return false
    }
    val actionManager = ActionManager.getInstance()
    val group = actionManager.getAction(groupId)
    val action = actionManager.getAction(removal.actionId)
    if (group is DefaultActionGroup && action != null) {
      if (!group.containsAction(action)) {
        log.info("ProjectDefaults: toolbar action ${removal.actionId} is already absent from $groupId")
        return false
      }
      group.remove(action)
      log.info("ProjectDefaults: removed toolbar action ${removal.actionId} from $groupId")
      return true
    }
    log.info(
      "ProjectDefaults: toolbar action ${removal.actionId} or group $groupId is not registered " +
        "(group=${group?.javaClass?.simpleName}, action=${action != null})",
    )
    return false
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
    val options = FormatOnSaveOptions.getInstance(project)
    if (!options.isRunOnSaveEnabled) {
      options.isRunOnSaveEnabled = true
    }
    log.info("ProjectDefaults: format-on-save enabled for ${project.basePath ?: project.name}")
  }

  fun parseAnchor(raw: String): ToolWindowAnchor? =
    when (raw.trim().lowercase()) {
      "left" -> ToolWindowAnchor.LEFT
      "right" -> ToolWindowAnchor.RIGHT
      "top" -> ToolWindowAnchor.TOP
      "bottom" -> ToolWindowAnchor.BOTTOM
      else -> null
    }

  private val STRIPE_LISTENER_KEY = Key.create<Boolean>("projectdefaults.stripeListener")
  private val APPLY_STARTED_AT_KEY = Key.create<Long>("projectdefaults.applyStartedAt")
  private val ENFORCING_KEY = Key.create<Boolean>("projectdefaults.enforcingStripe")
  private val STRIPE_TRACKER_KEY = Key.create<StripeStateTracker>("projectdefaults.stripeTracker")
  private val RETRY_DELAYS_MS = longArrayOf(1_500L, 5_000L, 15_000L)
  private const val STARTUP_GRACE_MS = 30_000L
}
