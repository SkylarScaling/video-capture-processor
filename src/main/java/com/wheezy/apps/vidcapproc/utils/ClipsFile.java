package com.wheezy.apps.vidcapproc.utils;

import java.io.File;
import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The contents of one {@code .clips} file, for changing the labels of its marks and deleting marks.
 * <p>
 * Only labels can be changed, and marks removed. Every other line keeps its place, and lines that are not
 * marks are kept as they are.
 */
public final class ClipsFile
{
  // The time, then an optional label in parentheses. The Swing app left a space after the label.
  private static final Pattern MARK = Pattern.compile("\\s*(\\d+(?::\\d{1,2}){1,2})(?:\\s+\\((.*)\\))?\\s*");

  /**
   * One line of the file.
   *
   * @param text  the line as it is in the file
   * @param time  the marked time, or null if the line is not a mark
   * @param label the mark's label; empty if it has none or the line is not a mark
   */
  public record Line(String text, String time, String label)
  {
    public boolean isMark()
    {
      return time != null;
    }

    static Line parse(String text)
    {
      Matcher matcher = MARK.matcher(text);
      if (!matcher.matches())
      {
        return new Line(text, null, "");
      }
      return new Line(text, matcher.group(1), matcher.group(2) == null ? "" : matcher.group(2).strip());
    }

    /** This line with another label, in the format Mark Clip writes. An unchanged label leaves the line alone. */
    Line withLabel(String newLabel)
    {
      String cleaned = clean(newLabel);
      if (!isMark() || cleaned.equals(label))
      {
        return this;
      }
      return new Line(cleaned.isEmpty() ? time : time + " (" + cleaned + ")", time, cleaned);
    }
  }

  private final File file;
  private final List<Line> lines;

  private ClipsFile(File file, List<Line> lines)
  {
    this.file = file;
    this.lines = lines;
  }

  public static ClipsFile read(File file) throws IOException
  {
    List<Line> lines = new ArrayList<>();
    for (String text : readText(file.toPath()).lines().toList())
    {
      if (!text.isBlank())
      {
        lines.add(Line.parse(text));
      }
    }
    return new ClipsFile(file, List.copyOf(lines));
  }

  public File file()
  {
    return file;
  }

  /** Every line that is not blank, in file order. */
  public List<Line> lines()
  {
    return lines;
  }

  /** A label as it can be stored: on one line, without surrounding space. */
  public static String clean(String label)
  {
    return label == null ? "" : label.replaceAll("[\\r\\n]+", " ").strip();
  }

  /**
   * Writes new labels to the file. The file is read again first, so marks added to it
   * since it was read are kept.
   *
   * @param labels one for each of {@link #lines()}; those for lines that are not marks are ignored
   * @return the file as it now is
   * @throws IOException if the file is gone, no longer starts with the lines that were read, or cannot be written.
   *                     Nothing is changed in that case.
   */
  public ClipsFile saveLabels(List<String> labels) throws IOException
  {
    return save(labels, Set.of());
  }

  /**
   * Writes new labels to the file, leaving out some of its marks. The file is read again first, so marks added to
   * it since it was read are kept.
   * <p>
   * A file left with no lines at all is deleted instead: a capture with no marks has no marks file.
   *
   * @param labels  one for each of {@link #lines()}; those for lines that are not marks are ignored
   * @param removed the indexes in {@link #lines()} of the marks to delete; any other line is kept
   * @return the file as it now is
   * @throws IOException if the file is gone, no longer starts with the lines that were read, or cannot be written.
   *                     Nothing is changed in that case.
   */
  public ClipsFile save(List<String> labels, Set<Integer> removed) throws IOException
  {
    if (labels.size() != lines.size())
    {
      throw new IllegalArgumentException("Expected " + lines.size() + " labels, got " + labels.size());
    }
    if (!file.isFile())
    {
      // Writing it again would leave a stray copy behind: the marks move with their capture
      throw new IOException("The marks file is no longer there. Its capture may have been moved or cleaned up: "
          + file.getAbsolutePath());
    }

    List<Line> current = read(file).lines();
    if (current.size() < lines.size() || !current.subList(0, lines.size()).equals(lines))
    {
      throw new IOException("The marks file was changed by something else: " + file.getAbsolutePath());
    }

    List<Line> updated = new ArrayList<>(current);
    for (int i = 0; i < lines.size(); i++)
    {
      updated.set(i, lines.get(i).withLabel(labels.get(i)));
    }
    // From the end, so each index still means the line it was given for
    for (int i = lines.size() - 1; i >= 0; i--)
    {
      if (removed.contains(i) && lines.get(i).isMark())
      {
        updated.remove(i);
      }
    }
    if (updated.isEmpty())
    {
      Files.delete(file.toPath());
      return new ClipsFile(file, List.of());
    }
    write(file.toPath(), updated);
    return new ClipsFile(file, List.copyOf(updated));
  }

  private static String readText(Path path) throws IOException
  {
    try
    {
      return Files.readString(path, StandardCharsets.UTF_8);
    }
    catch (CharacterCodingException e)
    {
      // The Swing app wrote in the system's own encoding
      return Files.readString(path, Charset.forName("windows-1252"));
    }
  }

  /** Writes beside the file and then swaps it in, so a failure cannot leave the marks half written. */
  private static void write(Path path, List<Line> lines) throws IOException
  {
    StringBuilder contents = new StringBuilder();
    for (Line line : lines)
    {
      // Every line ends with a separator, so that the next mark starts on its own line
      contents.append(line.text()).append(System.lineSeparator());
    }

    Path temporary = Files.createTempFile(path.toAbsolutePath().getParent(), "marks", ".tmp");
    try
    {
      Files.writeString(temporary, contents, StandardCharsets.UTF_8);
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
