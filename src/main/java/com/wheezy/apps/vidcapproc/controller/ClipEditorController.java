package com.wheezy.apps.vidcapproc.controller;

import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.wheezy.apps.vidcapproc.data.Game;
import com.wheezy.apps.vidcapproc.data.GameCatalog;
import com.wheezy.apps.vidcapproc.ui.GameIcons;
import com.wheezy.apps.vidcapproc.utils.ClipMarker;
import com.wheezy.apps.vidcapproc.utils.ClipsFile;
import com.wheezy.apps.vidcapproc.utils.ClipsLibrary;
import com.wheezy.apps.vidcapproc.utils.LosslessCutProject;
import com.wheezy.apps.vidcapproc.utils.file.properties.VideoCaptureProcessorProperties;
import com.wheezy.apps.vidcapproc.utils.file.properties.VideoCaptureProcessorProperty;
import com.wheezy.components.FXMLController;
import com.wheezy.utils.ui.AlertDialog;

import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Alert.AlertType;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

/**
 * The clip editor: lists the {@code .clips} files on the left, and on the right the
 * marks of the chosen one, each with a box for its label. Save writes the labels back.
 */
public class ClipEditorController extends FXMLController
{
  private static final Logger logger = Logger.getLogger(ClipEditorController.class.getName());

  static final ButtonType SAVE_BUTTON = new ButtonType("Save", ButtonData.YES);
  static final ButtonType DISCARD_BUTTON = new ButtonType("Discard", ButtonData.NO);

  @FXML
  private ImageView gameIconView;
  @FXML
  private Label gameNameLabel;
  @FXML
  private Label captureNameLabel;
  @FXML
  private SplitPane splitPane;
  @FXML
  private ListView<ClipsLibrary.Entry> fileList;
  @FXML
  private ScrollPane markScrollPane;
  @FXML
  private VBox markListBox;
  @FXML
  private Label statusLabel;
  @FXML
  private Button saveButton;
  @FXML
  private Button projectButton;

  private final BooleanProperty unsaved = new SimpleBooleanProperty();
  private final BooleanProperty hasMarks = new SimpleBooleanProperty();

  private File waitingDir;
  private File keepersDir;
  private File clipsDir;
  private GameCatalog catalog;

  /** The file on the right, or null if there is none. */
  private ClipsLibrary.Entry shown;
  private ClipsFile contents;
  /** A box for each of the contents' lines; null for a line that is not a mark. */
  private final List<TextField> labelFields = new ArrayList<>();
  /** The indexes of the contents' lines whose Delete was pressed. They are deleted on Save. */
  private final Set<Integer> removed = new HashSet<>();

  /** Set while the list's selection is being changed by this class rather than the user. */
  private boolean selecting;

  /** Asks what to do with unsaved labels. Replaceable so tests need no dialog. */
  private Supplier<Optional<ButtonType>> unsavedQuestion = this::askAboutUnsavedLabels;

  /** Tells the user why a save failed. Replaceable too. */
  private Consumer<String> errorReport = message -> AlertDialog.displayErrorDialog(getStage(), "Error Saving Labels",
      "Your labels could not be saved.", message);

  @Override
  public void setStage(Stage stage)
  {
    super.setStage(stage);
    if (stage != null)
    {
      stage.setOnCloseRequest(event ->
      {
        if (!mayLeaveShownFile())
        {
          event.consume();
        }
      });
    }
  }

  @Override
  public void initialize(URL location, ResourceBundle resources)
  {
    super.initialize(location, resources);
    saveButton.disableProperty().bind(unsaved.not());
    projectButton.disableProperty().bind(unsaved.or(hasMarks.not()));
    SplitPane.setResizableWithParent(fileList, false);
    fileList.setCellFactory(list -> new EntryCell());
    fileList.setPlaceholder(new Label("No clip marks found"));
    fileList.getSelectionModel().selectedItemProperty()
        .addListener((observable, oldEntry, newEntry) -> selectionChanged(newEntry));

    VideoCaptureProcessorProperties properties = VideoCaptureProcessorProperties.getInstance();
    useSources(new File(ClipMarker.CLIPS_DIRECTORY),
        folder(properties.getProperty(VideoCaptureProcessorProperty.KEEPERS_LOCATION_PROPERTY)),
        folder(properties.getProperty(VideoCaptureProcessorProperty.CLIPS_LOCATION_PROPERTY)),
        GameCatalog.getInstance());
  }

