<div align="center">

# JetBrains Liquid

**Background-only transparency for JetBrains IDEs (IntelliJ platform 263) on Linux/Wayland.**

[![Platform](https://img.shields.io/badge/platform-Linux%20%2F%20Wayland-333333?style=flat-square)](#compatibility)
[![IntelliJ Platform](https://img.shields.io/badge/IntelliJ%20Platform-263.7307-000000?style=flat-square)](#compatibility)
[![License](https://img.shields.io/badge/license-MIT-blue?style=flat-square)](LICENSE)

Theme-aware surfaces · Solid foregrounds · Opaque popups and dialogs · Reversible installation

</div>

JetBrains Liquid lets the desktop show through the IDE's window surfaces: the frame, islands, tool windows, editor background, tab strip and status bar. Text, icons, selections, the caret row, banners, balloons, popups, menus and dialogs stay opaque. The whole window shares one 50% base taken from the theme, as in [claude-desktop-liquid](https://github.com/adenanteng/claude-desktop-liquid), chatgpt-liquid and [antigravity-liquid](https://github.com/adenanteng/antigravity-liquid). Blur and refraction come from the compositor ([hyprglass-liquid](https://github.com/adenanteng/hyprglass-liquid)).

JetBrains IDEs are Java Swing on the JetBrains Runtime (JBR), not Electron. The Electron approach (patched ASAR copy plus guarded launcher) does not carry over. Liquid is an ordinary **IDE plugin** instead: the installed IDEs are never modified, no launcher is needed, and removing the plugin restores the stock look.

This is an independent visual customization, not a JetBrains release.

## Verdict: feasible on Wayland (WLToolkit), not on XWayland

| Question | Answer | Evidence |
| --- | --- | --- |
| Toolkit under Hyprland | **Native Wayland (WLToolkit)**, Vulkan pipeline | The IDEs ship `-Dawt.toolkit.name=auto -Dsun.java2d.vulkan=true`. Live trial: `sun.awt.wl.WLToolkit`, `WLVKGraphicsConfig[B8G8R8A8_UNORM, Intel Arc (MTL)]`. Hyprland reports `xwayland: false` for `jetbrains-pycharm`. |
| Per-pixel alpha on WLToolkit | **Yes** | `PERPIXEL_TRANSLUCENT=true` for both pipelines. `WAYLAND_DEBUG=1` shows Vulkan dmabufs created as `875713089` = `AR24` (ARGB8888), shared-memory buffers as format `0` (ARGB8888), and no `set_opaque_region`. A probe window composited its alpha-0 area to exactly the desktop pixels and its 50% white area to a 50/50 blend. |
| Per-pixel alpha on XWayland | API yes, late switch no | `XToolkit` reports `PERPIXEL_TRANSLUCENT=true` and gives *new* translucent frames an ARGB visual. The visual is fixed when the peer is created, and the IDE frame already exists when a plugin runs, so the plugin stays inactive there (verified: it logs `inactive: toolkit sun.awt.X11.XToolkit`). |
| Is the main frame undecorated? | **Yes** on WLToolkit (and not required) | `IdeFrameImpl.show()` calls `setUndecorated(true)` when the custom Linux header is active (live: `undecorated=true`). For decorated frames, `Frame.setBackground(alpha)` throws `The frame is decorated`, but `Window.setBackground` can be reached because the IDE launcher opens `java.awt` to plugins (`--add-opens=java.desktop/java.awt=ALL-UNNAMED`). That path was verified on a decorated probe frame. |
| Plugin instead of jar patches | **Yes**, public hooks plus a few impl classes | See [How it works](#how-it-works). Nothing in the IDE folders is changed. |

**Partial points / limits.** These stay solid by design or are not handled:
- the Islands **project-color gradient** in the title bar and left stripe (an image/gradient accent; turn it off under *Settings › Appearance & Behavior › Appearance › Use project colors in main toolbar*);
- the 1 px island outlines (strokes);
- JCEF views (*What's New*, Markdown preview, web tool windows);
- the caret-row band in editors.

JBR's Wayland peer always throws `UnsupportedOperationException: Transparent windows are not supported` from `WLWindowPeer.setOpaque(false)`. That is harmless: AWT updates its own state before calling the peer, and the peer's buffers are ARGB anyway.

## How it works

1. **Frame.** On `WINDOW_OPENED`/`WINDOW_ACTIVATED` of each `IdeFrame`, the frame background becomes `#00000000`, which makes the window non-opaque. If the IDE later sets an opaque frame background, the plugin re-asserts alpha 0 afterwards.
2. **Leave the per-window BufferStrategy.** JBR's `BufferStrategyPaintManager` keeps painting non-opaque windows through a `BltSubRegionBufferStrategy` whose back buffer was allocated while the frame was still opaque. Every pixel came out solid (measured: exactly `#191A1C`, sd 0, everywhere). `rootPane.setDoubleBuffered(false)` removes the frame from that path (`fetchRoot` requires a double-buffered root), after which alpha reaches the surface.
3. **One tint, never compounded.** A bottom layer in the layered pane (`GlassBase`, below `FRAME_CONTENT_LAYER`) fills every repainted area with the tint using `AlphaComposite.Src`. Src *replaces* pixels, so nested panels cannot stack 50% on 50%, and areas nothing else paints never keep stale pixels or alpha 0. Before this layer existed, an inactive frame showed a fully clear tool-window stripe.
4. **Structural fills become glass.** A global component-graphics transform (`JBSwingUtilities.addGlobalCGTransform`, the platform hook behind *Set Background Image*) wraps the `Graphics` of components inside glass frames. A fill whose paint is one of the theme's opaque **structural colors** becomes a Src fill with the tint. All other fills, text, icons, images and gradients pass through. These components route painting through the hook: editor, gutter, `TextEditorComponent`, `ToolbarFrameHeader`/`MainToolbar`, `IdeStatusBarImpl`, tool-window stripes, `JBPanel`, `JBViewport`, `Tree`, `JBList`, `JBTable`, `JBTabsImpl`, `ActionToolbarImpl`, splitter dividers, and the terminal. Editors use a narrower set (their own background only), so the caret row, selection and highlights stay solid.
5. **Plain panels.** Opaque components outside the hook whose background is structural are switched to non-opaque. New components are handled as they are added.

**Scope.** Only content of `IdeFrame` root panes, inside the layered pane below `POPUP_LAYER`, is affected. Popups, menus and dialogs are separate Wayland surfaces with their own root panes, so they are never touched. Lightweight popups and the glass pane are excluded explicitly.

**Why not a theme.** A UI theme with transparent keys cannot be scoped to the main window. In Islands Dark, `Popup.background` = `PopupMenu.background` = `MainWindow.background` = `#26282C`, and `Panel`/`List`/`Tree`/`OptionPane.background` = `#191A1C`. Transparent keys would hollow out popups and dialogs, which are opaque windows. The structural set is read from those keys at runtime, plus the editor scheme's background and gutter, so it follows light, dark and custom themes. The tint is `Panel.background` at 50%.

### Components that paint their own background regardless of `setOpaque(false)`

Measured on a live 263.7307 frame (component dump plus bytecode of the paint methods):

| Component | Why `setOpaque(false)` is not enough | Handled by |
| --- | --- | --- |
| `EditorComponentImpl`, `EditorGutterComponentImpl` | fill the editor/gutter background (and caret row) from the color scheme in `paint` | transform (editor scope) |
| `EditorsSplitters` | `paintComponent` paints through `IdeBackgroundUtil.withFrameBackground` | sweep + base layer |
| `ToolbarFrameHeader`, `MainToolbar` | non-opaque but `fillRect` with `mainToolbarBackground` | transform |
| `XNextIslandHolder` (Islands) | overrides `isOpaque()`, so it cannot be switched off | its content (viewport, tree) refills with Src tint; measured 0.50 |
| `IdeStatusBarImpl`, `ToolWindowLeftToolbar`/`RightToolbar`, `StripeV2`, `InternalDecoratorImpl`, `JBViewport`/`JBScrollPane` | opaque with structural colors | transform + sweep |
| `IslandsGradientPainter` | draws a cached gradient image (project color) | left solid (accent) |
| JCEF browser components | web content | left solid |

## Rendering cost and glitches

- **Pipeline.** Vulkan (`WLVKGraphicsConfig`). JBR allocates its own dmabufs (`zwp_linux_buffer_params_v1`, `AR24`) instead of a VkSwapchain. For non-opaque windows `WLWindowPeer.updateWindow()` is only `commitToServer()`: there is no full-window software upload as with classic X11/Windows translucency.
- **Paint time.** With the plugin, the trial frame paints without the per-window back buffer. Scrolling `long.py` 300 × 3 lines with synchronous `paintDirtyRegions`: **3.4–3.9 ms/step with glass** versus 3.9–7.5 ms/step without (fresh IDE, JIT warming). There is no measurable regression on the Swing side. GPU and compositor cost (Hyprglass blur over a large window) is not part of this number.
- **Scrolling and blitting.** After 40 scroll steps, a capture compared with a forced full repaint differed in **13 of 1.4 M pixels** (likely the caret blink): no trails or stale blits. Only editor scrolling was diffed this way; tool-window and tree repaints were checked by eye and with the opacity maps.
- **Flicker.** None observed in captures. JBR commits the Wayland surface after Swing has painted.
- **Glitches found and fixed:** the opaque back buffer (step 2 above), a tool-window stripe left fully clear on an inactive frame (step 3), and the IDE re-setting an opaque frame background (step 1).

## Fallbacks if you don't want a plugin

| Option | How | Trade-off |
| --- | --- | --- |
| (a) Compositor opacity | a Hyprland window rule with the `opacity` effect matching `^jetbrains-` (not applied or tested here; check the Lua rule syntax for your Hyprland version) | No code, works on XWayland too. It multiplies the **whole** window: text, icons, popups and dialogs (same app id) fade with the background. Not background-only. |
| (b) Fake glass | *Settings › Appearance & Behavior › Appearance › Background Image…* with a pre-blurred copy of the wallpaper | Text stays crisp and it works everywhere. It is static: it doesn't follow windows behind it, workspace switches or wallpaper changes, and has no live blur or refraction. The image is drawn over fills at the chosen opacity. Don't combine it with Liquid: inside glass frames Liquid's transform wraps the same fills. |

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

Alternatively, use *Settings › Plugins › ⚙ › Install Plugin from Disk…* with `dist/jetbrains-liquid-0.1.0.zip`.

**Options** (*Help › Edit Custom VM Options…*):

```text
-Djetbrains.liquid.alpha=0.5      # base opacity, 0.0–1.0
-Djetbrains.liquid.enabled=false  # keep the plugin installed but inactive
```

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

| Check (PyCharm 263.7307.351, Islands Dark) | Result |
| --- | --- |
| Project tree, editor gutter, editor background, tab strip, status bar | opacity 0.50–0.54 |
| Text, selected tab and tree row, caret row, notification banner, balloons | 1.00 |
| List popup (heavyweight) / non-modal dialog | 1.00 / 1.00 (sampled inside their bounds) |
| Over 8 px black/white stripes | stripes averaged by Hyprglass blur (sd ≈ 4) |
| Theme switch to Islands Light and back (Islands Darcula) | tint recomputed; structural areas 0.50 in both |
| GoLand 263.7307.354, code editor open | tree 0.50, gutter 0.53, tab strip 0.50, status bar 0.51 |
| `-Dawt.toolkit.name=XToolkit` | plugin inactive, IDE unchanged on XWayland |

**Not validated live:** CLion, DataGrip, PhpStorm, WebStorm; HiDPI or fractional scaling; multiple monitors; the software pipeline (`-Dsun.java2d.vulkan=false`) inside the IDE (only the standalone probe: ARGB `wl_shm`); full-screen and maximize transitions; Settings and diff windows as separate frames; long sessions; the owner's real profile and plugins.

## Tools (development only, not shipped)

`tools/` holds what produced the evidence above:
- `TranslucencyProbe.java`: standalone JBR window in `undecorated`, `decorated` and `late` modes;
- `Backdrop.java` and `capture.sh`: a backdrop placed exactly behind the trial IDE, plus capture;
- `alpha.py`: the black/white opacity map;
- `trial.sh` / `stop-trial.sh`: throwaway IDE runs;
- `probe-plugin/` with `build-probe.sh` and `act.sh`: a dev-only plugin for the trial IDE that dumps component structure and theme keys (classes, opacity, colors; no text) and runs the live checks (popup, dialog, scroll, bench, theme switch).

Never install the probe into a real IDE profile, and never commit captures.
