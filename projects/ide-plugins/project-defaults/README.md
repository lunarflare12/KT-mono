<img src="src/main/resources/META-INF/pluginIcon.svg" width="64" alt="Project Defaults">

# Project Defaults

**Beta:** this is a beta build. Current version: **0.0.3-beta**.

Applies a swappable **Project Template** when a project is opened: tool window layout, the More Tool Windows (⋮) button side, stripe-button visibility, and toolbar actions.

- Templates live in `~/.config/project-defaults/templates/*.yaml` — no layout positions are hardcoded in the plugin.
- One template is marked as default and is applied on every project open, except paths listed in the exclusion list (also in the config, not in code).
- **Settings | Tools | Project Templates**: list, create, capture from the current project, duplicate, rename, delete, set default.
- Actions to apply the default template to the current project or to all open projects (also under **Tools | Project Templates**).

## Screenshots

![Tool window layout](docs/screenshots/01-tool-window-layout.png)

*Tool window layout*

![Project Templates settings](docs/screenshots/02-project-templates-settings.png)

*Project Templates settings*

![Tools menu templates](docs/screenshots/03-tools-menu-templates.png)

*Tools menu templates*

## Build and install

Plugin id: `local.dd.project.defaults`

From the monorepo root:

```bash
./gradlew :projects:ide-plugins:project-defaults:buildPlugin
```

The zip is written to:

`projects/ide-plugins/project-defaults/build/distributions/project-defaults-0.0.3-beta.zip`

Install it in the IDE: **Settings | Plugins | ⚙ | Install Plugin from Disk…**, pick the zip, then restart.
