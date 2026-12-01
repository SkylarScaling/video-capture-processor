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

    assertSame(panel(), ((BorderPane) node("mainBody")).getBottom());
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
    assertNull(((BorderPane) node("mainBody")).getRight());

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
  public void aWindowIsKeptWithinTheScreen()
  {
    assertEquals(100, VideoCaptureProcessorController.within(100, 300, 0, 1000), 0);
    assertEquals(700, VideoCaptureProcessorController.within(900, 300, 0, 1000), 0);
    assertEquals(0, VideoCaptureProcessorController.within(-50, 300, 0, 1000), 0);
    assertEquals("too big: the top or left edge stays visible", 0,
        VideoCaptureProcessorController.within(20, 1200, 0, 1000), 0);
  }
}
