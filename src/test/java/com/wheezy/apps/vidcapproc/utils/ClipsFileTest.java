package com.wheezy.apps.vidcapproc.utils;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class ClipsFileTest
{
  private static final String NL = System.lineSeparator();

  @Rule
  public TemporaryFolder temp = new TemporaryFolder();

  private File marks(String... lines) throws IOException
  {
    File file = temp.newFile("2024-05-17 20-14-06.clips");
    Files.writeString(file.toPath(), String.join(NL, lines) + NL);
    return file;
  }

  private static String text(File file) throws IOException
  {
    return Files.readString(file.toPath(), StandardCharsets.UTF_8);
  }

  @Test
  public void readsTimesAndLabelsIncludingTheSwingForm() throws IOException
  {
    ClipsFile file = ClipsFile.read(marks("0:05", "12:34 (nice shot)", "1:05 (old (very) one) ", "", "some note"));

    assertEquals(List.of("0:05", "12:34", "1:05"),
        file.lines().stream().filter(ClipsFile.Line::isMark).map(ClipsFile.Line::time).toList());
    assertEquals(List.of("", "nice shot", "old (very) one", ""),
        file.lines().stream().map(ClipsFile.Line::label).toList());
    assertFalse(file.lines().get(3).isMark());
  }

  @Test
  public void savesLabelsInTheMarkClipFormatAndLeavesOtherLinesAlone() throws IOException
  {
    File marks = marks("0:05", "12:34 (nice shot)", "1:05 (kept) ", "some note", "80:00 (remove me)");

    ClipsFile saved = ClipsFile.read(marks).saveLabels(List.of("  first ", "better (shot)", "kept", "ignored", " "));

    assertEquals("0:05 (first)" + NL + "12:34 (better (shot))" + NL + "1:05 (kept) " + NL + "some note" + NL
        + "80:00" + NL, text(marks));
    assertEquals("better (shot)", saved.lines().get(1).label());
    assertEquals("better (shot)", ClipsFile.read(marks).lines().get(1).label());
    assertArrayEquals("no temporary file is left", new String[] { marks.getName() }, temp.getRoot().list());
  }

  @Test
  public void deletedMarksAreLeftOutAndOtherLinesStay() throws IOException
  {
    File marks = marks("0:05 (first)", "some note", "12:34 (second)", "1:05 (third)");

    ClipsFile saved = ClipsFile.read(marks).save(List.of("first", "x", "second", "third"), Set.of(0, 1, 2));

    assertEquals("a note is not a mark, so it stays", "some note" + NL + "1:05 (third)" + NL, text(marks));
    assertEquals(2, saved.lines().size());
    assertEquals("1:05", saved.lines().get(1).time());
  }

  @Test
  public void aFileWithNothingLeftIsDeleted() throws IOException
  {
    File marks = marks("0:05", "12:34 (second)");

    ClipsFile saved = ClipsFile.read(marks).save(List.of("", ""), Set.of(0, 1));

    assertFalse(marks.exists());
    assertTrue(saved.lines().isEmpty());
    assertArrayEquals("no temporary file is left", new String[0], temp.getRoot().list());
  }

  @Test
  public void aDeletionKeepsMarksAddedSinceTheFileWasRead() throws IOException
  {
    File marks = marks("0:05", "0:09");
    ClipsFile read = ClipsFile.read(marks);
    Files.writeString(marks.toPath(), "0:05" + NL + "0:09" + NL + "0:12 (new)" + NL);

    read.save(List.of("", ""), Set.of(0, 1));

    assertEquals("0:12 (new)" + NL, text(marks));
  }

  @Test
  public void keepsMarksAddedSinceTheFileWasRead() throws IOException
  {
    File marks = marks("0:05");
    ClipsFile read = ClipsFile.read(marks);
    Files.writeString(marks.toPath(), "0:05" + NL + "0:09 (new)" + NL);

    ClipsFile saved = read.saveLabels(List.of("mine"));

    assertEquals("0:05 (mine)" + NL + "0:09 (new)" + NL, text(marks));
    assertEquals(2, saved.lines().size());
  }

  @Test
  public void aMarkMadeAfterSavingGoesOnItsOwnLine() throws IOException
  {
    File marks = temp.newFile("2024-05-17 20-14-06.clips");
    Files.writeString(marks.toPath(), "0:05"); // no line break at the end

    ClipsFile.read(marks).saveLabels(List.of("a"));
    ClipMarker.mark("2024-05-17 20-14-06", temp.getRoot(), "b", LocalDateTime.of(2024, 5, 17, 20, 15, 6));

    assertEquals("0:05 (a)" + NL + "1:00 (b)" + NL, text(marks));
  }

  @Test
  public void doesNotRecreateAFileThatHasMoved() throws IOException
  {
    File marks = marks("0:05");
    ClipsFile read = ClipsFile.read(marks);
    Files.delete(marks.toPath());

    assertThrows(IOException.class, () -> read.saveLabels(List.of("a")));
    assertFalse(marks.exists());
  }

  @Test
  public void refusesToOverwriteAFileChangedBySomethingElse() throws IOException
  {
    File marks = marks("0:05", "0:09");
    ClipsFile read = ClipsFile.read(marks);
    Files.writeString(marks.toPath(), "0:05 (edited elsewhere)" + NL + "0:09" + NL);

    assertThrows(IOException.class, () -> read.saveLabels(List.of("a", "b")));
    assertEquals("0:05 (edited elsewhere)" + NL + "0:09" + NL, text(marks));
  }

  @Test
  public void readsAFileInTheOldWindowsEncoding() throws IOException
  {
    String cafe = "caf" + (char) 0xE9;
    File marks = temp.newFile("old.clips");
    Files.write(marks.toPath(), ("0:05 (" + cafe + ")").getBytes(Charset.forName("windows-1252")));

    ClipsFile file = ClipsFile.read(marks);
    assertEquals(cafe, file.lines().get(0).label());

    file.saveLabels(List.of(cafe + " two"));
    assertEquals("0:05 (" + cafe + " two)" + NL, text(marks));
  }
}
