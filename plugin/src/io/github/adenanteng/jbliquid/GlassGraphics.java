package io.github.adenanteng.jbliquid;

import com.intellij.ui.Graphics2DDelegate;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Paint;
import java.awt.Polygon;
import java.awt.Shape;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;

/**
 * Graphics wrapper for components inside a glass frame.
 *
 * <p>Fills: a solid fill in a color with a fill rule (structural surfaces, banners, caret row) is redone as an
 * {@link AlphaComposite#Src} fill with the rule's translucent color. Src replaces the destination instead of
 * blending, so nested panels never stack opacity. Strokes: borders and separators in a color with a line rule
 * are drawn with the soft rim color instead. Everything else (selection, hover, text, icons, images, gradients)
 * passes through unchanged and stays opaque.
 */
final class GlassGraphics extends Graphics2DDelegate {
  private final Palette.Scope scope;

  GlassGraphics(Graphics2D delegate, Palette.Scope scope) {
    super(delegate);
    this.scope = scope;
  }

  Palette.Scope scope() {
    return scope;
  }

  @Override
  public Graphics create() {
    return new GlassGraphics((Graphics2D) myDelegate.create(), scope);
  }

  /** Rules apply to plain painting only; fades and XOR/Src tricks keep their own composite. */
  private boolean plainComposite() {
    Composite k = myDelegate.getComposite();
    return k instanceof AlphaComposite a && a.getRule() == AlphaComposite.SRC_OVER && a.getAlpha() == 1f;
  }

  private Color fillRule() {
    Paint p = myDelegate.getPaint();
    return p instanceof Color c && c.getAlpha() == 255 && plainComposite() ? scope.fill(c.getRGB()) : null;
  }

  private Color lineRule() {
    Paint p = myDelegate.getPaint();
    return p instanceof Color c && c.getAlpha() == 255 && plainComposite() ? scope.line(c.getRGB()) : null;
  }

  /** Fill {@code shape} with {@code color}, replacing (Src) whatever is underneath. */
  private void replace(Shape shape, Color color) {
    Composite oldComposite = myDelegate.getComposite();
    Paint oldPaint = myDelegate.getPaint();
    try {
      myDelegate.setComposite(AlphaComposite.Src);
      myDelegate.setPaint(color);
      if (shape instanceof Rectangle2D.Float r && r.x == (int) r.x && r.y == (int) r.y && r.width == (int) r.width && r.height == (int) r.height) {
        myDelegate.fillRect((int) r.x, (int) r.y, (int) r.width, (int) r.height); // no AA seams on plain rects
      } else {
        myDelegate.fill(shape);
      }
    } finally {
      myDelegate.setComposite(oldComposite);
      myDelegate.setPaint(oldPaint);
    }
  }

  /** Stroke {@code shape} with a line rule: colored outlines replace (Src), the neutral rim goes over the glass. */
  private void rim(Shape shape, Color color) {
    Composite oldComposite = myDelegate.getComposite();
    Paint oldPaint = myDelegate.getPaint();
    try {
      if (scope.replacesLine(color)) myDelegate.setComposite(AlphaComposite.Src);
      myDelegate.setPaint(color);
      myDelegate.draw(shape);
    } finally {
      myDelegate.setComposite(oldComposite);
      myDelegate.setPaint(oldPaint);
    }
  }

  /** A thin fill in a border color is a line (CustomLineBorder, separators paint 1 px fillRects). */
  private boolean thinLine(int x, int y, int width, int height, Color rule) {
    if (rule == null || (width > 2 && height > 2)) return false;
    fillLine(new Rectangle2D.Float(x, y, width, height), rule);
    return true;
  }

  // ---- fills -------------------------------------------------------------------------------------------

  @Override
  public void fillRect(int x, int y, int width, int height) {
    if (width <= 0 || height <= 0) return;
    Color r = fillRule();
    if (r != null) {
      replace(new Rectangle2D.Float(x, y, width, height), r);
      return;
    }
    if (!thinLine(x, y, width, height, lineRule())) super.fillRect(x, y, width, height);
  }

  @Override
  public void clearRect(int x, int y, int width, int height) {
    // clearRect is already a Src operation with the background color.
    Color bg = myDelegate.getBackground();
    Color r = bg != null && bg.getAlpha() == 255 ? scope.fill(bg.getRGB()) : null;
    if (r == null) {
      super.clearRect(x, y, width, height);
      return;
    }
    myDelegate.setBackground(r);
    try {
      myDelegate.clearRect(x, y, width, height);
    } finally {
      myDelegate.setBackground(bg);
    }
  }

