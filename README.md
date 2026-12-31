
# Dino Walker

<img width=100% height=100% alt="Dino Walker" src="https://github.com/user-attachments/assets/051182f6-e5c6-4579-a8fb-1667e0a6f6f4" />

[![Build](https://github.com/ahin042/dino-terminal-walker/actions/workflows/build.yml/badge.svg?branch=main)](https://github.com/ahin042/dino-terminal-walker/actions/workflows/build.yml)

**English** | [한국어](README.ko.md)

A JetBrains IDE plugin that lets a tiny pixel dinosaur walk back and forth along the top edge of your IDE's bottom
tool windows: Terminal, Run, Debug, CMake and so on
(IntelliJ IDEA, WebStorm, and any IntelliJ-based IDE 2024.2 or newer).

Type `start dino` in the IDE terminal and the dinosaur appears. Type `exit dino` and a meteor takes care of the rest.

## Installation

### Install from a build artifact

```bash
./gradlew buildPlugin
```

Then in your IDE open **Settings → Plugins → ⚙ → Install Plugin from Disk…** and select
`build/distributions/dino-walker-<version>.zip`. This is a dynamic plugin, so a restart is usually not required.

### Try it in a sandbox IDE

```bash
./gradlew runIde
```

Requirements: JDK 21. The Gradle wrapper downloads everything else.

## Usage

| In the IDE terminal | What happens |
|---------------------|---|
| `start dino`        | A dinosaur appears above the bottom tool window and starts walking. |
| `santa dino`        | The same dinosaur, wearing a Santa hat. Type `start dino` to take the hat off. |
| `exit dino`         | The dinosaur stops, a meteor falls, and it blinks three times before disappearing. |
| Click the dino      | It jumps, using the original game's jump physics. Click again in mid-air to double jump. |

<table>
<tr>
<td align="center"><img width="320" alt="start dino" src="docs/images/start-dino.gif" /><br/><code>start dino</code></td>
<td align="center"><img width="320" alt="santa dino" src="docs/images/santa-dino.gif" /><br/><code>santa dino</code></td>
</tr>
<tr>
<td align="center"><img width="320" alt="Click to jump" src="docs/images/jump-dino.gif" /><br/>Click to jump</td>
<td align="center"><img width="320" alt="exit dino" src="docs/images/exit-dino.gif" /><br/><code>exit dino</code></td>
</tr>
</table>

The dinosaur walks on whichever bottom tool window is open and follows you when you switch to another one. With two
of them open side by side, it stands on the one you focused last. It hides while all of them are closed and comes back
when you open one.

## Shell setup fallback

If `start dino` / `exit dino` are not recognized (for example, if you turned off the IDE's shell integration under
**Settings → Tools → Terminal**, or your shell starts up in an unusual way), add the following line to your
`~/.bashrc` or `~/.zshrc`:

```sh
[ -n "$DINO_WALKER_INIT" ] && . "$DINO_WALKER_INIT"
```

It does nothing outside the IDE terminal. `dino start` / `dino santa` / `dino exit` and the Find Action entries
work without this setup.

## Build

```bash
./gradlew buildPlugin    # build/distributions/*.zip
./gradlew verifyPlugin   # IntelliJ Plugin Verifier against IDEA 2024.2.6, IDEA 2026.3, WebStorm 2026.3
```

## Credits / License

- **Plugin code**: MIT License, see [`LICENSE`](LICENSE).
- **Dino sprites** (`src/main/resources/assets/dino_*.png`): cut from the sprite sheet of the
  [Chromium](https://www.chromium.org/) project's offline page (`components/neterror`), licensed under
  **BSD-3-Clause**. Copyright 2015 The Chromium Authors. See [`NOTICE`](NOTICE) for the full notice, which is also
  bundled inside the plugin as `META-INF/NOTICE`.
  The PNG files are distributed unmodified. The Chromium 200% sheet contains a few pixels of the offline page's
  background color (`#F7F7F7`) inside the T-Rex's feet; in the browser they blend into the page background, so the
  plugin renders exactly those pixels as transparent.
- **Meteor sprites** (`src/main/resources/assets/meteor_*.png`): created for this project and distributed under the
  same MIT License as the plugin code.
- **Santa hat** (`src/main/resources/assets/santa_hat*.png`): created for this project and distributed under the same
  MIT License as the plugin code. It is a separate image drawn over the unmodified dino sprites.
- **README animations** (`docs/images/*.gif`): illustrations composed from the sprites above, not IDE screenshots.
  The same licenses apply.
