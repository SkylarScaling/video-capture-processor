package com.wheezy.apps.vidcapproc.controller;

import static com.wheezy.apps.vidcapproc.FxTestSupport.onFxThread;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.BeforeClass;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.wheezy.apps.vidcapproc.FxTestSupport;
import com.wheezy.apps.vidcapproc.FxTestSupport.AppData;
import com.wheezy.apps.vidcapproc.data.Game;
import com.wheezy.apps.vidcapproc.data.GameSort;
import com.wheezy.apps.vidcapproc.ui.VideoCaptureProcessorResources;
import com.wheezy.apps.vidcapproc.ui.elements.GamePanel;
import com.wheezy.apps.vidcapproc.utils.SaveActionType;
import com.wheezy.apps.vidcapproc.utils.VideoCaptureProcessorUtils;
import com.wheezy.apps.vidcapproc.utils.file.properties.VideoCaptureProcessorProperty;

import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.VBox;

/** Choosing the games' order in the manager, and what counts as using a game. */
public class GameSortScreensTest
{
  @Rule
  public TemporaryFolder temp = new TemporaryFolder();

  private Parent root;
  private GameManagerController controller;
  private final List<GameSort> asked = new ArrayList<>();
  private boolean answer;

  @BeforeClass
  public static void startToolkit()
  {
    FxTestSupport.startToolkit();
  }

  private AppData withGames(String... titles) throws Exception
  {
    AppData data = FxTestSupport.useTemporaryAppData(temp.getRoot());
    for (String title : titles)
    {
      Game game = new Game();
      game.setGameTitle(title);
      game.setDisplayed(true);
      data.catalog().add(game);
    }
    return data;
  }

  private void openManager() throws Exception
  {
    onFxThread(() ->
    {
      try
      {
        FXMLLoader loader = new FXMLLoader(
            getClass().getClassLoader().getResource(VideoCaptureProcessorResources.GAME_MANAGER_FXML));
        root = loader.load();
        controller = loader.getController();
        controller.setReplaceOrderConfirmation(sort ->
        {
          asked.add(sort);
          return answer;
        });
      }
      catch (IOException e)
      {
        throw new RuntimeException(e);
      }
    });
  }

  @SuppressWarnings("unchecked")
  private ComboBox<GameSort> sortBox()
  {
    return (ComboBox<GameSort>) root.lookup("#sortBox");
  }

  private List<GamePanel> rows()
  {
    VBox list = (VBox) ((ScrollPane) root.lookup("#gameScrollPane")).getContent();
    return list.getChildren().stream().map(node -> (GamePanel) node).toList();
  }

  private List<String> titles() throws Exception
  {
    return onFxThread(() -> rows().stream().map(row -> row.getGame().getGameTitle()).toList());
  }

  private void pressDown(int row) throws Exception
  {
    onFxThread(() ->
    {
      for (Node node : rows().get(row).lookupAll(".button"))
      {
        if ("▼".equals(((Button) node).getText()))
        {
          ((Button) node).fire();
          return;
        }
      }
    });
  }

  @Test
  public void theManagerOffersTheFourOrdersAndShowsTheChosenOne() throws Exception
  {
    AppData data = withGames("Beta", "Alpha", "Gamma");
    openManager();

    assertEquals(List.of(GameSort.TITLE, GameSort.DATE_ADDED, GameSort.RECENTLY_USED, GameSort.CUSTOM),
        onFxThread(() -> List.copyOf(sortBox().getItems())));
    assertEquals(GameSort.CUSTOM, onFxThread(() -> sortBox().getValue()));

    onFxThread(() -> sortBox().setValue(GameSort.TITLE));

    assertEquals(GameSort.TITLE, data.catalog().getSort());
    assertEquals(List.of("Alpha", "Beta", "Gamma"), titles());
  }

  @Test
  public void anArrowInAnotherOrderAsksAndCancellingChangesNothing() throws Exception
  {
    AppData data = withGames("Beta", "Alpha", "Gamma");
    data.catalog().setSort(GameSort.TITLE);
    openManager();

    pressDown(0);

    assertEquals(List.of(GameSort.TITLE), asked);
    assertEquals(GameSort.TITLE, data.catalog().getSort());
    assertEquals(List.of("Alpha", "Beta", "Gamma"), titles());
  }

  @Test
  public void agreeingMovesTheRowAndSwitchesToCustomWithoutAskingAgain() throws Exception
  {
    AppData data = withGames("Beta", "Alpha", "Gamma");
    data.catalog().setSort(GameSort.TITLE);
    openManager();
    answer = true;

    pressDown(0);
    pressDown(1);

    assertEquals(List.of(GameSort.TITLE), asked);
    assertEquals(GameSort.CUSTOM, data.catalog().getSort());
    assertEquals(GameSort.CUSTOM, onFxThread(() -> sortBox().getValue()));
    assertEquals(List.of("Beta", "Gamma", "Alpha"), titles());
  }

