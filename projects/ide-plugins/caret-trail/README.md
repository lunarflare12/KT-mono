<img src="src/main/resources/META-INF/pluginIcon.svg" width="64" alt="Caret Trail [dd]">

# Caret Trail [dd]

**Beta:** this is a beta build. Current version: **0.0.1-beta**.

An animated editor caret in the spirit of Neovide. When the caret jumps, it stretches between the old and the new position and catches up with a spring motion: the leading corners move fast and the trailing corners lag behind, so your eye can follow where the caret went after Go to Line, search, navigation or a mouse click.

### Features

- Spring-based trail for every caret jump, with a separate, shorter animation for 1–2 character moves while typing.
- Adjustable animation length, trail size, trail opacity, short-move opacity and caret width.
- Optional effects, all off by default: **sparks** (a particle burst on long jumps, with count, minimum jump in lines and lifetime), **glow** around the head (opacity and radius), **blur** for soft trail edges and an **extra head** that travels along the trail.
- Uses the theme caret colour by default.
- Changes apply live, without restarting the IDE.
- Only the area covered by the trail is repainted, so typing stays light on CPU and scrolling is not affected. The status bar is not affected.

### Settings

- **Settings | Appearance & Behavior | Appearance | Cursor Trail**, or **Tools | Cursor Trail...**
- Settings are stored in `~/.config/dd-caret-trail/config.yaml` and can also be edited by hand.

Source code (Apache-2.0): [github.com/lunarflare12/intellij-plugins-mono](https://github.com/lunarflare12/intellij-plugins-mono).

## Screenshots

![Trail on a diagonal jump](docs/screenshots/01-trail-diagonal-jump.png)

*Trail on a diagonal jump*

![Trail on a long vertical jump](docs/screenshots/02-trail-long-vertical-jump.png)

*Trail on a long vertical jump*

![Cursor Trail settings](docs/screenshots/03-cursor-trail-settings.png)

*Cursor Trail settings*

![Caret trail animation](docs/screenshots/trail.gif)

*Caret trail animation*

## Build and install

Plugin id: `dev.dd.caret-trail`

From the monorepo root:

```bash
./gradlew :projects:ide-plugins:caret-trail:buildPlugin
```

The zip is written to:

`projects/ide-plugins/caret-trail/build/distributions/caret-trail-0.0.1-beta.zip`

Install it in the IDE: **Settings | Plugins | ⚙ | Install Plugin from Disk…**, pick the zip, then restart.
