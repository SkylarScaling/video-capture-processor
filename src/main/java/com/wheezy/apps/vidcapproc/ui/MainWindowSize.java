package com.wheezy.apps.vidcapproc.ui;

import com.wheezy.apps.vidcapproc.ui.elements.GameSelectorPanel;
import com.wheezy.apps.vidcapproc.ui.elements.GameSelectorSide;
import com.wheezy.apps.vidcapproc.utils.file.properties.VideoCaptureProcessorProperties;
import com.wheezy.apps.vidcapproc.utils.file.properties.VideoCaptureProcessorProperty;

import javafx.geometry.Dimension2D;

/**
 * The sizes the user has given the parts of the main window: the main controls, and the
 * game selector when it is open beside them or below them. Each is kept on its own, so
 * that opening and closing the selector never loses them.
 * <p>
 * A "body" is everything below the menu bar. While the selector is open, resizing the
 * window resizes the selector; while it is closed, it resizes the main controls. The
 * direction the two share (the height beside, the width below) resizes both.
 */
public final class MainWindowSize
{
  public static final double MIN_CONTROLS_WIDTH = 256;
  public static final double MIN_CONTROLS_HEIGHT = 245;

  private double controlsWidth = MIN_CONTROLS_WIDTH;
  private double controlsHeight = MIN_CONTROLS_HEIGHT;
  private double sideWidth = GameSelectorPanel.CONTENT_WIDTH;
  private double bottomWidth = GameSelectorPanel.CONTENT_WIDTH;
  private double bottomHeight = GameSelectorPanel.BOTTOM_CONTENT_HEIGHT;

  public double controlsWidth()
  {
    return controlsWidth;
  }

  public double controlsHeight()
  {
    return controlsHeight;
  }

  /** The width of the games when the selector is open on the left or right. */
  public double sideWidth()
  {
    return sideWidth;
  }

  /** The width of the window when the selector is open below, unless the controls are wider. */
  public double bottomWidth()
  {
    return bottomWidth;
  }

  /** The height of the games when the selector is open below. */
  public double bottomHeight()
  {
    return bottomHeight;
  }

  /** @return the saved sizes, with the default for any that was not saved or is unusable */
  public static MainWindowSize load(VideoCaptureProcessorProperties props)
  {
    MainWindowSize size = new MainWindowSize();
    size.controlsWidth = read(props, VideoCaptureProcessorProperty.WINDOW_WIDTH_PROPERTY, size.controlsWidth,
        MIN_CONTROLS_WIDTH);
    size.controlsHeight = read(props, VideoCaptureProcessorProperty.WINDOW_HEIGHT_PROPERTY, size.controlsHeight,
        MIN_CONTROLS_HEIGHT);
    size.sideWidth = read(props, VideoCaptureProcessorProperty.SELECTOR_WIDTH_PROPERTY, size.sideWidth,
        GameSelectorPanel.MIN_CONTENT_WIDTH);
    size.bottomWidth = read(props, VideoCaptureProcessorProperty.SELECTOR_BOTTOM_WIDTH_PROPERTY, size.bottomWidth,
        GameSelectorPanel.MIN_CONTENT_WIDTH);
    size.bottomHeight = read(props, VideoCaptureProcessorProperty.SELECTOR_BOTTOM_HEIGHT_PROPERTY,
        size.bottomHeight, GameSelectorPanel.MIN_CONTENT_HEIGHT);
    return size;
  }

  private static double read(VideoCaptureProcessorProperties props, VideoCaptureProcessorProperty property,
      double otherwise, double min)
  {
    String text = props.getProperty(property);
    if (text == null)
    {
      return otherwise;
    }
    try
    {
      double value = Double.parseDouble(text.trim());
      return Double.isFinite(value) ? Math.max(min, value) : otherwise;
    }
    catch (NumberFormatException e)
    {
      return otherwise;
    }
  }

  /** Puts the sizes in the settings; the caller saves them. */
  public void save(VideoCaptureProcessorProperties props)
  {
    props.setProperty(VideoCaptureProcessorProperty.WINDOW_WIDTH_PROPERTY, Double.toString(controlsWidth));
    props.setProperty(VideoCaptureProcessorProperty.WINDOW_HEIGHT_PROPERTY, Double.toString(controlsHeight));
    props.setProperty(VideoCaptureProcessorProperty.SELECTOR_WIDTH_PROPERTY, Double.toString(sideWidth));
    props.setProperty(VideoCaptureProcessorProperty.SELECTOR_BOTTOM_WIDTH_PROPERTY, Double.toString(bottomWidth));
    props.setProperty(VideoCaptureProcessorProperty.SELECTOR_BOTTOM_HEIGHT_PROPERTY, Double.toString(bottomHeight));
  }

