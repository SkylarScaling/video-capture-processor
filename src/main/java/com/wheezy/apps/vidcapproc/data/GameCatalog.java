package com.wheezy.apps.vidcapproc.data;

import java.io.File;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;

import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.JAXBException;
import jakarta.xml.bind.Marshaller;

import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

/**
 * The user's games, stored in {@code SavedGames.xml} with the order they are to be shown in.
 * The list itself is in the user's custom order, last shown first; see {@link #shownGames()}.
 * <p>
 * The games are exposed as a read-only {@link ObservableList}, so screens can
 * listen for changes. Every change is saved to disk straight away, and undone in
 * memory if the save fails, so the list and the file never disagree. Game titles
 * are unique, ignoring case.
 */
public class GameCatalog
{
  public static final String DEFAULT_FILENAME = "SavedGames.xml";

  private static final Logger logger = Logger.getLogger(GameCatalog.class.getName());
  private static GameCatalog instance;

  private final File file;
  private final ObservableList<Game> games = FXCollections.observableArrayList();
  private final ObservableList<Game> readOnlyGames = FXCollections.unmodifiableObservableList(games);
  private final ReadOnlyObjectWrapper<GameSort> sort = new ReadOnlyObjectWrapper<>(GameSort.CUSTOM);
  private String loadFailure;

  public GameCatalog(File file)
  {
    this.file = file;
  }

  /** The app's catalog, stored in the working directory. A file that cannot be read is reported by {@link #takeLoadFailure()}. */
  public static synchronized GameCatalog getInstance()
  {
    if (instance == null)
    {
      instance = new GameCatalog(new File(DEFAULT_FILENAME));
      try
      {
        instance.load();
      }
      catch (IOException e)
      {
        logger.log(Level.SEVERE, "Game Load Error", e);
        instance.loadFailure = e.getMessage();
      }
    }
    return instance;
  }

  /** Replaces the app's catalog. Tests use this so that they never read or change the real games file. */
  public static synchronized void setInstance(GameCatalog catalog)
  {
    instance = catalog;
  }

  public ObservableList<Game> getGames()
  {
    return readOnlyGames;
  }

  /** @return what went wrong loading the games the first time, once; empty after that or if nothing did */
  public synchronized Optional<String> takeLoadFailure()
  {
    String failure = loadFailure;
    loadFailure = null;
    return Optional.ofNullable(failure);
  }

  public Optional<Game> find(String title)
  {
    return games.stream().filter(game -> sameTitle(game.getGameTitle(), title)).findFirst();
  }

  /** @param ignoring a game that may keep the title (the one being edited), or null */
  public boolean isTitleTaken(String title, Game ignoring)
  {
    return games.stream().anyMatch(game -> game != ignoring && sameTitle(game.getGameTitle(), title));
  }

  /**
   * Reads the games from the file; a missing file means no games.
   * <p>
   * Games with no title, and repeats of a title (ignoring case), are skipped, since
   * titles identify games. If the file cannot be parsed, a copy is kept next to it as
   * {@code .unreadable} so the next save cannot silently destroy it.
   *
   * @throws IOException if the file exists but cannot be read
   */
  public synchronized void load() throws IOException
  {
    if (!file.exists())
    {
      sort.set(GameSort.CUSTOM);
      games.clear();
      return;
    }

    GameCollection collection;
    try
    {
      collection = (GameCollection) JAXBContext.newInstance(GameCollection.class).createUnmarshaller().unmarshal(file);
    }
    catch (JAXBException e)
    {
      File copy = new File(file.getPath() + ".unreadable");
      Files.copy(file.toPath(), copy.toPath(), StandardCopyOption.REPLACE_EXISTING);
      throw new IOException("The games file " + file.getAbsolutePath() + " could not be read. A copy was kept as "
          + copy.getName() + ".", e);
    }

    Map<String, Game> byTitle = new LinkedHashMap<>();
    for (Game game : collection.getGameSet())
    {
      String title = game.getGameTitle();
      if (title == null || title.isBlank())
      {
        logger.warning("Skipping a game with no title in " + file);
      }
      else if (byTitle.putIfAbsent(title.toLowerCase(Locale.ROOT), game) != null)
      {
        logger.warning("Skipping a repeat of the game title '" + title + "' in " + file);
      }
    }
    dateUndatedGames(byTitle.values());
    sort.set(GameSort.fromSetting(collection.getSortOrder()));
    games.setAll(byTitle.values());
  }

