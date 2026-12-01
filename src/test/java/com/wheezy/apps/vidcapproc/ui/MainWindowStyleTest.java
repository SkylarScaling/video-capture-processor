package com.wheezy.apps.vidcapproc.ui;

import static com.wheezy.apps.vidcapproc.FxTestSupport.onFxThread;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import org.junit.BeforeClass;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.wheezy.apps.vidcapproc.FxTestSupport;

import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.paint.Color;

/** The main window's stylesheet. */
public class MainWindowStyleTest
{
  @Rule
  public TemporaryFolder temp = new TemporaryFolder();

  @BeforeClass
  public static void startToolkit()
  {
    FxTestSupport.startToolkit();
  }

  private Parent loadStyled() throws Exception
  {
    FxTestSupport.useTemporaryAppData(temp.getRoot());
    return onFxThread(() ->
    {
      try
      {
        Parent root = new FXMLLoader(getClass().getClassLoader()
            .getResource(VideoCaptureProcessorResources.VIDEO_CAPTURE_PROCESSOR_FXML)).load();
        new Scene(root);
        root.applyCss();
        root.layout();
        return root;
      }
      catch (Exception e)
      {
        throw new RuntimeException(e);
      }
    });
  }

  @Test
  public void eachMainButtonHasItsOwnColor() throws Exception
  {
    Parent root = loadStyled();

    String[][] expected = { { "keepersButton", "#1f9d57" }, { "clipsButton", "#4c6ef5" },
        { "markClipButton", "#d97706" } };
    for (String[] button : expected)
    {
      // The second background layer is the face of the button; the first is its shadow
      Object face = onFxThread(() -> ((Button) root.lookup("#" + button[0])).getBackground().getFills().get(1).getFill());
      assertEquals(button[0], Color.web(button[1]), face);
    }
  }

  @Test
  public void theMainButtonsAreTheSameSize() throws Exception
  {
    Parent root = loadStyled();

    Button keepers = onFxThread(() -> (Button) root.lookup("#keepersButton"));
    for (String id : new String[] { "clipsButton", "markClipButton" })
    {
      Button button = onFxThread(() -> (Button) root.lookup("#" + id));
      assertEquals(id, keepers.getWidth(), button.getWidth(), 0.01);
      assertEquals(id, keepers.getHeight(), button.getHeight(), 0.01);
    }
  }

  @Test
  public void theStylesheetDoesNotUndoTheFlash() throws Exception
  {
    Parent root = loadStyled();

    for (String id : new String[] { "keepersButton", "clipsButton", "markClipButton", "cleanupButton" })
    {
      assertNotNull(id, onFxThread(() ->
      {
        Button button = (Button) root.lookup("#" + id);
        ButtonFlash.flash(button);
        root.applyCss();
        return button.getEffect();
      }));
    }
  }
}
