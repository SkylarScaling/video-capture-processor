package com.wheezy.apps.vidcapproc.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.attribute.BasicFileAttributeView;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.util.List;

import org.junit.BeforeClass;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import javafx.application.Platform;

public class LosslessCutProjectTest
{
  @Rule
  public TemporaryFolder temp = new TemporaryFolder();

  @BeforeClass
  public static void startToolkit()
  {
    // The move and cleanup tasks report progress on the FX thread
    try
    {
      Platform.startup(() -> {});
    }
    catch (IllegalStateException alreadyStarted)
    {
      // fine: another test started it
    }
  }

  private static File write(File directory, String name, String contents) throws IOException
  {
    File file = new File(directory, name);
    Files.writeString(file.toPath(), contents);
    return file;
  }

  private static JsonObject read(File project) throws IOException
  {
    return JsonParser.parseString(Files.readString(project.toPath())).getAsJsonObject();
  }

  /** Each segment as {@code start-end name}, with no end for a marker. */
  private static List<String> segments(File project) throws IOException
  {
    JsonArray segments = read(project).getAsJsonArray("cutSegments");
    return segments.asList().stream().map(element ->
    {
      JsonObject segment = element.getAsJsonObject();
      return segment.get("start").getAsLong() + "-" + (segment.has("end") ? segment.get("end").getAsLong() : "")
          + " " + segment.get("name").getAsString();
    }).toList();
  }

  private File folderWithCapture(String... marks) throws IOException
  {
    File folder = temp.newFolder("saved");
    write(folder, "game.mp4", "video");
    write(folder, "game.clips", String.join("\n", marks) + "\n");
    return folder;
  }

  private static LosslessCutProject.Creation create(File folder) throws IOException
  {
    return LosslessCutProject.create(folder, "game", new File(folder, "game.clips"), 30);
  }

  @Test
  public void aSegmentEndsAtEachMark() throws Exception
  {
    File folder = folderWithCapture("0:00", "0:10 (early)", "12:34 (it's <great> \"shot\")", "not a mark", "1:00:05");

    assertEquals(LosslessCutProject.Creation.CREATED, create(folder));

    File project = new File(folder, "game-proj.llc");
    assertEquals(2, read(project).get("version").getAsInt());
    assertEquals("game.mp4", read(project).get("mediaFileName").getAsString());
    assertEquals(List.of("0- ", "0-10 early", "724-754 it's <great> \"shot\"", "3575-3605 "), segments(project));
  }

  /** Sets a file's modified and created dates to a time long ago. */
  private static FileTime backdate(File file) throws IOException
  {
    FileTime then = FileTime.fromMillis(1_600_000_000_000L);
    Files.getFileAttributeView(file.toPath(), BasicFileAttributeView.class).setTimes(then, null, then);
    return then;
  }

  private static void assertDated(FileTime expected, File file) throws IOException
  {
    BasicFileAttributes attributes = Files.readAttributes(file.toPath(), BasicFileAttributes.class);
    assertEquals(expected, attributes.lastModifiedTime());
    if (System.getProperty("os.name").startsWith("Windows")) // others cannot set when a file was created
    {
      assertEquals(expected, attributes.creationTime());
    }
  }

  @Test
  public void aProjectGetsTheDatesOfItsMarksAndKeepsThemWhenRewritten() throws Exception
  {
    File folder = folderWithCapture("1:00");
    FileTime then = backdate(new File(folder, "game.clips"));

    create(folder);

    File project = new File(folder, "game-proj.llc");
    assertDated(then, project);

    ClipsFile marks = ClipsFile.read(new File(folder, "game.clips"));
    ClipsFile relabelled = marks.saveLabels(List.of("new"));
    assertEquals(LosslessCutProject.Update.UPDATED,
        LosslessCutProject.update(folder, "game", marks.lines(), relabelled.lines(), 30));
    assertDated(then, project);
  }

