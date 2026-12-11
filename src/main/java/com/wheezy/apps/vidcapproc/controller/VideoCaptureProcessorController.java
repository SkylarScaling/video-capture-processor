package com.wheezy.apps.vidcapproc.controller;

import java.io.IOException;
import java.net.URL;
import java.util.List;
import java.util.Optional;
import java.util.ResourceBundle;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

import com.wheezy.apps.vidcapproc.data.Game;
import com.wheezy.apps.vidcapproc.data.GameCatalog;
import com.wheezy.apps.vidcapproc.data.GameSelection;
import com.wheezy.apps.vidcapproc.ui.ButtonFlash;
import com.wheezy.apps.vidcapproc.ui.MainWindowSize;
import com.wheezy.apps.vidcapproc.ui.Theme;
import com.wheezy.apps.vidcapproc.ui.Themes;
import com.wheezy.apps.vidcapproc.ui.VideoCaptureProcessorResources;
import com.wheezy.apps.vidcapproc.ui.components.VideoCaptureProcessorStage;
import com.wheezy.apps.vidcapproc.ui.elements.GameSelectorButton;
import com.wheezy.apps.vidcapproc.ui.elements.GameSelectorPanel;
import com.wheezy.apps.vidcapproc.ui.elements.GameSelectorSide;
import com.wheezy.apps.vidcapproc.ui.elements.MainWindowHeader;
import com.wheezy.apps.vidcapproc.utils.FileCleanupTask;
import com.wheezy.apps.vidcapproc.utils.FileMoveTask;
import com.wheezy.apps.vidcapproc.utils.SaveActionType;
import com.wheezy.apps.vidcapproc.utils.VideoCaptureProcessorUtils;
import com.wheezy.apps.vidcapproc.utils.file.properties.VideoCaptureProcessorProperties;
import com.wheezy.apps.vidcapproc.utils.file.properties.VideoCaptureProcessorProperty;
import com.wheezy.components.FXMLController;
import com.wheezy.utils.ui.AlertDialog;

import javafx.animation.Animation;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.concurrent.Worker;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.geometry.Dimension2D;
import javafx.geometry.Pos;
import javafx.geometry.Point2D;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert.AlertType;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;
import javafx.util.Duration;

public class VideoCaptureProcessorController extends FXMLController
{
  private static Logger logger = Logger.getLogger(VideoCaptureProcessorController.class.getName());

  private VideoCaptureProcessorProperties propertiesInstance;
  
  @FXML
  private GameSelectorButton gameButton;

  @FXML
  private GameSelectorPanel gameSelectorPanel;

  @FXML
  private Button keepersButton;

  @FXML
  private Button clipsButton;

  @FXML
  private Button markClipButton;

  @FXML
  private TextField clipLabelField;

  @FXML
  private TextField filenameLabelField;

  @FXML
  private Button cleanupButton;

  @FXML
  private Label statusLabel;

  @FXML
  private ProgressBar progressBar;

  @FXML
  private CheckMenuItem alwaysOnTopMenuItem;
  @FXML
  private RadioMenuItem themeSystemMenuItem;
  @FXML
  private RadioMenuItem themeLightMenuItem;
  @FXML
  private RadioMenuItem themeDarkMenuItem;

  @FXML
  private CheckMenuItem showGameSelectorMenuItem;

  @FXML
  private MainWindowHeader header;

  @FXML
  private BorderPane mainBody;

  @FXML
  private Region mainControls;

  @FXML
  private RadioMenuItem selectorLeftMenuItem;

  @FXML
  private RadioMenuItem selectorRightMenuItem;

  @FXML
  private RadioMenuItem selectorBottomMenuItem;

  /** Moves and cleanups in progress. Closing the window while this is above zero asks first. */
  private int runningTasks;

  /**
   * How much a window may hang over the edges of a screen and still count as fitting: Windows
   * gives windows invisible borders, so one that looks flush is a few pixels over.
   */
  private static final double SIDE_OVERHANG = 8;

  /** The sizes the user has given the window's parts. */
  private MainWindowSize size;

  /** Set once the window is showing, when it starts being sized and watched for resizing. */
  private boolean shown;

