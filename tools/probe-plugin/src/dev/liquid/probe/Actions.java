package dev.liquid.probe;

import com.intellij.ide.ui.LafManager;
import com.intellij.ide.ui.laf.UIThemeLookAndFeelInfo;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.fileEditor.FileEditorManager;
import com.intellij.openapi.fileEditor.TextEditor;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.project.ProjectManager;
import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.openapi.ui.popup.JBPopup;
import com.intellij.openapi.ui.popup.JBPopupFactory;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.openapi.wm.IdeFrame;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;

/** DEV ONLY. Live checks triggered by files in the probe dir; they only touch the throwaway demo project. */
final class Actions {
  static final List<JBPopup> popups = new ArrayList<>();
  static final List<DialogWrapper> dialogs = new ArrayList<>();

  static JFrame frame() { for (Frame f : Frame.getFrames()) if (f instanceof IdeFrame && f.isShowing() && f instanceof JFrame jf) return jf; return null; }
  static Project project() { Project[] ps = ProjectManager.getInstance().getOpenProjects(); return ps.length > 0 ? ps[0] : null; }

  static void run(String what) {
    switch (what) {
      case "popup" -> { JBPopup p = JBPopupFactory.getInstance().createPopupChooserBuilder(List.of("alpha", "beta", "gamma", "delta", "epsilon", "zeta", "eta", "theta"))
          .setTitle("Liquid probe popup").createPopup(); popups.add(p); p.showInCenterOf(frame().getRootPane()); }
      case "dialog" -> { DialogWrapper d = new DialogWrapper(project(), true, DialogWrapper.IdeModalityType.MODELESS) {
          { setTitle("Liquid probe dialog"); init(); }
          @Override protected JComponent createCenterPanel() { JPanel p = new JPanel(new BorderLayout(8, 8)); p.add(new JLabel("Dialogs must stay opaque."), BorderLayout.NORTH); p.add(new JTextField("text field"), BorderLayout.CENTER); p.setPreferredSize(new Dimension(420, 160)); return p; } };
          dialogs.add(d); d.show(); }
      case "close" -> { popups.forEach(JBPopup::cancel); popups.clear(); dialogs.forEach(d -> d.close(DialogWrapper.CANCEL_EXIT_CODE)); dialogs.clear(); }
      case "openlong" -> { VirtualFile vf = LocalFileSystem.getInstance().refreshAndFindFileByPath(project().getBasePath() + "/long.py"); FileEditorManager.getInstance(project()).openFile(vf, true); }
      case "scroll" -> scroll(false);
      case "bench" -> scroll(true);
      case "repaint" -> { JFrame f = frame(); f.getRootPane().paintImmediately(f.getRootPane().getBounds()); }
      case "light", "dark" -> theme(what.equals("light"));
      case "dump" -> ProbeStartup.dump();
      case "bgtrace" -> bgtrace();
      case "zerolatency" -> ProbeStartup.log("editor.zero.latency.rendering=" + com.intellij.openapi.util.registry.Registry.get("editor.zero.latency.rendering").asBoolean()
          + " (system property " + System.getProperty("editor.zero.latency.rendering") + ")");
      case "plugins" -> SwingUtilities.invokeLater(() -> com.intellij.openapi.options.ShowSettingsUtil.getInstance().showSettingsDialog(
          project(), com.intellij.ide.plugins.PluginManagerConfigurable.class, c -> c.navigateToMarketplace(System.getProperty("liquid.probe.search", "rainbow"))));
      case "closedialogs" -> { for (Window w : Window.getWindows()) if (w instanceof Dialog d && d.isShowing()) d.dispose(); }
      case "deactivate" -> { JWindow w = new JWindow(); w.setSize(200, 100); w.setVisible(true); w.toFront(); new Timer(1500, e -> { w.dispose(); ((Timer) e.getSource()).stop(); }).start(); }
      case "keys" -> ProbeStartup.keys();
      default -> ProbeStartup.log("unknown action " + what);
    }
  }

  /** Logs who changes an IDE frame's background (class/method names only). */
  static void bgtrace() {
    JFrame f = frame();
    f.addPropertyChangeListener("background", ev -> {
      StringBuilder sb = new StringBuilder("frame background " + ev.getOldValue() + " -> " + ev.getNewValue() + "\n");
      for (StackTraceElement el : new Throwable().getStackTrace()) if (!el.getClassName().startsWith("java.") && !el.getClassName().startsWith("javax.")) sb.append("    at ").append(el).append('\n');
      ProbeStartup.log(sb.toString());
    });
    ProbeStartup.log("bgtrace installed");
  }

  static Editor editor() { var fe = FileEditorManager.getInstance(project()).getSelectedEditor(); return fe instanceof TextEditor te ? te.getEditor() : null; }

  /** Scrolls the selected editor through the file and repaints synchronously, timing the paint work. */
  static void scroll(boolean bench) {
    Editor e = editor(); if (e == null) { ProbeStartup.log("no editor"); return; }
    var sm = e.getScrollingModel(); sm.disableAnimation();
    int lh = e.getLineHeight(); JRootPane rp = frame().getRootPane();
    int steps = bench ? 300 : 40; long t0 = System.nanoTime();
    for (int i = 1; i <= steps; i++) {
      sm.scrollVertically(i * lh * 3);
      RepaintManager.currentManager(rp).paintDirtyRegions();
    }
    long ms = (System.nanoTime() - t0) / 1_000_000;
    if (bench) { sm.scrollVertically(0); RepaintManager.currentManager(rp).paintDirtyRegions(); }
    sm.enableAnimation();
    ProbeStartup.log((bench ? "bench" : "scroll") + " steps=" + steps + " ms=" + ms + " perStep=" + String.format("%.2f", ms / (double) steps)
        + " glassRootDB=" + rp.isDoubleBuffered() + " frameOpaque=" + frame().isOpaque());
  }

  static void theme(boolean light) {
    LafManager lm = LafManager.getInstance();
    UIThemeLookAndFeelInfo pick = null;
    for (var it = lm.getInstalledThemes().iterator(); it.hasNext(); ) {
      UIThemeLookAndFeelInfo i = it.next();
      if (i.isDark() != light && (pick == null || i.getName().contains("Islands"))) pick = i;
    }
    if (pick == null) { ProbeStartup.log("no theme"); return; }
    lm.setCurrentLookAndFeel(pick, false); lm.updateUI();
    ProbeStartup.log("theme " + pick.getName());
  }
}