  private static File folder(String location)
  {
    return location == null || location.isBlank() ? null : new File(location);
  }

  /** Lists the marks files of the given folders, which tests use to stay away from the real ones. */
  void useSources(File waiting, File keepers, File clips, GameCatalog newCatalog)
  {
    waitingDir = waiting;
    keepersDir = keepers;
    clipsDir = clips;
    catalog = newCatalog;
    reload();
  }

  @FXML
  void refresh(ActionEvent event)
  {
    if (mayLeaveShownFile())
    {
      reload();
    }
  }

  @FXML
  void save(ActionEvent event)
  {
    saveShownFile();
  }

  /** Writes a LosslessCut project for the shown capture, for one saved without it. */
  @FXML
  void createProject(ActionEvent event)
  {
    if (shown.location() == ClipsLibrary.Location.WAITING)
    {
      showStatus("A project is written when this capture is saved", false);
      return;
    }
    try
    {
      LosslessCutProject.Creation creation = LosslessCutProject.create(shown.file().getParentFile(),
          shown.captureName(), shown.file(), segmentSeconds());
      switch (creation)
      {
        case CREATED -> showStatus("Project created", false);
        case ALREADY_EXISTS -> showStatus("It already has a project, left as it is", false);
        case NO_VIDEO -> showStatus("No video beside the marks file", true);
        case NO_MARKS -> showStatus("There are no marks", true);
      }
    }
    catch (IOException e)
    {
      logger.log(Level.WARNING, "Unable to write a project for " + shown.file(), e);
      showStatus("Project not created: " + e.getMessage(), true);
    }
  }

  private static int segmentSeconds()
  {
    return VideoCaptureProcessorProperties.getInstance().getSegmentSeconds();
  }

  @FXML
  void requestClose(ActionEvent event)
  {
    if (mayLeaveShownFile())
    {
      getStage().close();
    }
  }

  /** Reads the list of files again, staying on the shown one if it is still there. */
  private void reload()
  {
    List<ClipsLibrary.Entry> entries = ClipsLibrary.find(waitingDir, keepersDir, clipsDir);
    File previous = shown == null ? null : shown.file();
    ClipsLibrary.Entry next = entries.stream().filter(entry -> Objects.equals(entry.file(), previous)).findFirst()
        .orElse(entries.isEmpty() ? null : entries.get(0));

    selecting = true;
    fileList.getItems().setAll(entries);
    select(next);
    selecting = false;
    show(next);
  }

  private void select(ClipsLibrary.Entry entry)
  {
    if (entry == null)
    {
      fileList.getSelectionModel().clearSelection();
    }
    else
    {
      fileList.getSelectionModel().select(entry);
    }
  }

  private void selectionChanged(ClipsLibrary.Entry entry)
  {
    if (selecting || entry == null || entry.equals(shown))
    {
      return;
    }
    if (mayLeaveShownFile())
    {
      show(entry);
    }
    else
    {
      // The list cannot be changed while it is reporting a change, so go back afterwards
      Platform.runLater(() ->
      {
        selecting = true;
        select(shown);
        selecting = false;
      });
    }
  }

  private void show(ClipsLibrary.Entry entry)
  {
    shown = entry;
    contents = null;
    labelFields.clear();
    removed.clear();
    markListBox.getChildren().clear();
    unsaved.set(false);
    hasMarks.set(false);
    statusLabel.setText("");
    showHeading(entry);
    markScrollPane.setVvalue(0);

    if (entry == null)
    {
      addNote("Marks appear here after you press Mark Clip.");
      return;
    }
    try
    {
      contents = ClipsFile.read(entry.file());
    }
    catch (IOException e)
    {
      logger.log(Level.WARNING, "Unable to read " + entry.file(), e);
      addNote("This file could not be read: " + e.getMessage());
      return;
    }

    for (ClipsFile.Line line : contents.lines())
    {
      if (line.isMark())
      {
        addMark(line);
      }
      else
      {
        labelFields.add(null);
        addNote("Not a clip mark, left as it is: " + line.text());
      }
    }
    if (contents.lines().isEmpty())
    {
      addNote("This file has no marks.");
    }
    hasMarks.set(contents.lines().stream().anyMatch(ClipsFile.Line::isMark));
  }