  @Test
  public void aProjectKeepsItsDatesWhenItsCaptureIsRenamed() throws Exception
  {
    File captureDir = temp.newFolder("capture");
    File destDir = temp.newFolder("dest");
    write(captureDir, "game.mp4", "video");
    FileTime then = backdate(write(captureDir, "game-proj.llc", "{ mediaFileName: 'game.mp4' }"));

    new FileMoveTask("game", "BF3_game", captureDir, destDir, null).call();

    assertDated(then, new File(destDir, "BF3_game-proj.llc"));
  }

  @Test
  public void segmentsNeverOverlap() throws Exception
  {
    File folder = folderWithCapture("1:00 (a)", "1:10 (b)", "1:10 (c)", "1:40 (d)", "3:00 (e)", "2:50 (out of order)");

    create(folder);

    assertEquals(List.of("30-60 a", "60-70 b", "70- c", "70-100 d", "140-170 out of order", "170-180 e"),
        segments(new File(folder, "game-proj.llc")));
  }

  @Test
  public void aProjectWhoseSegmentsAreAllCutShortStillFollowsNewLabels() throws Exception
  {
    File folder = folderWithCapture("0:20", "0:35");
    create(folder);
    ClipsFile marks = ClipsFile.read(new File(folder, "game.clips"));
    ClipsFile relabelled = marks.saveLabels(List.of("first", "second"));

    assertEquals(LosslessCutProject.Update.UPDATED,
        LosslessCutProject.update(folder, "game", marks.lines(), relabelled.lines(), 90));

    assertEquals(List.of("0-20 first", "20-35 second"), segments(new File(folder, "game-proj.llc")));
  }

  @Test
  public void anExistingProjectIsNeverOverwritten() throws Exception
  {
    File folder = folderWithCapture("1:00");
    File project = write(folder, "game-proj.llc", "mine");

    assertEquals(LosslessCutProject.Creation.ALREADY_EXISTS, create(folder));
    assertEquals("mine", Files.readString(project.toPath()));
  }

  @Test
  public void nothingIsWrittenWithoutMarksOrVideo() throws Exception
  {
    File folder = temp.newFolder("saved");
    write(folder, "game.srt", "subtitles");
    write(folder, "game.clips", "1:00\n");
    assertEquals(LosslessCutProject.Creation.NO_VIDEO, create(folder));

    write(folder, "game.MKV", "video");
    write(folder, "game.clips", "nothing here\n");
    assertEquals(LosslessCutProject.Creation.NO_MARKS, create(folder));
    assertFalse(new File(folder, "game-proj.llc").exists());
  }

  @Test
  public void mp4IsPreferredWhenThereAreTwoVideos() throws Exception
  {
    File folder = folderWithCapture("1:00");
    write(folder, "game.mkv", "video");

    create(folder);

    assertEquals("game.mp4", read(new File(folder, "game-proj.llc")).get("mediaFileName").getAsString());
  }

  @Test
  public void anUntouchedProjectFollowsNewLabels() throws Exception
  {
    File folder = folderWithCapture("0:10", "5:00 (old)");
    create(folder);
    ClipsFile marks = ClipsFile.read(new File(folder, "game.clips"));
    ClipsFile relabelled = marks.saveLabels(List.of("first", "new"));

    // The setting has changed since the project was written: it keeps the length it has
    assertEquals(LosslessCutProject.Update.UPDATED,
        LosslessCutProject.update(folder, "game", marks.lines(), relabelled.lines(), 90));

    assertEquals(List.of("0-10 first", "270-300 new"), segments(new File(folder, "game-proj.llc")));
    assertEquals(LosslessCutProject.Update.UNCHANGED,
        LosslessCutProject.update(folder, "game", relabelled.lines(), relabelled.lines(), 30));
  }