  /**
   * Files from before games recorded when they were added, and the Swing app's, have no
   * dates. Their games were added at the end, so each is dated just after the one before.
   */
  private static void dateUndatedGames(Iterable<Game> loaded)
  {
    long previous = 0;
    for (Game game : loaded)
    {
      if (game.getDateAdded() == null)
      {
        game.setDateAdded(previous + 1);
      }
      previous = game.getDateAdded();
    }
  }

  /**
   * Writes the games to the file. The new file is written beside the old one and
   * swapped in, and the previous version is kept as {@code .bak}.
   *
   * @throws IOException if the file cannot be written
   */
  public synchronized void save() throws IOException
  {
    GameCollection collection = new GameCollection();
    collection.setSortOrder(sort.get().name());
    collection.getGameSet().addAll(games);

    File temp = new File(file.getPath() + ".tmp");
    try
    {
      Marshaller marshaller = JAXBContext.newInstance(GameCollection.class).createMarshaller();
      marshaller.setProperty(Marshaller.JAXB_FORMATTED_OUTPUT, true);
      marshaller.marshal(collection, temp);
    }
    catch (JAXBException e)
    {
      throw new IOException("Unable to write the games file " + file.getAbsolutePath(), e);
    }

    if (file.exists())
    {
      Files.copy(file.toPath(), new File(file.getPath() + ".bak").toPath(), StandardCopyOption.REPLACE_EXISTING);
    }
    try
    {
      Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
    catch (AtomicMoveNotSupportedException e)
    {
      Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
    }
  }

  public ReadOnlyObjectProperty<GameSort> sortProperty()
  {
    return sort.getReadOnlyProperty();
  }

  public GameSort getSort()
  {
    return sort.get();
  }

  /** @throws IOException if the choice could not be saved (nothing changed) */
  public void setSort(GameSort newSort) throws IOException
  {
    GameSort previous = sort.get();
    if (newSort == previous)
    {
      return;
    }
    sort.set(newSort);
    saveOrUndo(() -> sort.set(previous));
  }

  /** @return the games in the order the screens show them, as chosen with {@link #setSort} */
  public List<Game> shownGames()
  {
    // The custom order, which also settles any ties: the list keeps the newest last, as the file does
    List<Game> shown = new ArrayList<>(games.reversed());
    Comparator<Game> newestAdded = latestFirst(Game::getDateAdded);
    switch (sort.get())
    {
      case TITLE -> shown.sort(Comparator.comparing(Game::getGameTitle, String.CASE_INSENSITIVE_ORDER));
      case DATE_ADDED -> shown.sort(newestAdded);
      case RECENTLY_USED -> shown.sort(latestFirst(Game::getLastUsed).thenComparing(newestAdded));
      case CUSTOM ->
      {
        // already in order
      }
    }
    return shown;
  }

  /** @return the {@link #shownGames()}, leaving out the archived ones unless they are included */
  public List<Game> shownGames(boolean includeArchived)
  {
    List<Game> shown = shownGames();
    if (!includeArchived)
    {
      shown.removeIf(Game::isArchived);
    }
    return shown;
  }

  /** Orders games by a time, latest first, with games that have none at the end. */
  private static Comparator<Game> latestFirst(Function<Game, Long> time)
  {
    return Comparator.comparing(time, Comparator.nullsLast(Comparator.<Long>reverseOrder()));
  }

  /** The time to record now: later than any recorded before, even within the same millisecond. */
  private long stamp(Function<Game, Long> time)
  {
    long latest = games.stream().map(time).filter(value -> value != null).mapToLong(Long::longValue).max().orElse(0);
    return Math.max(System.currentTimeMillis(), latest + 1);
  }

  /** Notes that a capture has just been saved for this game. */
  public void markUsed(Game game) throws IOException
  {
    int index = indexOf(game);
    Game listed = games.get(index);
    Long previous = listed.getLastUsed();
    listed.setLastUsed(stamp(Game::getLastUsed));
    games.set(index, listed); // the same instance, so listeners hear about the change
    saveOrUndo(() ->
    {
      listed.setLastUsed(previous);
      games.set(index, listed);
    });
  }

  /**
   * Adds a game at the end of the list.
   *
   * @throws IllegalArgumentException if the title is blank or already used
   * @throws IOException              if the change could not be saved (nothing changed)
   */
  public void add(Game game) throws IOException
  {
    requireUsableTitle(game, null);
    game.setDateAdded(stamp(Game::getDateAdded));
    games.add(game);
    saveOrUndo(() -> games.remove(games.size() - 1));
  }

  /**
   * Replaces a game with an edited version, in the same position.
   *
   * @throws IllegalArgumentException if the new title is blank or used by another game
   * @throws IOException              if the change could not be saved (nothing changed)
   */
  public void replace(Game original, Game updated) throws IOException
  {
    int index = indexOf(original);
    requireUsableTitle(updated, original);
    // An edit does not change when the game was added or used
    updated.setDateAdded(games.get(index).getDateAdded());
    updated.setLastUsed(games.get(index).getLastUsed());
    updated.setArchived(games.get(index).isArchived());
    games.set(index, updated);
    saveOrUndo(() -> games.set(index, original));
  }

  /** @throws IOException if the change could not be saved (nothing changed) */
  public void remove(Game game) throws IOException
  {
    int index = indexOf(game);
    games.remove(index);
    saveOrUndo(() -> games.add(index, game));
  }

  /**
   * Moves a game among the {@link #shownGames()}, and makes the result the custom order.
   * If another order was being shown, this replaces the custom order there was with that
   * one, and switches to showing the custom order. Does nothing if the game is already at
   * that end.
   *
   * @param offset how many places later to move it, or earlier if negative; the games passed over close up
   * @throws IOException if the change could not be saved (nothing changed)
   */
  public void moveShown(Game game, int offset) throws IOException
  {
    moveShown(game, offset, true);
  }

  /**
   * Like {@link #moveShown(Game, int)}, but with {@code includeArchived} false the places
   * are counted among the games that are not archived, and the archived ones stay between
   * whichever games they were between, as far as that is possible.
   */
  public void moveShown(Game game, int offset, boolean includeArchived) throws IOException
  {
    Game listed = games.get(indexOf(game));
    List<Game> reordered = shownGames();
    List<Game> counted = shownGames(includeArchived);
    int target = counted.indexOf(listed) + offset;
    if (target < 0 || target >= counted.size() || offset == 0)
    {
      return;
    }
    int from = reordered.indexOf(listed);
    int to = reordered.indexOf(counted.get(target)); // taking its place puts the game on its far side
    reordered.remove(from);
    reordered.add(to, listed);

    List<Game> original = new ArrayList<>(games);
    GameSort previous = sort.get();
    sort.set(GameSort.CUSTOM);
    games.setAll(reordered.reversed());
    saveOrUndo(() ->
    {
      sort.set(previous);
      games.setAll(original);
    });
  }

  /** Shows or hides a game in the game selector. Listeners are told the game changed. */
  public void setDisplayed(Game game, boolean displayed) throws IOException
  {
    int index = indexOf(game);
    boolean previous = game.isDisplayed();
    game.setDisplayed(displayed);
    games.set(index, game); // the same instance, so listeners hear about the change
    saveOrUndo(() ->
    {
      game.setDisplayed(previous);
      games.set(index, game);
    });
  }


  /** Archives a game, or brings it back. Listeners are told the game changed. */
  public void setArchived(Game game, boolean archived) throws IOException
  {
    int index = indexOf(game);
    Game listed = games.get(index);
    boolean previous = listed.isArchived();
    listed.setArchived(archived);
    games.set(index, listed); // the same instance, so listeners hear about the change
    saveOrUndo(() ->
    {
      listed.setArchived(previous);
      games.set(index, listed);
    });
  }

  private void saveOrUndo(Runnable undo) throws IOException
  {
    try
    {
      save();
    }
    catch (IOException | RuntimeException e)
    {
      undo.run();
      throw e;
    }
  }

  private void requireUsableTitle(Game game, Game ignoring)
  {
    String title = game.getGameTitle();
    if (title == null || title.isBlank())
    {
      throw new IllegalArgumentException("A game needs a title");
    }
    if (isTitleTaken(title, ignoring))
    {
      throw new IllegalArgumentException("A game titled '" + title + "' already exists");
    }
  }

  /** Finds the exact instance in the list, since an edited copy may have a new title. */
  private int indexOf(Game game)
  {
    for (int i = 0; i < games.size(); i++)
    {
      if (games.get(i) == game)
      {
        return i;
      }
    }
    int byTitle = games.indexOf(game);
    if (byTitle < 0)
    {
      throw new IllegalArgumentException("That game is not in the list: " + game);
    }
    return byTitle;
  }

  private static boolean sameTitle(String a, String b)
  {
    return a != null && b != null && a.equalsIgnoreCase(b);
  }
}
