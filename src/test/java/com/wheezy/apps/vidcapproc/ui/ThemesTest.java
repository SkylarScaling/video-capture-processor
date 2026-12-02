package com.wheezy.apps.vidcapproc.ui;

import static com.wheezy.apps.vidcapproc.FxTestSupport.onFxThread;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.junit.After;
import org.junit.BeforeClass;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.wheezy.apps.vidcapproc.FxTestSupport;

import javafx.application.ColorScheme;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.stage.Stage;

public class ThemesTest
{
  private static final Color DARK_SURFACE = Color.web("#23262b");

  @Rule
  public TemporaryFolder temp = new TemporaryFolder();

  @BeforeClass
  public static void startToolkit()
  {
    FxTestSupport.startToolkit();
    Platform.setImplicitExit(false); // closing a test's window must not stop the toolkit
  }

  @After
  public void restore() throws Exception
  {
    onFxThread(() -> Themes.setTheme(Theme.SYSTEM));
  }

  @Test
  public void followsTheSystemUntilAThemeIsChosen()
  {
    assertTrue(Themes.isDark(Theme.SYSTEM, ColorScheme.DARK));
    assertFalse(Themes.isDark(Theme.SYSTEM, ColorScheme.LIGHT));
    assertTrue(Themes.isDark(Theme.DARK, ColorScheme.LIGHT));
    assertFalse(Themes.isDark(Theme.LIGHT, ColorScheme.DARK));
  }

  @Test
  public void readsTheStoredName()
  {
    assertEquals(Theme.DARK, Theme.fromSetting("DARK"));
    assertEquals(Theme.LIGHT, Theme.fromSetting("LIGHT"));
    assertEquals(Theme.SYSTEM, Theme.fromSetting(null));
    assertEquals(Theme.SYSTEM, Theme.fromSetting("purple"));
  }

  @Test
  public void everyScreenIsWhiteWhenLightAndDarkWhenDark() throws Exception
  {
    FxTestSupport.useTemporaryAppData(temp.getRoot());
    for (String fxml : List.of(VideoCaptureProcessorResources.VIDEO_CAPTURE_PROCESSOR_FXML,
        VideoCaptureProcessorResources.SETTINGS_DIALOG_FXML, VideoCaptureProcessorResources.GAME_MANAGER_FXML,
        VideoCaptureProcessorResources.GAME_EDITOR_FXML, VideoCaptureProcessorResources.ICON_SEARCH_FXML,
        VideoCaptureProcessorResources.CLIP_EDITOR_FXML))
    {
      onFxThread(() ->
      {
        try
        {
          Region root = new FXMLLoader(getClass().getClassLoader().getResource(fxml)).load();
          Scene scene = new Scene(root);

          Themes.apply(scene, false);
          assertEquals(fxml, Color.WHITE, background(root));

          Themes.apply(scene, true);
          assertEquals(fxml, DARK_SURFACE, background(root));

          Themes.apply(scene, false);
          assertEquals(fxml, Color.WHITE, background(root));
        }
        catch (java.io.IOException e)
        {
          throw new RuntimeException(e);
        }
      });
    }
  }

  @Test
  public void aWindowWithoutItsOwnStylesheetIsThemedToo() throws Exception
  {
    onFxThread(() ->
    {
      StackPane root = new StackPane(new Label("text"));
      root.getStyleClass().add("app-surface");
      Scene scene = new Scene(root);

      Themes.apply(scene, true);
      Themes.apply(scene, true);

      assertEquals(DARK_SURFACE, background(root));
      assertEquals(1, scene.getStylesheets().size());
      assertEquals(1, root.getStyleClass().stream().filter(Themes.DARK_STYLE_CLASS::equals).count());
      assertEquals(ColorScheme.DARK, scene.getPreferences().getColorScheme());
    });
  }

  @Test
  public void changingTheThemeRestylesOpenWindowsAndNewOnesGetIt() throws Exception
  {
    onFxThread(() ->
    {
      Themes.install();
      Themes.setTheme(Theme.LIGHT);
      Stage first = new Stage();
      first.setScene(new Scene(new StackPane()));
      first.show();
      Stage second = new Stage();
      second.setScene(new Scene(new StackPane()));
      try
      {
        assertFalse(isDarkWindow(first));
        Themes.setTheme(Theme.DARK);
        assertTrue(isDarkWindow(first));

        second.show();
        assertTrue(isDarkWindow(second));
      }
      finally
      {
        first.close();
        second.close();
      }
    });
  }

  private static boolean isDarkWindow(Stage stage)
  {
    Parent root = stage.getScene().getRoot();
    return root.getStyleClass().contains(Themes.DARK_STYLE_CLASS);
  }

  private static Object background(Region root)
  {
    root.applyCss();
    return root.getBackground().getFills().get(0).getFill();
  }
}
