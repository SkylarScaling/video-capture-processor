package com.wheezy.apps.vidcapproc.ui;

import javafx.application.ColorScheme;
import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.scene.Scene;
import javafx.scene.layout.HeaderBar;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;

/**
 * Gives every window the chosen theme: the screens, the dialogs, and popups such as menus and
 * tooltips. The colors are all in {@code theme.css}; the dark ones apply to a window whose root
 * has the {@value #DARK_STYLE_CLASS} style class.
 * <p>
 * Use it on the FX thread only.
 */
public final class Themes
{
  public static final String DARK_STYLE_CLASS = "dark-theme";

  private static final String STYLESHEET = Themes.class.getResource("theme.css").toExternalForm();

  private static Theme theme = Theme.SYSTEM;
  private static boolean installed;

  private Themes()
  {
  }

  /** Starts theming windows as they open, and following the system's setting. Calling it again does nothing. */
  public static void install()
  {
    if (installed)
    {
      return;
    }
    installed = true;

    Window.getWindows().addListener((ListChangeListener<Window>) change ->
    {
      while (change.next())
      {
        change.getAddedSubList().forEach(Themes::apply);
      }
    });
    Platform.getPreferences().colorSchemeProperty().addListener((observable, oldScheme, newScheme) -> applyToAll());
    applyToAll();
  }

  public static Theme getTheme()
  {
    return theme;
  }

  /** Changes the theme, of the open windows too. */
  public static void setTheme(Theme newTheme)
  {
    theme = newTheme == null ? Theme.SYSTEM : newTheme;
    applyToAll();
  }

  public static boolean isDark()
  {
    return isDark(theme, Platform.getPreferences().getColorScheme());
  }

  static boolean isDark(Theme chosen, ColorScheme system)
  {
    return chosen == Theme.DARK || chosen == Theme.SYSTEM && system == ColorScheme.DARK;
  }

  /** Gives one window the current theme. */
  static void apply(Window window)
  {
    Scene scene = window.getScene();
    if (scene != null)
    {
      apply(scene, isDark());
    }
    // So do the buttons of a title bar the app draws itself
    if (window instanceof Stage stage && stage.getStyle() == StageStyle.EXTENDED)
    {
      HeaderBar.setSystemColorScheme(stage, isDark() ? ColorScheme.DARK : ColorScheme.LIGHT);
    }
  }

  static void apply(Scene scene, boolean dark)
  {
    // Dialogs and popups have no stylesheet of their own
    if (!scene.getStylesheets().contains(STYLESHEET))
    {
      scene.getStylesheets().add(STYLESHEET);
    }
    // The window's title bar follows too, where the system supports it
    scene.getPreferences().setColorScheme(dark ? ColorScheme.DARK : ColorScheme.LIGHT);

    if (scene.getRoot() != null)
    {
      scene.getRoot().getStyleClass().remove(DARK_STYLE_CLASS);
      if (dark)
      {
        scene.getRoot().getStyleClass().add(DARK_STYLE_CLASS);
      }
    }
  }

  private static void applyToAll()
  {
    // A copy: restyling a window must not trip over the list changing underneath
    Window.getWindows().stream().toList().forEach(Themes::apply);
  }
}
