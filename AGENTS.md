# Agent entry point: JetBrains Liquid

Read [README.md](README.md) before maintaining this plugin, then `plugin/src/**` (`LiquidGlass`, `GlassGraphics`, `GlassBase`, `Palette`), `plugin/resources/META-INF/plugin.xml`, `build.sh`, `install.py`, `rollback.py`, and the checks. The sibling antigravity-liquid and claude-desktop-liquid projects define the house rules this follows.

## Non-negotiable behavior

- Background-only transparency: one uniform base (theme `Panel.background` at 50%) under the whole project frame, no project-color gradient. Banners and the active line are translucent in their own color, and borders are a soft rim. Solid text, icons, selections, highlights, balloons, popups, menus and dialogs. Blur belongs to Hyprglass.
- Never modify the installed IDEs (`~/.local/share/JetBrains/Toolbox/apps/**`) or patch platform jars. Ship a plugin; install only into the per-user plugin dir via `install.py`, which records SHA-256 hashes so `rollback.py` removes exactly that.
- Keep all four mechanisms in step; each one alone leaves solid or broken areas:
  1. the frame non-opaque, plus the re-assert listener;
  2. the root pane out of the per-window BufferStrategy (`setDoubleBuffered(false)`), since that back buffer drops alpha;
  3. the `GlassBase` Src tint layer;
  4. the CG transform (`GlassGraphics`) and the sweep.
- Scope: only content of `IdeFrame` root panes below `POPUP_LAYER`. Never change theme keys globally: popups and dialogs share them.
- Rewrite only opaque, solid `Color` paints under plain SrcOver, and only for colors with a fill or line rule in `Palette`. Gradients, images, custom composites and text pass through.
- Keep the Islands gradient mode off (session property `idea.background.frame=,0`, set only if unset). While it is on, Islands bypasses the transform (raw Graphics in `EditorsSplitters`/island holders) and paints an opaque gradient.
- WLToolkit only. Stay inactive on other toolkits rather than half-working.
- Keep zero-latency typing off for the session (system property `editor.zero.latency.rendering=false`, set only if unset): its opaque immediate painting flashes on glass.
- `tools/trial.sh` must take the VM-options variable from the IDE's own launcher (WebStorm reads `WEBIDE_VM_OPTIONS`) and verify the JVM runs on the trial config. A wrong name silently opens the owner's real profile (happened once with WebStorm on 2026-12-01).
- Live probes run only in a throwaway trial (`tools/trial.sh`: own config/system/plugins/log dirs and a throwaway project). Never use the owner's IDE configs or projects. The dev probe plugin (`tools/probe-plugin`) never goes into a real profile and dumps no text content.
- Commit locally and give the owner push commands unless publishing is explicitly authorized. Never commit captures, build output, plugin zips, trial dirs or profiles. The only exception is owner-approved showcase media in `assets/` (README "See it in action"), recorded from a throwaway trial profile.

## Update checklist (new platform build)

1. Read `product-info.json` (`buildNumber`, `dataDirectoryName`) and the JBR `release` file of each installed IDE.
2. Re-check JBR: `WLWindowPeer.setOpaque`, `WLVKWindowSurfaceData`, `BufferStrategyPaintManager.fetchRoot`/`paint`, `RepaintManager` (`isSwingBackbufferTranslucencySupported`). Run `tools/TranslucencyProbe.java late` with `WAYLAND_DEBUG=1` (expect `AR24`).
3. Re-check the platform: `IdeBackgroundUtil`/`JBSwingUtilities.addGlobalCGTransform`, which classes call `runGlobalCGTransform`, `IdeFrameImpl`, Islands painters. Re-dump the frame (`tools/act.sh dump keys`) and update `Palette.STRUCTURAL_KEYS`.
4. Update `since-build`/`until-build`, `EXPECTED_BUILD_PREFIX` in `build.sh`, `TARGET_BUILD_PREFIX` in `install.py`, and the README tables.
5. Run `./check.sh`, then validate a live trial window: opacity maps over black/white, popup, dialog, scroll diff, light/dark.