  private void showHeading(ClipsLibrary.Entry entry)
  {
    Optional<Game> game = entry == null ? Optional.empty() : ClipsLibrary.gameFor(entry, catalog.getGames());
    gameIconView.setImage(game.map(GameIcons::load).orElseGet(GameIcons::defaultIcon));
    gameNameLabel.setText(entry == null ? "No clip marks" : game.map(Game::getGameTitle).orElse("Unknown game"));
    captureNameLabel.setText(entry == null ? "" : entry.captureName());
  }

  private void addMark(ClipsFile.Line line)
  {
    Label time = new Label(line.time());
    time.getStyleClass().add("mark-time");
    time.setMinWidth(Region.USE_PREF_SIZE);
    time.setPrefWidth(64);

    TextField field = new TextField(line.label());
    field.setPromptText("Add a label");
    field.textProperty().addListener((observable, oldText, newText) -> labelEdited());
    HBox.setHgrow(field, Priority.ALWAYS);
    int index = labelFields.size();
    labelFields.add(field);

    // Deleting is only marked until Save, so it can be taken back
    Button delete = new Button("Delete");
    delete.setId("delete" + index);
    delete.setMinWidth(Region.USE_PREF_SIZE);
    delete.setPrefWidth(60); // the same size as Undo, so the label boxes do not change width
    delete.setTooltip(new Tooltip("Delete this mark when you press Save"));
    delete.setOnAction(event ->
    {
      boolean deleting = removed.add(index);
      if (!deleting)
      {
        removed.remove(index);
      }
      field.setDisable(deleting);
      time.setDisable(deleting);
      delete.setText(deleting ? "Undo" : "Delete");
      labelEdited();
    });

    HBox row = new HBox(10, time, field, delete);
    row.setAlignment(Pos.CENTER_LEFT);
    markListBox.getChildren().add(row);
  }

  private void addNote(String text)
  {
    Label note = new Label(text);
    note.setWrapText(true);
    note.getStyleClass().add("muted-text");
    markListBox.getChildren().add(note);
  }

  private void labelEdited()
  {
    boolean changed = !removed.isEmpty();
    for (int i = 0; i < labelFields.size(); i++)
    {
      TextField field = labelFields.get(i);
      changed |= field != null && !removed.contains(i)
          && !ClipsFile.clean(field.getText()).equals(contents.lines().get(i).label());
    }
    unsaved.set(changed);
    statusLabel.setText("");
  }

  /** @return whether the labels are now in the file */
  private boolean saveShownFile()
  {
    if (contents == null)
    {
      return true;
    }
    List<String> labels = labelFields.stream().map(field -> field == null ? "" : field.getText()).toList();
    try
    {
      List<ClipsFile.Line> before = contents.lines();
      int lineCount = before.size();
      int deleted = (int) removed.stream().filter(index -> before.get(index).isMark()).count();
      ClipsFile saved = contents.save(labels, removed);
      LosslessCutProject.Update project = updateProject(before, saved.lines());
      boolean fileGone = saved.lines().isEmpty();
      if (fileGone)
      {
        // The list still has it. It is dropped afterwards, as this may be a reply to a change of selection.
        unsaved.set(false);
        Platform.runLater(this::reload);
      }
      else if (deleted > 0 || saved.lines().size() != lineCount)
      {
        show(shown); // lines moved, or marks were added while editing: show the file as it is
      }
      else
      {
        contents = saved;
        unsaved.set(false);
      }

      String done = deleted == 0 ? "Saved" : deleted == 1 ? "Saved, mark deleted" : "Saved, " + deleted + " marks deleted";
      String message;
      boolean error = false;
      if (project == null)
      {
        message = done + ", but not the LosslessCut project";
        error = true;
      }
      else if (project == LosslessCutProject.Update.LEFT_ALONE)
      {
        message = done + ". LosslessCut project has other edits, left as is";
      }
      else
      {
        message = project == LosslessCutProject.Update.UPDATED ? done + ", project updated" : done;
      }
      if (fileGone)
      {
        // Shown once the list has been read again, which clears it
        String text = message;
        boolean isError = error;
        Platform.runLater(() -> showStatus(text, isError));
      }
      else
      {
        showStatus(message, error);
      }
      return true;
    }
    catch (IOException e)
    {
      logger.log(Level.WARNING, "Unable to save " + contents.file(), e);
      showStatus("Not saved", true);
      errorReport.accept(e.getMessage());
      return false;
    }
  }