  /**
   * Running just after the window's screen scaling changed, as it does between monitors set to
   * different scales. Windows then resizes the window by itself, which is not the user's doing.
   */
  private final PauseTransition rescaling = new PauseTransition(Duration.millis(500));

  /** Runs once the window has stopped moving, to look at which screen it ended up on. */
  private final PauseTransition moving = new PauseTransition(Duration.millis(300));

  /** The selector changed while the window was maximized, so its normal size is out of date. */
  private boolean resizeWhenRestored;

  /** How far the window was last moved to keep a grown selector on the screen, and where that left it. */
  private Point2D pushed = Point2D.ZERO;
  private Point2D placedAt;

  /** Asks whether to close anyway while work is running. Replaceable so tests need no dialog. */
  private BooleanSupplier closeAnywayConfirmation = this::askToCloseAnyway;

  @Override
  public void setStage(Stage stage)
  {
    super.setStage(stage);
    if (stage != null)
    {
      header.attach(stage); // before it is shown: this decides what kind of window it is
      stage.setOnCloseRequest(this::closeRequested);
      stage.addEventHandler(WindowEvent.WINDOW_SHOWN, event -> windowShown());
      stage.addEventHandler(WindowEvent.WINDOW_HIDING, event -> rememberSize());
      stage.maximizedProperty().addListener((observable, wasMaximized, isMaximized) ->
      {
        if (!isMaximized && resizeWhenRestored)
        {
          Platform.runLater(() ->
          {
            resizeWhenRestored = false;
            setWindowSize();
          });
        }
      });
    }
  }

  @Override
  public void initialize(URL location, ResourceBundle resources)
  {
    super.initialize(location, resources);

    keepersButton.setTooltip(new Tooltip("Move latest video to keepers folder (F1)"));
    clipsButton.setTooltip(new Tooltip("Move latest video to clips folder (F2)"));
    markClipButton.setTooltip(new Tooltip("Mark the timestamp for a clip (F3)"));
    clipLabelField.setTooltip(new Tooltip("Add a label to the clip mark"));
    filenameLabelField.setTooltip(new Tooltip(
        "Text added to the saved file names, before the original name (used by Keepers and Clips)"));
    cleanupButton.setTooltip(new Tooltip("Delete all files from the capture folder"));

    // The scene doesn't exist until the stage wraps the loaded FXML, so wait for it
    markClipButton.sceneProperty().addListener((observable, oldScene, scene) ->
    {
      if (scene != null)
      {
        installHotkeys(scene);
      }
    });

    try
    {
      propertiesInstance = VideoCaptureProcessorProperties.getInstance();
      propertiesInstance.loadProperties();
    }
    catch (IOException ioe)
    {
      AlertDialog.displayErrorDialog("Error Reading Properties",
          "An error was encountered while reading from the properties file.", ioe.getMessage());

      logger.log(Level.SEVERE, "Property Read Error", ioe);
    }

    alwaysOnTopMenuItem.setSelected(propertiesInstance.isAlwaysOnTop());
    showTheme(propertiesInstance.getTheme());

    // After the properties are loaded: the remembered game and selector state come from them
    setUpGameSelector();
  }

  private void setUpGameSelector()
  {
    GameSelection selection = GameSelection.getInstance();
    gameSelectorPanel.bind(GameCatalog.getInstance(), selection);
    gameSelectorPanel.setOnManageGames(this::openGameManager);
    gameSelectorPanel.setOnEditGame(game -> GameEditorController.open(getStage(), GameCatalog.getInstance(), game));

    // The game button always shows the selected game, so it is useful even with the selector collapsed
    showSelectedGame(selection.getSelectedGame());
    selection.selectedGameProperty().addListener((observable, oldGame, newGame) -> showSelectedGame(newGame));

    // Start as the user left it. This comes before the listener below, so it neither saves nor resizes.
    size = MainWindowSize.load(propertiesInstance);
    GameSelectorSide side = propertiesInstance.getGameSelectorSide();
    gameSelectorPanel.setSide(side);
    menuItemFor(side).setSelected(true);
    gameSelectorPanel.setExpanded(Boolean
        .parseBoolean(propertiesInstance.getProperty(VideoCaptureProcessorProperty.GAME_SELECTOR_VISIBLE_PROPERTY)));
    arrange(); // the window takes its first size from this
    gameSelectorPanel.expandedProperty()
        .addListener((observable, wasExpanded, isExpanded) -> gameSelectorToggled(isExpanded));

    // The Games menu item, the game button and the strip on the panel all show and change the same state
    showGameSelectorMenuItem.selectedProperty().bindBidirectional(gameSelectorPanel.expandedProperty());
  }

