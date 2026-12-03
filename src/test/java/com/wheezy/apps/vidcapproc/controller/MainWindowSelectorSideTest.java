package com.wheezy.apps.vidcapproc.controller;

import static com.wheezy.apps.vidcapproc.FxTestSupport.onFxThread;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.io.File;

import org.junit.After;
import org.junit.BeforeClass;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.wheezy.apps.vidcapproc.FxTestSupport;
import com.wheezy.apps.vidcapproc.FxTestSupport.AppData;
import com.wheezy.apps.vidcapproc.ui.VideoCaptureProcessorResources;
import com.wheezy.apps.vidcapproc.ui.components.VideoCaptureProcessorStage;
import com.wheezy.apps.vidcapproc.ui.elements.GameSelectorPanel;
import com.wheezy.apps.vidcapproc.ui.elements.GameSelectorSide;
import com.wheezy.apps.vidcapproc.utils.file.properties.VideoCaptureProcessorProperties;
import com.wheezy.apps.vidcapproc.utils.file.properties.VideoCaptureProcessorProperty;

import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.layout.BorderPane;
import javafx.stage.Screen;
import javafx.stage.Stage;

/** Opening the game selector on the left, the right or below the main controls. */
public class MainWindowSelectorSideTest
{
  @Rule
  public TemporaryFolder temp = new TemporaryFolder();

  private Stage stage;

  @BeforeClass
  public static void startToolkit()
  {
    FxTestSupport.startToolkit();
    // Closing the window after each test must not shut JavaFX down for the tests that follow
    javafx.application.Platform.setImplicitExit(false);
  }

  @After
  public void closeWindow() throws Exception
  {
    if (stage != null)
    {
      onFxThread(() -> stage.close());
    }
  }

  /** Shows the main window in the middle of the screen, where it has room to grow in any direction. */
  private AppData show(String savedSide, boolean expanded) throws Exception
  {
    AppData data = FxTestSupport.useTemporaryAppData(temp.getRoot());
    if (savedSide != null)
    {
      data.properties().setProperty(VideoCaptureProcessorProperty.GAME_SELECTOR_SIDE_PROPERTY, savedSide);
    }
    data.properties().setProperty(VideoCaptureProcessorProperty.GAME_SELECTOR_VISIBLE_PROPERTY,
        Boolean.toString(expanded));
    data.properties().storeProperties();
    stage = onFxThread(() ->
    {
      VideoCaptureProcessorStage created = new VideoCaptureProcessorStage(
          VideoCaptureProcessorResources.VIDEO_CAPTURE_PROCESSOR_FXML, "test", false);
      Rectangle2D screen = Screen.getPrimary().getVisualBounds();
      created.setX(screen.getMinX() + screen.getWidth() / 2 - 140);
      created.setY(screen.getMinY() + 40);
      created.show();
      return created;
    });
    return data;
  }

  private Node node(String id)
  {
    return stage.getScene().getRoot().lookup("#" + id);
  }

  private GameSelectorPanel panel()
  {
    return (GameSelectorPanel) node("gameSelectorPanel");
  }

  private RadioMenuItem item(String text)
  {
    MenuBar bar = (MenuBar) node("menuBar");
    Menu games = bar.getMenus().get(1);
    Menu position = (Menu) games.getItems().stream().filter(i -> "Selector _Position".equals(i.getText())).findFirst()
        .orElseThrow();
    return (RadioMenuItem) position.getItems().stream().filter(i -> i.getText().equals(text)).findFirst().orElseThrow();
  }

  /** What a click on a radio item does: it becomes the selected one, then fires. */
  private void choose(String text) throws Exception
  {
    onFxThread(() ->
    {
      item(text).setSelected(true);
      item(text).fire();
    });
  }

  private Bounds onScreen(String id) throws Exception
  {
    return onFxThread(() ->
    {
      stage.getScene().getRoot().applyCss();
      stage.getScene().getRoot().layout();
      Node found = node(id);
      // The layout bounds, since the status line's shadow reaches outside the controls
      return found.localToScreen(found.getLayoutBounds());
    });
  }

  private Point2D controlsCorner() throws Exception
  {
    Bounds bounds = onScreen("mainControls");
    return new Point2D(bounds.getMinX(), bounds.getMinY());
  }

  @Test
  public void opensOnTheRightUntilChosen() throws Exception
  {
    show(null, false);

    assertSame(panel(), ((BorderPane) node("mainBody")).getRight());
    assertTrue(item("_Right").isSelected());
  }

