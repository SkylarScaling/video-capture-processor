package com.wheezy.apps.vidcapproc.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class GameSortTest
{
  @Rule
  public TemporaryFolder temp = new TemporaryFolder();

  private static Game game(String title)
  {
    Game game = new Game();
    game.setGameTitle(title);
    return game;
  }

  private File file()
  {
    return new File(temp.getRoot(), "SavedGames.xml");
  }

  private GameCatalog catalogWith(String... titles) throws IOException
  {
    GameCatalog catalog = new GameCatalog(file());
    for (String title : titles)
    {
      catalog.add(game(title));
    }
    return catalog;
  }

  private static List<String> shown(GameCatalog catalog)
  {
    return catalog.shownGames().stream().map(Game::getGameTitle).toList();
  }

  private GameCatalog reload() throws IOException
  {
    GameCatalog catalog = new GameCatalog(file());
    catalog.load();
    return catalog;
  }

  @Test
  public void anOlderFileKeepsItsOrderAsCustomAndAsDateAdded() throws IOException
  {
    Files.writeString(file().toPath(), "<gameCollection><gameSet><gameTitle>Old</gameTitle></gameSet>"
        + "<gameSet><gameTitle>Middle</gameTitle></gameSet><gameSet><gameTitle>New</gameTitle></gameSet>"
        + "</gameCollection>");
    GameCatalog catalog = reload();

    assertEquals(GameSort.CUSTOM, catalog.getSort());
    assertEquals(List.of("New", "Middle", "Old"), shown(catalog));
    catalog.setSort(GameSort.DATE_ADDED);
    assertEquals(List.of("New", "Middle", "Old"), shown(catalog));
    catalog.add(game("Newest"));
    assertEquals(List.of("Newest", "New", "Middle", "Old"), shown(catalog));
  }

  @Test
  public void sortsByTitleIgnoringCaseAndRemembersTheChoice() throws IOException
  {
    GameCatalog catalog = catalogWith("beta", "Gamma", "Alpha");

    catalog.setSort(GameSort.TITLE);

    assertEquals(List.of("Alpha", "beta", "Gamma"), shown(catalog));
    assertEquals(GameSort.TITLE, reload().getSort());
    assertEquals(List.of("Alpha", "beta", "Gamma"), shown(reload()));
    catalog.setSort(GameSort.CUSTOM);
    assertEquals("the custom order is untouched", List.of("Alpha", "Gamma", "beta"), shown(catalog));
  }

  @Test
  public void dateAddedDoesNotFollowTheArrows() throws IOException
  {
    GameCatalog catalog = catalogWith("One", "Two", "Three");

    catalog.moveShown(catalog.shownGames().get(0), 1);

    assertEquals(List.of("Two", "Three", "One"), shown(catalog));
    catalog.setSort(GameSort.DATE_ADDED);
    assertEquals(List.of("Three", "Two", "One"), shown(reload()));
  }

  @Test
  public void recentlyUsedPutsSavedForGamesFirstThenTheNewest() throws IOException
  {
    GameCatalog catalog = catalogWith("One", "Two", "Three", "Four");
    catalog.setSort(GameSort.RECENTLY_USED);
    assertEquals(List.of("Four", "Three", "Two", "One"), shown(catalog));

    catalog.markUsed(catalog.find("One").orElseThrow());
    catalog.markUsed(catalog.find("Two").orElseThrow());

    assertEquals(List.of("Two", "One", "Four", "Three"), shown(catalog));
    assertEquals(List.of("Two", "One", "Four", "Three"), shown(reload()));
  }

  @Test
  public void anEditKeepsTheDates() throws IOException
  {
    GameCatalog catalog = catalogWith("One", "Two");
    catalog.markUsed(catalog.find("One").orElseThrow());
    Game one = catalog.find("One").orElseThrow();

    catalog.replace(one, game("Renamed"));

    Game renamed = catalog.find("Renamed").orElseThrow();
    assertEquals(one.getDateAdded(), renamed.getDateAdded());
    assertNotNull(renamed.getLastUsed());
    assertNull(catalog.find("Two").orElseThrow().getLastUsed());
  }

  @Test
  public void movingInAnotherOrderMakesThatTheCustomOrder() throws IOException
  {
    GameCatalog catalog = catalogWith("Beta", "Delta", "Alpha", "Charlie");
    catalog.setSort(GameSort.TITLE);

    catalog.moveShown(catalog.find("Delta").orElseThrow(), -1);

    assertEquals(GameSort.CUSTOM, catalog.getSort());
    assertEquals(List.of("Alpha", "Beta", "Delta", "Charlie"), shown(catalog));
    assertEquals(List.of("Alpha", "Beta", "Delta", "Charlie"), shown(reload()));
  }

  @Test
  public void movingPastAnEndChangesNothing() throws IOException
  {
    GameCatalog catalog = catalogWith("Beta", "Alpha");
    catalog.setSort(GameSort.TITLE);

    catalog.moveShown(catalog.find("Alpha").orElseThrow(), -1);

    assertEquals(GameSort.TITLE, catalog.getSort());
  }

  @Test
  public void aFailedSaveUndoesTheSortAndTheMove() throws IOException
  {
    GameCatalog catalog = catalogWith("Beta", "Alpha");
    catalog.setSort(GameSort.TITLE);
    // A directory where the temporary file goes makes the save fail
    new File(file().getPath() + ".tmp").mkdir();
    new File(file().getPath() + ".tmp/x").createNewFile();

    assertThrows(IOException.class, () -> catalog.moveShown(catalog.find("Beta").orElseThrow(), -1));
    assertThrows(IOException.class, () -> catalog.setSort(GameSort.CUSTOM));

    assertEquals(GameSort.TITLE, catalog.getSort());
    assertEquals("the games are in their old order", List.of("Beta", "Alpha"),
        catalog.getGames().stream().map(Game::getGameTitle).toList());
  }
}