  private void showSelectedGame(Game game)
  {
    gameButton.setGame(game == null ? new Game() : game);
  }

  /** Remembers whether the selector is open, and grows or shrinks the window to match. */
  private void gameSelectorToggled(boolean isExpanded)
  {
    remember(VideoCaptureProcessorProperty.GAME_SELECTOR_VISIBLE_PROPERTY, Boolean.toString(isExpanded));
    fitWindow(gameSelectorPanel.getSide(), !isExpanded);
  }

  /** The Games menu's Selector Position items: moves the selector and remembers where it was put. */
  @FXML
  void chooseSelectorSide(ActionEvent event)
  {
    GameSelectorSide side = event.getSource() == selectorLeftMenuItem ? GameSelectorSide.LEFT
        : event.getSource() == selectorBottomMenuItem ? GameSelectorSide.BOTTOM : GameSelectorSide.RIGHT;

    GameSelectorSide oldSide = gameSelectorPanel.getSide();
    boolean wasExpanded = gameSelectorPanel.isExpanded();
    gameSelectorPanel.setSide(side);
    remember(VideoCaptureProcessorProperty.GAME_SELECTOR_SIDE_PROPERTY, side.name());
    fitWindow(oldSide, wasExpanded);
  }

  private RadioMenuItem menuItemFor(GameSelectorSide side)
  {
    return switch (side)
    {
      case LEFT -> selectorLeftMenuItem;
      case RIGHT -> selectorRightMenuItem;
      case BOTTOM -> selectorBottomMenuItem;
    };
  }

  /**
   * Lays out the controls and the selector for the selector's side and state, at the
   * user's sizes. Whichever of the two should take up any extra room goes in the center:
   * the selector while it is open, otherwise the controls.
   */
  private void arrange()
  {
    GameSelectorSide side = gameSelectorPanel.getSide();
    boolean isExpanded = gameSelectorPanel.isExpanded();

    gameSelectorPanel.setContentSize(size.sideWidth(), size.bottomWidth(), size.bottomHeight());
    mainControls.setPrefSize(size.controlsWidth(), size.controlsHeight());
    // Above a wider selector the controls keep their width, and are centered
    mainControls.setMaxSize(side == GameSelectorSide.BOTTOM && isExpanded ? size.controlsWidth() : Double.MAX_VALUE,
        Double.MAX_VALUE);
    BorderPane.setAlignment(mainControls, Pos.TOP_CENTER);

    Node center = isExpanded ? gameSelectorPanel : mainControls;
    Node edge = isExpanded ? mainControls : gameSelectorPanel;
    Node top = side == GameSelectorSide.BOTTOM && isExpanded ? edge : null;
    Node bottom = side == GameSelectorSide.BOTTOM && !isExpanded ? edge : null;
    // Open on one side puts the controls on the other
    Node left = side != GameSelectorSide.BOTTOM && (side == GameSelectorSide.LEFT) != isExpanded ? edge : null;
    Node right = side != GameSelectorSide.BOTTOM && (side == GameSelectorSide.RIGHT) != isExpanded ? edge : null;

    if (mainBody.getCenter() != center || mainBody.getTop() != top || mainBody.getBottom() != bottom
        || mainBody.getLeft() != left || mainBody.getRight() != right)
    {
      // A node can only be in one place, so they all leave their old ones first
      mainBody.setCenter(null);
      mainBody.setTop(null);
      mainBody.setBottom(null);
      mainBody.setLeft(null);
      mainBody.setRight(null);
      mainBody.setCenter(center);
      mainBody.setTop(top);
      mainBody.setBottom(bottom);
      mainBody.setLeft(left);
      mainBody.setRight(right);
    }
  }

