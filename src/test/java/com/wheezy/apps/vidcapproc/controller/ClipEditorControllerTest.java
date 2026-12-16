package com.wheezy.apps.vidcapproc.controller;

import static com.wheezy.apps.vidcapproc.FxTestSupport.onFxThread;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.After;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.wheezy.apps.vidcapproc.FxTestSupport;
import com.wheezy.apps.vidcapproc.FxTestSupport.AppData;
import com.wheezy.apps.vidcapproc.data.Game;
import com.wheezy.apps.vidcapproc.ui.VideoCaptureProcessorResources;
import com.wheezy.apps.vidcapproc.ui.components.VideoCaptureProcessorStage;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.WindowEvent;

public class ClipEditorControllerTest
{
  private static final String NL = System.lineSeparator();

  @Rule
  public TemporaryFolder temp = new TemporaryFolder();

  private File waiting;
  private File keepers;
  private File older;
  private File newer;
  private VideoCaptureProcessorStage stage;
  private ButtonType answer;
  private int questions;
  private final List<String> errors = new ArrayList<>();

  @BeforeClass
  public static void startToolkit()
  {
    FxTestSupport.startToolkit();
    Platform.setImplicitExit(false); // closing a test's window must not stop the toolkit
  }

  @Before
  public void openEditor() throws Exception
  {
    AppData data = FxTestSupport.useTemporaryAppData(temp.getRoot());
    Game game = new Game();
    game.setGameTitle("Battlefield 3");
    game.setFilenameLabel("BF3");
    data.catalog().add(game);

    waiting = temp.newFolder("waiting");
    keepers = temp.newFolder("keepers");
    older = write(waiting, "2024-05-17 20-14-06.clips", 1_000_000, "0:05", "1:10 (old)");
    newer = write(keepers, "BF3_2024-05-18 20-00-00.clips", 2_000_000, "2:00 (ace)", "3:00");

    onFxThread(() ->
    {
      stage = new VideoCaptureProcessorStage(VideoCaptureProcessorResources.CLIP_EDITOR_FXML, "test", false);
      ClipEditorController controller = (ClipEditorController) stage.getController();
      controller.setDialogs(() ->
      {
        questions++;
        return Optional.ofNullable(answer);
      }, errors::add);
      controller.useSources(waiting, keepers, null, data.catalog());
      stage.show();
      stage.getScene().getRoot().applyCss();
      stage.getScene().getRoot().layout();
    });
  }

  @After
  public void closeEditor() throws Exception
  {
    onFxThread(() -> stage.close());
  }

  private static File write(File directory, String name, long modified, String... lines) throws IOException
  {
    File file = new File(directory, name);
    Files.writeString(file.toPath(), String.join(NL, lines) + NL);
    assertTrue(file.setLastModified(modified));
    return file;
  }

  @SuppressWarnings("unchecked")
  private <T extends Node> T node(String id)
  {
    return (T) stage.getScene().getRoot().lookup("#" + id);
  }

  /** The rows on the right. Nodes inside a split or scroll pane are reached through their parents' items. */
  private VBox marks()
  {
    SplitPane split = node("splitPane");
    return (VBox) ((ScrollPane) split.getItems().get(1)).getContent();
  }

  private ListView<?> fileList()
  {
    SplitPane split = node("splitPane");
    return (ListView<?>) split.getItems().get(0);
  }

  private List<String> times()
  {
    return marks().getChildren().stream().map(row -> ((Label) ((HBox) row).getChildren().get(0)).getText()).toList();
  }

  private TextField field(int row)
  {
    return (TextField) ((HBox) marks().getChildren().get(row)).getChildren().get(1);
  }

  private String heading()
  {
    Label label = node("gameNameLabel");
    return label.getText();
  }

  private Button button(String id)
  {
    return node(id);
  }

  @Test
  public void listsTheFilesAndShowsTheNewestWithItsGame() throws Exception
  {
    onFxThread(() ->
    {
      assertEquals(2, fileList().getItems().size());
      assertEquals("Battlefield 3", heading());
      assertEquals(List.of("2:00", "3:00"), times());
      assertEquals("ace", field(0).getText());
      assertEquals("", field(1).getText());
      assertTrue(button("saveButton").isDisabled());

      fileList().getSelectionModel().select(1);

      assertEquals("Unknown game", heading());
      assertEquals(List.of("0:05", "1:10"), times());
      assertEquals(0, questions);
    });
  }

  @Test
  public void createsAProjectForASavedCaptureAndKeepsItsLabelsInStep() throws Exception
  {
    File video = new File(keepers, "BF3_2024-05-18 20-00-00.mp4");
    Files.writeString(video.toPath(), "video");
    File project = new File(keepers, "BF3_2024-05-18 20-00-00-proj.llc");
    Label status = onFxThread(() -> node("statusLabel"));

    onFxThread(() ->
    {
      button("projectButton").fire();
      assertEquals("Project created", status.getText());

      field(1).setText("clutch");
      assertTrue("save the labels first", button("projectButton").isDisabled());
      button("saveButton").fire();
      assertEquals("Saved, project updated", status.getText());
    });
    assertTrue(Files.readString(project.toPath()).contains("clutch"));

    Files.writeString(project.toPath(), "mine");
    onFxThread(() ->
    {
      button("projectButton").fire();
      assertEquals("It already has a project, left as it is", status.getText());

      field(1).setText("another");
      button("saveButton").fire();
      assertEquals("Saved. LosslessCut project has other edits, left as is", status.getText());
    });
    assertEquals("mine", Files.readString(project.toPath()));
  }