  @Test
  public void startsOnTheSavedSide() throws Exception
  {
    show("BOTTOM", true);

    BorderPane body = (BorderPane) node("mainBody");
    assertSame("open, the panel takes up the room", panel(), body.getCenter());
    assertSame(node("mainControls"), body.getTop());
    assertTrue(item("_Bottom").isSelected());
    assertEquals(GameSelectorSide.BOTTOM, panel().getSide());
  }

  @Test
  public void eachSidePutsThePanelThereAndRemembersIt() throws Exception
  {
    show(null, true);

    choose("_Left");
    assertTrue(onScreen("gameSelectorPanel") + " | " + onScreen("mainControls") + " | window " + stage.getWidth(),
        onScreen("gameSelectorPanel").getMaxX() <= onScreen("mainControls").getMinX() + 1);
    assertSame(node("mainControls"), ((BorderPane) node("mainBody")).getRight());
    assertNull(((BorderPane) node("mainBody")).getLeft());

    choose("_Bottom");
    assertTrue(onScreen("gameSelectorPanel").getMinY() >= onScreen("mainControls").getMaxY() - 1);

    choose("_Right");
    assertTrue(onScreen("gameSelectorPanel").getMinX() >= onScreen("mainControls").getMaxX() - 1);

    choose("_Left");
    VideoCaptureProcessorProperties saved = new VideoCaptureProcessorProperties(
        new File(temp.getRoot(), "CapProcConfig.xml").getPath());
    saved.loadProperties();
    assertEquals(GameSelectorSide.LEFT, saved.getGameSelectorSide());
  }

  @Test
  public void theControlsStayPutWhileThePanelOpensClosesAndMoves() throws Exception
  {
    show("LEFT", false);
    // Far enough from the left edge for the selector to fit there
    onFxThread(() -> stage.setX(Screen.getPrimary().getVisualBounds().getMinX() + 600));
    Point2D start = controlsCorner();

    for (String side : new String[] { "_Left", "_Bottom", "_Right" })
    {
      choose(side);
      onFxThread(() -> panel().setExpanded(true));
      assertEquals(side + " open, x", start.getX(), controlsCorner().getX(), 2);
      assertEquals(side + " open, y", start.getY(), controlsCorner().getY(), 2);
      onFxThread(() -> panel().setExpanded(false));
      assertEquals(side + " closed, x", start.getX(), controlsCorner().getX(), 2);
      assertEquals(side + " closed, y", start.getY(), controlsCorner().getY(), 2);
    }
  }

  @Test
  public void theWindowGrowsSidewaysOrDownwardsToFit() throws Exception
  {
    show(null, false);
    double width = stage.getWidth();
    double height = stage.getHeight();

    onFxThread(() -> panel().setExpanded(true));
    assertTrue("wider on the right", stage.getWidth() > width + 400);
    assertEquals(height, stage.getHeight(), 2);

    choose("_Bottom");
    assertTrue("taller below", stage.getHeight() > height + GameSelectorPanel.BOTTOM_CONTENT_HEIGHT);
    assertTrue("only as wide as the games need", stage.getWidth() < width + 200);

    onFxThread(() -> panel().setExpanded(false));
    // The width measured at the start included the 22 pixel handle on the right
    assertEquals("a closed panel below adds no width", width - 22, stage.getWidth(), 2);
    assertTrue("just the handle is added", stage.getHeight() < height + 40);
  }

  @Test
  public void openingAndClosingNearACornerLeavesTheWindowWhereItWas() throws Exception
  {
    show("LEFT", false);
    Rectangle2D screen = onFxThread(() -> Screen.getPrimary().getVisualBounds());

    // Inside the corner, flush with it, and hanging past it (as a window's invisible borders do)
    for (String side : new String[] { "_Left", "_Right", "_Bottom" })
    {
      choose(side);
      for (double past : new double[] { -60, 0, 7, 100 })
      {
        onFxThread(() ->
        {
          stage.setX(screen.getMaxX() - stage.getWidth() + past);
          stage.setY(screen.getMaxY() - stage.getHeight() + past);
        });
        Point2D start = controlsCorner();
        for (int time = 1; time <= 3; time++)
        {
          String when = side + ", " + past + " past the corner, time " + time;
          onFxThread(() -> panel().setExpanded(true));
          if (side.equals("_Left"))
          {
            assertEquals(when + ": open, x", start.getX(), controlsCorner().getX(), 2);
            assertEquals(when + ": open, y", start.getY(), controlsCorner().getY(), 2);
          }
          onFxThread(() -> panel().setExpanded(false));
          assertEquals(when + ": closed, x", start.getX(), controlsCorner().getX(), 2);
          assertEquals(when + ": closed, y", start.getY(), controlsCorner().getY(), 2);
        }
      }
    }
  }