  /** Once the window is up: makes sure it fits the screen it opened on, and watches it being resized. */
  private void windowShown()
  {
    Stage stage = getStage();
    Scene scene = stage.getScene();
    scene.getRoot().applyCss();
    scene.getRoot().layout();
    shown = true;

    header.setCompact(isOnLowResolutionScreen(header.isCompact()));
    scene.getRoot().applyCss();
    scene.getRoot().layout();
    fitToScreen();
    // Looked at afterwards, once the window knows whether it was maximized rather than resized
    scene.widthProperty().addListener((observable, oldWidth, newWidth) -> Platform.runLater(this::windowResized));
    scene.heightProperty().addListener((observable, oldHeight, newHeight) -> Platform.runLater(this::windowResized));
    rescaling.setOnFinished(event -> restoreSize());
    stage.outputScaleXProperty().addListener((observable, oldScale, newScale) -> rescaling.playFromStart());
    moving.setOnFinished(event -> matchHeaderToScreen());
    stage.xProperty().addListener((observable, oldX, newX) -> moving.playFromStart());
    stage.yProperty().addListener((observable, oldY, newY) -> moving.playFromStart());
    if (Boolean.parseBoolean(propertiesInstance.getProperty(VideoCaptureProcessorProperty.WINDOW_MAXIMIZED_PROPERTY)))
    {
      stage.setMaximized(true);
    }
  }

  /**
   * @param otherwise the answer if the window is not on any screen
   * @return whether the screen under the middle of the window is a low resolution one
   */
  private boolean isOnLowResolutionScreen(boolean otherwise)
  {
    Stage stage = getStage();
    return Screen
        .getScreensForRectangle(stage.getX() + stage.getWidth() / 2, stage.getY() + stage.getHeight() / 2, 1, 1)
        .stream().findFirst().map(MainWindowHeader::isLowResolution).orElse(otherwise);
  }

  /** Gives the title bar the height that suits the screen the window is now on. */
  private void matchHeaderToScreen()
  {
    Stage stage = getStage();
    if (!stage.isShowing() || stage.isIconified())
    {
      return;
    }
    boolean isLow = isOnLowResolutionScreen(header.isCompact());
    if (isLow != header.isCompact())
    {
      setCompactHeader(isLow);
    }
  }

  /** Changes the height of the title bar, keeping everything under it the size it was. */
  void setCompactHeader(boolean isCompact)
  {
    Stage stage = getStage();
    windowResized(); // any resize so far was made with the old title bar
    header.setCompact(isCompact);
    stage.getScene().getRoot().applyCss();
    stage.getScene().getRoot().layout();
    if (stage.isMaximized() || resizeWhenRestored)
    {
      resizeWhenRestored = true;
    }
    else
    {
      setWindowSize();
    }
  }

  /**
   * Shrinks and moves a window that does not fit its screen, as can happen when the sizes
   * were saved on a bigger monitor or at a higher resolution.
   */
  private void fitToScreen()
  {
    Stage stage = getStage();
    Rectangle2D screen = screenAt(stage.getX(), stage.getY(), stage.getWidth(), stage.getHeight());
    shrinkToFit(screen);
    arrange();
    setWindowSize();
    stage.setX(within(stage.getX(), stage.getWidth(), screen.getMinX(), screen.getMaxX(), SIDE_OVERHANG));
    stage.setY(within(stage.getY(), stage.getHeight(), screen.getMinY(), screen.getMaxY(), 0));
  }

  private static Rectangle2D screenAt(double x, double y, double width, double height)
  {
    Rectangle2D window = new Rectangle2D(x, y, Math.max(1, width), Math.max(1, height));
    List<Rectangle2D> screens = Screen.getScreensForRectangle(window).stream().map(Screen::getVisualBounds).toList();
    return mostCovered(window, screens).orElse(Screen.getPrimary().getVisualBounds());
  }

  /**
   * The screen the window is mostly on. A window next to a monitor edge can reach into the next monitor
   * (the saved size is applied after it is placed), and the first screen listed is not necessarily its own.
   */
  static Optional<Rectangle2D> mostCovered(Rectangle2D window, List<Rectangle2D> screens)
  {
    Rectangle2D best = null;
    double bestArea = 0;
    for (Rectangle2D screen : screens)
    {
      double width = Math.min(window.getMaxX(), screen.getMaxX()) - Math.max(window.getMinX(), screen.getMinX());
      double height = Math.min(window.getMaxY(), screen.getMaxY()) - Math.max(window.getMinY(), screen.getMinY());
      double area = Math.max(0, width) * Math.max(0, height);
      if (best == null || area > bestArea)
      {
        best = screen;
        bestArea = area;
      }
    }
    return Optional.ofNullable(best);
  }