  private final List<String> prompts = new ArrayList<>();

  /** Presses the number on a row, and answers the prompt it opens. */
  private void typePosition(int row, Integer typed) throws Exception
  {
    onFxThread(() ->
    {
      controller.setPositionPrompt((game, current, count) ->
      {
        prompts.add(game.getGameTitle() + " " + current + "/" + count);
        return Optional.ofNullable(typed);
      });
      ((Button) rows().get(row).lookup(".position-button")).fire();
    });
  }

  @Test
  public void theNumberButtonMovesAGameToThePositionTyped() throws Exception
  {
    AppData data = withGames("Four", "Three", "Two", "One");
    openManager();
    assertEquals(List.of("1", "2", "3", "4"), onFxThread(
        () -> rows().stream().map(row -> ((Button) row.lookup(".position-button")).getText()).toList()));

    typePosition(0, 3);

    assertEquals(List.of("One 1/4"), prompts);
    assertEquals(List.of("Two", "Three", "One", "Four"), titles());
    typePosition(3, 1);
    assertEquals(List.of("Four", "Two", "Three", "One"), titles());
    assertEquals("the custom order needs no warning", List.of(), asked);
    data.catalog().load();
    assertEquals(List.of("Four", "Two", "Three", "One"),
        data.catalog().shownGames().stream().map(Game::getGameTitle).toList());
  }

  @Test
  public void movingByNumberInAnotherOrderWarnsOnlyIfSomethingWouldMove() throws Exception
  {
    AppData data = withGames("Beta", "Alpha", "Gamma");
    data.catalog().setSort(GameSort.TITLE);
    openManager();

    typePosition(0, null);
    typePosition(0, 1);
    assertEquals(List.of(), asked);

    typePosition(0, 3);
    assertEquals(List.of(GameSort.TITLE), asked);
    assertEquals(GameSort.TITLE, data.catalog().getSort());

    answer = true;
    typePosition(0, 3);
    assertEquals(GameSort.CUSTOM, data.catalog().getSort());
    assertEquals(List.of("Beta", "Gamma", "Alpha"), titles());
  }

  @Test
  public void onlyAPositionInTheListIsAccepted()
  {
    assertEquals(Optional.of(3), GameManagerController.parsePosition(" 3 ", 3));
    for (String text : new String[] { "", "0", "4", "-1", "two", "1.5" })
    {
      assertEquals(text, Optional.empty(), GameManagerController.parsePosition(text, 3));
    }
  }

  private void saveCapture(AppData data, SaveActionType action) throws Exception
  {
    File capture = temp.newFolder("capture");
    Files.writeString(new File(capture, "2024-05-17 20-14-06.mp4").toPath(), "video");
    File destination = new File(temp.getRoot(), "saved");
    data.properties().setProperty(VideoCaptureProcessorProperty.CAPTURE_LOCATION_PROPERTY, capture.getPath());
    data.properties().setProperty(VideoCaptureProcessorProperty.KEEPERS_LOCATION_PROPERTY, destination.getPath());
    data.properties().setProperty(VideoCaptureProcessorProperty.CLIPS_LOCATION_PROPERTY, destination.getPath());
    var task = onFxThread(() -> VideoCaptureProcessorUtils.saveNewestFile(action, null));
    task.get();
    onFxThread(() -> {}); // the success handler has run by the time this does
  }

  @Test
  public void onlySelectingAGameDoesNotCountAsUsingIt() throws Exception
  {
    AppData data = withGames("One", "Two");

    onFxThread(() -> data.selection().select(data.catalog().find("One").orElseThrow()));

    assertNull(data.catalog().find("One").orElseThrow().getLastUsed());
  }

  @Test
  public void savingAKeeperUsesTheSelectedGame() throws Exception
  {
    AppData data = withGames("One", "Two");
    onFxThread(() -> data.selection().select(data.catalog().find("One").orElseThrow()));

    saveCapture(data, SaveActionType.SAVE_KEEPER);

    assertNotNull(data.catalog().find("One").orElseThrow().getLastUsed());
    assertNull(data.catalog().find("Two").orElseThrow().getLastUsed());
  }

  @Test
  public void savingAClipUsesTheSelectedGame() throws Exception
  {
    AppData data = withGames("One", "Two");
    onFxThread(() -> data.selection().select(data.catalog().find("Two").orElseThrow()));

    saveCapture(data, SaveActionType.SAVE_CLIP);

    assertNotNull(data.catalog().find("Two").orElseThrow().getLastUsed());
  }
}
