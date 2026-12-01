package io.github.adenanteng.jbliquid;

import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.editor.ex.EditorGutterComponentEx;
import com.intellij.openapi.editor.impl.EditorComponentImpl;
import com.intellij.openapi.fileEditor.impl.EditorsSplitters;
import com.intellij.ui.BorderPainter;
import com.intellij.openapi.wm.IdeFrame;
import com.intellij.openapi.wm.impl.IdeBackgroundUtil;
import com.intellij.openapi.wm.impl.IdeGlassPaneImpl;
import com.intellij.util.ui.JBSwingUtilities;
import java.awt.AWTEvent;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Frame;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsDevice;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.ContainerEvent;
import java.awt.event.WindowEvent;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLayeredPane;
import javax.swing.JRootPane;
import javax.swing.SwingUtilities;
import javax.swing.text.JTextComponent;

/**
 * Background-only transparency for IDE project frames on the JetBrains Runtime Wayland toolkit.
 *
 * <ol>
 *   <li>The frame becomes non-opaque (alpha-0 window background). JBR's Wayland peer always allocates ARGB
 *       buffers and sets no opaque region, so per-pixel alpha reaches the compositor.</li>
 *   <li>The root pane leaves Swing's per-window BufferStrategy, whose back buffer was allocated while the frame
 *       was opaque and drops alpha. A bottom layer ({@link GlassBase}) re-lays exactly one tint (Src) under
 *       every repaint, so areas nothing else fills never keep stale pixels or alpha 0.</li>
 *   <li>A global component-graphics transform (the platform hook behind "Set Background Image") wraps the
 *       Graphics of components in glass frames; structural-color fills become Src tint fills.</li>
 *   <li>Opaque plain panels outside that hook are switched to non-opaque when their color is structural.</li>
 * </ol>
 *
 * Popups, menus and dialogs are separate windows and are never touched. Lightweight popups and the glass pane
 * inside a glass frame are excluded too.
 */
final class LiquidGlass {
  private static final Logger LOG = Logger.getInstance(LiquidGlass.class);
  private static final String GLASS = "jetbrains.liquid.glass";
  private static final String CLEARED = "jetbrains.liquid.cleared";

  private static boolean installed;
  private static volatile Palette palette;

  private LiquidGlass() {}

  static void install() {
    if (installed) return;
    installed = true;
    if ("false".equals(System.getProperty("jetbrains.liquid.enabled"))) {
      LOG.info("JetBrains Liquid disabled by -Djetbrains.liquid.enabled=false");
      return;
    }
    String toolkit = Toolkit.getDefaultToolkit().getClass().getName();
    if (!"sun.awt.wl.WLToolkit".equals(toolkit)) {
      // XToolkit (X11/XWayland) chooses the window visual when the peer is created; a late switch is not
      // supported there, so stay out of the way instead of half-working.
      LOG.info("JetBrains Liquid inactive: toolkit " + toolkit + " (needs the Wayland toolkit, WLToolkit)");
      return;
    }
    palette = Palette.fromTheme();
    disableIslandsGradient();
    disableZeroLatencyTyping();
    JBSwingUtilities.addGlobalCGTransform(LiquidGlass::transform);
    Toolkit.getDefaultToolkit().addAWTEventListener(LiquidGlass::onEvent, AWTEvent.WINDOW_EVENT_MASK | AWTEvent.CONTAINER_EVENT_MASK);
    for (Window w : Window.getWindows()) glass(w);
    LOG.info("JetBrains Liquid installed (" + toolkit + ", tint " + Integer.toHexString(palette.tint().getRGB())
        + ", caret row " + (palette.caretRow() == null ? "none" : Integer.toHexString(palette.caretRow().getRGB())) + ")");
  }

  /**
   * Turns off the Islands project-color gradient mode for this IDE session. While it is on, Islands hands some
   * components (EditorsSplitters, island holders) the raw Graphics, bypassing the glass transform, and paints an
   * opaque gradient. Islands disables the mode whenever a frame background image is configured, and that check
   * also reads the system property {@code idea.background.frame}. An empty image path (",0") counts as "set" but
   * loads and paints nothing. Only the in-memory property is set: no user setting changes, and nothing persists
   * once the plugin is removed. A background image the user configured is left alone.
   */
  private static void disableIslandsGradient() {
    if (System.getProperty(IdeBackgroundUtil.FRAME_PROP) != null) return;
    System.setProperty(IdeBackgroundUtil.FRAME_PROP, ",0");
    IdeBackgroundUtil.resetBackgroundImagePainters();
  }

