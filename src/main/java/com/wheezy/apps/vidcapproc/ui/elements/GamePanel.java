package com.wheezy.apps.vidcapproc.ui.elements;

import com.wheezy.apps.vidcapproc.data.Game;
import com.wheezy.apps.vidcapproc.ui.GameIcons;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;

/**
 * One row of the game manager: the game's icon, title and filename format, whether it
 * is displayed in the game selector, and buttons to reorder, edit and delete it.
 * Clicking anywhere else on the row shows or hides the game.
 * <p>
 * The row only shows a game and reports what the user asked for through
 * {@link Actions}; it never changes the game itself.
 */
public class GamePanel extends HBox
{
  /** What the user can ask for from a row. */
  public interface Actions
  {
    void toggleDisplayed(Game game);

    void edit(Game game);

    void delete(Game game);

    void moveUp(Game game);

    void moveDown(Game game);

    /** The user wants to type the position to move the game to. */
    void changePosition(Game game);

    /** Archive the game, or bring it back if it is archived. */
    void toggleArchived(Game game);
  }

  private static final double HIDDEN_OPACITY = 0.55;
  /** Room for three digits, so that the arrows line up from row to row. */
  private static final double POSITION_WIDTH = 42;
  /** Room for "Unarchive", so that the buttons line up from row to row. */
  private static final double ARCHIVE_WIDTH = 78;

  private final Game game;
  private final Button moveUpButton = new Button("▲");
  private final Button positionButton = new Button();
  private final Button moveDownButton = new Button("▼");
  private final Button editButton = new Button("Edit...");
  private final Button archiveButton = new Button();
  private final Button deleteButton = new Button("Delete");

  /**
   * @param position where the game is in the list, counting from 1
   * @param count    how many games the list has
   */
  public GamePanel(Game game, int position, int count, Actions actions)
  {
    this.game = game;
    boolean isFirst = position == 1;
    boolean isLast = position == count;

    setSpacing(12);
    setPadding(new Insets(6));
    setAlignment(Pos.CENTER_LEFT);
    getStyleClass().add("game-row");
    boolean isArchived = game.isArchived();
    if (!isArchived)
    {
      setCursor(Cursor.HAND);
      Tooltip.install(this, new Tooltip("Click to show or hide this game in the game selector"));
    }

    ImageView iconView = new ImageView(GameIcons.load(game));
    iconView.setFitWidth(GameIcons.ICON_SIZE);
    iconView.setFitHeight(GameIcons.ICON_SIZE);
    iconView.setPreserveRatio(true);
    StackPane iconBox = new StackPane(iconView);
    iconBox.setMinSize(GameIcons.ICON_SIZE + 6, GameIcons.ICON_SIZE + 6);
    iconBox.setPrefSize(GameIcons.ICON_SIZE + 6, GameIcons.ICON_SIZE + 6);

    Label titleLabel = new Label(game.getGameTitle());
    titleLabel.setFont(Font.font(null, FontWeight.BOLD, 15));
    titleLabel.setTooltip(new Tooltip("Game title"));

    Label formatLabel = new Label(filenameFormat(game.getFilenameLabel()));
    formatLabel.getStyleClass().add("muted-text");
    formatLabel.setTooltip(new Tooltip("Filename label format"));

    boolean isShown = game.isDisplayed() && !isArchived;
    Label statusLabel = new Label(isArchived ? "Archived" : isShown ? "Displayed" : "Not displayed");
    statusLabel.getStyleClass().addAll(isArchived ? "muted-text" : isShown ? "good-text" : "error-text",
        "small-text");

    VBox text = new VBox(2, titleLabel, formatLabel, statusLabel);
    text.setAlignment(Pos.CENTER_LEFT);

    // A hidden game is dimmed, but its buttons stay fully readable
    HBox shown = new HBox(12, iconBox, text);
    shown.setAlignment(Pos.CENTER_LEFT);
    shown.setOpacity(isShown ? 1.0 : HIDDEN_OPACITY);
    HBox.setHgrow(shown, Priority.ALWAYS);
    shown.setMaxWidth(Double.MAX_VALUE);

    moveUpButton.setTooltip(new Tooltip("Move up"));
    moveUpButton.setDisable(isFirst);
    moveUpButton.setOnAction(event -> actions.moveUp(game));
    positionButton.setText(Integer.toString(position));
    positionButton.getStyleClass().add("position-button");
    positionButton.setMinWidth(POSITION_WIDTH);
    positionButton.setTooltip(new Tooltip("Position in this order. Click to move the game to another"));
    positionButton.setDisable(count < 2);
    positionButton.setOnAction(event -> actions.changePosition(game));
    moveDownButton.setTooltip(new Tooltip("Move down"));
    moveDownButton.setDisable(isLast);
    moveDownButton.setOnAction(event -> actions.moveDown(game));
    editButton.setOnAction(event -> actions.edit(game));
    archiveButton.setText(isArchived ? "Unarchive" : "Archive");
    archiveButton.setMinWidth(ARCHIVE_WIDTH);
    archiveButton.setTooltip(new Tooltip(isArchived ? "Bring this game back"
        : "Put this game away: out of the game selector, and listed here only with Show Archived Games"));
    archiveButton.setOnAction(event -> actions.toggleArchived(game));
    deleteButton.setOnAction(event -> actions.delete(game));

    HBox buttons = new HBox(4, moveUpButton, positionButton, moveDownButton, editButton, archiveButton, deleteButton);
    buttons.setMinWidth(Region.USE_PREF_SIZE); // a long title is cut short rather than the buttons
    buttons.setAlignment(Pos.CENTER_RIGHT);

    getChildren().addAll(shown, buttons);

    setOnMouseClicked(event ->
    {
      // A click on one of the buttons bubbles up to here too, but it is not a request to toggle
      if (!isArchived && event.getButton() == MouseButton.PRIMARY && !isOnButton(event.getTarget()))
      {
        actions.toggleDisplayed(game);
      }
    });
  }

  public Game getGame()
  {
    return game;
  }

  /** What saved files will be named: {@code BF3_<filename>}, or just {@code <filename>} with no label. */
  static String filenameFormat(String filenameLabel)
  {
    return filenameLabel == null || filenameLabel.isBlank() ? "<filename>" : filenameLabel.strip() + "_<filename>";
  }

  private static boolean isOnButton(Object target)
  {
    for (Node node = target instanceof Node ? (Node) target : null; node != null; node = node.getParent())
    {
      if (node instanceof ButtonBase)
      {
        return true;
      }
    }
    return false;
  }
}
