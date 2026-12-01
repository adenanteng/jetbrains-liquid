import java.awt.*;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import javax.swing.*;

/**
 * Standalone JBR translucency probe (no IDE). Three columns: CLEAR (alpha 0), HALF (50% white), SOLID (red).
 * Modes: undecorated  - alpha background set before the window is shown
 *        decorated    - decorated frame; Frame.setBackground refuses, Window.setBackground is used instead
 *        late         - shown opaque first, made translucent after 1 s (what the plugin does to IDE frames)
 * Run: jbr/bin/java [--add-opens=java.desktop/java.awt=ALL-UNNAMED] -Dawt.toolkit.name=WLToolkit TranslucencyProbe.java late 6
 * Add WAYLAND_DEBUG=1 to see the buffer format (create_immed ... 875713089 = AR24 / ARGB8888).
 */
public class TranslucencyProbe {
  public static void main(String[] a) throws Exception {
    String mode = a.length > 0 ? a[0] : "undecorated";
    int secs = a.length > 1 ? Integer.parseInt(a[1]) : 6;
    GraphicsDevice gd = GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice();
    System.out.println("toolkit=" + Toolkit.getDefaultToolkit().getClass().getName() + " gc=" + gd.getDefaultConfiguration().getClass().getName());
    for (GraphicsDevice.WindowTranslucency t : GraphicsDevice.WindowTranslucency.values())
      System.out.println("supports " + t + "=" + gd.isWindowTranslucencySupported(t));
    SwingUtilities.invokeAndWait(() -> {
      JFrame f = new JFrame("jbliquid-probe");
      f.setUndecorated(!mode.equals("decorated"));
      if (!mode.equals("late")) makeTranslucent(f);
      JPanel p = new JPanel(new GridLayout(1, 3));
      p.setOpaque(false);
      p.add(label("CLEAR", null));
      p.add(label("HALF", new Color(255, 255, 255, 128)));
      p.add(label("SOLID", Color.RED));
      f.setContentPane(p);
      f.setSize(600, 240);
      f.setVisible(true);
      if (mode.equals("late")) new Timer(1000, e -> { ((Timer) e.getSource()).stop(); makeTranslucent(f); f.repaint(); }).start();
    });
    Thread.sleep(secs * 1000L);
    System.exit(0);
  }

  static void makeTranslucent(JFrame f) {
    Color clear = new Color(0, 0, 0, 0);
    try {
      f.setBackground(clear);
      System.out.println("Frame.setBackground(alpha 0) ok");
    } catch (IllegalComponentStateException decorated) {
      System.out.println("Frame.setBackground refused: " + decorated.getMessage() + "; using Window.setBackground");
      try {
        MethodHandles.privateLookupIn(Frame.class, MethodHandles.lookup())
            .findSpecial(Window.class, "setBackground", MethodType.methodType(void.class, Color.class), Frame.class).invoke((Frame) f, clear);
      } catch (UnsupportedOperationException peer) {
        System.out.println("peer.setOpaque refused (expected on WLToolkit): " + peer.getMessage());
      } catch (Throwable t) {
        System.out.println("Window.setBackground failed: " + t);
      }
    } catch (UnsupportedOperationException peer) {
      System.out.println("peer.setOpaque refused (expected on WLToolkit): " + peer.getMessage());
    }
    System.out.println("window opaque=" + f.isOpaque());
  }

  static JComponent label(String text, Color fill) {
    JLabel l = new JLabel(text, SwingConstants.CENTER) {
      @Override protected void paintComponent(Graphics g) {
        if (fill != null) { g.setColor(fill); g.fillRect(0, 0, getWidth(), getHeight()); }
        super.paintComponent(g);
      }
    };
    l.setForeground(Color.WHITE);
    l.setFont(l.getFont().deriveFont(28f));
    return l;
  }
}
