package dev.dd.taskssidebar.ui

import com.intellij.openapi.application.ApplicationManager
import com.intellij.util.ui.JBUI
import dev.dd.taskssidebar.TasksSidebarSession
import dev.dd.taskssidebar.config.TaskProfile
import dev.dd.taskssidebar.config.TasksSidebarSettings
import dev.dd.taskssidebar.config.TrackerKind
import dev.dd.taskssidebar.model.Status
import dev.dd.taskssidebar.model.Task
import dev.dd.taskssidebar.model.TaskFilter
import dev.dd.taskssidebar.model.TaskList
import dev.dd.taskssidebar.model.User
import java.awt.BorderLayout
import java.awt.CardLayout
import javax.swing.JPanel
import javax.swing.JSplitPane

/**
 * Корневая панель tool window по макету: профили слева, тулбар и фильтры сверху,
 * таблица или канбан в центре, карточка задачи справа.
 */
class TasksSidebarPanel(
    private val session: TasksSidebarSession,
) : JPanel(BorderLayout()) {
    private var filter = TaskFilter()
    private var listView = true
    private var selectedTaskId: String? = null

    private val profiles =
        ProfileListPanel(
            onSelectProfile = { id -> selectProfile(id) },
            onSelectList = { listId -> updateFilter(filter.copy(listId = listId)) },
            onAddProfile = { addProfile() },
            onManageProfiles = { session.onManageProfiles() },
            onSettings = { session.onManageProfiles() },
        )
    private val toolbar =
        ToolbarPanel(
            onWorkspace = { workspace -> selectWorkspace(workspace) },
            onView = { list ->
                listView = list
                showView()
            },
            onRefresh = { reload() },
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
            selectedTaskId = task?.id
            detail.render(task, tracker(), session.provider().currentUser())
        }
    private val board =
        KanbanPanel(
            onSelect = { task ->
                selectedTaskId = task.id
                reload()
            },
            onAdd = { status, title ->
                val profile = activeProfile() ?: return@KanbanPanel
                session.provider().addTask(profile.id, filter.listId, status, title)
                reload()
            },
        )
    private val detail =
        TaskDetailPanel(
            onStatus = { status -> moveSelected(status) },
            onComment = { body -> commentSelected(body) },
            onClose = { closeSelected() },
        )
    private val views = JPanel(CardLayout())
    private val emptyState = EmptyStatePanel { session.onManageProfiles() }
    private val workspace = JPanel(BorderLayout())
    private val contentCards = JPanel(CardLayout())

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
        top.add(toolbar, BorderLayout.NORTH)
        top.add(filterRow, BorderLayout.SOUTH)
        val content = JSplitPane(JSplitPane.HORIZONTAL_SPLIT, views, detail)
        content.resizeWeight = 0.74
        content.dividerSize = 6
        content.border = JBUI.Borders.empty()
        content.isOpaque = true
        workspace.isOpaque = true
        workspace.background = TasksSidebarColors.panel
        workspace.add(top, BorderLayout.NORTH)
        workspace.add(content, BorderLayout.CENTER)
        contentCards.isOpaque = true
        contentCards.background = TasksSidebarColors.panel
        contentCards.add(workspace, "workspace")
        contentCards.add(emptyState, "empty")
        main.add(contentCards, BorderLayout.CENTER)
        val split = JSplitPane(JSplitPane.HORIZONTAL_SPLIT, profiles, main)
        split.resizeWeight = 0.16
        split.dividerSize = 6
        split.dividerLocation = JBUI.scale(220)
        split.border = JBUI.Borders.empty()
        add(split, BorderLayout.CENTER)
        reload()
    }

    override fun addNotify() {
        super.addNotify()
        reload()
    }

    fun showListView() {
        listView = true
        showView()
        reload()
    }

    fun showKanbanView() {
        listView = false
        showView()
        reload()
    }

    private fun showView() {
        (views.layout as CardLayout).show(views, if (listView) "list" else "kanban")
        toolbar.render(
            session.settings.settings().profiles,
            activeProfile(),
            filter.onlyMine,
            session.provider().currentUser(),
            filter.activeCount(),
            listView,
            filter.textQuery.orEmpty(),
        )
    }

    fun reload() {
        val app = ApplicationManager.getApplication()
        val background =
            app != null &&
                !app.isUnitTestMode &&
                app.isDispatchThread &&
                session.provider().connected
        if (background) {
            app.executeOnPooledThread {
                val snapshot = runCatching { capture() }
                app.invokeLater { applyReload(snapshot) }
            }
        } else {
            applyReload(runCatching { capture() })
        }
    }

    private data class ReloadSnapshot(
        val settings: TasksSidebarSettings,
        val profile: TaskProfile?,
        val tasks: List<Task>,
        val tags: List<String>,
        val user: User,
        val lists: List<TaskList>,
        val connected: Boolean,
    )

    private fun capture(): ReloadSnapshot {
        val settings = session.settings.settings()
        val profile = settings.activeProfile()
        val provider = session.provider()
        val tasks =
            if (profile == null || !provider.connected) {
                emptyList()
            } else {
                provider.listTasks(profile.id, filter)
            }
        val tags =
            if (profile == null || !provider.connected) {
                emptyList()
            } else {
                provider.availableTags(profile.id)
            }
        val lists =
            if (profile == null || !provider.connected) {
                emptyList()
            } else {
                provider.availableLists(profile.id)
            }
        return ReloadSnapshot(
            settings = settings,
            profile = profile,
            tasks = tasks,
            tags = tags,
            user = provider.currentUser(),
            lists = lists,
            connected = provider.connected,
        )
    }

    private fun mergeLists(snapshot: ReloadSnapshot): TasksSidebarSettings {
        val profile = snapshot.profile ?: return snapshot.settings
        if (snapshot.lists.isEmpty() || profile.lists == snapshot.lists) {
            return snapshot.settings
        }
        val updated =
            snapshot.settings.copy(
                profiles =
                    snapshot.settings.profiles.map { item ->
                        if (item.id == profile.id) item.copy(lists = snapshot.lists) else item
                    },
            )
        session.settings.update(updated)
        return updated
    }

    private fun applyReload(result: Result<ReloadSnapshot>) {
        val snapshot = result.getOrNull()
        val settings = snapshot?.let { mergeLists(it) } ?: session.settings.settings()
        val profile = settings.activeProfile()
        val tasks = snapshot?.tasks ?: emptyList()
        if (selectedTaskId == null) {
            selectedTaskId = tasks.firstOrNull()?.id
        }
        val selected = tasks.firstOrNull { it.id == selectedTaskId } ?: tasks.firstOrNull()
        selectedTaskId = selected?.id
        val user = snapshot?.user ?: session.provider().currentUser()
        val tags = snapshot?.tags ?: emptyList()
        val connected = snapshot?.connected ?: session.provider().connected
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
        filterRow.render(filter, tags)
        table.render(tasks, user, selectedTaskId)
        board.render(tasks, user, selectedTaskId)
        detail.render(selected, tracker(), user)
        showView()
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

    private fun updateFilter(next: TaskFilter) {
        filter = next
        reload()
    }

    private fun selectProfile(id: String) {
        val settings = session.settings.settings()
        session.settings.update(settings.withActive(id))
        filter = filter.copy(listId = null)
        selectedTaskId = null
        reload()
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
        selectedTaskId = null
        reload()
    }

    private fun moveSelected(status: Status) {
        val profile = activeProfile() ?: return
        val id = selectedTaskId ?: return
        session.provider().moveStatus(profile.id, id, status)
        reload()
    }

    private fun commentSelected(body: String) {
        val profile = activeProfile() ?: return
        val id = selectedTaskId ?: return
        session.provider().addComment(profile.id, id, body)
        reload()
    }

    private fun closeSelected() {
        val profile = activeProfile() ?: return
        val id = selectedTaskId ?: return
        session.provider().close(profile.id, id)
        reload()
    }

    private fun activeProfile(): TaskProfile? = session.settings.settings().activeProfile()

    private fun tracker(): TrackerKind = activeProfile()?.tracker ?: TrackerKind.CLICKUP
}