  /**
   * Turns off zero-latency typing for this session. ImmediatePainter draws each typed character at once into an
   * opaque VolatileImage filled with the editor background, through a raw Graphics outside the glass rules, so
   * every keystroke would flash a solid block until the regular repaint covers it. Registry values fall back to
   * system properties when the user has not stored a value, so nothing in the user's registry changes. A value the
   * user stored themselves wins and is only reported in the log.
   */
  private static void disableZeroLatencyTyping() {
    String key = "editor.zero.latency.rendering";
    if (System.getProperty(key) == null) System.setProperty(key, "false");
    boolean on;
    try {
      on = com.intellij.openapi.util.registry.Registry.get(key).asBoolean();
    } catch (RuntimeException e) {
      return;
    }
    if (on) LOG.info("JetBrains Liquid: zero-latency typing stays on (set in the registry); typed characters may flash");
  }

  /** Theme or editor scheme changed: recompute colors and re-evaluate every glass frame. */
  static void themeChanged() {
    if (palette == null) return;
    palette = Palette.fromTheme();
    for (Window w : Window.getWindows()) {
      JRootPane root = glassRoot(w);
      if (root != null) {
        root.setBackground(palette.tint());
        clearBackgroundPainters(root);
        sweep(root);
        w.repaint();
      }
    }
  }

  private static void onEvent(AWTEvent e) {
    if (e.getID() == WindowEvent.WINDOW_OPENED || e.getID() == WindowEvent.WINDOW_ACTIVATED) {
      glass(((WindowEvent) e).getWindow());
    } else if (e.getID() == ContainerEvent.COMPONENT_ADDED) {
      Component child = ((ContainerEvent) e).getChild();
      if (insideGlass(child) != null) sweep(child);
    }
  }

  private static JRootPane glassRoot(Window w) {
    if (w instanceof JFrame f && Boolean.TRUE.equals(f.getRootPane().getClientProperty(GLASS))) return f.getRootPane();
    return null;
  }

  private static void glass(Window w) {
    if (!(w instanceof IdeFrame) || !(w instanceof JFrame frame)) return;
    if (glassRoot(w) != null) {
      clearBackgroundPainters(frame.getRootPane());
      return;
    }
    if (!translucencyCapable(frame)) {
      LOG.info("JetBrains Liquid: frame is not translucency capable, left opaque");
      return;
    }
    makeNonOpaque(frame);
    if (frame.isOpaque()) {
      LOG.warn("JetBrains Liquid: frame stayed opaque, left as is");
      return;
    }
    JRootPane root = frame.getRootPane();
    root.putClientProperty(GLASS, Boolean.TRUE);
    prepareRoot(root);
    // The IDE re-sets an opaque frame background later (theme/UI refresh), which also flips the root and
    // layered panes back to opaque. Re-assert after that call has finished (it continues past the event).
    frame.addPropertyChangeListener("background", evt -> {
      if (evt.getNewValue() instanceof Color c && c.getAlpha() == 255) SwingUtilities.invokeLater(() -> reassert(frame));
    });
    sweep(root);
    frame.repaint();
  }

  private static void reassert(JFrame frame) {
    if (glassRoot(frame) == null || !frame.isOpaque() || palette == null) return;
    makeNonOpaque(frame);
    prepareRoot(frame.getRootPane());
    frame.repaint();
  }

  /**
   * Root pane setup. Turning off the root pane's double buffering takes the frame out of Swing's
   * per-window BufferStrategy (BufferStrategyPaintManager.fetchRoot requires a double-buffered root).
   * That strategy's back buffer was allocated while the frame was still opaque and drops alpha, so without
   * this every tint lands as a solid color (measured: #191A1C, sd 0). Without the strategy, alpha reaches the
   * window surface; JBR commits the Wayland surface only after Swing has painted, so this adds no flicker.
   */
  private static void prepareRoot(JRootPane root) {
    root.setOpaque(false);
    root.setBackground(palette.tint());
    root.setDoubleBuffered(false);
    GlassBase.install(root.getLayeredPane(), () -> palette.tint());
    clearBackgroundPainters(root);
  }

  /**
   * Removes the frame's background painters: the Islands project-color gradient (IslandsGradientPainter, a
   * fallback painter) and the Background Image painter. They run after every solid background fill and would
   * paint an opaque gradient/image over the glass. PainterHelper is package-private, hence reflection.
   * Painting itself is also marked NO_BACKGROUND in {@link #transform}.
   */
  private static void clearBackgroundPainters(JRootPane root) {
    if (!(root.getGlassPane() instanceof IdeGlassPaneImpl glassPane)) return;
    for (String name : new String[] {IdeBackgroundUtil.EDITOR_PROP, IdeBackgroundUtil.FRAME_PROP}) {
      try {
        Object helper = IdeGlassPaneImpl.class.getMethod("getNamedPainters", String.class).invoke(glassPane, name);
        java.lang.reflect.Method clear = helper.getClass().getDeclaredMethod("clear");
        clear.setAccessible(true);
        clear.invoke(helper);
      } catch (ReflectiveOperationException | RuntimeException e) {
        LOG.warn("JetBrains Liquid: could not clear background painters (" + name + ")", e);
      }
    }
  }

