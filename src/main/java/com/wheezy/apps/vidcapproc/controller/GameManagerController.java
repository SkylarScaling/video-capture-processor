package com.wheezy.apps.vidcapproc.controller;

import java.io.IOException;
import java.net.URL;
import java.util.List;
import java.util.Optional;
import java.util.ResourceBundle;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.wheezy.apps.vidcapproc.data.Game;
import com.wheezy.apps.vidcapproc.data.GameCatalog;
import com.wheezy.apps.vidcapproc.data.GameSort;
import com.wheezy.apps.vidcapproc.ui.elements.GamePanel;
import com.wheezy.components.FXMLController;
import com.wheezy.utils.ui.AlertDialog;

import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.WeakChangeListener;
import javafx.collections.ListChangeListener;
import javafx.collections.WeakListChangeListener;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.control.Alert.AlertType;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextInputDialog;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

/**
 * The game manager: lists every game and lets the user add, edit, delete, reorder
 * and show or hide them. Each change is saved straight away by the {@link GameCatalog}.
 */
public class GameManagerController extends FXMLController
{
  private static final Logger logger = Logger.getLogger(GameManagerController.class.getName());
  private static final ButtonType DELETE_BUTTON = new ButtonType("Delete", javafx.scene.control.ButtonBar.ButtonData.OTHER);

  private static final ButtonType REPLACE_ORDER_BUTTON = new ButtonType("Replace Custom Order",
      javafx.scene.control.ButtonBar.ButtonData.OTHER);

  /** Asks where to move a game. Replaceable so tests need no dialog. */
  interface PositionPrompt
  {
    /** @return the new position, counting from 1, or empty if the user cancelled */
    Optional<Integer> ask(Game game, int current, int count);
  }

  @FXML
  private CheckBox showArchivedBox;
  @FXML
  private ComboBox<GameSort> sortBox;
  @FXML
  private ScrollPane gameScrollPane;
  @FXML
  private VBox gameListBox;
  @FXML
  private Label summaryLabel;

  private GameCatalog catalog;

  // Held strongly here, and registered weakly, so a closed manager is not kept alive by the catalog
  private final ListChangeListener<Game> catalogListener = change -> refresh();
  private final ChangeListener<GameSort> sortListener = (observable, oldSort, newSort) -> refresh();

  /** Asks whether the custom order may be replaced, given the order shown now. Replaceable so tests need no dialog. */
  private Predicate<GameSort> replaceOrderConfirmation = this::askToReplaceCustomOrder;
  private PositionPrompt positionPrompt = this::askForPosition;

  /** An action that changes the catalog. */
  private interface CatalogChange
  {
    void run() throws IOException;
  }

  private final GamePanel.Actions actions = new GamePanel.Actions()
  {
    @Override
    public void toggleDisplayed(Game game)
    {
      attempt(() -> catalog.setDisplayed(game, !game.isDisplayed()));
    }

    @Override
    public void edit(Game game)
    {
      openEditor(game);
    }

    @Override
    public void delete(Game game)
    {
      Optional<ButtonType> answer = AlertDialog.displayChoiceDialog(owner(), AlertType.WARNING, "Delete Game",
          "Delete \"" + game.getGameTitle() + "\"?",
          "The game is removed from your list. Its icon file is not deleted.", DELETE_BUTTON, ButtonType.CANCEL);
      if (answer.isPresent() && answer.get() == DELETE_BUTTON)
      {
        attempt(() -> catalog.remove(game));
      }
    }

    @Override
    public void moveUp(Game game)
    {
      move(game, -1);
    }

    @Override
    public void moveDown(Game game)
    {
      move(game, 1);
    }

    @Override
    public void toggleArchived(Game game)
    {
      attempt(() -> catalog.setArchived(game, !game.isArchived()));
    }

    @Override
    public void changePosition(Game game)
    {
      List<Game> games = listedGames();
      int current = games.indexOf(game) + 1;
      positionPrompt.ask(game, current, games.size())
          .filter(position -> position != current)
          .ifPresent(position -> move(game, position - current));
    }
  };

  @Override
  public void initialize(URL location, ResourceBundle resources)
  {
    super.initialize(location, resources);
    showArchivedBox.selectedProperty().addListener((observable, wasShowing, isShowing) -> refresh());
    sortBox.getItems().setAll(GameSort.values());
    sortBox.valueProperty().addListener((observable, oldSort, newSort) -> chooseSort(newSort));
    useCatalog(GameCatalog.getInstance());

    // Tell the user about an unreadable games file once the window is up, not while it is loading
    Platform.runLater(() -> catalog.takeLoadFailure().ifPresent(message -> AlertDialog.displayErrorDialog(owner(),
        "Error Loading Games", "The saved games could not be read, so the list starts empty.", message)));
  }

