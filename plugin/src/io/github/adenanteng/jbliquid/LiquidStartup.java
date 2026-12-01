package io.github.adenanteng.jbliquid;

import com.intellij.ide.AppLifecycleListener;
import com.intellij.ide.ui.LafManager;
import com.intellij.ide.ui.LafManagerListener;
import com.intellij.openapi.editor.colors.EditorColorsListener;
import com.intellij.openapi.editor.colors.EditorColorsScheme;
import java.util.List;
import javax.swing.SwingUtilities;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Installs the glass when the first frame is created; follows theme and color-scheme changes. */
public final class LiquidStartup implements AppLifecycleListener, LafManagerListener, EditorColorsListener {
  @Override
  public void appFrameCreated(@NotNull List<String> commandLineArgs) {
    SwingUtilities.invokeLater(LiquidGlass::install);
  }

  @Override
  public void appStarted() {
    SwingUtilities.invokeLater(LiquidGlass::install);
  }

  @Override
  public void lookAndFeelChanged(@NotNull LafManager source) {
    SwingUtilities.invokeLater(LiquidGlass::themeChanged);
  }

  @Override
  public void globalSchemeChange(@Nullable EditorColorsScheme scheme) {
    SwingUtilities.invokeLater(LiquidGlass::themeChanged);
  }
}
