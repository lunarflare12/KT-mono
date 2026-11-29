package dev.dd.taskssidebar.ui

import com.intellij.openapi.application.ApplicationManager
import com.intellij.ui.components.JBLabel
import com.intellij.util.ui.JBUI
import dev.dd.taskssidebar.TasksSidebarSession
import dev.dd.taskssidebar.config.TaskProfile
import dev.dd.taskssidebar.config.TasksSidebarSettings
import dev.dd.taskssidebar.config.TrackerKind
import dev.dd.taskssidebar.model.BoardColumn
import dev.dd.taskssidebar.model.Status
import dev.dd.taskssidebar.model.Task
import dev.dd.taskssidebar.model.TaskFilter
import dev.dd.taskssidebar.model.TaskFilters
import dev.dd.taskssidebar.model.TaskList
import dev.dd.taskssidebar.model.User
import dev.dd.taskssidebar.provider.ReloadGeneration
import dev.dd.taskssidebar.provider.TaskMutationGate
import dev.dd.taskssidebar.provider.UnconnectedTaskProvider
import java.awt.BorderLayout
import java.awt.CardLayout
import java.awt.Dimension
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import javax.swing.JPanel
import javax.swing.JSplitPane
import javax.swing.Timer

/**
 * Корневая панель tool window по макету: профили слева, тулбар и фильтры сверху,
 * таблица или канбан в центре, карточка задачи справа.
 * Профили рисуются сразу, задачи подгружаются в фоне. Сеть с EDT не вызывается.
 */