  private static boolean translucencyCapable(Window w) {
    GraphicsConfiguration gc = w.getGraphicsConfiguration();
    return gc != null && gc.isTranslucencyCapable()
        && gc.getDevice().isWindowTranslucencySupported(GraphicsDevice.WindowTranslucency.PERPIXEL_TRANSLUCENT);
  }

  /**
   * Window.setBackground(alpha &lt; 255) updates AWT state (window and layers non-opaque) and then asks the peer
   * to follow. The Wayland peer rejects that call with UnsupportedOperationException, but it needs nothing:
   * its buffers are ARGB already. Frame.setBackground refuses decorated frames, so for those go through
   * Window.setBackground (java.awt is opened to plugins by the IDE launcher).
   */
  private static void makeNonOpaque(Frame frame) {
    Color clear = new Color(0, 0, 0, 0);
    try {
      if (frame.isUndecorated()) {
        frame.setBackground(clear);
      } else {
        MethodHandle windowSetBackground = MethodHandles.privateLookupIn(Frame.class, MethodHandles.lookup())
            .findSpecial(Window.class, "setBackground", MethodType.methodType(void.class, Color.class), Frame.class);
        windowSetBackground.invoke(frame, clear);
      }
    } catch (UnsupportedOperationException expected) {
      // WLWindowPeer.setOpaque(false); see above.
    } catch (Throwable t) {
      LOG.warn("JetBrains Liquid: could not make the frame non-opaque", t);
    }
  }

  /** Returns the glass root pane if {@code c} is frame content (not glass pane or a popup/drag layer). */
  private static JRootPane insideGlass(Component c) {
    Component child = null;
    for (Component p = c; p != null; child = p, p = p.getParent()) {
      if (p instanceof JLayeredPane lp && !(p instanceof JRootPane) && child != null) {
        int layer = lp.getLayer(child);
        if (layer >= JLayeredPane.POPUP_LAYER) return null;
      }
      if (p instanceof JRootPane root) {
        if (child != null && child != root.getLayeredPane()) return null;
        return Boolean.TRUE.equals(root.getClientProperty(GLASS)) ? root : null;
      }
      if (p instanceof Window) return null;
    }
    return null;
  }

  static java.awt.Graphics2D transform(JComponent c, java.awt.Graphics2D g) {
    Palette p = palette;
    if (p == null) return g;
    boolean editorPart = c instanceof EditorComponentImpl || c instanceof EditorGutterComponentEx;
    if (g instanceof GlassGraphics glass) {
      // An editor nested in an already-wrapped parent (TextEditorComponent) needs its own, narrower rules.
      return editorPart ? new GlassGraphics(glass.getDelegate(), scopeFor(c, p)) : g;
    }
    if (insideGlass(c) == null) return g;
    // Skip any background painter still reachable through IdeBackgroundUtil's own wrapper.
    g.setRenderingHint(IdeBackgroundUtil.NO_BACKGROUND_HINT, Boolean.TRUE);
    return new GlassGraphics(g, scopeFor(c, p));
  }

  /** Editors rewrite only their background (tint) and caret row (translucent); see {@link Palette#editorScope}. */
  private static Palette.Scope scopeFor(JComponent c, Palette p) {
    if (c instanceof EditorComponentImpl ec) return p.editorScope(ec.getEditor().getBackgroundColor());
    if (c instanceof EditorGutterComponentEx gutter) return p.editorScope(gutter.getBackground());
    return p.general();
  }

  /** Clears opaque structural fills of components that do not route painting through the transform. */
  private static void sweep(Component c) {
    Palette p = palette;
    if (p == null) return;
    if (c instanceof EditorsSplitters splitters) {
      BorderPainter painter = splitters.getBorderPainter$intellij_platform_ide_impl();
      if (!(painter instanceof GlassBorderPainter)) splitters.setBorderPainter$intellij_platform_ide_impl(new GlassBorderPainter(painter));
    }
    if (c instanceof JComponent jc && !(c instanceof JTextComponent) && !(c instanceof EditorComponentImpl) && !(c instanceof GlassBase)) {
      if (jc.isOpaque() && p.isStructural(jc.getBackground())) {
        jc.setOpaque(false);
        jc.putClientProperty(CLEARED, Boolean.TRUE);
      } else if (Boolean.TRUE.equals(jc.getClientProperty(CLEARED)) && !p.isStructural(jc.getBackground())) {
        jc.setOpaque(true);
        jc.putClientProperty(CLEARED, null);
      }
    }
    if (c instanceof Container k) {
      for (Component child : k.getComponents()) sweep(child);
    }
  }
}
