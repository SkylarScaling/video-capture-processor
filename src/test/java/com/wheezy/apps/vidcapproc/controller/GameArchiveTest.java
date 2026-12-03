package com.wheezy.apps.vidcapproc.controller;

import static com.wheezy.apps.vidcapproc.FxTestSupport.onFxThread;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Optional;

import org.junit.BeforeClass;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.wheezy.apps.vidcapproc.FxTestSupport;
import com.wheezy.apps.vidcapproc.FxTestSupport.AppData;
import com.wheezy.apps.vidcapproc.data.Game;
import com.wheezy.apps.vidcapproc.data.GameCatalog;
import com.wheezy.apps.vidcapproc.data.GameValidation;
import com.wheezy.apps.vidcapproc.ui.VideoCaptureProcessorResources;
import com.wheezy.apps.vidcapproc.ui.elements.GamePanel;

import javafx.event.Event;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.VBox;

/** Putting games away in the archive, and bringing them back. */
public class GameArchiveTest
{
  @Rule
  public TemporaryFolder temp = new TemporaryFolder();

  private AppData data;
  private Parent root;

  @BeforeClass
  public static void startToolkit()
  {
    FxTestSupport.startToolkit();
  }

  /** Adds the games, oldest first, so the manager lists them the other way round. */
  private void withGames(String... titles) throws Exception
  {
    data = FxTestSupport.useTemporaryAppData(temp.getRoot());
    for (String title : titles)
    {
      Game game = new Game();
      game.setGameTitle(title);
      game.setDisplayed(true);
      data.catalog().add(game);
    }
  }

  private void openManager() throws Exception
  {
    root = onFxThread(() ->
    {
      try
      {
        return new FXMLLoader(getClass().getClassLoader().getResource(VideoCaptureProcessorResources.GAME_MANAGER_FXML))
            .load();
      }
      catch (IOException e)
      {
        throw new RuntimeException(e);
      }
    });
  }

  private Game game(String title)
  {
    return data.catalog().find(title).orElseThrow();
  }

  private List<GamePanel> rows()
  {
    VBox list = (VBox) ((ScrollPane) root.lookup("#gameScrollPane")).getContent();
    return list.getChildren().stream().map(node -> (GamePanel) node).toList();
  }

  private GamePanel row(String title)
  {
    return rows().stream().filter(row -> row.getGame().getGameTitle().equals(title)).findFirst().orElseThrow();
  }

  private List<String> titles() throws Exception
  {
    return onFxThread(() -> rows().stream().map(row -> row.getGame().getGameTitle()).toList());
  }

  private void press(String title, String button) throws Exception
  {
    onFxThread(() -> row(title).lookupAll(".button").stream().map(node -> (Button) node)
        .filter(found -> found.getText().equals(button)).findFirst().orElseThrow().fire());
  }

  private void showArchived(boolean show) throws Exception
  {
    onFxThread(() -> ((CheckBox) root.lookup("#showArchivedBox")).setSelected(show));
  }

  private String summary() throws Exception
  {
    return onFxThread(() -> ((Label) root.lookup("#summaryLabel")).getText());
  }

  @Test
  public void anArchivedGameIsListedOnlyWhenAskedForAndCanComeBack() throws Exception
  {
    withGames("One", "Two", "Three");
    openManager();
    assertFalse(onFxThread(() -> ((CheckBox) root.lookup("#showArchivedBox")).isSelected()));

    press("Two", "Archive");

    assertEquals(List.of("Three", "One"), titles());
    assertEquals("2 games, 2 displayed, 1 archived", summary());
    showArchived(true);
    assertEquals(List.of("Three", "Two", "One"), titles());
    assertEquals("2 games, 2 displayed, 1 archived", summary());

    press("Two", "Unarchive");
    showArchived(false);

    assertEquals(List.of("Three", "Two", "One"), titles());
    assertTrue("it is displayed again", game("Two").isDisplayed());
    assertEquals("3 games, 3 displayed", summary());
  }

  @Test
  public void clickingAnArchivedRowChangesNothing() throws Exception
  {
    withGames("One");
    data.catalog().setArchived(game("One"), true);
    openManager();
    showArchived(true);

    onFxThread(() -> Event.fireEvent(row("One"), new MouseEvent(MouseEvent.MOUSE_CLICKED, 0, 0, 0, 0,
        MouseButton.PRIMARY, 1, false, false, false, false, true, false, false, true, false, false, null)));

    assertTrue(game("One").isDisplayed());
  }

  @Test
  public void archivingIsSavedAndSurvivesAnEdit() throws Exception
  {
    withGames("One", "Two");
    data.catalog().setArchived(game("One"), true);
    Game renamed = new Game();
    renamed.setGameTitle("Uno");
    data.catalog().replace(game("One"), renamed);

    GameCatalog reloaded = new GameCatalog(new File(temp.getRoot(), "SavedGames.xml"));
    reloaded.load();

    assertTrue(reloaded.find("Uno").orElseThrow().isArchived());
    assertFalse(reloaded.find("Two").orElseThrow().isArchived());
    assertEquals("only archived games are marked", 1,
        Files.readString(new File(temp.getRoot(), "SavedGames.xml").toPath()).split("<archived>", -1).length - 1);
  }

  @Test
  public void archivingTheSelectedGameClearsTheSelection() throws Exception
  {
    withGames("One", "Two");
    onFxThread(() -> data.selection().select(game("One")));

    data.catalog().setArchived(game("One"), true);

    assertNull(data.selection().getSelectedGame());
    data.selection().restore("One");
    assertNull("nor is it restored", data.selection().getSelectedGame());
  }

  @Test
  public void movesSkipOverArchivedGamesThatAreNotListed() throws Exception
  {
    withGames("A", "B", "C", "D"); // listed D C B A
    data.catalog().setArchived(game("C"), true);
    openManager();

    press("B", "▲");

    assertEquals(List.of("B", "D", "A"), titles());
    showArchived(true);
    assertEquals(List.of("B", "D", "C", "A"), titles());
    showArchived(false);
    press("B", "▼");
    assertEquals(List.of("D", "B", "A"), titles());
    assertEquals(List.of("1", "2", "3"), onFxThread(
        () -> rows().stream().map(row -> ((Button) row.lookup(".position-button")).getText()).toList()));
  }

  @Test
  public void aTitleUsedInTheArchiveSaysSo() throws Exception
  {
    withGames("One");
    data.catalog().setArchived(game("One"), true);

    assertEquals(Optional.of("An archived game already has this title."),
        GameValidation.titleError("one", null, data.catalog()));
  }
}
