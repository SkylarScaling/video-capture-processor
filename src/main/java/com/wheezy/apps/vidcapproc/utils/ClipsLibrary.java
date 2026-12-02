package com.wheezy.apps.vidcapproc.utils;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.wheezy.apps.vidcapproc.data.Game;
import com.wheezy.utils.file.FileUtility;
import com.wheezy.utils.file.filter.list.FileExtensionListFilter;

/**
 * Finds the {@code .clips} files there are: those still waiting for their capture to
 * be saved, and those that moved with it to the Keepers or Clips folder, or to a
 * game's folder inside one of them.
 */
public final class ClipsLibrary
{
  public enum Location
  {
    WAITING("Not saved yet"), KEEPERS("Keepers"), CLIPS("Clips");

    private final String text;

    Location(String text)
    {
      this.text = text;
    }

    @Override
    public String toString()
    {
      return text;
    }
  }

  /**
   * @param folder the folder inside the Keepers or Clips folder that holds the file, or null if it is not in one
   */
  public record Entry(File file, Location location, String folder)
  {
    /** The capture's name: the file's name without {@code .clips}. */
    public String captureName()
    {
      return FileUtility.getFilename(file, false);
    }
  }

  private ClipsLibrary()
  {
  }

  /**
   * @param waiting where Mark Clip writes
   * @param keepers the Keepers folder, or null if it is not set
   * @param clips   the Clips folder, or null if it is not set
   * @return the marks files, most recently changed first. Folders that don't exist have none.
   */
  public static List<Entry> find(File waiting, File keepers, File clips)
  {
    List<Entry> found = new ArrayList<>();
    Set<File> seen = new HashSet<>(); // the same folder may be configured twice
    add(found, seen, waiting, Location.WAITING, null);
    addWithSubfolders(found, seen, keepers, Location.KEEPERS);
    addWithSubfolders(found, seen, clips, Location.CLIPS);
    found.sort(Comparator.comparingLong((Entry entry) -> entry.file().lastModified()).reversed()
        .thenComparing(Entry::captureName, Comparator.reverseOrder()));
    return found;
  }

  private static void addWithSubfolders(List<Entry> found, Set<File> seen, File base, Location location)
  {
    if (base == null)
    {
      return;
    }
    add(found, seen, base, location, null);
    File[] folders = base.listFiles(File::isDirectory);
    if (folders != null)
    {
      for (File folder : folders)
      {
        add(found, seen, folder, location, folder.getName());
      }
    }
  }

  private static void add(List<Entry> found, Set<File> seen, File directory, Location location, String folder)
  {
    File[] files = directory.listFiles(new FileExtensionListFilter(ClipMarker.CLIPS_FILE_EXTENSION));
    if (files == null)
    {
      return;
    }
    for (File file : files)
    {
      if (file.isFile() && seen.add(canonical(file)))
      {
        found.add(new Entry(file, location, folder));
      }
    }
  }

  private static File canonical(File file)
  {
    try
    {
      return file.getCanonicalFile();
    }
    catch (IOException e)
    {
      return file.getAbsoluteFile();
    }
  }

  /**
   * Works out which game a marks file belongs to: the one whose folder it is in, or else
   * the one whose filename label starts its name (see {@link CaptureNaming}).
   *
   * @return the game, or empty if neither says, or if more than one game fits equally well
   */
  public static Optional<Game> gameFor(Entry entry, Collection<Game> games)
  {
    if (entry.folder() != null)
    {
      File base = entry.file().getParentFile().getParentFile();
      List<Game> owners = games.stream()
          .filter(game -> game.getGameTitle() != null
              && GameFolders.resolve(base, game.getGameTitle(), true).getName().equalsIgnoreCase(entry.folder()))
          .toList();
      if (owners.size() == 1)
      {
        return Optional.of(owners.get(0));
      }
    }

    String name = entry.captureName();
    int longest = 0;
    List<Game> matches = new ArrayList<>();
    for (Game game : games)
    {
      String label = game.getFilenameLabel();
      if (label == null || label.isBlank())
      {
        continue;
      }
      String prefix = FileUtility.sanitizeStringForFilename(label.strip()) + "_";
      if (prefix.length() >= longest && name.regionMatches(true, 0, prefix, 0, prefix.length()))
      {
        if (prefix.length() > longest)
        {
          matches.clear();
          longest = prefix.length();
        }
        matches.add(game);
      }
    }
    return matches.size() == 1 ? Optional.of(matches.get(0)) : Optional.empty();
  }
}
