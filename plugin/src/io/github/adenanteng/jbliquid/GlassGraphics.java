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
import java.awt.geom.RoundRectangle2D;

/**
 * Graphics wrapper for components inside a glass frame.
 *
 * <p>A fill whose paint is one of the theme's opaque structural colors becomes a {@link AlphaComposite#Src}
 * fill with the frame's translucent tint. Src replaces the destination instead of blending with it, so the
 * base stays at exactly one tint however many nested panels fill the same area. Every other fill (selection,
 * hover, buttons, highlights) and all text, icons and images pass through unchanged and stay opaque.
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

  private boolean structural(Paint paint) {
    if (!(paint instanceof Color c) || c.getAlpha() != 255 || !scope.contains(c.getRGB())) return false;
    // Only rewrite plain painting. Fade animations and XOR/Src tricks keep their own composite.
    Composite k = myDelegate.getComposite();
    return k instanceof AlphaComposite a && a.getRule() == AlphaComposite.SRC_OVER && a.getAlpha() == 1f;
  }

  private void tinted(Shape shape) {
    Composite oldComposite = myDelegate.getComposite();
    Paint oldPaint = myDelegate.getPaint();
    try {
      myDelegate.setComposite(AlphaComposite.Src);
      myDelegate.setPaint(scope.tint());
      myDelegate.fill(shape);
    } finally {
      myDelegate.setComposite(oldComposite);
      myDelegate.setPaint(oldPaint);
    }
  }

  @Override
  public void fillRect(int x, int y, int width, int height) {
    if (width > 0 && height > 0 && structural(myDelegate.getPaint())) {
      Composite oldComposite = myDelegate.getComposite();
      Paint oldPaint = myDelegate.getPaint();
      try {
        myDelegate.setComposite(AlphaComposite.Src);
        myDelegate.setPaint(scope.tint());
        myDelegate.fillRect(x, y, width, height);
      } finally {
        myDelegate.setComposite(oldComposite);
        myDelegate.setPaint(oldPaint);
      }
    } else {
      super.fillRect(x, y, width, height);
    }
  }

  @Override
  public void clearRect(int x, int y, int width, int height) {
    // clearRect is already a Src operation with the background color.
    Color bg = myDelegate.getBackground();
    if (bg != null && bg.getAlpha() == 255 && scope.contains(bg.getRGB())) {
      myDelegate.setBackground(scope.tint());
      try {
        myDelegate.clearRect(x, y, width, height);
      } finally {
        myDelegate.setBackground(bg);
      }
    } else {
      super.clearRect(x, y, width, height);
    }
  }

  @Override
  public void fill(Shape s) {
    if (structural(myDelegate.getPaint())) tinted(s); else super.fill(s);
  }

  @Override
  public void fillRoundRect(int x, int y, int width, int height, int arcWidth, int arcHeight) {
    if (structural(myDelegate.getPaint())) tinted(new RoundRectangle2D.Float(x, y, width, height, arcWidth, arcHeight));
    else super.fillRoundRect(x, y, width, height, arcWidth, arcHeight);
  }

  @Override
  public void fillOval(int x, int y, int width, int height) {
    if (structural(myDelegate.getPaint())) tinted(new Ellipse2D.Float(x, y, width, height));
    else super.fillOval(x, y, width, height);
  }

  @Override
  public void fillArc(int x, int y, int width, int height, int startAngle, int arcAngle) {
    if (structural(myDelegate.getPaint())) tinted(new Arc2D.Float(x, y, width, height, startAngle, arcAngle, Arc2D.PIE));
    else super.fillArc(x, y, width, height, startAngle, arcAngle);
  }

  @Override
  public void fillPolygon(int[] xPoints, int[] yPoints, int nPoints) {
    if (structural(myDelegate.getPaint())) tinted(new Polygon(xPoints, yPoints, nPoints));
    else super.fillPolygon(xPoints, yPoints, nPoints);
  }
}
