package io.github.adenanteng.jbliquid;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.BasicStroke;
import java.util.Map;
import javax.swing.JLayeredPane;

/** Headless checks of the paint rules on an ARGB image (no IDE needed, platform jars on the classpath). */
public final class CheckGlass {
  static final int ISLAND = 0xff191a1c, FRAME = 0xff26282c, SELECTION = 0xff2e436e, BANNER = 0xff233558, CARET_ROW = 0xff26282d, SEPARATOR = 0xff33353b;
  static final Color TINT = new Color(0x19, 0x1a, 0x1c, 128);
  static final Color BANNER_GLASS = new Color(0x23, 0x35, 0x58, 128), CARET_GLASS = new Color(0x26, 0x28, 0x2d, 128);
  static final Color RIM = new Color(255, 255, 255, 26);
  static int failures;

  public static void main(String[] args) {
    Palette.Scope scope = new Palette.Scope(Map.of(ISLAND, TINT, FRAME, TINT, BANNER, BANNER_GLASS), Map.of(ISLAND, RIM, FRAME, RIM, SEPARATOR, RIM), TINT);

    BufferedImage img = stale();
    Graphics2D g = glass(img, scope);
    g.setColor(new Color(FRAME)); g.fillRect(0, 0, 100, 100);
    g.setColor(new Color(ISLAND)); g.fillRect(10, 10, 80, 80);
    g.setColor(new Color(ISLAND)); g.fillRoundRect(20, 20, 60, 60, 12, 12);
    expect(img.getRGB(50, 50), TINT.getRGB(), "nested structural fills give exactly one tint (no compounding)");
    expect(img.getRGB(5, 5), TINT.getRGB(), "structural fill replaces stale pixels (Src, not SrcOver)");

    g.setColor(new Color(SELECTION)); g.fillRect(30, 30, 10, 10);
    expect(img.getRGB(35, 35), SELECTION, "non-structural fills (selection, hover) stay opaque");

    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setColor(Color.WHITE); g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 40)); g.drawString("W", 45, 90);
    expect(maxAlpha(img, 45, 90, 55, 90), 255, "text keeps fully opaque glyph pixels");

    img = stale(); g = glass(img, scope);
    g.setPaint(new GradientPaint(0, 0, new Color(ISLAND), 100, 0, Color.GREEN)); g.fillRect(0, 0, 100, 100);
    expect(img.getRGB(0, 50) >>> 24, 255, "gradient paints (project-color accents) pass through");

    img = stale(); g = glass(img, scope);
    g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.5f)); g.setColor(new Color(ISLAND)); g.fillRect(0, 0, 100, 100);
    expect(img.getRGB(50, 50) >>> 24, 255, "fills under a custom composite (fades) are left alone");

    img = stale(); g = glass(img, scope);
    g.setBackground(new Color(FRAME)); g.clearRect(0, 0, 100, 100);
    expect(img.getRGB(50, 50), TINT.getRGB(), "clearRect with a structural background clears to the tint");

    img = stale(); g = glass(img, scope);
    Graphics2D child = (Graphics2D) g.create(10, 10, 50, 50);
    child.setColor(new Color(ISLAND)); child.fillRect(0, 0, 50, 50);
    expect(img.getRGB(20, 20), TINT.getRGB(), "Graphics.create() keeps the glass rules");

    img = stale(); g = glass(img, scope);
    g.setColor(new Color(BANNER)); g.fillRect(0, 0, 100, 30);
    expect(img.getRGB(5, 5), BANNER_GLASS.getRGB(), "banner background becomes translucent in its own color");

    Palette.Scope editor = new Palette.Scope(Map.of(ISLAND, TINT, CARET_ROW, CARET_GLASS), Map.of(), TINT);
    img = stale(); g = glass(img, editor);
    g.setColor(new Color(ISLAND)); g.fillRect(0, 0, 100, 100);
    g.setColor(new Color(CARET_ROW)); g.fillRect(0, 40, 100, 20);
    expect(img.getRGB(5, 50), CARET_GLASS.getRGB(), "editor caret row is translucent, not solid");
    g.setColor(new Color(FRAME)); g.fillRect(0, 0, 100, 10);
    expect(img.getRGB(5, 5), FRAME, "editor scope keeps other bands (selection, highlights) solid");

    img = new BufferedImage(100, 100, BufferedImage.TYPE_INT_ARGB); g = glass(img, scope);
    g.setColor(new Color(FRAME)); g.fillRect(0, 0, 100, 100);
    g.setStroke(new BasicStroke(1)); g.setColor(new Color(ISLAND)); g.drawLine(0, 50, 99, 50);
    expect(img.getRGB(50, 50) >>> 24, 128 + (26 * (255 - 128) + 127) / 255, "island border stroke becomes a soft rim over the glass");
    g.setColor(new Color(SELECTION)); g.drawLine(0, 70, 99, 70);
    expect(img.getRGB(50, 70), SELECTION, "non-border strokes stay solid");
    g.setColor(new Color(FRAME)); g.fillRect(0, 0, 100, 100);
    g.setColor(new Color(SEPARATOR)); g.fillRect(0, 20, 100, 1);
    expect(img.getRGB(50, 20) >>> 24, 128 + (26 * (255 - 128) + 127) / 255, "1 px border fills (CustomLineBorder) become the soft rim too");

    Palette.Scope banner = new Palette.Scope(Map.of(BANNER, BANNER_GLASS), Map.of(0xff694820, new Color(0x69, 0x48, 0x20, 128)), TINT);
    img = stale(); g = glass(img, banner);
    g.setColor(new Color(0xff694820)); g.fillRect(0, 99, 100, 1);
    expect(img.getRGB(50, 99), new Color(0x69, 0x48, 0x20, 128).getRGB(), "colored banner outline becomes its own color at base opacity");
    g.setColor(new Color(0xff694820)); g.fillRect(0, 0, 100, 40);
    expect(img.getRGB(50, 20), 0xff694820, "large fills in a border color are not treated as lines");
    img = stale(); g = glass(img, banner);
    java.awt.geom.Path2D ring = new java.awt.geom.Path2D.Float(java.awt.geom.Path2D.WIND_EVEN_ODD);
    ring.append(new java.awt.Rectangle(10, 10, 80, 80), false); ring.append(new java.awt.Rectangle(11, 11, 78, 78), false);
    g.setColor(new Color(0xff694820)); g.fill(ring);
    expect(img.getRGB(10, 50), new Color(0x69, 0x48, 0x20, 128).getRGB(), "outline drawn as a filled ring (RectanglePainter2D.DRAW) is softened");

    JLayeredPane lp = new JLayeredPane(); lp.setSize(100, 100);
    GlassBase.install(lp, () -> TINT); GlassBase.install(lp, () -> TINT);
    expect(lp.getComponentsInLayer(GlassBase.LAYER).length, 1, "base layer is installed once");
    img = stale(); Graphics2D bg = img.createGraphics(); lp.getComponentsInLayer(GlassBase.LAYER)[0].paint(bg); bg.dispose();
    expect(img.getRGB(50, 50), TINT.getRGB(), "base layer re-lays the tint over stale pixels");

    if (failures > 0) { System.out.println("CheckGlass: " + failures + " failure(s)"); System.exit(1); }
    System.out.println("CheckGlass: all passed");
  }

  static BufferedImage stale() {
    BufferedImage img = new BufferedImage(100, 100, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = img.createGraphics(); g.setColor(Color.RED); g.fillRect(0, 0, 100, 100); g.dispose();
    return img;
  }

  static Graphics2D glass(BufferedImage img, Palette.Scope scope) {
    return new GlassGraphics(img.createGraphics(), scope);
  }

  static int maxAlpha(BufferedImage img, int x0, int x1, int y0, int y1) {
    int max = 0;
    for (int x = x0; x < x1; x++) for (int y = y0; y < y1; y++) {
      int rgb = img.getRGB(x, y); if ((rgb & 0xffffff) == 0xffffff) max = Math.max(max, rgb >>> 24);
    }
    return max;
  }

  static void expect(int actual, int expected, String what) {
    if (actual == expected) System.out.println("ok   " + what);
    else { failures++; System.out.printf("FAIL %s: expected %08x, got %08x%n", what, expected, actual); }
  }
}
