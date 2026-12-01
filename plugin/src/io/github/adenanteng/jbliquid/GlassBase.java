package io.github.adenanteng.jbliquid;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.util.function.Supplier;
import javax.swing.JComponent;
import javax.swing.JLayeredPane;

/**
 * Bottom layer of a glass frame's layered pane. It replaces (Src) every repainted area with the tint before
 * the frame content paints over it, so areas that nothing else fills never keep stale pixels or alpha 0.
 * Non-opaque, so Swing never uses it as a painting origin, and it has no listeners, so it takes no input.
 */
final class GlassBase extends JComponent {
  static final Integer LAYER = JLayeredPane.FRAME_CONTENT_LAYER - 1;
  private final Supplier<Color> tint;

  private GlassBase(Supplier<Color> tint) {
    this.tint = tint;
    setOpaque(false);
    setFocusable(false);
    setName("jetbrains-liquid.base");
  }

  static void install(JLayeredPane layeredPane, Supplier<Color> tint) {
    for (var c : layeredPane.getComponentsInLayer(LAYER)) if (c instanceof GlassBase) return;
    GlassBase base = new GlassBase(tint);
    layeredPane.add(base, LAYER);
    base.setBounds(0, 0, layeredPane.getWidth(), layeredPane.getHeight());
    layeredPane.addComponentListener(new ComponentAdapter() {
      @Override
      public void componentResized(ComponentEvent e) {
        base.setBounds(0, 0, layeredPane.getWidth(), layeredPane.getHeight());
      }
    });
  }

  @Override
  protected void paintComponent(Graphics g) {
    Graphics2D g2 = (Graphics2D) g.create();
    try {
      g2.setComposite(AlphaComposite.Src);
      g2.setColor(tint.get());
      Rectangle clip = g2.getClipBounds();
      if (clip == null) clip = new Rectangle(0, 0, getWidth(), getHeight());
      g2.fillRect(clip.x, clip.y, clip.width, clip.height);
    } finally {
      g2.dispose();
    }
  }
}
