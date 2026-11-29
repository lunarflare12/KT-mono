<img src="src/main/resources/META-INF/pluginIcon.svg" width="64" alt="Transparent Status Bar [dd]">

# Transparent Status Bar [dd]

**Beta:** this is a beta build. Current version: **0.0.1-beta**.

Makes the IDE status bar transparent and lets it float over the bottom edge of the window. The editor and tool windows keep the full height of the frame and continue underneath the status bar instead of stopping above an opaque strip.

### Features

- Transparent status bar: code and tool window content stay visible under it; nothing is pushed up.
- Visible status bar widgets on the right (for example the caret position, encoding, the read-only lock, the memory indicator or MCP status) get a compact dark rounded background, so they stay readable over any content.
- Flicker-free: the area under the bar is composited synchronously, without a periodic repaint timer.
- Applied automatically to every open project window.

### Settings

None needed: install the plugin and the status bar becomes transparent. Disable the plugin in **Settings | Plugins** to get the standard status bar back.

Source code (Apache-2.0): [github.com/lunarflare12/intellij-plugins-mono](https://github.com/lunarflare12/intellij-plugins-mono).

## Screenshots

![Code under the transparent status bar](docs/screenshots/01-code-under-transparent-status-bar.png)

*Code under the transparent status bar*

![Status bar close-up](docs/screenshots/01b-status-bar-closeup.png)

*Status bar close-up*

## Build and install

Plugin id: `dev.dd.transparent-statusbar`

From the monorepo root:

```bash
./gradlew :projects:ide-plugins:transparent-statusbar:buildPlugin
```

The zip is written to:

`projects/ide-plugins/transparent-statusbar/build/distributions/transparent-statusbar-0.0.1-beta.zip`

Install it in the IDE: **Settings | Plugins | ⚙ | Install Plugin from Disk…**, pick the zip, then restart.
