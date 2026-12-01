package dev.liquid.probe;

import com.intellij.ide.AppLifecycleListener;
import com.intellij.openapi.editor.colors.EditorColorsManager;
import java.awt.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.List;
import java.util.TreeMap;
import javax.swing.*;

/**
 * DEV ONLY. Polls $liquid.probe.dir for "<action>.act" files and runs them on the EDT (see Actions).
 * Dumps contain component classes, opacity, background colors and sizes only; no text content.
 */
public final class ProbeStartup implements AppLifecycleListener {
  static final Path DIR = Paths.get(System.getProperty("liquid.probe.dir", "/tmp/jetbrains-liquid-trial"));
  private static boolean installed;

  @Override public void appFrameCreated(List<String> args) { SwingUtilities.invokeLater(ProbeStartup::install); }
  @Override public void appStarted() { SwingUtilities.invokeLater(ProbeStartup::install); }

  static void install() {
    if (installed) return;
    installed = true;
    log("probe installed, toolkit=" + Toolkit.getDefaultToolkit().getClass().getName());
    new Timer(1000, e -> {
      try (var ds = Files.newDirectoryStream(DIR, "*.act")) {
        for (Path p : ds) {
          String name = p.getFileName().toString().replace(".act", "");
          Files.deleteIfExists(p);
          try { Actions.run(name); } catch (Throwable t) { log("action " + name + " failed: " + t); }
        }
      } catch (IOException ignored) {
        // directory missing: nothing to do
      }
    }).start();
  }

  /** Component tree of every showing IDE frame: class, opacity, explicit background, size, plus the buffer strategy. */
  static void dump() {
    for (Frame f : Frame.getFrames()) {
      if (!f.isShowing()) continue;
      StringBuilder sb = new StringBuilder("# ").append(f.getClass().getName()).append(" opaque=").append(f.isOpaque())
          .append(" bufferStrategy=").append(f.getBufferStrategy() == null ? "none" : f.getBufferStrategy().getClass().getName()).append('\n');
      walk(f, 0, sb);
      write("dump-" + System.currentTimeMillis() + ".txt", sb.toString());
    }
  }

  private static void walk(Component c, int depth, StringBuilder sb) {
    if (!c.isShowing() || c.getWidth() == 0 || c.getHeight() == 0) return;
    Color bg = c.isBackgroundSet() ? c.getBackground() : null;
    sb.append("  ".repeat(depth)).append(c.getClass().getName())
        .append(" opaque=").append(c.isOpaque())
        .append(" bg=").append(bg == null ? "-" : String.format("%08x%s", bg.getRGB(), bg instanceof javax.swing.plaf.UIResource ? "U" : ""))
        .append(' ').append(c.getWidth()).append('x').append(c.getHeight()).append('\n');
    if (c instanceof Container k) for (Component child : k.getComponents()) walk(child, depth + 1, sb);
  }

  /** All Color-valued UI defaults plus the editor scheme background: maps colors back to theme keys. */
  static void keys() {
    StringBuilder sb = new StringBuilder();
    TreeMap<String, String> m = new TreeMap<>();
    UIDefaults d = UIManager.getDefaults();
    for (Object k : java.util.Collections.list(d.keys())) if (d.get(k) instanceof Color c) m.put(String.valueOf(k), String.format("%08x", c.getRGB()));
    m.forEach((k, v) -> sb.append(v).append(' ').append(k).append('\n'));
    var scheme = EditorColorsManager.getInstance().getGlobalScheme();
    sb.append("scheme ").append(scheme.getName()).append(" bg=").append(String.format("%08x", scheme.getDefaultBackground().getRGB())).append('\n');
    write("keys.txt", sb.toString());
  }

  static void write(String name, String text) {
    try { Files.writeString(DIR.resolve(name), text); } catch (IOException ignored) { }
  }

  static void log(String s) {
    try { Files.writeString(DIR.resolve("probe.log"), s + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND); } catch (IOException ignored) { }
  }
}
