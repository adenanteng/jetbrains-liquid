package io.github.adenanteng.jbliquid;

import com.intellij.ui.BorderPainter;
import java.awt.Graphics;
import java.awt.Graphics2D;
import javax.swing.JComponent;

/**
 * Wraps the Islands border painter of the editor area (EditorsSplitters). That painter fills the empty editor
 * with the tab background and draws the island outline using the splitter's raw Graphics, which never passes
 * the glass transform; this hands it the glass Graphics instead.
 */
final class GlassBorderPainter implements BorderPainter {
  private final BorderPainter delegate;

  GlassBorderPainter(BorderPainter delegate) {
    this.delegate = delegate;
  }

  @Override
  public void paintBeforeChildren(JComponent component, Graphics g) {
    delegate.paintBeforeChildren(component, glass(component, g));
  }

  @Override
  public void paintAfterChildren(JComponent component, Graphics g) {
    delegate.paintAfterChildren(component, glass(component, g));
  }

  @Override
  public boolean isPaintingOrigin(JComponent component) {
    return delegate.isPaintingOrigin(component);
  }

  private static Graphics glass(JComponent component, Graphics g) {
    return g instanceof Graphics2D g2 ? LiquidGlass.transform(component, g2) : g;
  }
}