  @Test
  public void aCaptureNotSavedYetGetsNoProject() throws Exception
  {
    onFxThread(() ->
    {
      fileList().getSelectionModel().select(1);
      button("projectButton").fire();

      Label status = node("statusLabel");
      assertEquals("A project is written when this capture is saved", status.getText());
      assertEquals("only the marks file", 1, waiting.list().length);
    });
  }

  @Test
  public void saveWritesTheLabels() throws Exception
  {
    onFxThread(() ->
    {
      field(1).setText("clutch");
      assertFalse(button("saveButton").isDisabled());

      button("saveButton").fire();

      assertTrue(button("saveButton").isDisabled());
      Label status = node("statusLabel");
      assertEquals("Saved", status.getText());
    });
    assertEquals("2:00 (ace)" + NL + "3:00 (clutch)" + NL, Files.readString(newer.toPath()));
  }

  private static String read(File file)
  {
    try
    {
      return Files.readString(file.toPath());
    }
    catch (IOException e)
    {
      throw new IllegalStateException(e);
    }
  }

  private Button deleteButton(int row)
  {
    return (Button) ((HBox) marks().getChildren().get(row)).getChildren().get(2);
  }

  @Test
  public void aMarkIsDeletedOnSaveAndTheProjectFollows() throws Exception
  {
    File video = new File(keepers, "BF3_2024-05-18 20-00-00.mp4");
    Files.writeString(video.toPath(), "video");
    Label status = onFxThread(() -> node("statusLabel"));
    onFxThread(() ->
    {
      button("projectButton").fire();
      deleteButton(0).fire();

      assertEquals("Undo", deleteButton(0).getText());
      assertTrue(field(0).isDisabled());
      assertFalse(button("saveButton").isDisabled());
      assertEquals("nothing is deleted before Save", "2:00 (ace)" + NL + "3:00" + NL, read(newer));

      button("saveButton").fire();

      assertEquals("Saved, mark deleted, project updated", status.getText());
      assertEquals(List.of("3:00"), times());
      assertTrue(button("saveButton").isDisabled());
    });
    assertEquals("3:00" + NL, Files.readString(newer.toPath()));
    assertFalse(Files.readString(new File(keepers, "BF3_2024-05-18 20-00-00-proj.llc").toPath()).contains("ace"));
  }

  @Test
  public void aDeletionCanBeTakenBack() throws Exception
  {
    onFxThread(() ->
    {
      deleteButton(1).fire();
      deleteButton(1).fire();

      assertEquals("Delete", deleteButton(1).getText());
      assertFalse(field(1).isDisabled());
      assertTrue("nothing differs now", button("saveButton").isDisabled());
    });
  }

  @Test
  public void deletingEveryMarkRemovesTheFileFromTheList() throws Exception
  {
    onFxThread(() ->
    {
      deleteButton(0).fire();
      deleteButton(1).fire();
      button("saveButton").fire();
    });
    onFxThread(() ->
    {
      assertFalse(newer.exists());
      assertEquals(1, fileList().getItems().size());
      assertEquals(List.of("0:05", "1:10"), times());
      Label status = node("statusLabel");
      assertEquals("Saved, 2 marks deleted", status.getText());
    });
  }

  @Test
  public void cancelStaysOnTheFileWithTheUnsavedLabel() throws Exception
  {
    onFxThread(() ->
    {
      field(1).setText("clutch");
      answer = ButtonType.CANCEL;
      fileList().getSelectionModel().select(1);
    });
    onFxThread(() ->
    {
      assertEquals(1, questions);
      assertEquals(0, fileList().getSelectionModel().getSelectedIndex());
      assertEquals("clutch", field(1).getText());

      WindowEvent close = new WindowEvent(stage, WindowEvent.WINDOW_CLOSE_REQUEST);
      stage.getOnCloseRequest().handle(close);
      assertTrue("the window stays open", close.isConsumed());
    });
  }

  @Test
  public void leavingAFileCanSaveOrDiscardItsLabels() throws Exception
  {
    onFxThread(() ->
    {
      field(1).setText("clutch");
      answer = ClipEditorController.DISCARD_BUTTON;
      fileList().getSelectionModel().select(1);
      assertEquals(List.of("0:05", "1:10"), times());

      field(0).setText("start");
      answer = ClipEditorController.SAVE_BUTTON;
      fileList().getSelectionModel().select(0);
      assertEquals("", field(1).getText());
    });
    assertEquals("2:00 (ace)" + NL + "3:00" + NL, Files.readString(newer.toPath()));
    assertEquals("0:05 (start)" + NL + "1:10 (old)" + NL, Files.readString(older.toPath()));
  }

  @Test
  public void aFileThatHasMovedIsReportedAndRefreshDropsIt() throws Exception
  {
    onFxThread(() ->
    {
      field(1).setText("clutch");
      assertTrue(newer.delete());

      button("saveButton").fire();

      assertEquals(1, errors.size());
      assertFalse(newer.exists());
      assertFalse(button("saveButton").isDisabled());

      answer = ClipEditorController.DISCARD_BUTTON;
      button("refreshButton").fire();
      assertEquals(1, fileList().getItems().size());
      assertEquals(List.of("0:05", "1:10"), times());
    });
  }
}
