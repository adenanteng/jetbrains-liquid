package io.github.adenanteng.jbliquid;

import com.intellij.openapi.editor.colors.EditorColors;
import com.intellij.openapi.editor.colors.EditorColorsManager;
import com.intellij.openapi.editor.colors.EditorColorsScheme;
import java.awt.Color;
import java.util.HashSet;
import java.util.Set;
import javax.swing.UIManager;

/**
 * Structural (window-surface) colors of the current theme and the single translucent tint they become.
 *
 * <p>The set is read from theme keys at runtime, so it follows light/dark/custom themes. Popups, menus and
 * dialogs use some of the same keys, which is why the plugin never changes the keys themselves: it only
 * rewrites fills inside glass frames (see {@link GlassGraphics}).
 */
record Palette(Scope general, Color editorBackground) {
  /** Theme keys whose colors paint the main window's base surfaces (frame, islands, tool windows, header, status bar). */
  static final String[] STRUCTURAL_KEYS = {
    "MainWindow.background",
    "Panel.background",
    "ToolWindow.background",
    "ToolWindow.Header.background",
    "ToolWindow.Header.inactiveBackground",
    "ToolWindow.Stripe.background",
    "MainToolbar.background",
    "MainToolbar.inactiveBackground",
    "MainMenu.background",
    "MenuBar.background",
    "TitlePane.background",
    "StatusBar.background",
    "EditorTabs.background",
    "Editor.background",
    "Content.background",
    "Tree.background",
    "List.background",
    "Table.background",
    "Viewport.background",
    "ScrollPane.background",
    "SplitPane.background",
    "TabbedPane.background",
    "ToolBar.background",
    "SidePanel.background",
  };

  /** Default base opacity, matching the other liquid apps (50%). Override with -Djetbrains.liquid.alpha=0.0..1.0. */
  static final float DEFAULT_ALPHA = 0.5f;

  record Scope(Set<Integer> rgbs, Color tint) {
    boolean contains(int argb) {
      return rgbs.contains(argb | 0xff000000);
    }
  }

  static Palette fromTheme() {
    Set<Integer> rgbs = new HashSet<>();
    for (String key : STRUCTURAL_KEYS) add(rgbs, UIManager.getColor(key));
    EditorColorsScheme scheme = EditorColorsManager.getInstance().getGlobalScheme();
    add(rgbs, scheme.getDefaultBackground());
    add(rgbs, scheme.getColor(EditorColors.GUTTER_BACKGROUND));
    Color base = UIManager.getColor("Panel.background");
    if (base == null) base = scheme.getDefaultBackground();
    return new Palette(new Scope(Set.copyOf(rgbs), tint(base)), scheme.getDefaultBackground());
  }

  static Color tint(Color base) {
    float alpha = DEFAULT_ALPHA;
    String prop = System.getProperty("jetbrains.liquid.alpha");
    if (prop != null) {
      try {
        alpha = Math.max(0f, Math.min(1f, Float.parseFloat(prop)));
      } catch (NumberFormatException ignored) {
        // keep the default
      }
    }
    return new Color(base.getRed(), base.getGreen(), base.getBlue(), Math.round(alpha * 255));
  }

  private static void add(Set<Integer> rgbs, Color c) {
    if (c != null && c.getAlpha() == 255) rgbs.add(c.getRGB() | 0xff000000);
  }

  boolean isStructural(Color c) {
    return c != null && c.getAlpha() == 255 && general.contains(c.getRGB());
  }

  Color tint() {
    return general.tint();
  }
}
