package com.wheezy.apps.vidcapproc.ui.elements;

import com.wheezy.apps.vidcapproc.data.Game;
import com.wheezy.apps.vidcapproc.data.GameCatalog;
import com.wheezy.apps.vidcapproc.data.GameSelection;
import com.wheezy.apps.vidcapproc.data.GameSort;

import java.util.function.Consumer;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.value.ChangeListener;
import javafx.collections.ListChangeListener;

import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;

/**
 * The game selector: a panel beside or below the main controls that is collapsed to a
 * narrow handle until the user clicks it. Expanded, it shows an icon for each displayed
 * game (and one for no game) and the user clicks one to select it.
 * <p>
 * The panel does not resize the window itself. It reports being expanded or collapsed
 * through {@link #expandedProperty()}, and the window follows.
 */
public class GameSelectorPanel extends BorderPane
{
  /** How wide the games are until resized: four game buttons in a row, beside the scroll bar. */
  public static final double CONTENT_WIDTH = 430;
  /** How tall the games are below the controls until resized: about three rows. */
  public static final double BOTTOM_CONTENT_HEIGHT = 360;
  /** The narrowest the games can be made: room for the Manage Games button and one column of icons. */
  public static final double MIN_CONTENT_WIDTH = 140;
  /** The shortest the games can be made below the controls: one row. */
  public static final double MIN_CONTENT_HEIGHT = 180;
  /** The width, or below the controls the height, of the strip that opens and closes the panel. */
  public static final double HANDLE_THICKNESS = 22;

  private final BooleanProperty expanded = new SimpleBooleanProperty(false);
  private final Button handle = new Button();
  private final VBox content = new VBox(8);
  private final Label gameNameLabel = new Label();
  private final FlowPane gamesPane = new FlowPane(6, 6);
  private final Button manageButton = new Button("Manage Games...");

  private final ListChangeListener<Game> catalogListener = change -> rebuild();
  private final ChangeListener<Game> selectionListener = (observable, oldGame, newGame) -> refreshSelection();
  private final ChangeListener<GameSort> sortListener = (observable, oldSort, newSort) -> rebuild();

  private GameCatalog catalog;
  private GameSelection selection;
  private GameSelectorButton noneButton;
  private Runnable onManageGames = () -> {};
  private Consumer<Game> onEditGame = game -> {};
  private GameSelectorSide side = GameSelectorSide.RIGHT;
  private double sideWidth = CONTENT_WIDTH;
  private double bottomWidth = CONTENT_WIDTH;
  private double bottomHeight = BOTTOM_CONTENT_HEIGHT;

  public GameSelectorPanel()
  {
    handle.setPadding(Insets.EMPTY);
    handle.setFont(Font.font(null, FontWeight.BOLD, 16)); // the arrow is the only clue that this is clickable
    handle.getStyleClass().add("selector-handle");
    handle.setOnAction(event -> toggle());

    gameNameLabel.setFont(Font.font(null, FontWeight.BOLD, 14));

    gamesPane.setPadding(new Insets(8));
    ScrollPane scroll = new ScrollPane(gamesPane);
    scroll.setFitToWidth(true);
    scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
    scroll.setMinHeight(0);
    VBox.setVgrow(scroll, Priority.ALWAYS);

    manageButton.setOnAction(event -> onManageGames.run());

    content.setPadding(new Insets(10));
    content.getChildren().addAll(gameNameLabel, scroll, manageButton);

    getStyleClass().add("app-surface");
    arrange();

    expanded.addListener((observable, wasExpanded, isExpanded) -> showExpanded(isExpanded));
    showExpanded(false);
    refreshSelection();
  }

  /**
   * The sizes the open games ask for: their width beside the controls, and their width and
   * height below them. They stretch to whatever room the window gives beyond that.
   */
  public void setContentSize(double newSideWidth, double newBottomWidth, double newBottomHeight)
  {
    sideWidth = newSideWidth;
    bottomWidth = newBottomWidth;
    bottomHeight = newBottomHeight;
    applySizes();
  }

  public GameSelectorSide getSide()
  {
    return side;
  }

  /** Lays the panel out for the side of the window it is on. The window decides where to put it. */
  public void setSide(GameSelectorSide newSide)
  {
    side = newSide;
    arrange();
    showExpanded(isExpanded());
  }

  /** The handle always sits between the main controls and the games. */
  private void arrange()
  {
    setTop(null);
    setLeft(null);
    setRight(null);
    setCenter(null);

    if (side == GameSelectorSide.BOTTOM)
    {
      setTop(handle);
    }
    else if (side == GameSelectorSide.LEFT)
    {
      setRight(handle);
    }
    else
    {
      setLeft(handle);
    }
    setCenter(content);
    applySizes();
  }

