package io.github.adenanteng.jbliquid;

import com.intellij.openapi.editor.colors.EditorColors;
import com.intellij.openapi.editor.colors.EditorColorsManager;
import com.intellij.openapi.editor.colors.EditorColorsScheme;
import java.awt.Color;
import java.util.HashMap;
import java.util.Map;
import javax.swing.UIManager;

/**
 * Theme colors and what they become inside a glass frame.
 *
 * <p>Fill rules replace a solid fill (Src) with a translucent color: structural surfaces become the single
 * base tint, and colored surfaces (banners, the editor caret row) become their own color at base opacity.
 * Line rules redraw border and separator strokes as a soft rim. Everything is read from theme keys at runtime,
 * so it follows light/dark/custom themes. Popups, menus and dialogs share many of these keys, which is why
 * the keys themselves are never changed: only painting inside glass frames is rewritten (see GlassGraphics).
 */
record Palette(Scope general, Color editorBackground, Color caretRow) {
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

  /** Colored surfaces that become translucent in their own color (editor notification banners). */
  static final String[] COLORED_SURFACE_KEYS = {
    "Banner.infoBackground",
    "Banner.infoMutedBackground",
    "Banner.successBackground",
    "Banner.warningBackground",
    "Banner.errorBackground",
    "Banner.aiBackground",
    "Banner.neutralMutedBackground",
  };

  /** Border and separator colors redrawn as a soft rim (structural colors are added as well: Islands outlines use them). */
  static final String[] LINE_KEYS = {
    "Island.borderColor",
    "Borders.color",
    "Borders.ContrastBorderColor",
    "Separator.separatorColor",
    "OnePixelDivider.background",
    "ToolWindow.Header.borderColor",
    "EditorTabs.underTabsBorderColor",
    "Editor.Toolbar.borderColor",
    "MainWindow.Tab.borderColor",
    "StatusBar.borderColor",
    "MainToolbar.borderColor",
    "ToolWindow.borderColor",
    "ToolWindow.Stripe.borderColor",
  };

  /** Colored outlines (banner borders) drawn in their own color at base opacity. */
  static final String[] COLORED_LINE_KEYS = {
    "Banner.infoBorderColor",
    "Banner.infoMutedBorderColor",
    "Banner.successBorderColor",
    "Banner.warningBorderColor",
    "Banner.errorBorderColor",
    "Banner.aiBorderColor",
    "Banner.neutralMutedBorderColor",
  };

  /** Default base opacity, matching the other liquid apps (50%). Override with -Djetbrains.liquid.alpha=0.0..1.0. */
  static final float DEFAULT_ALPHA = 0.5f;
  /** Default rim opacity for borders. Override with -Djetbrains.liquid.rim=0.0..1.0 (0 hides them). */
  static final float DEFAULT_RIM = 0.10f;

  /**
   * @param fills solid fill color (opaque ARGB) to its Src replacement
   * @param lines border color (opaque ARGB) to its replacement, for strokes and thin (&lt;= 2 px) fills. A
   *              replacement with alpha &gt;= base opacity (colored outlines) replaces the pixels (Src); a
   *              fainter one (the neutral rim) is drawn over the glass (SrcOver).
   * @param tint  the base tint, laid under every repaint by GlassBase
   */
  record Scope(Map<Integer, Color> fills, Map<Integer, Color> lines, Color tint) {
    boolean replacesLine(Color rule) {
      return rule.getAlpha() >= tint.getAlpha();
    }

    Color fill(int argb) {
      return fills.get(argb | 0xff000000);
    }

    Color line(int argb) {
      return lines.get(argb | 0xff000000);
    }

    boolean contains(int argb) {
      return fills.containsKey(argb | 0xff000000);
    }
  }

  static Palette fromTheme() {
    EditorColorsScheme scheme = EditorColorsManager.getInstance().getGlobalScheme();
    Color base = UIManager.getColor("Panel.background");
    if (base == null) base = scheme.getDefaultBackground();
    float alpha = property("jetbrains.liquid.alpha", DEFAULT_ALPHA);
    Color tint = withAlpha(base, alpha);
    Color rim = rim(base);

    Map<Integer, Color> fills = new HashMap<>();
    for (String key : STRUCTURAL_KEYS) put(fills, UIManager.getColor(key), tint);
    put(fills, scheme.getDefaultBackground(), tint);
    put(fills, scheme.getColor(EditorColors.GUTTER_BACKGROUND), tint);
    for (String key : COLORED_SURFACE_KEYS) {
      Color c = UIManager.getColor(key);
      if (c != null) fills.putIfAbsent(c.getRGB() | 0xff000000, withAlpha(c, alpha));
    }

    Map<Integer, Color> lines = new HashMap<>();
    for (Integer structural : fills.keySet()) if (fills.get(structural) == tint) lines.put(structural, rim);
    for (String key : LINE_KEYS) put(lines, UIManager.getColor(key), rim);
    for (String key : COLORED_LINE_KEYS) {
      Color c = UIManager.getColor(key);
      if (c != null && c.getAlpha() == 255) lines.putIfAbsent(c.getRGB() | 0xff000000, withAlpha(c, alpha));
    }

    Color caretRow = scheme.getColor(EditorColors.CARET_ROW_COLOR);
    return new Palette(new Scope(Map.copyOf(fills), Map.copyOf(lines), tint), scheme.getDefaultBackground(),
        caretRow == null ? null : withAlpha(caretRow, alpha));
  }

  /** Light rim on dark themes, dark rim on light themes. */
  static Color rim(Color base) {
    float rim = property("jetbrains.liquid.rim", DEFAULT_RIM);
    boolean dark = (base.getRed() * 299 + base.getGreen() * 587 + base.getBlue() * 114) / 1000 < 128;
    return dark ? new Color(255, 255, 255, Math.round(rim * 255)) : new Color(0, 0, 0, Math.round(rim * 255));
  }

  static Color withAlpha(Color c, float alpha) {
    return new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.round(alpha * 255));
  }

  private static float property(String name, float fallback) {
    String prop = System.getProperty(name);
    if (prop == null) return fallback;
    try {
      return Math.max(0f, Math.min(1f, Float.parseFloat(prop)));
    } catch (NumberFormatException e) {
      return fallback;
    }
  }

  /** Only opaque theme colors are rules; translucent ones (e.g. Islands' 00191a1c borders) already show through. */
  private static void put(Map<Integer, Color> map, Color c, Color replacement) {
    if (c != null && c.getAlpha() == 255) map.putIfAbsent(c.getRGB() | 0xff000000, replacement);
  }

  boolean isStructural(Color c) {
    return c != null && c.getAlpha() == 255 && general.fill(c.getRGB()) == general.tint();
  }

  Color tint() {
    return general.tint();
  }

  /**
   * Editors only rewrite their own background (to the tint) and the caret row (to translucent caret-row color),
   * so selection, search results and other highlight bands stay solid.
   */
  Scope editorScope(Color... backgrounds) {
    Map<Integer, Color> fills = new HashMap<>();
    for (Color bg : backgrounds) put(fills, bg, general.tint());
    put(fills, editorBackground, general.tint());
    if (caretRow != null) fills.putIfAbsent(caretRow.getRGB() | 0xff000000, caretRow);
    return new Scope(Map.copyOf(fills), Map.of(), general.tint());
  }
}