  /**
   * A creep of a pixel or two each time only shows over many openings, and only showed
   * on a monitor scaled differently from the main one, so every monitor is tried.
   */
  @Test
  public void manyOpeningsInTheCornerOfEveryScreenDoNotMoveTheWindow() throws Exception
  {
    show("LEFT", false);
    for (Screen screen : onFxThread(() -> java.util.List.copyOf(Screen.getScreens())))
    {
      Rectangle2D bounds = screen.getVisualBounds();
      onFxThread(() ->
      {
        stage.setX(bounds.getMaxX() - stage.getWidth() + 7);
        stage.setY(bounds.getMaxY() - stage.getHeight() + 7);
      });
      // The first time may settle the window onto a whole pixel
      toggleTwice();
      Point2D start = onFxThread(() -> new Point2D(stage.getX(), stage.getY()));

      for (int time = 1; time <= 10; time++)
      {
        toggleTwice();
        Point2D now = onFxThread(() -> new Point2D(stage.getX(), stage.getY()));
        assertEquals(bounds + ", time " + time + ", x", start.getX(), now.getX(), 0.5);
        assertEquals(bounds + ", time " + time + ", y", start.getY(), now.getY(), 0.5);
      }
    }
  }

  private void toggleTwice() throws Exception
  {
    onFxThread(() -> panel().toggle());
    Thread.sleep(50); // let the system report the new size, as it would between two clicks
    onFxThread(() -> panel().toggle());
    Thread.sleep(50);
  }

  @Test
  public void aSelectorOpeningPastTheScreenEdgeIsBroughtIntoView() throws Exception
  {
    show(null, false);
    Rectangle2D screen = onFxThread(() -> Screen.getPrimary().getVisualBounds());
    onFxThread(() -> stage.setX(screen.getMaxX() - stage.getWidth()));

    onFxThread(() -> panel().setExpanded(true));

    assertTrue(stage.getX() + stage.getWidth() <= screen.getMaxX() + 2);
  }

  @Test
  public void aWindowMovedByTheUserIsNotMovedBack() throws Exception
  {
    show(null, false);
    Rectangle2D screen = onFxThread(() -> Screen.getPrimary().getVisualBounds());
    onFxThread(() -> stage.setX(screen.getMaxX() - stage.getWidth()));
    onFxThread(() -> panel().setExpanded(true)); // pushed left to fit

    onFxThread(() -> stage.setX(screen.getMinX() + 100));
    Point2D moved = controlsCorner();
    onFxThread(() -> panel().setExpanded(false));

    assertEquals(moved.getX(), controlsCorner().getX(), 2);
  }

  @Test
  public void onlyWhatTheWindowGrewByIsMovedOntoTheScreen()
  {
    // reveal(start, length, oldStart, oldLength, screenStart, screenEnd)
    assertEquals("fits", 100, VideoCaptureProcessorController.reveal(100, 700, 100, 300, 0, 1000), 0);
    assertEquals("grew past the end", 300, VideoCaptureProcessorController.reveal(600, 700, 600, 300, 0, 1000), 0);
    assertEquals("grew past the start", 0, VideoCaptureProcessorController.reveal(-350, 700, 50, 300, 0, 1000), 0);
    assertEquals("already past the end and grew the other way", 307,
        VideoCaptureProcessorController.reveal(307, 700, 707, 300, 0, 1000), 0);
    assertEquals("shrinking never moves it", 707,
        VideoCaptureProcessorController.reveal(707, 300, 307, 700, 0, 1000), 0);
    assertEquals("a fraction of a pixel is not growth", 706.67,
        VideoCaptureProcessorController.reveal(706.67, 301, 707, 300, 0, 1000), 0);
    assertEquals("too big: the top or left edge stays visible", 0,
        VideoCaptureProcessorController.reveal(20, 1200, 20, 300, 0, 1000), 0);
  }
}
