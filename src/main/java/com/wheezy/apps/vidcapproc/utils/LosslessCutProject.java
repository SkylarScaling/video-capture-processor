package com.wheezy.apps.vidcapproc.utils;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributeView;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

/**
 * Writes <a href="https://github.com/mifi/lossless-cut">LosslessCut</a> project files from clip marks, so that a
 * capture opens there with a segment for each mark already filled in.
 * <p>
 * LosslessCut loads {@code <video name without extension>-proj.llc} from beside a video as it opens it, and saves the
 * user's own edits to the same file. So an existing project file is never overwritten, except that one still exactly
 * as this class wrote it follows later changes to the marks' labels.
 * <p>
 * A new project file gets the dates of its marks file, and one that is rewritten keeps its own, so that projects sort by
 * date beside the recordings they belong to.
 * <p>
 * A segment ends at its mark, because a mark is usually pressed just after the moment, and starts the segment length
 * before it, or at the start of the video or the end of the previous segment if that is later.
 */
public final class LosslessCutProject
{
  /** What follows the video's name, without its extension, in the project file's name. */
  public static final String FILE_SUFFIX = "-proj.llc";

  /** How long a segment is unless the user chooses otherwise. */
  public static final int DEFAULT_SEGMENT_SECONDS = 30;

  /** In order of preference, for when a capture has more than one video, such as an MKV remuxed to MP4. */
  private static final List<String> VIDEO_EXTENSIONS =
      List.of("mp4", "mov", "m4v", "mkv", "webm", "ts", "m2ts", "flv", "avi", "wmv");

  private static final Logger logger = Logger.getLogger(LosslessCutProject.class.getName());

  private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

  /** The media file's name inside a project file, in LosslessCut's JSON5 as well as in plain JSON. */
  private static final Pattern MEDIA_FILE_NAME =
      Pattern.compile("(mediaFileName[\"']?\\s*:\\s*)([\"'])(?:\\\\.|(?!\\2)[^\\\\])*\\2");

  public enum Creation
  {
    CREATED, ALREADY_EXISTS, NO_MARKS, NO_VIDEO
  }

  public enum Update
  {
    /** There is no project file. */
    NO_PROJECT,
    UPDATED,
    /** The project file already says what it should. */
    UNCHANGED,
    /** The project file is not as this class wrote it, so it was not touched. */
    LEFT_ALONE
  }

  private LosslessCutProject()
  {
  }

  public static boolean isProjectFile(File file)
  {
    return file.getName().endsWith(FILE_SUFFIX);
  }

  /** Whether a file's name has the extension of a video. */
  static boolean isVideo(File file)
  {
    String name = file.getName().toLowerCase(Locale.ROOT);
    return VIDEO_EXTENSIONS.stream().anyMatch(extension -> name.endsWith("." + extension));
  }

  /** Where the project file of a capture is, or would be. */
  public static File fileFor(File directory, String captureName)
  {
    return new File(directory, captureName + FILE_SUFFIX);
  }

  /** The capture's video in a directory: a file of that name with a video extension. */
  public static Optional<File> findVideo(File directory, String captureName)
  {
    File[] files = directory.listFiles(File::isFile);
    if (files == null)
    {
      return Optional.empty();
    }
    for (String extension : VIDEO_EXTENSIONS)
    {
      for (File file : files)
      {
        if (file.getName().equalsIgnoreCase(captureName + "." + extension))
        {
          return Optional.of(file);
        }
      }
    }
    return Optional.empty();
  }

  /**
   * Writes the project file of a capture beside its video, unless there is one already.
   *
   * @param directory the folder holding the capture's video
   * @param marksFile the capture's {@code .clips} file
   * @throws IOException if the marks cannot be read or the project file cannot be written
   */
  public static Creation create(File directory, String captureName, File marksFile, int segmentSeconds)
      throws IOException
  {
    File project = fileFor(directory, captureName);
    if (project.exists())
    {
      return Creation.ALREADY_EXISTS;
    }
    List<ClipsFile.Line> lines = ClipsFile.read(marksFile).lines();
    if (lines.stream().noneMatch(ClipsFile.Line::isMark))
    {
      return Creation.NO_MARKS;
    }
    Optional<File> video = findVideo(directory, captureName);
    if (video.isEmpty())
    {
      return Creation.NO_VIDEO;
    }
    try
    {
      write(project.toPath(), render(video.get().getName(), lines, segmentSeconds), false);
      copyDates(marksFile.toPath(), project.toPath());
    }
    catch (FileAlreadyExistsException e)
    {
      return Creation.ALREADY_EXISTS;
    }
    return Creation.CREATED;
  }