  private void shrinkToFit(Rectangle2D screen)
  {
    Dimension2D frame = frame();
    size.shrinkToFit(gameSelectorPanel.getSide(), gameSelectorPanel.isExpanded(),
        screen.getWidth() + 2 * SIDE_OVERHANG - frame.getWidth(),
        screen.getHeight() + SIDE_OVERHANG - frame.getHeight() - menuHeight());
  }

  /** How much bigger the window is than what is in it. It can differ between monitors, so it is not kept. */
  private Dimension2D frame()
  {
    Stage stage = getStage();
    return new Dimension2D(stage.getWidth() - stage.getScene().getWidth(),
        stage.getHeight() - stage.getScene().getHeight());
  }

  /** The height of what is above the body. */
  private double menuHeight()
  {
    Parent root = getStage().getScene().getRoot();
    return root.prefHeight(-1) - mainBody.prefHeight(-1);
  }

  /**
   * Where a window has to start, along one axis, to be on the screen. One that is over an
   * edge by no more than the overhang is left alone. If it cannot fit, its left or top edge wins.
   */
  static double within(double start, double length, double min, double max, double overhang)
  {
    double shown = start;
    if (shown + length > max + SIDE_OVERHANG)
    {
      shown = max + overhang - length;
    }
    if (shown < min - overhang)
    {
      shown = min - overhang;
    }
    return shown;
  }

  /** Gives the window the size its parts add up to, and stops the user making it too small for them. */
  private void setWindowSize()
  {
    Stage stage = getStage();
    GameSelectorSide side = gameSelectorPanel.getSide();
    boolean isExpanded = gameSelectorPanel.isExpanded();
    Dimension2D minimum = size.minimumBody(side, isExpanded);
    Dimension2D frame = frame();
    stage.setMinWidth(minimum.getWidth() + frame.getWidth());
    stage.setMinHeight(minimum.getHeight() + frame.getHeight() + menuHeight());
    // The parts ask for exactly these sizes. Unlike setting the width and height, which waits
    // for the next frame, this resizes at once, so the layout and the position stay in step.
    stage.sizeToScene();
  }

  /** Gives the window its own size again, unless it is maximized or minimized. */
  private void restoreSize()
  {
    Stage stage = getStage();
    if (stage.isShowing() && !stage.isMaximized() && !stage.isIconified() && !resizeWhenRestored)
    {
      setWindowSize();
    }
  }

  private void windowResized()
  {
    if (takeUserSize(gameSelectorPanel.getSide(), gameSelectorPanel.isExpanded()))
    {
      arrange();
    }
  }

  /**
   * Takes note of a window the user has resized, with the selector as given.
   *
   * @return whether the window was a different size from the one its parts add up to
   */
  private boolean takeUserSize(GameSelectorSide side, boolean isExpanded)
  {
    Stage stage = getStage();
    if (!shown || resizeWhenRestored || rescaling.getStatus() == Animation.Status.RUNNING || !stage.isShowing()
        || stage.isMaximized() || stage.isIconified())
    {
      return false;
    }
    // The size of what is in the window: unlike the window's own size, it has no frame to guess at
    Dimension2D body = size.body(side, isExpanded);
    double wider = noticeable(stage.getScene().getWidth() - body.getWidth());
    double taller = noticeable(stage.getScene().getHeight() - menuHeight() - body.getHeight());
    if (wider == 0 && taller == 0)
    {
      return false;
    }
    size.resize(side, isExpanded, wider, taller);
    return true;
  }

  /** Screen scaling can shift a size by a fraction of a pixel, which must not add up over time. */
  private static double noticeable(double change)
  {
    return Math.abs(change) < 2 ? 0 : change;
  }

