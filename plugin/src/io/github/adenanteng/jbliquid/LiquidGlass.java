package io.github.adenanteng.jbliquid;

import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.editor.ex.EditorGutterComponentEx;
import com.intellij.openapi.editor.impl.EditorComponentImpl;
import com.intellij.openapi.editor.impl.EditorImpl;
import com.intellij.openapi.wm.IdeFrame;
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
import java.util.Set;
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
    JBSwingUtilities.addGlobalCGTransform(LiquidGlass::transform);
    Toolkit.getDefaultToolkit().addAWTEventListener(LiquidGlass::onEvent, AWTEvent.WINDOW_EVENT_MASK | AWTEvent.CONTAINER_EVENT_MASK);
    for (Window w : Window.getWindows()) glass(w);
    LOG.info("JetBrains Liquid installed (" + toolkit + ", tint " + Integer.toHexString(palette.tint().getRGB()) + ")");
  }

  /** Theme or editor scheme changed: recompute colors and re-evaluate every glass frame. */
  static void themeChanged() {
    if (palette == null) return;
    palette = Palette.fromTheme();
    for (Window w : Window.getWindows()) {
      JRootPane root = glassRoot(w);
      if (root != null) {
        root.setBackground(palette.tint());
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
    if (!(w instanceof IdeFrame) || !(w instanceof JFrame frame) || glassRoot(w) != null) return;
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

  private static java.awt.Graphics2D transform(JComponent c, java.awt.Graphics2D g) {
    Palette p = palette;
    if (p == null || g instanceof GlassGraphics || insideGlass(c) == null) return g;
    return new GlassGraphics(g, scopeFor(c, p));
  }

  /** Editors only clear their own background, so caret-row, selection and highlight bands stay solid. */
  private static Palette.Scope scopeFor(JComponent c, Palette p) {
    if (c instanceof EditorComponentImpl ec) return editorScope(ec.getEditor(), p);
    if (c instanceof EditorGutterComponentEx gutter) {
      Set<Integer> rgbs = new java.util.HashSet<>(2);
      for (Color bg : new Color[] {gutter.getBackground(), p.editorBackground()}) if (bg != null) rgbs.add(bg.getRGB() | 0xff000000);
      return new Palette.Scope(Set.copyOf(rgbs), p.tint());
    }
    return p.general();
  }

  private static Palette.Scope editorScope(EditorImpl editor, Palette p) {
    Color bg = editor.getBackgroundColor();
    return new Palette.Scope(bg == null ? Set.of() : Set.of(bg.getRGB() | 0xff000000), p.tint());
  }

  /** Clears opaque structural fills of components that do not route painting through the transform. */
  private static void sweep(Component c) {
    Palette p = palette;
    if (p == null) return;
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