  /** @return what became of the shown capture's LosslessCut project, or null if updating it failed */
  private LosslessCutProject.Update updateProject(List<ClipsFile.Line> before, List<ClipsFile.Line> after)
  {
    // A capture not saved yet has no video beside its marks, and any project is the user's own
    if (shown.location() == ClipsLibrary.Location.WAITING)
    {
      return LosslessCutProject.Update.NO_PROJECT;
    }
    try
    {
      return LosslessCutProject.update(shown.file().getParentFile(), shown.captureName(), before, after,
          segmentSeconds());
    }
    catch (IOException e)
    {
      logger.log(Level.WARNING, "Unable to update the project for " + shown.file(), e);
      return null;
    }
  }

  private void showStatus(String text, boolean error)
  {
    statusLabel.setTooltip(new Tooltip(text)); // in case the window is too narrow for it
    statusLabel.getStyleClass().removeAll("good-text", "error-text");
    statusLabel.getStyleClass().add(error ? "error-text" : "good-text");
    statusLabel.setText(text);
  }

  /** @return false if the user wants to stay on the shown file, with its unsaved labels */
  private boolean mayLeaveShownFile()
  {
    if (!unsaved.get())
    {
      return true;
    }
    ButtonType answer = unsavedQuestion.get().orElse(ButtonType.CANCEL);
    if (answer == SAVE_BUTTON)
    {
      return saveShownFile();
    }
    if (answer == DISCARD_BUTTON)
    {
      unsaved.set(false);
      return true;
    }
    return false;
  }

  private Optional<ButtonType> askAboutUnsavedLabels()
  {
    return AlertDialog.displayChoiceDialog(getStage(), AlertType.CONFIRMATION, "Unsaved Labels",
        "Save the labels you changed?", shown == null ? "" : shown.captureName(), SAVE_BUTTON, DISCARD_BUTTON,
        ButtonType.CANCEL);
  }

  /** For tests: replaces the unsaved labels dialog and the error dialog. */
  void setDialogs(Supplier<Optional<ButtonType>> question, Consumer<String> errors)
  {
    unsavedQuestion = question;
    errorReport = errors;
  }

  /** A file in the list: the capture's name, and where its marks are. */
  private static final class EntryCell extends ListCell<ClipsLibrary.Entry>
  {
    private final Label name = new Label();
    private final Label place = new Label();
    private final VBox box = new VBox(2, name, place);

    EntryCell()
    {
      name.getStyleClass().add("entry-name");
      place.getStyleClass().addAll("muted-text", "small-text");
      setPrefWidth(0); // long names are shortened instead of making the list scroll sideways
    }

    @Override
    protected void updateItem(ClipsLibrary.Entry entry, boolean empty)
    {
      super.updateItem(entry, empty);
      if (empty || entry == null)
      {
        setGraphic(null);
        setTooltip(null);
        return;
      }
      name.setText(entry.captureName());
      place.setText(entry.folder() == null ? entry.location().toString() : entry.location() + " / " + entry.folder());
      setGraphic(box);
      setTooltip(new Tooltip(entry.file().getAbsolutePath()));
    }
  }
}
