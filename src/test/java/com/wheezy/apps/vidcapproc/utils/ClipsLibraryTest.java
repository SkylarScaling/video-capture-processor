package com.wheezy.apps.vidcapproc.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Optional;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.wheezy.apps.vidcapproc.data.Game;

public class ClipsLibraryTest
{
  @Rule
  public TemporaryFolder temp = new TemporaryFolder();

  private File file(File directory, String name, long modified) throws IOException
  {
    directory.mkdirs();
    File file = new File(directory, name);
    assertTrue(file.createNewFile());
    assertTrue(file.setLastModified(modified));
    return file;
  }

  private static Game game(String title, String label)
  {
    Game game = new Game();
    game.setGameTitle(title);
    game.setFilenameLabel(label);
    return game;
  }

  private ClipsLibrary.Entry entry(String name)
  {
    return new ClipsLibrary.Entry(new File(temp.getRoot(), name), ClipsLibrary.Location.KEEPERS, null);
  }

  @Test
  public void findsMarksFilesInEveryPlaceNewestFirst() throws IOException
  {
    File waiting = temp.newFolder("waiting");
    File keepers = temp.newFolder("keepers");
    File clips = temp.newFolder("clips");
    file(waiting, "a.clips", 1_000_000);
    file(keepers, "b.clips", 3_000_000);
    file(keepers, "b.mp4", 3_000_000);
    file(new File(clips, "Halo"), "c.clips", 2_000_000);
    file(new File(clips, "Halo/deeper"), "d.clips", 2_000_000);

    List<ClipsLibrary.Entry> found = ClipsLibrary.find(waiting, keepers, clips);

    assertEquals(List.of("b", "c", "a"), found.stream().map(ClipsLibrary.Entry::captureName).toList());
    assertEquals(List.of(ClipsLibrary.Location.KEEPERS, ClipsLibrary.Location.CLIPS, ClipsLibrary.Location.WAITING),
        found.stream().map(ClipsLibrary.Entry::location).toList());
    assertEquals("Halo", found.get(1).folder());
  }

  @Test
  public void ignoresUnsetAndMissingFoldersAndListsASharedFolderOnce() throws IOException
  {
    File shared = temp.newFolder("shared");
    file(shared, "a.clips", 1_000_000);

    assertEquals(1, ClipsLibrary.find(new File(temp.getRoot(), "none"), shared, shared).size());
    assertEquals(0, ClipsLibrary.find(new File(temp.getRoot(), "none"), null, null).size());
  }

  @Test
  public void knowsTheGameFromTheFilenameLabel()
  {
    Game shorter = game("Battlefield", "BF");
    Game longer = game("Battlefield 3", "BF_3");
    List<Game> games = List.of(shorter, longer, game("No Label", null));

    assertEquals(Optional.of(longer), ClipsLibrary.gameFor(entry("BF_3_ace_2024.clips"), games));
    assertEquals(Optional.of(shorter), ClipsLibrary.gameFor(entry("bf_2024.clips"), games));
    assertEquals(Optional.empty(), ClipsLibrary.gameFor(entry("BFV_2024.clips"), games));
    assertEquals(Optional.empty(), ClipsLibrary.gameFor(entry("2024-05-17 20-14-06.clips"), games));
  }

  @Test
  public void doesNotGuessBetweenGamesWithTheSameLabel()
  {
    List<Game> games = List.of(game("One", "X"), game("Two", "x"));

    assertEquals(Optional.empty(), ClipsLibrary.gameFor(entry("X_2024.clips"), games));
  }

  @Test
  public void knowsTheGameFromItsFolderBeforeTheName()
  {
    Game folder = game("Halo: Reach", "HR");
    Game other = game("Other", "XX");
    ClipsLibrary.Entry entry = new ClipsLibrary.Entry(new File(temp.getRoot(), "Halo__Reach/XX_2024.clips"),
        ClipsLibrary.Location.CLIPS, "Halo__Reach");

    assertEquals(Optional.of(folder), ClipsLibrary.gameFor(entry, List.of(folder, other)));
  }
}