  /** Saves the window's sizes, and whether it is maximized, for next time. */
  private void rememberSize()
  {
    windowResized();
    size.save(propertiesInstance);
    remember(VideoCaptureProcessorProperty.WINDOW_MAXIMIZED_PROPERTY, Boolean.toString(getStage().isMaximized()));
  }

  private void remember(VideoCaptureProcessorProperty property, String value)
  {
    propertiesInstance.setProperty(property, value);
    try
    {
      propertiesInstance.storeProperties();
    }
    catch (IOException e)
    {
      // Not worth interrupting the user over
      logger.log(Level.WARNING, "Property Store Error", e);
    }
  }

  /**
   * Resizes the window around the selector, and moves it so the main controls stay where
   * they were: a selector opening on the left grows the window to the left. If that would
   * put the new part off the screen, the window is moved to show it, and moved back by
   * the same amount the next time, unless the user has moved the window since.
   * <p>
   * The new position is worked out from the old one and the panel's fixed sizes. Asking
   * where the controls are straight after resizing is unreliable: with monitors at
   * different scales the answer is a few pixels out, and the window crept.
   *
   * @param oldSide     the side the selector was on
   * @param wasExpanded whether it was open
   */
  private void fitWindow(GameSelectorSide oldSide, boolean wasExpanded)
  {
    Stage stage = getStage();
    if (stage == null || !stage.isShowing() || !shown)
    {
      arrange();
      return;
    }
    if (stage.isMaximized() || resizeWhenRestored)
    {
      // A maximized window stays as it is; it gets its new size when it is restored
      resizeWhenRestored = true;
      arrange();
      return;
    }
    GameSelectorSide side = gameSelectorPanel.getSide();
    boolean isExpanded = gameSelectorPanel.isExpanded();
    takeUserSize(oldSide, wasExpanded); // in case it was resized a moment ago
    double oldControlsX = size.controlsX(oldSide, wasExpanded);
    Dimension2D oldBody = size.body(oldSide, wasExpanded);

    // Still the old position and size: nothing has resized the window yet
    Rectangle2D old = new Rectangle2D(stage.getX(), stage.getY(), stage.getWidth(), stage.getHeight());
    boolean stillWhereItWasPut = placedAt != null && placedAt.distance(old.getMinX(), old.getMinY()) < 1;
    Point2D home = new Point2D(old.getMinX(), old.getMinY());
    if (stillWhereItWasPut)
    {
      home = home.subtract(pushed);
    }

    Rectangle2D screen = screenAt(old.getMinX() + oldControlsX, old.getMinY(), 1, 1);
    shrinkToFit(screen); // a selector sized on a bigger screen
    arrange();
    setWindowSize();

    // The controls are always at the same height in the window, so only a side selector moves it
    double x = home.getX() - (size.controlsX(side, isExpanded) - oldControlsX);
    double y = home.getY();
    // Worked out from what changed, not read back from the window: scaling can report that a pixel out
    Dimension2D body = size.body(side, isExpanded);
    double width = old.getWidth() + body.getWidth() - oldBody.getWidth();
    double height = old.getHeight() + body.getHeight() - oldBody.getHeight();

    double shownX = reveal(x, width, old.getMinX(), old.getWidth(), screen.getMinX(), screen.getMaxX());
    double shownY = reveal(y, height, old.getMinY(), old.getHeight(), screen.getMinY(), screen.getMaxY());
    stage.setX(shownX);
    stage.setY(shownY);

    pushed = new Point2D(shownX - x, shownY - y);
    placedAt = new Point2D(stage.getX(), stage.getY());
  }

  /**
   * Where a window has to start, along one axis, so that what it has just grown by is on
   * the screen. A window that shrank, and an edge that did not move outwards, are left alone even if off the
   * screen: the user put it there. If the window cannot fit, its left or top edge wins.
   */
  static double reveal(double start, double length, double oldStart, double oldLength, double min, double max)
  {
    final double rounding = 2; // screen scaling can shift an edge by a fraction of a pixel
    if (length < oldLength - rounding)
    {
      return start; // a window that shrank is going back to where it was
    }
    double shown = start;
    if (shown + length > oldStart + oldLength + rounding && shown + length > max)
    {
      shown = max - length;
    }
    if (shown < oldStart - rounding && shown < min)
    {
      shown = min;
    }
    return shown;
  }