  @Override
  public void fill(Shape s) {
    Color r = fillRule();
    if (r != null) {
      replace(s, r);
      return;
    }
    Color line = lineRule();
    if (line != null && isOutline(s)) {
      // RectanglePainter2D.DRAW and similar paint outlines by filling a ring-shaped path.
      fillLine(s, line);
      return;
    }
    super.fill(s);
  }

  /** A ring (outline) does not contain its own center; a solid fill does. Thin shapes are lines too. */
  private static boolean isOutline(Shape s) {
    Rectangle2D b = s.getBounds2D();
    return b.getWidth() <= 2 || b.getHeight() <= 2 || !s.contains(b.getCenterX(), b.getCenterY());
  }

  private void fillLine(Shape s, Color rule) {
    Composite oldComposite = myDelegate.getComposite();
    Paint oldPaint = myDelegate.getPaint();
    try {
      if (scope.replacesLine(rule)) myDelegate.setComposite(AlphaComposite.Src);
      myDelegate.setPaint(rule);
      myDelegate.fill(s);
    } finally {
      myDelegate.setComposite(oldComposite);
      myDelegate.setPaint(oldPaint);
    }
  }

  @Override
  public void fillRoundRect(int x, int y, int width, int height, int arcWidth, int arcHeight) {
    Color r = fillRule();
    if (r != null) replace(new RoundRectangle2D.Float(x, y, width, height, arcWidth, arcHeight), r);
    else super.fillRoundRect(x, y, width, height, arcWidth, arcHeight);
  }

  @Override
  public void fillOval(int x, int y, int width, int height) {
    Color r = fillRule();
    if (r != null) replace(new Ellipse2D.Float(x, y, width, height), r); else super.fillOval(x, y, width, height);
  }

  @Override
  public void fillArc(int x, int y, int width, int height, int startAngle, int arcAngle) {
    Color r = fillRule();
    if (r != null) replace(new Arc2D.Float(x, y, width, height, startAngle, arcAngle, Arc2D.PIE), r);
    else super.fillArc(x, y, width, height, startAngle, arcAngle);
  }

  @Override
  public void fillPolygon(int[] xPoints, int[] yPoints, int nPoints) {
    Color r = fillRule();
    if (r != null) replace(new Polygon(xPoints, yPoints, nPoints), r); else super.fillPolygon(xPoints, yPoints, nPoints);
  }

  // ---- strokes (borders, separators, Islands outlines) --------------------------------------------------

  @Override
  public void drawLine(int x1, int y1, int x2, int y2) {
    Color r = lineRule();
    if (r != null) rim(new Line2D.Float(x1, y1, x2, y2), r); else super.drawLine(x1, y1, x2, y2);
  }

  @Override
  public void drawRect(int x, int y, int width, int height) {
    Color r = lineRule();
    if (r != null) rim(new Rectangle2D.Float(x, y, width, height), r); else super.drawRect(x, y, width, height);
  }

  @Override
  public void drawRoundRect(int x, int y, int width, int height, int arcWidth, int arcHeight) {
    Color r = lineRule();
    if (r != null) rim(new RoundRectangle2D.Float(x, y, width, height, arcWidth, arcHeight), r);
    else super.drawRoundRect(x, y, width, height, arcWidth, arcHeight);
  }

  @Override
  public void drawArc(int x, int y, int width, int height, int startAngle, int arcAngle) {
    Color r = lineRule();
    if (r != null) rim(new Arc2D.Float(x, y, width, height, startAngle, arcAngle, Arc2D.OPEN), r);
    else super.drawArc(x, y, width, height, startAngle, arcAngle);
  }

  @Override
  public void drawOval(int x, int y, int width, int height) {
    Color r = lineRule();
    if (r != null) rim(new Ellipse2D.Float(x, y, width, height), r); else super.drawOval(x, y, width, height);
  }

  @Override
  public void drawPolyline(int[] xPoints, int[] yPoints, int nPoints) {
    Color r = lineRule();
    if (r == null || nPoints < 2) {
      super.drawPolyline(xPoints, yPoints, nPoints);
      return;
    }
    Path2D.Float path = new Path2D.Float();
    path.moveTo(xPoints[0], yPoints[0]);
    for (int i = 1; i < nPoints; i++) path.lineTo(xPoints[i], yPoints[i]);
    rim(path, r);
  }

  @Override
  public void drawPolygon(int[] xPoints, int[] yPoints, int nPoints) {
    Color r = lineRule();
    if (r != null) rim(new Polygon(xPoints, yPoints, nPoints), r); else super.drawPolygon(xPoints, yPoints, nPoints);
  }

  @Override
  public void draw(Shape s) {
    Color r = lineRule();
    if (r != null) rim(s, r); else super.draw(s);
  }
}
