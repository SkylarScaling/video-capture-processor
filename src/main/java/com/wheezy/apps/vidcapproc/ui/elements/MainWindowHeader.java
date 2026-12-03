package com.wheezy.apps.vidcapproc.ui.elements;

import javafx.application.ConditionalFeature;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.control.Label;
import javafx.scene.control.MenuBar;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.HeaderBar;
import javafx.scene.layout.HeaderDragType;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

/**
 * The main window's title bar and menu bar in one row: the app's icon, the menus, the
 * title where there is room for it, and the system's minimize, maximize and close buttons.
 * It is shorter on a low resolution screen.
 * <p>
 * Where the system can't give the title bar to the app, the window keeps its own and this
 * is only the menu bar.
 */
public class MainWindowHeader extends HeaderBar
{
  public static final double HEIGHT = 31;
  public static final double COMPACT_HEIGHT = 22;
  public static final String COMPACT_STYLE_CLASS = "compact";

  /** Screens with no more pixels than this along their shorter side get the compact bar. */
  private static final long LOW_RESOLUTION = 1080;

  /** The title is left out rather than cut down to less than this. */
  private static final double MIN_TITLE_WIDTH = 60;

  private static final double ICON_SIZE = 16;
  private static final double COMPACT_ICON_SIZE = 14;

  private final ImageView icon = new ImageView();
  private final Label title = new Label();
  private final HBox start = new HBox(icon);

  private Stage stage;
  private boolean compact;

  public MainWindowHeader()
  {
    getStyleClass().add("app-header");

    icon.setPreserveRatio(true);
    HBox.setMargin(icon, new javafx.geometry.Insets(0, 2, 0, 8));
    start.setAlignment(Pos.CENTER_LEFT);

    // It asks for no width, so a long title never widens the window
    title.setMinWidth(0);
    title.setPrefWidth(0);
    title.setMaxWidth(Double.MAX_VALUE);
    title.getStyleClass().add("header-title");
    title.visibleProperty().bind(title.widthProperty().greaterThanOrEqualTo(MIN_TITLE_WIDTH));

    // These look like part of a title bar, so dragging them moves the window
    HeaderBar.setDragType(icon, HeaderDragType.DRAGGABLE);
    HeaderBar.setDragType(title, HeaderDragType.DRAGGABLE);

    setLeft(start);
    setCenter(title);
    setMinWidth(0);
    setPrefWidth(0);
    applyHeight();
  }

  public MenuBar getMenuBar()
  {
    return start.getChildren().size() > 1 ? (MenuBar) start.getChildren().get(1) : null;
  }

  /** Set from the FXML. */
  public void setMenuBar(MenuBar menuBar)
  {
    start.getChildren().setAll(icon, menuBar);
  }

  /** Makes this the title bar of a window that has not been shown yet. */
  public void attach(Stage window)
  {
    stage = window;
    boolean isTitleBar = Platform.isSupported(ConditionalFeature.EXTENDED_WINDOW);
    if (isTitleBar)
    {
      window.initStyle(StageStyle.EXTENDED);
    }
    // A window with a title bar of its own already shows these
    icon.setManaged(isTitleBar);
    icon.setVisible(isTitleBar);
    title.setManaged(isTitleBar);
    if (!window.getIcons().isEmpty())
    {
      icon.setImage(window.getIcons().get(0));
    }
    title.textProperty().bind(window.titleProperty());
    applyHeight();
  }

  public boolean isCompact()
  {
    return compact;
  }

  public void setCompact(boolean isCompact)
  {
    compact = isCompact;
    applyHeight();
  }

  private void applyHeight()
  {
    double height = compact ? COMPACT_HEIGHT : HEIGHT;
    setMinHeight(height);
    setPrefHeight(height);
    setMaxHeight(height);
    icon.setFitWidth(compact ? COMPACT_ICON_SIZE : ICON_SIZE);
    getStyleClass().remove(COMPACT_STYLE_CLASS);
    if (compact)
    {
      getStyleClass().add(COMPACT_STYLE_CLASS);
    }
    if (stage != null && stage.getStyle() == StageStyle.EXTENDED)
    {
      HeaderBar.setSystemButtonHeight(stage, height);
    }
  }

  public static boolean isLowResolution(Screen screen)
  {
    return isLowResolution(screen.getBounds(), screen.getOutputScaleX());
  }

  /**
   * @param bounds a screen's size as JavaFX reports it, which is after its scaling
   * @param scale  the screen's scaling
   */
  static boolean isLowResolution(Rectangle2D bounds, double scale)
  {
    return Math.round(Math.min(bounds.getWidth(), bounds.getHeight()) * scale) <= LOW_RESOLUTION;
  }
}
