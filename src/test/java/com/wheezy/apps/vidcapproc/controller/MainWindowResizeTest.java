package com.wheezy.apps.vidcapproc.controller;

import static com.wheezy.apps.vidcapproc.FxTestSupport.onFxThread;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.util.List;
import java.util.Map;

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
import com.wheezy.apps.vidcapproc.ui.elements.MainWindowHeader;
import com.wheezy.apps.vidcapproc.utils.file.properties.VideoCaptureProcessorProperties;
import com.wheezy.apps.vidcapproc.utils.file.properties.VideoCaptureProcessorProperty;

import javafx.geometry.Rectangle2D;
import javafx.scene.control.MenuBar;
import javafx.scene.layout.HeaderBar;
import javafx.scene.layout.Region;
import javafx.stage.Screen;
import javafx.stage.Stage;

/** Resizing the main window, keeping its size through the selector, and between runs. */
public class MainWindowResizeTest
{
  @Rule
  public TemporaryFolder temp = new TemporaryFolder();

  private Stage stage;

  @BeforeClass
  public static void startToolkit()
  {
    FxTestSupport.startToolkit();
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

  private AppData show(Map<VideoCaptureProcessorProperty, String> settings) throws Exception
  {
    AppData data = FxTestSupport.useTemporaryAppData(temp.getRoot());
    settings.forEach(data.properties()::setProperty);
    data.properties().storeProperties();
    stage = onFxThread(() ->
    {
      VideoCaptureProcessorStage created = new VideoCaptureProcessorStage(
          VideoCaptureProcessorResources.VIDEO_CAPTURE_PROCESSOR_FXML, "test", false);
      Rectangle2D screen = Screen.getPrimary().getVisualBounds();
      created.setX(screen.getMinX() + 100);
      created.setY(screen.getMinY() + 40);
      created.show();
      return created;
    });
    settle();
    return data;
  }

  /** Lets the system report sizes and the window react to them, then lays it out. */
  private void settle() throws Exception
  {
    Thread.sleep(150);
    onFxThread(() ->
    {
      stage.getScene().getRoot().applyCss();
      stage.getScene().getRoot().layout();
    });
  }

  private Region region(String id)
  {
    return (Region) stage.getScene().getRoot().lookup("#" + id);
  }

  private GameSelectorPanel panel()
  {
    return (GameSelectorPanel) region("gameSelectorPanel");
  }

  private void resize(double wider, double taller) throws Exception
  {
    onFxThread(() ->
    {
      stage.setWidth(stage.getWidth() + wider);
      stage.setHeight(stage.getHeight() + taller);
    });
    settle();
  }

  private void toggle() throws Exception
  {
    onFxThread(() -> panel().toggle());
    settle();
  }

  @Test
  public void startsAtTheSmallestSize() throws Exception
  {
    show(Map.of());

    assertEquals(278, region("mainBody").getWidth(), 1);
    assertEquals(245, region("mainBody").getHeight(), 1);
    assertEquals(40, region("keepersButton").getHeight(), 1.5);
    // Within a pixel: screen scaling rounds each button to the pixels
    assertEquals(region("keepersButton").getHeight(), region("markClipButton").getHeight(), 1);
    assertTrue(stage.isResizable());
  }

  @Test
  public void theButtonsKeepTheirSizeInABiggerWindow() throws Exception
  {
    show(Map.of());
    double buttonWidth = region("keepersButton").getWidth();
    double buttonHeight = region("keepersButton").getHeight();

    resize(120, 150);

    assertEquals(376, region("mainControls").getWidth(), 1);
    assertEquals(buttonWidth, region("keepersButton").getWidth(), 1);
    assertEquals(buttonHeight, region("keepersButton").getHeight(), 1);
    assertEquals(region("keepersButton").getHeight(), region("clipsButton").getHeight(), 1);
  }

  @Test
  public void openingTheSelectorKeepsTheSizeAndEachPartKeepsItsOwn() throws Exception
  {
    show(Map.of());
    resize(100, 80);
    double closedWidth = stage.getWidth();
    double height = stage.getHeight();

    toggle();
    assertEquals(closedWidth + 430, stage.getWidth(), 2);
    assertEquals("the height is not reset", height, stage.getHeight(), 2);
    assertEquals(356, region("mainControls").getWidth(), 1);

    resize(150, 0);
    assertEquals("an open selector takes the extra width", 356, region("mainControls").getWidth(), 1);
    assertEquals(22 + 580, panel().getWidth(), 1);

    toggle();
    assertEquals(closedWidth, stage.getWidth(), 2);
    assertEquals(height, stage.getHeight(), 2);

    toggle();
    assertEquals("the selector's width is kept", closedWidth + 580, stage.getWidth(), 2);
  }


  @Test
  public void aSelectorBelowKeepsItsHeight() throws Exception
  {
    show(Map.of(VideoCaptureProcessorProperty.GAME_SELECTOR_SIDE_PROPERTY, "BOTTOM"));
    double closedHeight = stage.getHeight();

    toggle();
    resize(0, -100);
    assertEquals(245, region("mainControls").getHeight(), 1);
    toggle();
    assertEquals(closedHeight, stage.getHeight(), 2);
    toggle();
    assertEquals(closedHeight + 260, stage.getHeight(), 2);
  }

  @Test
  public void theSizeIsRememberedForTheNextRun() throws Exception
  {
    AppData data = show(Map.of());
    resize(100, 60);
    toggle();
    resize(80, 0);
    double width = stage.getWidth();
    double height = stage.getHeight();

    onFxThread(() -> stage.close());

    VideoCaptureProcessorProperties saved = new VideoCaptureProcessorProperties(
        new File(temp.getRoot(), "CapProcConfig.xml").getPath());
    saved.loadProperties();
    assertEquals(356, Double.parseDouble(saved.getProperty(VideoCaptureProcessorProperty.WINDOW_WIDTH_PROPERTY)), 2);
    assertEquals(510, Double.parseDouble(saved.getProperty(VideoCaptureProcessorProperty.SELECTOR_WIDTH_PROPERTY)), 2);

    show(Map.of(VideoCaptureProcessorProperty.GAME_SELECTOR_VISIBLE_PROPERTY,
        data.properties().getProperty(VideoCaptureProcessorProperty.GAME_SELECTOR_VISIBLE_PROPERTY),
        VideoCaptureProcessorProperty.WINDOW_WIDTH_PROPERTY,
        saved.getProperty(VideoCaptureProcessorProperty.WINDOW_WIDTH_PROPERTY),
        VideoCaptureProcessorProperty.WINDOW_HEIGHT_PROPERTY,
        saved.getProperty(VideoCaptureProcessorProperty.WINDOW_HEIGHT_PROPERTY),
        VideoCaptureProcessorProperty.SELECTOR_WIDTH_PROPERTY,
        saved.getProperty(VideoCaptureProcessorProperty.SELECTOR_WIDTH_PROPERTY)));

    assertEquals(width, stage.getWidth(), 2);
    assertEquals(height, stage.getHeight(), 2);
  }

  @Test
  public void sizesFromABiggerScreenAreShrunkToFitThisOne() throws Exception
  {
    show(Map.of(VideoCaptureProcessorProperty.WINDOW_WIDTH_PROPERTY, "900",
        VideoCaptureProcessorProperty.WINDOW_HEIGHT_PROPERTY, "9000",
        VideoCaptureProcessorProperty.SELECTOR_WIDTH_PROPERTY, "9000",
        VideoCaptureProcessorProperty.GAME_SELECTOR_VISIBLE_PROPERTY, "true"));
    Rectangle2D screen = onFxThread(() -> Screen.getPrimary().getVisualBounds());

    assertTrue("width " + stage.getWidth(), stage.getWidth() <= screen.getWidth() + 18);
    assertTrue("height " + stage.getHeight(), stage.getHeight() <= screen.getHeight() + 10);
    assertTrue(stage.getX() >= screen.getMinX() - 9);
    assertTrue(stage.getY() >= screen.getMinY() - 1);
    assertEquals("the selector gave way first", 900, region("mainControls").getWidth(), 1);
  }

  @Test
  public void togglingWhileMaximizedResizesOnRestore() throws Exception
  {
    show(Map.of());
    double width = stage.getWidth();

    onFxThread(() -> stage.setMaximized(true));
    settle();
    toggle();
    assertTrue("still maximized", stage.isMaximized());
    onFxThread(() -> stage.setMaximized(false));
    settle();

    assertEquals(width + 430, stage.getWidth(), 2);
    assertEquals(256, region("mainControls").getWidth(), 1);
  }

  @Test
  public void aShorterTitleBarShortensTheWindowAndNothingElse() throws Exception
  {
    show(Map.of());
    Thread.sleep(500); // until the window has looked at which screen it opened on
    resize(60, 40);
    double height = stage.getHeight();
    double controls = region("mainControls").getHeight();
    VideoCaptureProcessorController controller = (VideoCaptureProcessorController) ((VideoCaptureProcessorStage) stage)
        .getController();
    boolean wasCompact = ((MainWindowHeader) region("header")).isCompact();
    double difference = MainWindowHeader.HEIGHT - MainWindowHeader.COMPACT_HEIGHT;

    onFxThread(() -> controller.setCompactHeader(!wasCompact));
    settle();

    assertEquals(height + (wasCompact ? difference : -difference), stage.getHeight(), 2);
    assertEquals(controls, region("mainControls").getHeight(), 1);

    onFxThread(() -> controller.setCompactHeader(wasCompact));
    settle();

    assertEquals(height, stage.getHeight(), 2);
    assertEquals(controls, region("mainControls").getHeight(), 1);
  }

  @Test
  public void theTitleBarSuitsTheScreenTheWindowIsMovedTo() throws Exception
  {
    show(Map.of());
    List<Screen> screens = onFxThread(() -> List.copyOf(Screen.getScreens()));

    for (Screen screen : screens)
    {
      onFxThread(() ->
      {
        stage.setX(screen.getVisualBounds().getMinX() + 100);
        stage.setY(screen.getVisualBounds().getMinY() + 40);
      });
      Thread.sleep(900); // for the window to stop moving, and any change of scaling to pass
      settle();

      boolean isLow = onFxThread(() -> MainWindowHeader.isLowResolution(screen));
      assertEquals(screen.toString(), isLow ? MainWindowHeader.COMPACT_HEIGHT : MainWindowHeader.HEIGHT,
          region("header").getHeight(), 1);
      assertEquals(screen.toString(), 245, region("mainBody").getHeight(), 1);
    }
  }

  @Test
  public void theTitleBarNeverWidensTheWindow() throws Exception
  {
    show(Map.of(VideoCaptureProcessorProperty.GAME_SELECTOR_SIDE_PROPERTY, "BOTTOM"));

    assertEquals(256, region("mainBody").getWidth(), 1);
    MenuBar menus = ((MainWindowHeader) region("header")).getMenuBar();
    double menusEnd = onFxThread(() -> menus.localToScene(menus.getBoundsInLocal()).getMaxX());
    double buttons = onFxThread(() -> HeaderBar.getRightSystemInset(stage).getWidth());
    assertTrue("menus end at " + menusEnd + ", buttons take " + buttons,
        menusEnd <= stage.getScene().getWidth() - buttons);
  }

  @Test
  public void aWindowReachingIntoTheNextMonitorStaysOnTheOneItMostlyCovers()
  {
    Rectangle2D center = new Rectangle2D(0, 0, 1920, 1080);
    Rectangle2D left = new Rectangle2D(-1920, 0, 1920, 1080);
    // In the lower right corner of the left monitor, a few pixels over onto the center one
    Rectangle2D window = new Rectangle2D(-300, 900, 310, 200);
    assertEquals(left, VideoCaptureProcessorController.mostCovered(window, List.of(center, left)).orElseThrow());
    assertEquals("no screens", java.util.Optional.empty(),
        VideoCaptureProcessorController.mostCovered(window, List.of()));
  }

  @Test
  public void aWindowOffTheScreenIsBroughtBackOnlyByWhatItIsOver()
  {
    assertEquals("fits", 100, VideoCaptureProcessorController.within(100, 300, 0, 1000, 8), 0);
    assertEquals("a frame's width over is left alone", 707,
        VideoCaptureProcessorController.within(707, 300, 0, 1000, 8), 0);
    assertEquals("past the end", 708, VideoCaptureProcessorController.within(900, 300, 0, 1000, 8), 0);
    assertEquals("past the start", -8, VideoCaptureProcessorController.within(-200, 300, 0, 1000, 8), 0);
    assertEquals("too big: the start wins", -8, VideoCaptureProcessorController.within(50, 1200, 0, 1000, 8), 0);
  }
}
