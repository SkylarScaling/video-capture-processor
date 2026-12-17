package com.wheezy.apps.vidcapproc.utils;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.logging.Logger;

import com.wheezy.utils.file.FileUtility;
import com.wheezy.utils.file.FileUtilityReturnCode;
import com.wheezy.utils.file.filter.list.FileExtensionListFilter;
import com.wheezy.utils.file.filter.list.FileOnlyListFilter;

import javafx.concurrent.Task;

/**
 * Deletes every file in the capture directory and every clip mark file.
 * <p>
 * Optionally saves the captures that have clip marks first: they are moved, with
 * their marks, to a destination directory. If saving any of them fails, nothing is
 * deleted. Subdirectories of the capture directory are left alone.
 * <p>
 * This task never touches the UI, so it is safe to run on a background thread.
 */
public class FileCleanupTask extends Task<FileCleanupTask.Result>
{
  private static final Logger logger = Logger.getLogger(FileCleanupTask.class.getName());

  /**
   * @param succeeded       false if the cleanup stopped before deleting anything
   * @param savedCaptures   captures with marks that were moved to the save directory
   * @param deletedFiles    capture files deleted
   * @param undeletedFiles  capture files that could not be deleted (for example, still open in a recorder)
   * @param detail          what went wrong when {@code succeeded} is false
   * @param projectProblems saved captures whose LosslessCut project could not be written, and why
   */
  public record Result(boolean succeeded, int savedCaptures, int deletedFiles, int undeletedFiles, String detail,
      List<String> projectProblems)
  {
  }

  private final File captureDir;
  private final File marksDir;
  private final File saveDir;
  private final String gameLabel;
  private int segmentSeconds = LosslessCutProject.DEFAULT_SEGMENT_SECONDS;

  /**
   * @param captureDir directory whose files are deleted
   * @param marksDir   directory holding the .clips mark files, which are also deleted
   * @param saveDir    where to save captures that have marks before deleting, or null to save nothing
   * @param gameLabel  label of the selected game, used in the saved captures' names, or null
   */
  public FileCleanupTask(File captureDir, File marksDir, File saveDir, String gameLabel)
  {
    this.captureDir = captureDir;
    this.marksDir = marksDir;
    this.saveDir = saveDir;
    this.gameLabel = gameLabel;
  }

  /** How long the segments of saved captures' LosslessCut projects are. Set before starting the task. */
  public void setSegmentSeconds(int seconds)
  {
    segmentSeconds = seconds;
  }

  /**
   * The marks of captures that are in a capture directory. The marks directory may be shared with other computers,
   * whose captures are elsewhere: their marks are not this cleanup's to delete.
   */
  static List<File> marksWithCaptures(File captureDir, File marksDir)
  {
    File[] marks = marksDir.listFiles(new FileExtensionListFilter(ClipMarker.CLIPS_FILE_EXTENSION));
    return marks == null ? List.of()
        : Arrays.stream(marks).filter(mark -> hasCapture(captureDir, mark)).toList();
  }

  /** Whether any file of a mark's capture is there, by the rule that decides what is moved with it. */
  private static boolean hasCapture(File captureDir, File mark)
  {
    File[] files =
        FileUtility.getListOfFilesInDirectory(captureDir.getAbsolutePath(), FileUtility.getFilename(mark, false));
    return files != null && files.length > 0;
  }

  @Override
  protected Result call() throws Exception
  {
    updateMessage("Cleaning up files...");

    // Looked up first: afterwards the captures are gone
    List<File> marks = marksWithCaptures(captureDir, marksDir);
    int saved = 0;
    List<String> projectProblems = new ArrayList<>();
    if (saveDir != null)
    {
      for (File mark : marks)
      {
        String captureName = FileUtility.getFilename(mark, false);
        String savedName = CaptureNaming.buildName(gameLabel, null, captureName);
        FileMoveTask.Result result =
            FileMoveTask.moveCapture(captureName, savedName, captureDir, saveDir, marksDir, null);

        if (!result.succeeded())
        {
          logger.warning("Cleanup stopped while saving clips: " + result.code().getMessage() + " " + result.detail());
          return new Result(false, saved, 0, 0, result.code().getMessage() + " (" + result.detail() + ")",
              projectProblems);
        }
        saved++;
        String problem = FileMoveTask.writeProject(saveDir, savedName, segmentSeconds);
        if (problem != null)
        {
          projectProblems.add(problem);
        }
      }
    }

    File[] captureFiles = captureDir.listFiles(new FileOnlyListFilter());
    int total = captureFiles == null ? 0 : captureFiles.length;
    int undeleted = total == 0 ? 0 : FileUtility.deleteFilesFromDirectory(captureDir);

    for (File mark : marks)
    {
      // A capture that could not be deleted keeps its marks. A saved one has already taken them with it.
      if (!hasCapture(captureDir, mark) && mark.exists() && !mark.delete())
      {
        logger.warning("Unable to delete " + mark);
      }
    }

    updateMessage("Cleanup complete");
    return new Result(true, saved, total - undeleted, undeleted, "", projectProblems);
  }
}
