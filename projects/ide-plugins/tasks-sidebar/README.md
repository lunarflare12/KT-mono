<img src="src/main/resources/META-INF/pluginIcon.svg" width="64" alt="Tasks Sidebar [dd]">

# Tasks Sidebar [dd]

**Beta:** this is a beta build. Current version: **0.0.1-beta**.

Unified sidebar for tasks from **Jira** or **ClickUp**. Named profiles pick the tracker and workspace; the same list, filters and Kanban board are used for both systems.

- Several profiles per tracker kind, stored in settings, not hardcoded in the UI.
- Tool window with a profile sidebar, List and Kanban views, filters and a task detail pane.
- Kanban columns To Do / In Progress / In Review / Done, plus close, comment and add-task actions.
- Profiles pick Jira or ClickUp and store API tokens in the IDE password safe; ClickUp can also fall back to a local token file.

A detailed specification lives in [SPEC.md](SPEC.md).

## Screenshots

![Tasks Sidebar tool window](docs/screenshots/01-tasks-sidebar-tool-window.png)

*Tasks Sidebar tool window*

![Tasks Sidebar settings](docs/screenshots/02-tasks-sidebar-settings.png)

*Tasks Sidebar settings*

## Build and install

Plugin id: `dev.dd.tasks-sidebar`

From the monorepo root:

```bash
./gradlew :projects:ide-plugins:tasks-sidebar:buildPlugin
```

The zip is written to:

`projects/ide-plugins/tasks-sidebar/build/distributions/tasks-sidebar-0.0.1-beta.zip`

Install it in the IDE: **Settings | Plugins | ⚙ | Install Plugin from Disk…**, pick the zip, then restart.