  private void applySizes()
  {
    if (side == GameSelectorSide.BOTTOM)
    {
      // A strip across the top. It asks for no width, so a collapsed panel doesn't widen the window.
      width(handle, 0, 0, Double.MAX_VALUE);
      height(handle, HANDLE_THICKNESS, HANDLE_THICKNESS, HANDLE_THICKNESS);
      // The window has no height to spare below the controls, so the panel asks for its own
      width(content, MIN_CONTENT_WIDTH, bottomWidth, Double.MAX_VALUE);
      height(content, MIN_CONTENT_HEIGHT, bottomHeight, Double.MAX_VALUE);
      setMinHeight(Region.USE_COMPUTED_SIZE);
      setPrefHeight(Region.USE_COMPUTED_SIZE);
    }
    else
    {
      width(handle, HANDLE_THICKNESS, HANDLE_THICKNESS, HANDLE_THICKNESS);
      height(handle, 0, 0, Double.MAX_VALUE);
      // The panel takes the height of the window instead of asking for its own
      width(content, MIN_CONTENT_WIDTH, sideWidth, Double.MAX_VALUE);
      height(content, 0, 0, Double.MAX_VALUE);
      setMinHeight(0);
      setPrefHeight(0);
    }
  }

  private static void width(Region node, double min, double pref, double max)
  {
    node.setMinWidth(min);
    node.setPrefWidth(pref);
    node.setMaxWidth(max);
  }

  private static void height(Region node, double min, double pref, double max)
  {
    node.setMinHeight(min);
    node.setPrefHeight(pref);
    node.setMaxHeight(max);
  }

  /**
   * Shows the games of the catalog and the selected game. Call again to switch to other
   * ones, which tests do to avoid touching the real games.
   */
  public void bind(GameCatalog newCatalog, GameSelection newSelection)
  {
    if (catalog != null)
    {
      catalog.getGames().removeListener(catalogListener);
      selection.selectedGameProperty().removeListener(selectionListener);
      catalog.sortProperty().removeListener(sortListener);
    }
    catalog = newCatalog;
    selection = newSelection;
    catalog.getGames().addListener(catalogListener);
    selection.selectedGameProperty().addListener(selectionListener);
    catalog.sortProperty().addListener(sortListener);
    rebuild();
  }

  /** @param action what the "Manage Games..." button does */
  public void setOnManageGames(Runnable action)
  {
    onManageGames = action == null ? () -> {} : action;
  }

  /** @param action what "Edit..." in a game icon's right-click menu does with that game */
  public void setOnEditGame(Consumer<Game> action)
  {
    onEditGame = action == null ? game -> {} : action;
  }

  public BooleanProperty expandedProperty()
  {
    return expanded;
  }

  public boolean isExpanded()
  {
    return expanded.get();
  }

  public void setExpanded(boolean isExpanded)
  {
    expanded.set(isExpanded);
  }

  public void toggle()
  {
    setExpanded(!isExpanded());
  }

  /** The icon buttons, starting with the one for no game. Tests use this: nodes inside a scroll pane cannot be looked up. */
  java.util.List<GameSelectorButton> gameButtons()
  {
    java.util.List<GameSelectorButton> buttons = new java.util.ArrayList<>();
    for (Node node : gamesPane.getChildren())
    {
      buttons.add((GameSelectorButton) node);
    }
    return buttons;
  }

  private void showExpanded(boolean isExpanded)
  {
    // A hidden node that is still managed would keep taking up room, so it is not managed either
    content.setVisible(isExpanded);
    content.setManaged(isExpanded);
    handle.setText(side.arrow(isExpanded));
    handle.setTooltip(new Tooltip(isExpanded ? "Hide the game selector" : "Show the game selector"));
  }

  /** Rebuilds the icons: one for no game, then one for each displayed game. */
  private void rebuild()
  {
    gamesPane.getChildren().clear();

    Game none = new Game(); // a stand-in with no title, which shows the default icon
    noneButton = new GameSelectorButton(none);
    noneButton.setOnAction(event -> selection.select(null));
    gamesPane.getChildren().add(noneButton);

    for (Game game : catalog.shownGames())
    {
      if (game.isDisplayed() && !game.isArchived())
      {
        GameSelectorButton button = new GameSelectorButton(game);
        button.setOnAction(event -> selection.select(game));
        button.setOnEditRequested(() -> onEditGame.accept(game));
        gamesPane.getChildren().add(button);
      }
    }
    refreshSelection();
  }

  /** Highlights the selected game's icon and shows its name. */
  private void refreshSelection()
  {
    Game current = selection == null ? null : selection.getSelectedGame();
    gameNameLabel.setText("Game: " + (current == null ? "None" : current.getGameTitle()));

    for (Node node : gamesPane.getChildren())
    {
      GameSelectorButton button = (GameSelectorButton) node;
      boolean isSelected = button == noneButton ? current == null : button.getGame() == current;
      if (isSelected)
      {
        button.selected();
      }
      else
      {
        button.unselected();
      }
    }
  }
}
