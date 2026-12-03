package com.wheezy.apps.vidcapproc.ui.elements;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import javafx.geometry.Rectangle2D;

public class MainWindowHeaderTest
{
  private static boolean low(double width, double height, double scale)
  {
    return MainWindowHeader.isLowResolution(new Rectangle2D(0, 0, width, height), scale);
  }

  @Test
  public void goesByTheScreensPixelsAndNotItsScaling()
  {
    assertTrue("1080p", low(1920, 1080, 1));
    assertTrue("1080p at 150%", low(1280, 720, 1.5));
    assertTrue("1080p turned upright", low(1080, 1920, 1));
    assertFalse("1440p", low(2560, 1440, 1));
    assertFalse("4K at 150%", low(2560, 1440, 1.5));
    assertFalse("4K at 200%", low(1920, 1080, 2));
  }
}
