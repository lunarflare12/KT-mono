package dev.dd.taskssidebar.config

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage

/**
 * Сохраняет профили и активный профиль между сеансами IDE.
 * Состояние — только метаданные профилей; секреты сюда не пишутся.
 */
@Service(Service.Level.APP)
@State(
    name = "dev.dd.tasks-sidebar",
    storages = [Storage("dd-tasks-sidebar.xml")],
)
class TasksSidebarSettingsStore :
    PersistentStateComponent<TasksSidebarSettingsStore.State>,
    SettingsHolder {
    class State {
        var activeProfileId: String = ""
        var profiles: MutableList<ProfileState> = mutableListOf()
    }

    class ProfileState {
        var id: String = ""
        var name: String = ""
        var tracker: String = TrackerKind.CLICKUP.name
        var workspace: String = ""
        var tokenPath: String = ""
        var siteUrl: String = ""
        var email: String = ""
        var lists: MutableList<ListState> = mutableListOf()
    }

    class ListState {
        var id: String = ""
        var name: String = ""
    }

    private var state: State = State()

    override fun getState(): State = state

    override fun loadState(state: State) {
        this.state = SettingsMapper.toState(SettingsMapper.toSettings(state))
    }

    override fun settings(): TasksSidebarSettings = SettingsMapper.toSettings(state)

    override fun update(settings: TasksSidebarSettings) {
        state = SettingsMapper.toState(settings)
    }

    companion object {
        fun getInstance(): TasksSidebarSettingsStore = ApplicationManager.getApplication().getService(TasksSidebarSettingsStore::class.java)
    }
}

/**
 * Доступ к настройкам, чтобы UI и тесты не зависели от сервиса IDE.
 */
interface SettingsHolder {
    fun settings(): TasksSidebarSettings

    fun update(settings: TasksSidebarSettings)
}

class InMemorySettingsHolder(
    initial: TasksSidebarSettings = TasksSidebarSettings(),
) : SettingsHolder {
    private var current = initial

    override fun settings(): TasksSidebarSettings = current

    override fun update(settings: TasksSidebarSettings) {
        current = settings
    }
}
