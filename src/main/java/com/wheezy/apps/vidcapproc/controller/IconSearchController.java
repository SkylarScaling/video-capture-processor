package com.wheezy.apps.vidcapproc.controller;

import java.net.URL;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.ResourceBundle;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.wheezy.apps.vidcapproc.ui.GameIcons;
import com.wheezy.apps.vidcapproc.ui.VideoCaptureProcessorResources;
import com.wheezy.apps.vidcapproc.ui.components.VideoCaptureProcessorStage;
import com.wheezy.apps.vidcapproc.utils.SteamGridDb;
import com.wheezy.apps.vidcapproc.utils.SteamGridDb.GameMatch;
import com.wheezy.apps.vidcapproc.utils.SteamGridDb.Icon;
import com.wheezy.components.FXMLController;

import javafx.concurrent.Task;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.stage.Window;

/**
 * Searches SteamGridDB for a game's icon and lets the user pick one of the first few square icons.
 * <p>
 * The asking and the downloading run on background threads ({@link SteamGridDb} knows nothing about
 * screens) and the results are shown on the FX thread. An answer that arrives after a newer search was
 * started is ignored.
 */
public class IconSearchController extends FXMLController
{
  private static final Logger logger = Logger.getLogger(IconSearchController.class.getName());

  /** How many icons are shown. */
  static final int ICON_LIMIT = 12;
  private static final double TILE_SIZE = 96;
  private static final double PICTURE_SIZE = 80;

  @FXML
  private TextField searchField;
  @FXML
  private Button searchButton;
  @FXML
  private HBox matchRow;
  @FXML
  private ComboBox<GameMatch> matchBox;
  @FXML
  private Label statusLabel;
  @FXML
  private ScrollPane iconsScroll;
  @FXML
  private FlowPane iconsPane;
  @FXML
  private Button useButton;

  private final ToggleGroup tiles = new ToggleGroup();
  private SteamGridDb client;
  private Path chosen;
  private int generation;
  private boolean showingMatches;

  /** What one search found: the games that match, and the icons of the best match. */
  record Found(List<GameMatch> matches, List<Icon> icons)
  {
  }

  @Override
  public void initialize(URL location, ResourceBundle resources)
  {
    super.initialize(location, resources);
    matchBox.valueProperty().addListener((observable, oldMatch, newMatch) ->
    {
      if (!showingMatches && newMatch != null)
      {
        showIcons(newMatch);
      }
    });
    tiles.selectedToggleProperty().addListener((observable, oldTile, newTile) -> useButton.setDisable(newTile == null));
  }

  /**
   * Opens the search on its own window and waits for the user to pick an icon or cancel.
   *
   * @param gameTitle searched for straight away
   * @return the downloaded icon, or empty if the user cancelled
   */
  public static Optional<Path> open(Window owner, String gameTitle, SteamGridDb client)
  {
    VideoCaptureProcessorStage stage = new VideoCaptureProcessorStage(
        VideoCaptureProcessorResources.ICON_SEARCH_FXML, "Search for a Game Icon", true);
    if (owner != null)
    {
      stage.initOwner(owner);
    }
    IconSearchController search = (IconSearchController) stage.getController();
    search.useClient(client);
    search.searchField.setText(gameTitle == null ? "" : gameTitle.strip());
    if (!search.searchField.getText().isEmpty())
    {
      search.runSearch(search.searchField.getText());
    }
    stage.showAndWait();
    return Optional.ofNullable(search.chosen);
  }

  /** Where to search. Tests give a client for a local server. */
  void useClient(SteamGridDb newClient)
  {
    client = newClient;
  }

  void setSearchText(String text)
  {
    searchField.setText(text);
  }

  /** How many icons are shown. Tests use this: nodes inside a scroll pane cannot be looked up. */
  int tileCount()
  {
    return iconsPane.getChildren().size();
  }

  /** The nth icon's button, for tests. */
  ToggleButton tile(int index)
  {
    return (ToggleButton) iconsPane.getChildren().get(index);
  }

  String status()
  {
    return statusLabel.getText();
  }

  boolean matchesShown()
  {
    return matchRow.isVisible();
  }

  boolean canUseIcon()
  {
    return !useButton.isDisable();
  }

  /** Picks another of the matching games, as the user does in the list. */
  void chooseMatch(int index)
  {
    matchBox.setValue(matchBox.getItems().get(index));
  }

  /** The path of the icon that was picked, or null. */
  Path chosenIcon()
  {
    return chosen;
  }

  @FXML
  void search(ActionEvent event)
  {
    String term = searchField.getText() == null ? "" : searchField.getText().strip();
    if (!term.isEmpty())
    {
      runSearch(term);
    }
  }

