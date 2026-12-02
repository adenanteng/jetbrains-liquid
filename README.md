<div align="center">

# JetBrains Liquid

**Background-only transparency for JetBrains IDEs (IntelliJ platform 263) on Linux/Wayland.**

[![Platform](https://img.shields.io/badge/platform-Linux%20%2F%20Wayland-333333?style=flat-square)](#compatibility)
[![IntelliJ Platform](https://img.shields.io/badge/IntelliJ%20Platform-263.7307-000000?style=flat-square)](#compatibility)
[![License](https://img.shields.io/badge/license-MIT-blue?style=flat-square)](LICENSE)

Theme-aware surfaces · Solid foregrounds · Opaque popups and dialogs · Reversible installation

</div>

JetBrains Liquid lets the desktop show through the IDE's window surfaces: the frame, islands, tool windows, editor background, tab strip and status bar. Colored surfaces (editor banners, the active-line band) become translucent in their own color, and borders become a soft rim. Text, icons, selections, balloons, popups, menus and dialogs stay opaque. The whole window shares one 50% base taken from the theme, as in [claude-desktop-liquid](https://github.com/adenanteng/claude-desktop-liquid), chatgpt-liquid and [antigravity-liquid](https://github.com/adenanteng/antigravity-liquid). Blur and refraction come from the compositor ([hyprglass-liquid](https://github.com/adenanteng/hyprglass-liquid)).

JetBrains IDEs are Java Swing on the JetBrains Runtime (JBR), not Electron. The Electron approach (patched ASAR copy plus guarded launcher) does not carry over. Liquid is an ordinary **IDE plugin** instead: the installed IDEs are never modified, no launcher is needed, and removing the plugin restores the stock look.

This is an independent visual customization, not a JetBrains release.

## See it in action

<p align="center">
  <img src="assets/jetbrains.webp" alt="PyCharm with JetBrains Liquid: the editor, project tree and toolbars are translucent while code stays crisp" width="100%">
</p>

<p align="center">
  <img src="assets/jetbrains-demo.webp" alt="Moving the PyCharm window over a live video wallpaper; the wallpaper shows through every IDE surface" width="100%">
</p>

<p align="center"><sub>PyCharm 2026.3 (platform 263.7307), default dark theme, native Wayland, Hyprland 0.57 with <a href="https://github.com/adenanteng/hyprglass-liquid">hyprglass-liquid</a> over a live video wallpaper. <a href="assets/jetbrains-demo.mp4">Full-quality MP4</a>. Recorded with a throwaway IDE profile.</sub></p>

## Verdict: feasible on Wayland (WLToolkit), not on XWayland

| Question | Answer | Evidence |
| --- | --- | --- |
| Toolkit under Hyprland | **Native Wayland (WLToolkit)**, Vulkan pipeline | The IDEs ship `-Dawt.toolkit.name=auto -Dsun.java2d.vulkan=true`. Live trial: `sun.awt.wl.WLToolkit`, `WLVKGraphicsConfig[B8G8R8A8_UNORM, Intel Arc (MTL)]`. Hyprland reports `xwayland: false` for `jetbrains-pycharm`. |
| Per-pixel alpha on WLToolkit | **Yes** | `PERPIXEL_TRANSLUCENT=true` for both pipelines. `WAYLAND_DEBUG=1` shows Vulkan dmabufs created as `875713089` = `AR24` (ARGB8888), shared-memory buffers as format `0` (ARGB8888), and no `set_opaque_region`. A probe window composited its alpha-0 area to exactly the desktop pixels and its 50% white area to a 50/50 blend. |
| Per-pixel alpha on XWayland | API yes, late switch no | `XToolkit` reports `PERPIXEL_TRANSLUCENT=true` and gives *new* translucent frames an ARGB visual. The visual is fixed when the peer is created, and the IDE frame already exists when a plugin runs, so the plugin stays inactive there (verified: it logs `inactive: toolkit sun.awt.X11.XToolkit`). |
| Is the main frame undecorated? | **Yes** on WLToolkit (and not required) | `IdeFrameImpl.show()` calls `setUndecorated(true)` when the custom Linux header is active (live: `undecorated=true`). For decorated frames, `Frame.setBackground(alpha)` throws `The frame is decorated`, but `Window.setBackground` can be reached because the IDE launcher opens `java.awt` to plugins (`--add-opens=java.desktop/java.awt=ALL-UNNAMED`). That path was verified on a decorated probe frame. |
| Plugin instead of jar patches | **Yes**, public hooks plus a few impl classes | See [How it works](#how-it-works). Nothing in the IDE folders is changed. |

**Limits.** These stay solid by design or are not handled:
- text, icons, inlay hints, selections and search/highlight bands;
- JCEF views (*What's New*, Markdown preview, web tool windows), which paint their own web content.

The Islands project-color gradient is switched off in glass sessions (see step 6 below), so a configured *Background Image* is not shown in glass frames either.

JBR's Wayland peer always throws `UnsupportedOperationException: Transparent windows are not supported` from `WLWindowPeer.setOpaque(false)`. That is harmless: AWT updates its own state before calling the peer, and the peer's buffers are ARGB anyway.

## How it works

1. **Frame.** On `WINDOW_OPENED`/`WINDOW_ACTIVATED` of each `IdeFrame`, the frame background becomes `#00000000`, which makes the window non-opaque. If the IDE later sets an opaque frame background, the plugin re-asserts alpha 0 afterwards.
2. **Leave the per-window BufferStrategy.** JBR's `BufferStrategyPaintManager` keeps painting non-opaque windows through a `BltSubRegionBufferStrategy` whose back buffer was allocated while the frame was still opaque. Every pixel came out solid (measured: exactly `#191A1C`, sd 0, everywhere). `rootPane.setDoubleBuffered(false)` removes the frame from that path (`fetchRoot` requires a double-buffered root), after which alpha reaches the surface.
3. **One tint, never compounded.** A bottom layer in the layered pane (`GlassBase`, below `FRAME_CONTENT_LAYER`) fills every repainted area with the tint using `AlphaComposite.Src`. Src *replaces* pixels, so nested panels cannot stack 50% on 50%, and areas nothing else paints never keep stale pixels or alpha 0. Before this layer existed, an inactive frame showed a fully clear tool-window stripe.
4. **Fill and line rules.** A global component-graphics transform (`JBSwingUtilities.addGlobalCGTransform`, the platform hook behind *Set Background Image*) wraps the `Graphics` of components inside glass frames. Fill and line rules are read from theme keys at runtime:
   - **Structural fills** (window, islands, tool windows, header, status bar, editor background) become a Src fill with the tint.
   - **Colored surfaces** (`Banner.*Background`) become a Src fill in their own color at base opacity.
   - **Borders and separators** (`Island.borderColor`, `Borders.*`, `Separator.separatorColor`, tool-window and tab borders) become a soft rim: white at 10% on dark themes, black on light. This applies whether they are stroked, painted as 1–2 px fills (`CustomLineBorder`), or painted as filled rings (`RectanglePainter2D.DRAW`). Banner outlines keep their own color at base opacity.
   - **Editors** (editor and gutter) use their own scope: only their background becomes the tint and the **caret row** (`CARET_ROW_COLOR`) becomes translucent in its own color, so selection and highlight bands stay solid. Editors nested in an already-wrapped `TextEditorComponent` are re-scoped.
   - Everything else (other fills, text, icons, images, gradients, custom composites) passes through.

   These components route painting through the hook: editor, gutter, `TextEditorComponent`, `ToolbarFrameHeader`/`MainToolbar`, `IdeStatusBarImpl`, tool-window stripes, `JBPanel`, `JBViewport`, `Tree`, `JBList`, `JBTable`, `JBTabsImpl`, `ActionToolbarImpl`, splitter dividers, and the terminal.
5. **Plain panels and the editor area.** Opaque components outside the hook whose background is structural are switched to non-opaque, and new components are handled as they are added. The Islands `BorderPainter` of `EditorsSplitters` fills the empty editor through that component's raw Graphics, so it is wrapped (`GlassBorderPainter`) to paint through the glass rules.
6. **No project-color gradient.** Islands' gradient mode paints an opaque project-color gradient (`IslandsGradientPainter`) over the title bar and left stripe. It also hands `EditorsSplitters` and island holders the raw Graphics, bypassing the transform. Islands turns that mode off whenever a frame background image is configured (`isBackgroundImageSet`, which also reads the system property `idea.background.frame`). The plugin sets that property to `,0` for the running session only, which counts as set but loads and paints nothing, and only if you haven't set it yourself. It then clears the frame's background painters and marks glass painting `NO_BACKGROUND`. No setting is changed or persisted.

**Scope.** Only content of `IdeFrame` root panes, inside the layered pane below `POPUP_LAYER`, is affected. Popups, menus and dialogs are separate Wayland surfaces with their own root panes, so they are never touched. Lightweight popups and the glass pane are excluded explicitly.

**Why not a theme.** A UI theme with transparent keys cannot be scoped to the main window. In Islands Dark, `Popup.background` = `PopupMenu.background` = `MainWindow.background` = `#26282C`, and `Panel`/`List`/`Tree`/`OptionPane.background` = `#191A1C`. Transparent keys would hollow out popups and dialogs, which are opaque windows. The structural set is read from those keys at runtime, plus the editor scheme's background and gutter, so it follows light, dark and custom themes. The tint is `Panel.background` at 50%.

### Components that paint their own background regardless of `setOpaque(false)`

Measured on a live 263.7307 frame (component dump plus bytecode of the paint methods):

| Component | Why `setOpaque(false)` is not enough | Handled by |
| --- | --- | --- |
| `EditorComponentImpl`, `EditorGutterComponentImpl` | fill the editor/gutter background (and caret row) from the color scheme in `paint` | transform (editor scope) |
| `EditorsSplitters` | its Islands `BorderPainter` fills the empty editor through the raw Graphics | `GlassBorderPainter` wrapper |
| `ToolbarFrameHeader`, `MainToolbar` | non-opaque but `fillRect` with `mainToolbarBackground` | transform |
| `XNextIslandHolder` (Islands) | overrides `isOpaque()`, so it cannot be switched off | its content (viewport, tree) refills with Src tint; measured 0.50 |
| `IdeStatusBarImpl`, `ToolWindowLeftToolbar`/`RightToolbar`, `StripeV2`, `InternalDecoratorImpl`, `JBViewport`/`JBScrollPane` | opaque with structural colors | transform + sweep |
| `IslandsGradientPainter` | draws a cached gradient image (project color) after background fills | gradient mode off, painters cleared |
| Islands banner wrapper | outlines with `RectanglePainter2D.DRAW` (a filled ring) | line rule (outline detection) |
| JCEF browser components | web content | left solid |

## Rendering cost and glitches

- **Pipeline.** Vulkan (`WLVKGraphicsConfig`). JBR allocates its own dmabufs (`zwp_linux_buffer_params_v1`, `AR24`) instead of a VkSwapchain. For non-opaque windows `WLWindowPeer.updateWindow()` is only `commitToServer()`: there is no full-window software upload as with classic X11/Windows translucency.
- **Paint time.** With the plugin, the trial frame paints without the per-window back buffer. Scrolling `long.py` 300 × 3 lines with synchronous `paintDirtyRegions`: **3.4–3.9 ms/step with glass** versus 3.9–7.5 ms/step without (fresh IDE, JIT warming). There is no measurable regression on the Swing side. GPU and compositor cost (Hyprglass blur over a large window) is not part of this number.
- **Scrolling and blitting.** After 40 scroll steps, a capture compared with a forced full repaint differed in **30 of 1.33 M pixels** (likely the caret blink), so there are no trails, stale blits, or build-up of the SrcOver rim lines. The left 70 px were excluded: there Hyprglass blur samples desktop pixels outside the test backdrop, which also shows up as a fake "opaque" left-edge band in the opacity maps. Only editor scrolling was diffed this way; tool-window and tree repaints were checked by eye and with the opacity maps.
- **Flicker.**
  - **Typing:** zero-latency typing (`ImmediatePainter`, registry `editor.zero.latency.rendering`) draws each typed character at once into an opaque `VolatileImage` filled with the editor background, through a raw Graphics outside the glass rules. On a glass editor that flashes a solid block per keystroke until the normal repaint covers it. The plugin sets the system property `editor.zero.latency.rendering=false` for the session. Registry values fall back to system properties when you haven't stored one, so your registry is unchanged (verified: the value reads `false`). If you stored `true` yourself, it wins and the log says so. Typing latency is then regular Swing repaint latency.
  - **Otherwise:** none observed in captures. JBR commits the Wayland surface after Swing has painted.
- **Glitches found and fixed:**
  - the opaque back buffer (step 2 above);
  - a tool-window stripe left fully clear on an inactive frame (step 3);
  - the IDE re-setting an opaque frame background (step 1);
  - the project gradient and an opaque empty editor (steps 5–6);
  - a solid caret row caused by the editor inheriting its parent's rules (step 4).

## Fallbacks if you don't want a plugin

| Option | How | Trade-off |
| --- | --- | --- |
| (a) Compositor opacity | a Hyprland window rule with the `opacity` effect matching `^jetbrains-` (not applied or tested here; check the Lua rule syntax for your Hyprland version) | No code, works on XWayland too. It multiplies the **whole** window: text, icons, popups and dialogs (same app id) fade with the background. Not background-only. |
| (b) Fake glass | *Settings › Appearance & Behavior › Appearance › Background Image…* with a pre-blurred copy of the wallpaper | Text stays crisp and it works everywhere. It is static: it doesn't follow windows behind it, workspace switches or wallpaper changes, and has no live blur or refraction. The image is drawn over fills at the chosen opacity. It can't be combined with Liquid: glass frames clear the background painters. |

## Compatibility

| Component | Validated baseline |
| --- | --- |
| IDEs (Toolbox) | PyCharm 2026.3.0.2 (263.7307.351) and GoLand 2026.3.0.1 (263.7307.354) live. CLion, DataGrip, PhpStorm and WebStorm are 263.7307.x builds with the same platform; the plugin is expected to load there but they were not launched. |
| Runtime | JBR 25.0.4.1 (635.79), WLToolkit, Vulkan |
| Session | Hyprland 0.57.2 (Lua config) + Hyprglass 1.1.1-optical-rim, Manjaro, Intel Arc (Meteor Lake), 1920×1200 at scale 1 |
| Not supported | Android Studio (platform 253 / JDK 21: outside `since-build`), XWayland/X11 (`-Dawt.toolkit.name=XToolkit`) |

`plugin.xml` pins `since-build="263.7307"` / `until-build="263.*"`. On a platform update, re-read the components above, rerun the checks and validate a live window before widening the range.

## Installation

Prerequisites: an installed 263 IDE (its bundled JBR compiles the plugin), Python 3, `zip`/`unzip`.

```bash
./build.sh          # compiles against ~/.local/share/JetBrains/Toolbox/apps/pycharm by default
python3 install.py  # or: python3 install.py --only pycharm,goland
```

`install.py` copies the plugin to `~/.local/share/JetBrains/<Product><Version>/jetbrains-liquid` for every installed 263 IDE. It records each copy (with SHA-256) in `~/.local/share/jetbrains-liquid/install-state.json`. It refuses to overwrite a plugin directory it did not install, or one that was changed since. Quit each IDE completely (*File › Exit*) and start it again.

Alternatively, use *Settings › Plugins › ⚙ › Install Plugin from Disk…* with `dist/jetbrains-liquid-0.2.1.zip`.

**Options** (*Help › Edit Custom VM Options…*):

```text
-Djetbrains.liquid.alpha=0.5      # base opacity, 0.0–1.0 (also used for banners and the caret row)
-Djetbrains.liquid.rim=0.10       # border rim opacity, 0 hides borders
-Djetbrains.liquid.enabled=false  # keep the plugin installed but inactive
```

### "Cannot update plugin. Choose where it was installed from"

IntelliJ 263 asks for an update source for every non-bundled plugin (`PluginUtils.isUpdateable` = `!isBundled()`). A plugin installed from disk has none, so Liquid (like Air in GoLand before Liquid existed) shows this notice in *Settings › Plugins*. It applies only to Liquid itself; updates and installs of other plugins are unaffected, and you can ignore or dismiss it. Liquid doesn't touch `pluginUpdateSources.xml` or the repository list. *Manage Plugin Repositories* lists only *custom* repositories, so it's empty by default; JetBrains Marketplace is built in and not listed there. 2026.3 also has no separate Marketplace tab: *Search all plugins* searches the Marketplace.

## Rollback

```bash
python3 rollback.py
```

This removes exactly the recorded copies and refuses to delete one whose jar changed after installation. Restart the IDEs afterwards. *Settings › Plugins › JetBrains Liquid › Uninstall* works too. Your IDE settings, projects and the Toolbox installs are never touched.

## Testing

```bash
./check.sh
```

The check covers:
- **`CheckGlass`** (headless, on an ARGB image): one tint however many nested structural fills, Src over stale pixels, opaque selection/text, gradient and custom-composite passthrough, `clearRect`, `Graphics.create()`, the editor scope (caret row stays solid), and the base layer.
- **`check-install.py`** (disposable fake Toolbox and data home): it installs only into 263 IDEs; it refuses foreign or edited plugin directories; and rollback removes only its own copy and state.

### Live validation (what was actually checked)

All live runs used a throwaway config/system/plugins/log directory (`tools/trial.sh`) and a throwaway two-file project. The owner's IDE configs and projects were not used, and installed IDE folders were not modified. The window was captured over a known backdrop window (`tools/capture.sh`, Hyprland Lua dispatchers + `grim`). Effective opacity was computed from black/white backdrop pairs as `1 − (white − black)/255` (`tools/alpha.py`).

| Check (PyCharm 263.7307.351, Islands Dark, v0.2.0) | Result |
| --- | --- |
| Title bar (project gradient formerly 1.00 on the left) | 0.54 |
| Project tree, editor gutter, editor background, empty editor, tab strip, status bar | 0.50–0.53 |
| Active line (caret row) in editor and gutter | 0.50 (its own color, slightly lighter than the base) |
| Editor banner and its outline | 0.50 / 0.50 |
| Island outlines, separators | soft rim over the glass |
| Text, selected tab and tree row, balloons | 1.00 |
| List popup (heavyweight) / non-modal dialog | 1.00 / 1.00 (sampled inside their bounds) |
| Over 8 px black/white stripes | stripes averaged by Hyprglass blur (sd ≈ 4) |
| Theme switch to Islands Light and back (Islands Darcula) | tint recomputed; structural areas 0.50 in both |
| GoLand 263.7307.354, code editor open (v0.1.0) | tree 0.50, gutter 0.53, tab strip 0.50, status bar 0.51 |
| `-Dawt.toolkit.name=XToolkit` | plugin inactive, IDE unchanged on XWayland |

**Not validated live:** CLion, DataGrip, PhpStorm, WebStorm; HiDPI or fractional scaling; multiple monitors; the software pipeline (`-Dsun.java2d.vulkan=false`) inside the IDE (only the standalone probe: ARGB `wl_shm`); full-screen and maximize transitions; Settings and diff windows as separate frames; long sessions. v0.2.0 is installed in the owner's six 263 IDEs, but no capture of those real profiles was taken.

## Tools (development only, not shipped)

`tools/` holds what produced the evidence above:
- `TranslucencyProbe.java`: standalone JBR window in `undecorated`, `decorated` and `late` modes;
- `Backdrop.java` and `capture.sh`: a backdrop placed exactly behind the trial IDE, plus capture;
- `alpha.py`: the black/white opacity map;
- `trial.sh` / `stop-trial.sh`: throwaway IDE runs;
- `probe-plugin/` with `build-probe.sh` and `act.sh`: a dev-only plugin for the trial IDE that dumps component structure and theme keys (classes, opacity, colors; no text) and runs the live checks (popup, dialog, scroll, bench, theme switch).

Never install the probe into a real IDE profile, and never commit captures.