  /**
   * F1, F2 and F3 press the Keepers, Clips and Mark Clip buttons, so a hotkey does
   * exactly what a click does, and does nothing while a button is disabled (for
   * example during a file move).
   */
  private void installHotkeys(Scene scene)
  {
    scene.getAccelerators().put(new KeyCodeCombination(KeyCode.F1), keepersButton::fire);
    scene.getAccelerators().put(new KeyCodeCombination(KeyCode.F2), clipsButton::fire);
    scene.getAccelerators().put(new KeyCodeCombination(KeyCode.F3), markClipButton::fire);
  }

  /** Presses Keepers, Clips or Mark Clip as if clicked (for the tray icon); does nothing while the button is disabled. */
  public void triggerKeepers()
  {
    keepersButton.fire();
  }

  public void triggerClips()
  {
    clipsButton.fire();
  }

  public void triggerMarkClip()
  {
    markClipButton.fire();
  }

  @FXML
  void saveKeeper(ActionEvent event)
  {
    ButtonFlash.flash(keepersButton);
    startSave(SaveActionType.SAVE_KEEPER);
  }

  @FXML
  void saveClip(ActionEvent event)
  {
    ButtonFlash.flash(clipsButton);
    startSave(SaveActionType.SAVE_CLIP);
  }

  @FXML
  void markClip(ActionEvent event)
  {
    ButtonFlash.flash(markClipButton);
    String clipTime = VideoCaptureProcessorUtils.markClip(clipLabelField.getText());
    if (clipTime != null)
    {
      statusLabel.setText("Clip marked: " + clipTime);
      clipLabelField.clear();
    }
  }

  @FXML
  void cleanupFiles(ActionEvent event)
  {
    ButtonFlash.flash(cleanupButton);
    FileCleanupTask task = VideoCaptureProcessorUtils.cleanupCaptureDirectory();
    if (task != null)
    {
      // Marking a clip while the clip marks are being deleted would be pointless, so that is blocked too
      trackTask(task, List.of(keepersButton, clipsButton, markClipButton, cleanupButton),
          result -> result.succeeded(), "Cleanup complete", "Cleanup failed", null);
    }
  }

  private void startSave(SaveActionType action)
  {
    FileMoveTask task = VideoCaptureProcessorUtils.saveNewestFile(action, filenameLabelField.getText());
    if (task != null)
    {
      // Block repeat clicks, and a cleanup, until the move finishes. The label was used up by this save.
      trackTask(task, List.of(keepersButton, clipsButton, cleanupButton), result -> result.succeeded(),
          "Move complete", "Move failed", filenameLabelField::clear);
    }
  }

  /**
   * Keeps the given controls disabled while a background task runs, shows its
   * progress messages in the status line, and reports how it ended.
   *
   * @param succeeded decides, from the task's result, whether it counts as a success
   * @param onSuccess runs after a successful task, or null
   */
  <R> void trackTask(Task<R> task, List<? extends Node> disabledWhileRunning, Predicate<R> succeeded,
      String doneText, String failedText, Runnable onSuccess)
  {
    disabledWhileRunning.forEach(node -> node.setDisable(true));
    runningTasks++;

    // A task that reports no progress (a cleanup, or a move before its first file is done) shows as indeterminate
    progressBar.progressProperty().bind(task.progressProperty());
    progressBar.setVisible(true);

    task.messageProperty().addListener((observable, oldMessage, newMessage) -> statusLabel.setText(newMessage));
    task.stateProperty().addListener((observable, oldState, newState) ->
    {
      if (newState == Worker.State.SUCCEEDED || newState == Worker.State.FAILED || newState == Worker.State.CANCELLED)
      {
        boolean ok = newState == Worker.State.SUCCEEDED && succeeded.test(task.getValue());
        statusLabel.setText(ok ? doneText : failedText);
        disabledWhileRunning.forEach(node -> node.setDisable(false));
        if (--runningTasks == 0)
        {
          progressBar.progressProperty().unbind();
          progressBar.setVisible(false);
        }
        if (ok && onSuccess != null)
        {
          onSuccess.run();
        }
      }
    });
  }