  /** Looks the game up and shows the best match's icons. @return the task, so that tests can wait for it */
  Task<Found> runSearch(String term)
  {
    int mine = startOver("Searching...");
    Task<Found> task = new Task<>()
    {
      @Override
      protected Found call() throws Exception
      {
        List<GameMatch> matches = client.searchGames(term);
        List<Icon> icons = matches.isEmpty() ? List.of() : client.squareIcons(matches.get(0).id(), ICON_LIMIT);
        return new Found(matches, icons);
      }
    };
    task.setOnSucceeded(event ->
    {
      if (mine != generation)
      {
        return;
      }
      Found found = task.getValue();
      showMatches(found.matches());
      if (found.matches().isEmpty())
      {
        statusLabel.setText("No game called \"" + term + "\" was found.");
      }
      else
      {
        showIconTiles(found.icons(), found.matches().get(0));
      }
    });
    task.setOnFailed(event -> failed(mine, task.getException()));
    start(task);
    return task;
  }

  /** Shows the icons of another of the matching games. @return the task, so that tests can wait for it */
  Task<List<Icon>> showIcons(GameMatch match)
  {
    int mine = startOver("Searching...");
    Task<List<Icon>> task = new Task<>()
    {
      @Override
      protected List<Icon> call() throws Exception
      {
        return client.squareIcons(match.id(), ICON_LIMIT);
      }
    };
    task.setOnSucceeded(event ->
    {
      if (mine == generation)
      {
        showIconTiles(task.getValue(), match);
      }
    });
    task.setOnFailed(event -> failed(mine, task.getException()));
    start(task);
    return task;
  }

  @FXML
  void useSelected(ActionEvent event)
  {
    if (tiles.getSelectedToggle() == null)
    {
      return;
    }
    Icon icon = (Icon) tiles.getSelectedToggle().getUserData();
    int mine = ++generation;
    statusLabel.setText("Downloading...");
    useButton.setDisable(true);
    Task<Path> task = download(icon);
    task.setOnSucceeded(done ->
    {
      if (mine == generation)
      {
        chosen = task.getValue();
        if (getStage() != null)
        {
          getStage().close();
        }
      }
    });
    task.setOnFailed(done -> failed(mine, task.getException()));
  }

  /** Downloads an icon. @return the task, so that tests can wait for it */
  Task<Path> download(Icon icon)
  {
    Task<Path> task = new Task<>()
    {
      @Override
      protected Path call() throws Exception
      {
        return client.download(icon.url());
      }
    };
    start(task);
    return task;
  }

  /** Clears the icons and shows what is happening. @return a number that identifies this search */
  private int startOver(String status)
  {
    iconsPane.getChildren().clear();
    tiles.selectToggle(null);
    statusLabel.setText(status);
    return ++generation;
  }

  private void showMatches(List<GameMatch> matches)
  {
    showingMatches = true;
    try
    {
      matchBox.getItems().setAll(matches);
      matchBox.setValue(matches.isEmpty() ? null : matches.get(0));
    }
    finally
    {
      showingMatches = false;
    }
    boolean several = matches.size() > 1;
    matchRow.setVisible(several);
    matchRow.setManaged(several);
  }

  private void showIconTiles(List<Icon> icons, GameMatch match)
  {
    iconsPane.getChildren().clear();
    for (Icon icon : icons)
    {
      iconsPane.getChildren().add(tileFor(icon));
    }
    statusLabel.setText(icons.isEmpty() ? "SteamGridDB has no square icons for " + match.name() + "."
        : "Pick an icon for " + match.name() + ".");
  }

  private ToggleButton tileFor(Icon icon)
  {
    // Loaded in the background, scaled down as it arrives
    double pixels = PICTURE_SIZE * GameIcons.PIXELS_PER_UNIT;
    ImageView picture = new ImageView(new Image(icon.url(), pixels, pixels, true, true, true));
    picture.setFitWidth(PICTURE_SIZE);
    picture.setFitHeight(PICTURE_SIZE);
    picture.setPreserveRatio(true);

    ToggleButton tile = new ToggleButton();
    tile.setGraphic(picture);
    tile.setToggleGroup(tiles);
    tile.setUserData(icon);
    tile.setMinSize(TILE_SIZE, TILE_SIZE);
    tile.setPrefSize(TILE_SIZE, TILE_SIZE);
    tile.setTooltip(new Tooltip(icon.size() + " x " + icon.size()));
    tile.setOnMouseClicked(click ->
    {
      if (click.getClickCount() == 2)
      {
        useSelected(null);
      }
    });
    return tile;
  }

  private void failed(int mine, Throwable problem)
  {
    logger.log(Level.WARNING, "Icon search failed", problem);
    if (mine == generation)
    {
      statusLabel.setText(problem == null || problem.getMessage() == null ? "The search failed."
          : problem.getMessage());
      useButton.setDisable(tiles.getSelectedToggle() == null);
    }
  }

  private static void start(Task<?> task)
  {
    Thread thread = new Thread(task, "icon-search");
    thread.setDaemon(true);
    thread.start();
  }
}
