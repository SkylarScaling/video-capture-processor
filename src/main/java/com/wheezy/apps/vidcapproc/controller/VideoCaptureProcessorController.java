package com.wheezy.apps.vidcapproc.controller;

import java.io.IOException;
import java.net.URL;
import java.util.List;
import java.util.ResourceBundle;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

import com.wheezy.apps.vidcapproc.data.Game;
import com.wheezy.apps.vidcapproc.data.GameCatalog;
import com.wheezy.apps.vidcapproc.data.GameSelection;
import com.wheezy.apps.vidcapproc.ui.ButtonFlash;
import com.wheezy.apps.vidcapproc.ui.VideoCaptureProcessorResources;
import com.wheezy.apps.vidcapproc.ui.components.VideoCaptureProcessorStage;
import com.wheezy.apps.vidcapproc.ui.elements.GameSelectorButton;
import com.wheezy.apps.vidcapproc.ui.elements.GameSelectorPanel;
import com.wheezy.apps.vidcapproc.ui.elements.GameSelectorSide;
import com.wheezy.apps.vidcapproc.utils.FileCleanupTask;
import com.wheezy.apps.vidcapproc.utils.FileMoveTask;
import com.wheezy.apps.vidcapproc.utils.SaveActionType;
import com.wheezy.apps.vidcapproc.utils.VideoCaptureProcessorUtils;
import com.wheezy.apps.vidcapproc.utils.file.properties.VideoCaptureProcessorProperties;
import com.wheezy.apps.vidcapproc.utils.file.properties.VideoCaptureProcessorProperty;
import com.wheezy.components.FXMLController;
import com.wheezy.utils.ui.AlertDialog;

import javafx.concurrent.Task;
import javafx.concurrent.Worker;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.geometry.Point2D;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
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
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;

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
  private CheckMenuItem showGameSelectorMenuItem;

  @FXML
  private BorderPane mainBody;

  @FXML
  private Node mainControls;

  @FXML
  private RadioMenuItem selectorLeftMenuItem;

  @FXML
  private RadioMenuItem selectorRightMenuItem;

  @FXML
  private RadioMenuItem selectorBottomMenuItem;

  /** Moves and cleanups in progress. Closing the window while this is above zero asks first. */
  private int runningTasks;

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
      stage.setOnCloseRequest(this::closeRequested);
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
    GameSelectorSide side = propertiesInstance.getGameSelectorSide();
    placeSelector(side);
    menuItemFor(side).setSelected(true);
    gameSelectorPanel.setExpanded(Boolean
        .parseBoolean(propertiesInstance.getProperty(VideoCaptureProcessorProperty.GAME_SELECTOR_VISIBLE_PROPERTY)));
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
    // The window has not been laid out again yet, so this is still where the controls are now
    Point2D controls = controlsOnScreen();
    remember(VideoCaptureProcessorProperty.GAME_SELECTOR_VISIBLE_PROPERTY, Boolean.toString(isExpanded));
    fitWindow(controls);
  }

  /** The Games menu's Selector Position items: moves the selector and remembers where it was put. */
  @FXML
  void chooseSelectorSide(ActionEvent event)
  {
    GameSelectorSide side = event.getSource() == selectorLeftMenuItem ? GameSelectorSide.LEFT
        : event.getSource() == selectorBottomMenuItem ? GameSelectorSide.BOTTOM : GameSelectorSide.RIGHT;

    Point2D controls = controlsOnScreen();
    placeSelector(side);
    remember(VideoCaptureProcessorProperty.GAME_SELECTOR_SIDE_PROPERTY, side.name());
    fitWindow(controls);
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

  private void placeSelector(GameSelectorSide side)
  {
    // A node can only be in one place, so it leaves its old one before taking the new one
    mainBody.setLeft(null);
    mainBody.setRight(null);
    mainBody.setBottom(null);
    gameSelectorPanel.setSide(side);
    switch (side)
    {
      case LEFT -> mainBody.setLeft(gameSelectorPanel);
      case RIGHT -> mainBody.setRight(gameSelectorPanel);
      case BOTTOM -> mainBody.setBottom(gameSelectorPanel);
    }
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

  /** Where the main controls are on the screen, or null while the window is not showing. */
  private Point2D controlsOnScreen()
  {
    Stage stage = getStage();
    return stage != null && stage.isShowing() ? mainControls.localToScreen(0, 0) : null;
  }

  /**
   * Resizes the window around the selector, and moves it so the main controls stay where
   * they were: a selector opening on the left grows the window to the left. If that would
   * put the new part off the screen, the window is moved to show it, and moved back by
   * the same amount the next time, unless the user has moved the window since.
   *
   * @param before where the controls were, or null if the window is not showing
   */
  private void fitWindow(Point2D before)
  {
    if (before == null)
    {
      return;
    }
    Stage stage = getStage();
    // Still the old position and size: nothing has resized the window yet
    Rectangle2D old = new Rectangle2D(stage.getX(), stage.getY(), stage.getWidth(), stage.getHeight());
    boolean stillWhereItWasPut = placedAt != null && placedAt.distance(old.getMinX(), old.getMinY()) < 1;
    Point2D home = stillWhereItWasPut ? before.subtract(pushed) : before;

    stage.sizeToScene();
    stage.getScene().getRoot().applyCss();
    stage.getScene().getRoot().layout();

    Point2D after = mainControls.localToScreen(0, 0);
    double x = stage.getX() + home.getX() - after.getX();
    double y = stage.getY() + home.getY() - after.getY();

    Rectangle2D screen = Screen.getScreensForRectangle(before.getX(), before.getY(), 1, 1).stream().findFirst()
        .orElse(Screen.getPrimary()).getVisualBounds();
    double shownX = reveal(x, stage.getWidth(), old.getMinX(), old.getWidth(), screen.getMinX(), screen.getMaxX());
    double shownY = reveal(y, stage.getHeight(), old.getMinY(), old.getHeight(), screen.getMinY(), screen.getMaxY());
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

  private void openGameManager()
  {
    VideoCaptureProcessorStage stage = new VideoCaptureProcessorStage(
        VideoCaptureProcessorResources.GAME_MANAGER_FXML, "Manage Games", true);
    stage.initOwner(getStage());
    stage.showAndWait();
  }
}
