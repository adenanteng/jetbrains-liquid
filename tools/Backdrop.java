/* Opaque test backdrop placed behind the trial IDE. Usage: java Backdrop.java <seconds> [stripes|black|white] */
import java.awt.*; import javax.swing.*;
/** Opaque test backdrop: left half 8px black/white stripes, right half solid magenta. */
public class Backdrop { public static void main(String[] a) throws Exception {
  int secs = Integer.parseInt(a[0]); String mode = a.length > 1 ? a[1] : "stripes";
  SwingUtilities.invokeAndWait(() -> { JFrame f = new JFrame("jbliquid-backdrop"); f.setUndecorated(true);
    f.setContentPane(new JComponent() { protected void paintComponent(Graphics g) { int w = getWidth(), h = getHeight();
      if (!mode.equals("stripes")) { g.setColor(mode.equals("white") ? Color.WHITE : Color.BLACK); g.fillRect(0, 0, w, h); return; }
      for (int x = 0; x < w / 2; x += 8) { g.setColor((x / 8) % 2 == 0 ? Color.BLACK : Color.WHITE); g.fillRect(x, 0, 8, h); }
      g.setColor(Color.MAGENTA); g.fillRect(w / 2, 0, w - w / 2, h); } });
    f.setSize(1400, 1000); f.setVisible(true); });
  Thread.sleep(secs * 1000L); System.exit(0); } }