  /** The size of the body with the selector as given. */
  public Dimension2D body(GameSelectorSide side, boolean isExpanded)
  {
    double handle = GameSelectorPanel.HANDLE_THICKNESS;
    if (side == GameSelectorSide.BOTTOM)
    {
      return new Dimension2D(isExpanded ? Math.max(controlsWidth, bottomWidth) : controlsWidth,
          controlsHeight + handle + (isExpanded ? bottomHeight : 0));
    }
    return new Dimension2D(controlsWidth + handle + (isExpanded ? sideWidth : 0), controlsHeight);
  }

  /** The smallest the body can be made with the selector as given, leaving the other sizes as they are. */
  public Dimension2D minimumBody(GameSelectorSide side, boolean isExpanded)
  {
    double handle = GameSelectorPanel.HANDLE_THICKNESS;
    if (side == GameSelectorSide.BOTTOM)
    {
      return new Dimension2D(isExpanded ? Math.max(MIN_CONTROLS_WIDTH, GameSelectorPanel.MIN_CONTENT_WIDTH)
          : MIN_CONTROLS_WIDTH,
          isExpanded ? controlsHeight + handle + GameSelectorPanel.MIN_CONTENT_HEIGHT : MIN_CONTROLS_HEIGHT + handle);
    }
    return new Dimension2D(isExpanded ? controlsWidth + handle + GameSelectorPanel.MIN_CONTENT_WIDTH
        : MIN_CONTROLS_WIDTH + handle, MIN_CONTROLS_HEIGHT);
  }

  /** How far the main controls are from the left of the body. */
  public double controlsX(GameSelectorSide side, boolean isExpanded)
  {
    return switch (side)
    {
      case LEFT -> body(side, isExpanded).getWidth() - controlsWidth;
      case RIGHT -> 0;
      case BOTTOM -> (body(side, isExpanded).getWidth() - controlsWidth) / 2; // centered above a wider selector
    };
  }

  /** The user made the body wider and taller (or, if negative, narrower and shorter). */
  public void resize(GameSelectorSide side, boolean isExpanded, double widthChange, double heightChange)
  {
    if (side == GameSelectorSide.BOTTOM)
    {
      if (!isExpanded)
      {
        controlsWidth = Math.max(MIN_CONTROLS_WIDTH, controlsWidth + widthChange);
        controlsHeight = Math.max(MIN_CONTROLS_HEIGHT, controlsHeight + heightChange);
        return;
      }
      if (widthChange != 0)
      {
        double width = Math.max(GameSelectorPanel.MIN_CONTENT_WIDTH, body(side, true).getWidth() + widthChange);
        bottomWidth = width;
        controlsWidth = Math.max(MIN_CONTROLS_WIDTH, Math.min(controlsWidth, width));
      }
      bottomHeight = Math.max(GameSelectorPanel.MIN_CONTENT_HEIGHT, bottomHeight + heightChange);
      return;
    }

    if (isExpanded)
    {
      sideWidth = Math.max(GameSelectorPanel.MIN_CONTENT_WIDTH, sideWidth + widthChange);
    }
    else
    {
      controlsWidth = Math.max(MIN_CONTROLS_WIDTH, controlsWidth + widthChange);
    }
    controlsHeight = Math.max(MIN_CONTROLS_HEIGHT, controlsHeight + heightChange);
  }

  /**
   * Shrinks whatever makes the body bigger than the room there is, the selector before
   * the controls. Nothing goes below its minimum, so a tiny screen may still be exceeded.
   *
   * @return whether anything changed
   */
  public boolean shrinkToFit(GameSelectorSide side, boolean isExpanded, double maxWidth, double maxHeight)
  {
    Dimension2D before = body(side, isExpanded);
    double wide = before.getWidth() - maxWidth;
    double tall = before.getHeight() - maxHeight;
    if (wide <= 0 && tall <= 0)
    {
      return false;
    }

    if (side == GameSelectorSide.BOTTOM)
    {
      if (wide > 0)
      {
        bottomWidth = shrunk(bottomWidth, wide, GameSelectorPanel.MIN_CONTENT_WIDTH);
        controlsWidth = shrunk(controlsWidth, controlsWidth - maxWidth, MIN_CONTROLS_WIDTH);
      }
      if (tall > 0 && isExpanded)
      {
        double games = shrunk(bottomHeight, tall, GameSelectorPanel.MIN_CONTENT_HEIGHT);
        tall -= bottomHeight - games;
        bottomHeight = games;
      }
      controlsHeight = shrunk(controlsHeight, tall, MIN_CONTROLS_HEIGHT);
    }
    else
    {
      if (wide > 0 && isExpanded)
      {
        double games = shrunk(sideWidth, wide, GameSelectorPanel.MIN_CONTENT_WIDTH);
        wide -= sideWidth - games;
        sideWidth = games;
      }
      controlsWidth = shrunk(controlsWidth, wide, MIN_CONTROLS_WIDTH);
      controlsHeight = shrunk(controlsHeight, tall, MIN_CONTROLS_HEIGHT);
    }
    return !body(side, isExpanded).equals(before);
  }

  private static double shrunk(double value, double excess, double min)
  {
    return excess <= 0 ? value : Math.max(min, value - excess);
  }
}