class TasksSidebarPanel(
  private val session: TasksSidebarSession,
) : JPanel(BorderLayout()) {
  private var filter = TaskFilter()
  private var listView = true
  private var selectedTaskId: String? = null
  private var loadStarted = false
  private var loading = false
  private var hasMore = false
  private var nextPage = 1
  private var lastUser: User = UnconnectedTaskProvider.UNAVAILABLE_USER
  private var lastTasks: List<Task> = emptyList()
  private var lastColumns: List<BoardColumn> = emptyList()
  private var lastTags: List<String> = emptyList()
  private var lastLists: List<TaskList> = emptyList()
  private var pendingSettings: TasksSidebarSettings? = null
  private var persistTimer: Timer? = null
  private var applying = false
  private val generation = ReloadGeneration()
  private val mutations = TaskMutationGate()
  private val loadingLabel = JBLabel("Loading tasks…")

  private val profiles =
    ProfileListPanel(
      onSelectProfile = { id -> selectProfile(id) },
      onSelectList = { listId -> updateFilter(filter.copy(listId = listId)) },
      onAddProfile = { addProfile() },
      onManageProfiles = { session.onManageProfiles() },
      onSettings = { session.onManageProfiles() },
      onDropTask = { taskId, listId -> moveTaskToList(taskId, listId) },
    )
  private val toolbar =
    ToolbarPanel(
      onWorkspace = { workspace -> selectWorkspace(workspace) },
      onView = { list ->
        listView = list
        applyLocal()
      },
      onRefresh = { refreshFromNetwork(force = true) },
      onToggleMine = { updateFilter(filter.copy(onlyMine = !filter.onlyMine)) },
      onSearch = { query -> updateFilter(filter.copy(textQuery = query)) },
    )
  private val filterRow =
    FilterRowPanel(
      onChange = { next ->
        updateFilter(next.copy(onlyMine = filter.onlyMine, textQuery = filter.textQuery, listId = filter.listId))
      },
      onClear = { updateFilter(TaskFilter(listId = filter.listId)) },
    )
  private val table =
    TaskTablePanel(session.clock, session.zone) { task ->
      selectTask(task, loadComments = true)
    }
  private val board =
    KanbanPanel(
      onSelect = { task -> selectTask(task, loadComments = true) },
      onAdd = { status, title -> addTask(status, title) },
      onMove = { taskId, column -> moveTask(taskId, column) },
    )
  private val detail =
    TaskDetailPanel(
      onStatus = { column ->
        val id = selectedTaskId ?: return@TaskDetailPanel
        moveTask(id, column)
      },
      onComment = { body -> commentSelected(body) },
      onClose = { closeSelected() },
    )
  private val views = JPanel(CardLayout())
  private val emptyState = EmptyStatePanel { session.onManageProfiles() }
  private val workspace = JPanel(BorderLayout())
  private val contentCards = JPanel(CardLayout())
  private val contentSplit = JSplitPane(JSplitPane.HORIZONTAL_SPLIT, views, detail)
  private val rootSplit: JSplitPane
  private var lastBreakpoint: Breakpoint? = null
  private var adapting = false

  private enum class Breakpoint { Narrow, Medium, Wide }

  init {
    isOpaque = true
    background = TasksSidebarColors.panel
    views.isOpaque = true
    views.add(table, "list")
    views.add(board, "kanban")
    val main = JPanel(BorderLayout())
    main.isOpaque = true
    main.background = TasksSidebarColors.panel
    val top = JPanel(BorderLayout())
    top.isOpaque = true
    top.background = TasksSidebarColors.panel
    loadingLabel.foreground = TasksSidebarColors.muted
    loadingLabel.border = JBUI.Borders.empty(4, 12)
    loadingLabel.isVisible = false
    top.add(toolbar, BorderLayout.NORTH)
    val below = JPanel(BorderLayout())
    below.isOpaque = true
    below.background = TasksSidebarColors.panel
    below.add(loadingLabel, BorderLayout.NORTH)
    below.add(filterRow, BorderLayout.SOUTH)
    top.add(below, BorderLayout.SOUTH)
    contentSplit.resizeWeight = 0.74
    contentSplit.dividerSize = 6
    contentSplit.border = JBUI.Borders.empty()
    contentSplit.isOpaque = true
    workspace.isOpaque = true
    workspace.background = TasksSidebarColors.panel
    workspace.add(top, BorderLayout.NORTH)
    workspace.add(contentSplit, BorderLayout.CENTER)
    contentCards.isOpaque = true
    contentCards.background = TasksSidebarColors.panel
    contentCards.add(workspace, "workspace")
    contentCards.add(emptyState, "empty")
    main.add(contentCards, BorderLayout.CENTER)
    rootSplit = JSplitPane(JSplitPane.HORIZONTAL_SPLIT, profiles, main)
    rootSplit.resizeWeight = 0.16
    rootSplit.dividerSize = 6
    rootSplit.dividerLocation = JBUI.scale(180)
    rootSplit.border = JBUI.Borders.empty()
    add(rootSplit, BorderLayout.CENTER)
    addComponentListener(
      object : ComponentAdapter() {
        override fun componentResized(event: ComponentEvent) {
          applyAdaptiveLayout()
        }
      },
    )
    applySkeleton()
  }

  /**
   * Раскладывает панель в заданный размер. Для снимков и тестов:
   * холст совпадает с фактическим размером компонента.
   */
  fun layoutTo(
    width: Int,
    height: Int,
  ) {
    preferredSize = Dimension(width, height)
    size = Dimension(width, height)
    if (!isDisplayable) {
      addNotify()
    }
    lastBreakpoint = null
    applyAdaptiveLayout()
    invalidate()
    validate()
    applyAdaptiveLayout()
    validate()
    repaint()
  }

  private fun breakpointFor(width: Int): Breakpoint =
    when {
      width < JBUI.scale(420) -> Breakpoint.Narrow
      width < JBUI.scale(700) -> Breakpoint.Medium
      else -> Breakpoint.Wide
    }

  private fun applyAdaptiveLayout() {
    if (adapting) {
      return
    }
    val width = width
    if (width <= 0) {
      return
    }
    adapting = true
    try {
      val next = breakpointFor(width)
      if (next != lastBreakpoint) {
        lastBreakpoint = next
        if (next == Breakpoint.Wide) {
          contentSplit.orientation = JSplitPane.HORIZONTAL_SPLIT
          contentSplit.resizeWeight = 0.74
        } else {
          contentSplit.orientation = JSplitPane.VERTICAL_SPLIT
          contentSplit.resizeWeight = 0.62
        }
      }
      val side =
        when (next) {
          Breakpoint.Narrow -> JBUI.scale(132)
          Breakpoint.Medium -> JBUI.scale(160)
          Breakpoint.Wide -> JBUI.scale(200)
        }
      rootSplit.dividerLocation = side
      if (next == Breakpoint.Wide) {
        val mainWidth = (width - side).coerceAtLeast(JBUI.scale(200))
        contentSplit.dividerLocation = (mainWidth * 0.74).toInt().coerceAtLeast(JBUI.scale(200))
      } else {
        val body = (height - JBUI.scale(120)).coerceAtLeast(JBUI.scale(200))
        contentSplit.dividerLocation = (body * 0.62).toInt().coerceAtLeast(JBUI.scale(160))
      }
      val contentWidth = (width - side).coerceAtLeast(1)
      toolbar.adaptToWidth(contentWidth)
      table.adaptToWidth(if (next == Breakpoint.Wide) (contentWidth * 0.74).toInt() else contentWidth)
    } finally {
      adapting = false
    }
  }

  override fun addNotify() {
    super.addNotify()
    applyAdaptiveLayout()
    if (!loadStarted) {
      loadStarted = true
      refreshFromNetwork(force = false)
    }
  }

  fun showListView() {
    listView = true
    applyLocal()
  }

  fun showKanbanView() {
    listView = false
    applyLocal()
  }

  fun reload() {
    refreshFromNetwork(force = true)
  }

  fun previewLoadingState() {
    loading = true
    loadingLabel.isVisible = true
    applySkeleton()
    revalidate()
    repaint()
  }

  fun isLoading(): Boolean = loading

  private fun refreshFromNetwork(force: Boolean) {
    val gen = generation.next()
    val filterSnap = filter.copy()
    val profileSnap = activeProfile()
    setLoading(true)
    runOffEdt {
      val result = runCatching { capture(filterSnap, profileSnap, force) }
      onEdt {
        if (!generation.isCurrent(gen)) {
          return@onEdt
        }
        setLoading(false)
        applyReload(result)
      }
    }
  }

  private data class ReloadSnapshot(
    val settings: TasksSidebarSettings,
    val profile: TaskProfile?,
    val tasks: List<Task>,
    val tags: List<String>,
    val user: User,
    val lists: List<TaskList>,
    val columns: List<BoardColumn>,
    val connected: Boolean,
    val listId: String?,
    val hasMore: Boolean,
    val nextPage: Int,
  )

  private fun capture(
    filterSnap: TaskFilter,
    profileSnap: TaskProfile?,
    force: Boolean,
  ): ReloadSnapshot {
    val settings = session.settings.settings()
    val profile = settings.activeProfile() ?: profileSnap
    val provider = session.provider()
    val connected = provider.connected
    if (profile == null || !connected) {
      return ReloadSnapshot(
        settings = settings,
        profile = profile,
        tasks = emptyList(),
        tags = emptyList(),
        user = lastKnownUser(provider.cachedUser()),
        lists = emptyList(),
        columns = emptyList(),
        connected = connected,
        listId = filterSnap.listId,
        hasMore = false,
        nextPage = 1,
      )
    }
    val lists = provider.availableLists(profile.id)
    val listId = filterSnap.listId?.trim()?.ifEmpty { null } ?: lists.firstOrNull()?.id
    val effective = filterSnap.copy(listId = listId)
    if (force && listId != null) {
      provider.invalidateTasks(listId)
    }
    val page = provider.listTaskPage(profile.id, effective, 0)
    val columns = provider.availableColumns(profile.id, listId)
    val tags = provider.availableTags(profile.id)
    val user = lastKnownUser(provider.currentUser())
    return ReloadSnapshot(
      settings = settings,
      profile = profile,
      tasks = page.tasks,
      tags = tags,
      user = user,
      lists = lists,
      columns = columns,
      connected = connected,
      listId = listId,
      hasMore = page.hasMore,
      nextPage = 1,
    )
  }

  private fun persistListsIfChanged(
    settings: TasksSidebarSettings,
    profile: TaskProfile?,
    lists: List<TaskList>,
  ) {
    if (profile == null || lists.isEmpty() || profile.lists == lists) {
      return
    }
    val updated =
      settings.copy(
        profiles =
          settings.profiles.map { item ->
            if (item.id == profile.id) item.copy(lists = lists) else item
          },
      )
    val app = ApplicationManager.getApplication()
    if (app == null || app.isUnitTestMode) {
      session.settings.update(updated)
      return
    }
    pendingSettings = updated
    val timer = persistTimer
    if (timer == null) {
      val created =
        Timer(750) {
          val next = pendingSettings ?: return@Timer
          pendingSettings = null
          session.settings.update(next)
        }
      created.isRepeats = false
      persistTimer = created
      created.start()
    } else {
      timer.restart()
    }
  }

  private fun applyReload(result: Result<ReloadSnapshot>) {
    result.exceptionOrNull()?.let { error ->
      TasksSidebarAlerts.from(error)
    }
    val snapshot = result.getOrNull()
    val settings =
      snapshot?.let { item ->
        persistListsIfChanged(item.settings, item.profile, item.lists)
        session.settings.settings()
      } ?: session.settings.settings()
    if (snapshot != null) {
      lastTasks = snapshot.tasks
      lastTags = snapshot.tags
      lastUser = lastKnownUser(snapshot.user)
      lastLists = snapshot.lists
      lastColumns = snapshot.columns
      hasMore = snapshot.hasMore
      nextPage = snapshot.nextPage
      if (filter.listId.isNullOrBlank() && snapshot.listId != null) {
        filter = filter.copy(listId = snapshot.listId)
      }
    }
    if (selectedTaskId == null) {
      selectedTaskId = visibleTasks().firstOrNull()?.id
    }
    applyLocal()
    val profile = settings.activeProfile()
    val connected = snapshot?.connected ?: session.provider().connected
    val cards = contentCards.layout as CardLayout
    when {
      settings.profiles.isEmpty() -> {
        emptyState.showNoProfiles()
        cards.show(contentCards, "empty")
      }

      !connected -> {
        emptyState.showNotConnected(profile?.name ?: "This profile", tracker())
        cards.show(contentCards, "empty")
      }

      else -> {
        cards.show(contentCards, "workspace")
      }
    }
    revalidate()
    repaint()
  }

  private fun applyLocal() {
    applying = true
    try {
      val settings = session.settings.settings()
      val profile = settings.activeProfile()
      val tasks = visibleTasks()
      val selected = tasks.firstOrNull { it.id == selectedTaskId } ?: tasks.firstOrNull()
      selectedTaskId = selected?.id
      val user = lastUser
      val columns = lastColumns.ifEmpty { KanbanPanel.defaultColumns() }
      profiles.render(settings.profiles, profile?.id, filter.listId)
      toolbar.render(
        settings.profiles,
        profile,
        filter.onlyMine,
        user,
        filter.activeCount(),
        listView,
        filter.textQuery.orEmpty(),
      )
      filterRow.render(filter, lastTags)
      table.render(tasks, user, selectedTaskId)
      board.render(tasks, user, selectedTaskId, columns)
      detail.render(selected, tracker(), user, columns)
      (views.layout as CardLayout).show(views, if (listView) "list" else "kanban")
      applyAdaptiveLayout()
      revalidate()
      repaint()
    } finally {
      applying = false
    }
  }

  private fun applySkeleton() {
    applying = true
    try {
      val settings = session.settings.settings()
      val profile = settings.activeProfile()
      profiles.render(settings.profiles, profile?.id, filter.listId)
      toolbar.render(
        settings.profiles,
        profile,
        filter.onlyMine,
        lastUser,
        filter.activeCount(),
        listView,
        filter.textQuery.orEmpty(),
      )
      filterRow.render(filter, lastTags)
      table.render(emptyList(), lastUser, null)
      board.render(emptyList(), lastUser, null, lastColumns.ifEmpty { KanbanPanel.defaultColumns() })
      detail.render(null, tracker(), lastUser, lastColumns)
      (views.layout as CardLayout).show(views, if (listView) "list" else "kanban")
      val cards = contentCards.layout as CardLayout
      when {
        settings.profiles.isEmpty() -> {
          emptyState.showNoProfiles()
          cards.show(contentCards, "empty")
        }

        !session.provider().connected -> {
          emptyState.showNotConnected(profile?.name ?: "This profile", tracker())
          cards.show(contentCards, "empty")
        }

        else -> {
          cards.show(contentCards, "workspace")
        }
      }
    } finally {
      applying = false
    }
  }

  private fun visibleTasks(): List<Task> {
    val user = lastUser
    return lastTasks.filter { TaskFilters.matches(it, filter, user, session.clock, session.zone) }
  }

  private fun updateFilter(next: TaskFilter) {
    val listChanged = next.listId != filter.listId
    filter = next
    if (listChanged) {
      selectedTaskId = null
      val listId = next.listId
      if (listId != null && session.provider().isListCached(activeProfile()?.id.orEmpty(), listId)) {
        refreshFromNetwork(force = false)
      } else {
        refreshFromNetwork(force = false)
      }
    } else {
      applyLocal()
    }
  }

  private fun selectTask(
    task: Task?,
    loadComments: Boolean,
  ) {
    selectedTaskId = task?.id
    if (applying) {
      return
    }
    val columns = lastColumns.ifEmpty { KanbanPanel.defaultColumns() }
    detail.render(task, tracker(), lastUser, columns)
    if (!loadComments || task == null) {
      return
    }
    val profile = activeProfile() ?: return
    val taskId = task.id
    runOffEdt {
      val comments = runCatching { session.provider().listComments(profile.id, taskId) }
      onEdt {
        if (selectedTaskId != taskId) {
          return@onEdt
        }
        comments.fold(
          onSuccess = { items ->
            lastTasks =
              lastTasks.map { item ->
                if (item.id == taskId) item.copy(comments = items) else item
              }
            val updated = lastTasks.firstOrNull { it.id == taskId }
            detail.render(updated, tracker(), lastUser, columns)
          },
          onFailure = { error -> TasksSidebarAlerts.from(error) },
        )
      }
    }
  }

  private fun selectProfile(id: String) {
    val settings = session.settings.settings()
    session.settings.update(settings.withActive(id))
    session.provider().invalidateCache()
    lastTasks = emptyList()
    lastLists = emptyList()
    lastColumns = emptyList()
    lastTags = emptyList()
    filter = filter.copy(listId = null)
    selectedTaskId = null
    refreshFromNetwork(force = true)
  }

  private fun selectWorkspace(workspace: String) {
    val match =
      session.settings
        .settings()
        .profiles
        .firstOrNull { it.workspace == workspace } ?: return
    if (match.id != activeProfile()?.id) {
      selectProfile(match.id)
    }
  }

  private fun addProfile() {
    val settings = session.settings.settings()
    val id = "profile-${settings.profiles.size + 1}-${System.currentTimeMillis()}"
    val draft = ProfileEditorDialog.show(this, existing = null, newId = id, secrets = session.secrets) ?: return
    if (draft.name.isBlank()) {
      return
    }
    val profile = draft.toProfile()
    if (draft.token.isNotBlank()) {
      session.secrets.setToken(profile.id, draft.token)
    }
    session.settings.update(settings.copy(profiles = settings.profiles + profile, activeProfileId = profile.id))
    session.provider().invalidateCache()
    selectedTaskId = null
    refreshFromNetwork(force = true)
  }

  private fun moveTask(
    taskId: String,
    column: BoardColumn,
  ) {
    val profile = activeProfile() ?: return
    val previous = lastTasks.firstOrNull { it.id == taskId } ?: return
    val optimistic = previous.copy(status = column.mapped, statusName = column.key)
    lastTasks = lastTasks.map { item -> if (item.id == taskId) optimistic else item }
    applyLocal()
    mutations.submit(taskId) { done ->
      runOffEdt {
        val result = runCatching { session.provider().moveToStatusName(profile.id, taskId, column.key) }
        onEdt {
          result.fold(
            onSuccess = { updated ->
              lastTasks = lastTasks.map { item -> if (item.id == taskId) updated else item }
              applyLocal()
            },
            onFailure = { error ->
              lastTasks = lastTasks.map { item -> if (item.id == taskId) previous else item }
              applyLocal()
              TasksSidebarAlerts.from(error)
            },
          )
          done()
        }
      }
    }
  }

  private fun moveTaskToList(
    taskId: String,
    listId: String,
  ) {
    val profile = activeProfile() ?: return
    val previous = lastTasks.firstOrNull { it.id == taskId } ?: return
    val optimistic = previous.copy(listId = listId)
    lastTasks = lastTasks.map { item -> if (item.id == taskId) optimistic else item }
    applyLocal()
    mutations.submit(taskId) { done ->
      runOffEdt {
        val result = runCatching { session.provider().moveToList(profile.id, taskId, listId) }
        onEdt {
          result.fold(
            onSuccess = { updated ->
              if (filter.listId != null && updated.listId != filter.listId) {
                lastTasks = lastTasks.filterNot { it.id == taskId }
              } else {
                lastTasks = lastTasks.map { item -> if (item.id == taskId) updated else item }
              }
              applyLocal()
            },
            onFailure = { error ->
              lastTasks = lastTasks.map { item -> if (item.id == taskId) previous else item }
              applyLocal()
              TasksSidebarAlerts.from(error)
            },
          )
          done()
        }
      }
    }
  }

  private fun addTask(
    status: Status,
    title: String,
  ) {
    val profile = activeProfile() ?: return
    val listId = filter.listId?.trim()?.ifEmpty { null }
    if (listId == null) {
      TasksSidebarAlerts.error("Select a list to add a task")
      return
    }
    runOffEdt {
      val result = runCatching { session.provider().addTask(profile.id, listId, status, title) }
      onEdt {
        result.fold(
          onSuccess = { created ->
            lastTasks = listOf(created) + lastTasks.filterNot { it.id == created.id }
            selectedTaskId = created.id
            applyLocal()
          },
          onFailure = { error -> TasksSidebarAlerts.from(error) },
        )
      }
    }
  }

  private fun commentSelected(body: String) {
    val profile = activeProfile() ?: return
    val id = selectedTaskId ?: return
    runOffEdt {
      val result = runCatching { session.provider().addComment(profile.id, id, body) }
      onEdt {
        result.fold(
          onSuccess = { comment ->
            lastTasks =
              lastTasks.map { item ->
                if (item.id == id) item.copy(comments = item.comments + comment) else item
              }
            applyLocal()
          },
          onFailure = { error -> TasksSidebarAlerts.from(error) },
        )
      }
    }
  }

  private fun closeSelected() {
    val profile = activeProfile() ?: return
    val id = selectedTaskId ?: return
    val previous = lastTasks.firstOrNull { it.id == id } ?: return
    val doneColumn = lastColumns.firstOrNull { it.mapped == Status.Done }
    val optimistic =
      previous.copy(
        status = Status.Done,
        statusName = doneColumn?.key ?: previous.statusName,
      )
    lastTasks = lastTasks.map { item -> if (item.id == id) optimistic else item }
    applyLocal()
    runOffEdt {
      val result = runCatching { session.provider().close(profile.id, id) }
      onEdt {
        result.fold(
          onSuccess = { updated ->
            lastTasks = lastTasks.map { item -> if (item.id == id) updated else item }
            applyLocal()
          },
          onFailure = { error ->
            lastTasks = lastTasks.map { item -> if (item.id == id) previous else item }
            applyLocal()
            TasksSidebarAlerts.from(error)
          },
        )
      }
    }
  }

  private fun setLoading(value: Boolean) {
    loading = value
    loadingLabel.isVisible = value
  }

  private fun lastKnownUser(user: User?): User {
    if (user != null && user.id.isNotBlank()) {
      lastUser = user
      return user
    }
    return lastUser
  }

  private fun runOffEdt(block: () -> Unit) {
    val app = ApplicationManager.getApplication()
    if (app != null && app.isDispatchThread && !app.isUnitTestMode) {
      app.executeOnPooledThread {
        try {
          block()
        } catch (error: Throwable) {
          app.invokeLater { TasksSidebarAlerts.from(error) }
        }
      }
    } else {
      block()
    }
  }

  private fun onEdt(block: () -> Unit) {
    val app = ApplicationManager.getApplication()
    if (app != null && !app.isDispatchThread) {
      app.invokeLater(block)
    } else {
      block()
    }
  }

  private fun activeProfile(): TaskProfile? = session.settings.settings().activeProfile()

  private fun tracker(): TrackerKind = activeProfile()?.tracker ?: TrackerKind.CLICKUP
}