  /** Shows the games of the given catalog, which tests use to avoid touching the real games file. */
  void useCatalog(GameCatalog newCatalog)
  {
    if (catalog != null)
    {
      catalog.getGames().removeListener(catalogListener);
    }
    catalog = newCatalog;
    catalog.getGames().addListener(new WeakListChangeListener<>(catalogListener));
    catalog.sortProperty().addListener(new WeakChangeListener<>(sortListener));
    refresh();
  }

  void setReplaceOrderConfirmation(Predicate<GameSort> confirmation)
  {
    replaceOrderConfirmation = confirmation;
  }

  void setPositionPrompt(PositionPrompt prompt)
  {
    positionPrompt = prompt;
  }

  private Optional<Integer> askForPosition(Game game, int current, int count)
  {
    TextInputDialog dialog = new TextInputDialog(Integer.toString(current));
    dialog.initOwner(owner());
    dialog.setTitle("Move Game");
    dialog.setHeaderText("Move \"" + game.getGameTitle() + "\" to which position?");
    dialog.setContentText("Position (1 to " + count + "):");
    dialog.getDialogPane().lookupButton(ButtonType.OK).disableProperty().bind(Bindings.createBooleanBinding(
        () -> parsePosition(dialog.getEditor().getText(), count).isEmpty(), dialog.getEditor().textProperty()));
    Platform.runLater(() -> dialog.getEditor().selectAll()); // so that typing replaces the current number
    return dialog.showAndWait().flatMap(text -> parsePosition(text, count));
  }

  /** @return the number typed, if it is a position in a list of {@code count} games */
  static Optional<Integer> parsePosition(String text, int count)
  {
    try
    {
      int position = Integer.parseInt(text.strip());
      return position >= 1 && position <= count ? Optional.of(position) : Optional.empty();
    }
    catch (NumberFormatException e)
    {
      return Optional.empty();
    }
  }

  private void chooseSort(GameSort sort)
  {
    if (sort != null && sort != catalog.getSort())
    {
      attempt(() -> catalog.setSort(sort));
      sortBox.setValue(catalog.getSort()); // back as it was if it could not be saved
    }
  }

  /** Moves a row. In any order but the custom one this replaces the custom order, so it asks first. */
  private void move(Game game, int offset)
  {
    GameSort sort = catalog.getSort();
    if (sort == GameSort.CUSTOM || replaceOrderConfirmation.test(sort))
    {
      attempt(() -> catalog.moveShown(game, offset, showArchivedBox.isSelected()));
    }
  }

  /** The games in the rows, in order: the archived ones only when they are asked for. */
  private List<Game> listedGames()
  {
    return catalog.shownGames(showArchivedBox.isSelected());
  }

  private boolean askToReplaceCustomOrder(GameSort sort)
  {
    Optional<ButtonType> answer = AlertDialog.displayChoiceDialog(owner(), AlertType.WARNING, "Replace Custom Order",
        "Replace your saved custom order?",
        "The games are sorted by " + sort + ". Moving one replaces your custom order with the order shown now, "
            + "with this move made, and switches to Custom.",
        REPLACE_ORDER_BUTTON, ButtonType.CANCEL);
    return answer.isPresent() && answer.get() == REPLACE_ORDER_BUTTON;
  }

  @FXML
  void addGame(ActionEvent event)
  {
    openEditor(null);
  }

  /** Rebuilds the rows from the catalog, keeping the scroll position. */
  private void refresh()
  {
    double scrollPosition = gameScrollPane.getVvalue();

    sortBox.setValue(catalog.getSort());
    List<Game> games = listedGames();
    gameListBox.getChildren().clear();
    for (int i = 0; i < games.size(); i++)
    {
      gameListBox.getChildren().add(new GamePanel(games.get(i), i + 1, games.size(), actions));
    }

    List<Game> active = catalog.shownGames(false);
    long displayed = active.stream().filter(Game::isDisplayed).count();
    int archived = catalog.getGames().size() - active.size();
    summaryLabel.setText(active.size() + (active.size() == 1 ? " game, " : " games, ") + displayed + " displayed"
        + (archived == 0 ? "" : ", " + archived + " archived"));

    // The new rows are not laid out yet, so put the scroll position back afterwards
    Platform.runLater(() -> gameScrollPane.setVvalue(scrollPosition));
  }

  private void openEditor(Game game)
  {
    GameEditorController.open(getStage(), catalog, game);
  }

  private void attempt(CatalogChange change)
  {
    try
    {
      change.run();
    }
    catch (IOException e)
    {
      logger.log(Level.SEVERE, "Game Save Error", e);
      AlertDialog.displayErrorDialog(owner(), "Error Saving Games",
          "Your change could not be saved, so it was undone.", e.getMessage());
    }
  }

  private Window owner()
  {
    return getStage();
  }
}