  @Test
  public void aProjectWithOtherEditsIsLeftAlone() throws Exception
  {
    File folder = folderWithCapture("5:00 (old)");
    create(folder);
    File project = new File(folder, "game-proj.llc");
    ClipsFile marks = ClipsFile.read(new File(folder, "game.clips"));
    ClipsFile relabelled = marks.saveLabels(List.of("new"));

    for (String edited : new String[] { Files.readString(project.toPath()).replace("\"old\"", "\"mine\""),
        "{ version: 2, mediaFileName: 'game.mp4', cutSegments: [] }", "{}", "[1]", "" })
    {
      Files.writeString(project.toPath(), edited);
      assertEquals(edited, LosslessCutProject.Update.LEFT_ALONE,
          LosslessCutProject.update(folder, "game", marks.lines(), relabelled.lines(), 30));
      assertEquals(edited, Files.readString(project.toPath()));
    }

    assertTrue(project.delete());
    assertEquals(LosslessCutProject.Update.NO_PROJECT,
        LosslessCutProject.update(folder, "game", marks.lines(), relabelled.lines(), 30));
  }

  @Test
  public void savingACaptureWithMarksWritesItsProject() throws Exception
  {
    File captureDir = temp.newFolder("capture");
    File marksDir = temp.newFolder("marks");
    File destDir = temp.newFolder("dest");
    write(captureDir, "game.mp4", "video");
    write(marksDir, "game.clips", "2:00 (ace)\n");

    FileMoveTask task = new FileMoveTask("game", "BF3_game", captureDir, destDir, marksDir);
    task.setSegmentSeconds(45);
    FileMoveTask.Result result = task.call();

    assertTrue(result.detail(), result.succeeded());
    assertEquals(null, result.projectProblem());
    File project = new File(destDir, "BF3_game-proj.llc");
    assertEquals("BF3_game.mp4", read(project).get("mediaFileName").getAsString());
    assertEquals(List.of("75-120 ace"), segments(project));
  }

  @Test
  public void aCaptureWithoutMarksGetsNoProject() throws Exception
  {
    File captureDir = temp.newFolder("capture");
    File destDir = temp.newFolder("dest");
    write(captureDir, "game.mp4", "video");

    new FileMoveTask("game", captureDir, destDir, temp.newFolder("marks")).call();

    assertFalse(new File(destDir, "game-proj.llc").exists());
  }

  @Test
  public void aProjectMadeBeforeSavingMovesWithItsCapture() throws Exception
  {
    File captureDir = temp.newFolder("capture");
    File marksDir = temp.newFolder("marks");
    File destDir = temp.newFolder("dest");
    write(captureDir, "game.mp4", "video");
    write(captureDir, "game-proj.llc", "{\n  version: 2,\n  mediaFileName: 'game.mp4',\n  cutSegments: [],\n}\n");
    write(marksDir, "game.clips", "2:00\n");

    FileMoveTask.Result result = new FileMoveTask("game", "BF3_Bob's_game", captureDir, destDir, marksDir).call();

    assertTrue(result.detail(), result.succeeded());
    assertEquals("{\n  version: 2,\n  mediaFileName: 'BF3_Bob\\'s_game.mp4',\n  cutSegments: [],\n}\n",
        Files.readString(new File(destDir, "BF3_Bob's_game-proj.llc").toPath()));
    assertFalse(new File(captureDir, "game-proj.llc").exists());
  }

  @Test
  public void cleanupWritesProjectsForTheClipsItSaves() throws Exception
  {
    File captureDir = temp.newFolder("capture");
    File marksDir = temp.newFolder("marks");
    File saveDir = temp.newFolder("save");
    write(captureDir, "game.mp4", "video");
    write(captureDir, "unmarked.mp4", "video");
    write(marksDir, "game.clips", "2:00\n");

    FileCleanupTask task = new FileCleanupTask(captureDir, marksDir, saveDir, "BF3");
    task.setSegmentSeconds(10);
    FileCleanupTask.Result result = task.call();

    assertTrue(result.detail(), result.succeeded());
    assertEquals(List.of(), result.projectProblems());
    assertEquals(List.of("110-120 "), segments(new File(saveDir, "BF3_game-proj.llc")));
  }