  /**
   * Brings a project file in line with changed marks, but only if it still holds exactly what {@link #create} wrote
   * for the marks as they were.
   *
   * @param segmentSeconds the length in the settings; a project written with another length keeps its own
   * @throws IOException if the project file cannot be read or written
   */
  public static Update update(File directory, String captureName, List<ClipsFile.Line> before,
      List<ClipsFile.Line> after, int segmentSeconds) throws IOException
  {
    File project = fileFor(directory, captureName);
    if (!project.isFile())
    {
      return Update.NO_PROJECT;
    }
    String text = new String(Files.readAllBytes(project.toPath()), StandardCharsets.UTF_8);

    String media;
    Set<Integer> lengths = new LinkedHashSet<>();
    lengths.add(segmentSeconds);
    try
    {
      JsonObject json = JsonParser.parseString(text).getAsJsonObject();
      media = json.get("mediaFileName").getAsString();
      // The length it was written with: that of its longest segment, as only ones with less room are shorter
      int longest = 0;
      for (JsonElement element : json.getAsJsonArray("cutSegments"))
      {
        JsonObject segment = element.getAsJsonObject();
        if (segment.has("end"))
        {
          longest = Math.max(longest, segment.get("end").getAsInt() - segment.get("start").getAsInt());
        }
      }
      lengths.add(longest);
    }
    catch (JsonParseException | IllegalStateException | UnsupportedOperationException | ClassCastException
        | NumberFormatException | NullPointerException e)
    {
      return Update.LEFT_ALONE; // not something this class wrote
    }

    for (int length : lengths)
    {
      if (text.equals(render(media, before, length)))
      {
        String updated = render(media, after, length);
        if (updated.equals(text))
        {
          return Update.UNCHANGED;
        }
        rewrite(project.toPath(), updated);
        return Update.UPDATED;
      }
    }
    return Update.LEFT_ALONE;
  }

  /**
   * Points a project file that has moved with its video at the video's new name, leaving everything else in it as it
   * is.
   */
  static void renameMedia(File project, String oldCaptureName, String newCaptureName) throws IOException
  {
    String text = Files.readString(project.toPath(), StandardCharsets.UTF_8);
    Matcher matcher = MEDIA_FILE_NAME.matcher(text);
    if (!matcher.find())
    {
      return;
    }
    String quote = matcher.group(2);
    String value = text.substring(matcher.end(2), matcher.end() - 1);
    if (!value.startsWith(oldCaptureName))
    {
      return;
    }
    String renamed = newCaptureName.replace("\\", "\\\\").replace(quote, "\\" + quote)
        + value.substring(oldCaptureName.length());
    rewrite(project.toPath(), text.substring(0, matcher.end(2)) + renamed + text.substring(matcher.end() - 1));
  }

  /**
   * The text of a project file, with its segments in time order. Segments never overlap: one whose mark is less than
   * the segment length after the previous mark starts where that segment ends. A mark with no room before it, at the
   * very start or at the same second as the previous mark, is only a marker.
   */
  static String render(String mediaFileName, List<ClipsFile.Line> lines, int segmentSeconds)
  {
    JsonArray segments = new JsonArray();
    List<ClipsFile.Line> marks = lines.stream().filter(ClipsFile.Line::isMark)
        .sorted(Comparator.comparingLong(line -> seconds(line.time()))).toList();
    long previousEnd = 0;
    for (ClipsFile.Line line : marks)
    {
      long mark = seconds(line.time());
      long start = Math.max(previousEnd, mark - segmentSeconds);
      JsonObject segment = new JsonObject();
      segment.addProperty("start", start);
      if (mark > start)
      {
        segment.addProperty("end", mark);
      }
      segment.addProperty("name", line.label());
      segments.add(segment);
      previousEnd = mark;
    }
    JsonObject project = new JsonObject();
    project.addProperty("version", 2);
    project.addProperty("mediaFileName", mediaFileName);
    project.add("cutSegments", segments);
    return GSON.toJson(project) + "\n";
  }

  /** A mark's time, {@code minutes:seconds} or {@code hours:minutes:seconds}, in seconds. */
  private static long seconds(String time)
  {
    long total = 0;
    for (String part : time.split(":"))
    {
      total = total * 60 + Long.parseLong(part);
    }
    return total;
  }

  /** Replaces a file's contents, keeping its dates. */
  private static void rewrite(Path path, String contents) throws IOException
  {
    BasicFileAttributes before = Files.readAttributes(path, BasicFileAttributes.class);
    write(path, contents, true);
    setDates(path, before);
  }

  private static void copyDates(Path from, Path to)
  {
    try
    {
      setDates(to, Files.readAttributes(from, BasicFileAttributes.class));
    }
    catch (IOException e)
    {
      logger.log(Level.WARNING, "Unable to read the dates of " + from, e);
    }
  }

  /** Gives a file the modified and created dates of another. The file is good without them, so a failure is logged. */
  private static void setDates(Path path, BasicFileAttributes dates)
  {
    try
    {
      Files.getFileAttributeView(path, BasicFileAttributeView.class)
          .setTimes(dates.lastModifiedTime(), null, dates.creationTime());
    }
    catch (IOException e)
    {
      logger.log(Level.WARNING, "Unable to set the dates of " + path, e);
    }
  }

  /** Writes beside the file and then moves it into place, so a failure cannot leave it half written. */
  private static void write(Path path, String contents, boolean replace) throws IOException
  {
    Path temporary = Files.createTempFile(path.toAbsolutePath().getParent(), "project", ".tmp");
    try
    {
      Files.writeString(temporary, contents, StandardCharsets.UTF_8);
      if (!replace)
      {
        Files.move(temporary, path); // refuses if the file has appeared meanwhile
        return;
      }
      try
      {
        Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
      }
      catch (AtomicMoveNotSupportedException e)
      {
        Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
      }
    }
    finally
    {
      Files.deleteIfExists(temporary);
    }
  }
}