  /**
   * Closing the window does not stop a running move or cleanup (their thread is not a daemon),
   * but the result dialogs would never be shown, so the user is asked first.
   */
  private void closeRequested(WindowEvent event)
  {
    if (runningTasks > 0 && !closeAnywayConfirmation.getAsBoolean())
    {
      event.consume();
    }
  }

  private boolean askToCloseAnyway()
  {
    ButtonType closeAnyway = new ButtonType("Close Anyway", ButtonBar.ButtonData.OK_DONE);
    ButtonType cancel = new ButtonType("Cancel", ButtonBar.ButtonData.CANCEL_CLOSE);
    return AlertDialog.displayChoiceDialog(getStage(), AlertType.CONFIRMATION, "Work in Progress",
        "Files are still being moved or deleted.",
        "If you close now the work will finish in the background, but you will not be told whether it succeeded.",
        closeAnyway, cancel).filter(button -> button == closeAnyway).isPresent();
  }

  /** For tests: replaces the "Close Anyway?" dialog. */
  void setCloseAnywayConfirmation(BooleanSupplier confirmation)
  {
    this.closeAnywayConfirmation = confirmation;
  }

  @FXML
  void openSettingsDialog(ActionEvent event)
  {
    VideoCaptureProcessorStage stage = new VideoCaptureProcessorStage(
        VideoCaptureProcessorResources.SETTINGS_DIALOG_FXML, "Settings", true);
    stage.initOwner(getStage()); // keeps the dialog above this window even when it is always on top
    stage.showAndWait();

    // The always-on-top setting may have changed
    boolean alwaysOnTop = propertiesInstance.isAlwaysOnTop();
    getStage().setAlwaysOnTop(alwaysOnTop);
    alwaysOnTopMenuItem.setSelected(alwaysOnTop);
    showTheme(propertiesInstance.getTheme()); // it may have changed too
  }

  /** Gives the windows a theme, and ticks it in the menu. */
  private void showTheme(Theme theme)
  {
    Themes.setTheme(theme);
    (switch (theme)
    {
      case SYSTEM -> themeSystemMenuItem;
      case LIGHT -> themeLightMenuItem;
      case DARK -> themeDarkMenuItem;
    }).setSelected(true);
  }

  /** The File menu's Theme items: applies the choice and remembers it. */
  @FXML
  void chooseTheme(ActionEvent event)
  {
    Theme theme = event.getSource() == themeLightMenuItem ? Theme.LIGHT
        : event.getSource() == themeDarkMenuItem ? Theme.DARK : Theme.SYSTEM;
    showTheme(theme);
    remember(VideoCaptureProcessorProperty.THEME_PROPERTY, theme.name());
  }

  /** The File menu's Always On Top item: applies the choice to the window and remembers it. */
  @FXML
  void toggleAlwaysOnTop(ActionEvent event)
  {
    boolean alwaysOnTop = alwaysOnTopMenuItem.isSelected();
    if (getStage() != null)
    {
      getStage().setAlwaysOnTop(alwaysOnTop);
    }
    propertiesInstance.setProperty(VideoCaptureProcessorProperty.ALWAYS_ON_TOP_PROPERTY,
        Boolean.toString(alwaysOnTop));
    try
    {
      propertiesInstance.storeProperties();
    }
    catch (IOException e)
    {
      // Not worth interrupting the user over
      logger.log(Level.WARNING, "Property Store Error", e);
    }
  }

  @FXML
  void manageGames(ActionEvent event)
  {
    openGameManager();
  }

  @FXML
  void toggleGameSelector(ActionEvent event)
  {
    gameSelectorPanel.toggle();
  }

  @FXML
  void editClipLabels(ActionEvent event)
  {
    VideoCaptureProcessorStage stage = new VideoCaptureProcessorStage(
        VideoCaptureProcessorResources.CLIP_EDITOR_FXML, "Clip Labels", true);
    stage.initOwner(getStage());
    stage.showAndWait();
  }

  private void openGameManager()
  {
    VideoCaptureProcessorStage stage = new VideoCaptureProcessorStage(
        VideoCaptureProcessorResources.GAME_MANAGER_FXML, "Manage Games", true);
    stage.initOwner(getStage());
    stage.showAndWait();
  }
}