  @Test
  public void losslessCutExportsKeepTheirOwnNamesWhenTheirCaptureIsSaved() throws Exception
  {
    File captureDir = temp.newFolder("capture");
    File destDir = temp.newFolder("dest");
    write(captureDir, "game.mp4", "original");
    write(captureDir, "game-00.01.00.000-00.01.30.000-seg1.mp4", "export");
    write(captureDir, "game-seg2.mp4", "another");
    write(captureDir, "game-seg2-proj.llc", "{ mediaFileName: 'game-seg2.mp4' }");
    write(captureDir, "game.en.srt", "subtitles");

    FileMoveTask.Result result = new FileMoveTask("game", "BF3_game", captureDir, destDir, null).call();

    assertTrue(result.detail(), result.succeeded());
    assertEquals("original", Files.readString(new File(destDir, "BF3_game.mp4").toPath()));
    assertEquals("export",
        Files.readString(new File(destDir, "BF3_game-00.01.00.000-00.01.30.000-seg1.mp4").toPath()));
    assertEquals("another", Files.readString(new File(destDir, "BF3_game-seg2.mp4").toPath()));
    assertEquals("{ mediaFileName: 'BF3_game-seg2.mp4' }",
        Files.readString(new File(destDir, "BF3_game-seg2-proj.llc").toPath()));
    assertTrue(new File(destDir, "BF3_game.en.srt").exists());
    assertEquals(0, captureDir.list().length);
  }

  @Test
  public void twoFilesThatWouldGetOneNameAreNotMoved() throws Exception
  {
    File captureDir = temp.newFolder("capture");
    File marksDir = temp.newFolder("marks");
    File destDir = temp.newFolder("dest");
    write(captureDir, "game.mp4", "video");
    write(captureDir, "game.clips", "stray");
    write(marksDir, "game.clips", "1:00");

    FileMoveTask.Result result = new FileMoveTask("game", captureDir, destDir, marksDir).call();

    assertFalse(result.succeeded());
    assertEquals(0, destDir.list().length);
    assertEquals(2, captureDir.list().length);
    assertTrue(new File(marksDir, "game.clips").exists());
  }

  @Test
  public void anExportIsNeverTakenForTheNewestCapture() throws Exception
  {
    File captureDir = temp.newFolder("capture");
    File older = write(captureDir, "2024-05-17 20-14-06.mkv", "video");
    File newer = write(captureDir, "2024-05-18 09-00-00.mkv", "video");
    File export = write(captureDir, "2024-05-17 20-14-06-00.00.10.000-00.00.40.000-seg1.mkv", "export");
    assertTrue(older.setLastModified(1_000_000));
    assertTrue(newer.setLastModified(2_000_000));
    assertTrue(export.setLastModified(3_000_000));

    assertEquals(newer, VideoCaptureProcessorUtils.findNewestCapture(captureDir));

    // Without the video it was cut from, it is a recording like any other
    assertTrue(older.delete());
    assertEquals(export, VideoCaptureProcessorUtils.findNewestCapture(captureDir));
  }

  @Test
  public void aProjectFileIsNeverTakenForTheNewestCapture() throws Exception
  {
    File captureDir = temp.newFolder("capture");
    File video = write(captureDir, "game.mp4", "video");
    File project = write(captureDir, "older-proj.llc", "{}");
    assertTrue(video.setLastModified(1_000_000));
    assertTrue(project.setLastModified(2_000_000));

    assertEquals(video, VideoCaptureProcessorUtils.findNewestCapture(captureDir));
    assertTrue(video.delete());
    assertEquals(null, VideoCaptureProcessorUtils.findNewestCapture(captureDir));
    assertEquals(null, VideoCaptureProcessorUtils.findNewestCapture(new File(captureDir, "missing")));
  }
}
