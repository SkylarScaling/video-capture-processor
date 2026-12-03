package com.wheezy.apps.vidcapproc.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.wheezy.apps.vidcapproc.ui.elements.GameSelectorSide;
import com.wheezy.apps.vidcapproc.utils.file.properties.VideoCaptureProcessorProperties;
import com.wheezy.apps.vidcapproc.utils.file.properties.VideoCaptureProcessorProperty;

public class MainWindowSizeTest
{
  @Rule
  public TemporaryFolder temp = new TemporaryFolder();

  private VideoCaptureProcessorProperties properties()
  {
    return new VideoCaptureProcessorProperties(new File(temp.getRoot(), "CapProcConfig.xml").getPath());
  }

  @Test
  public void startsAtTheOriginalSizes()
  {
    MainWindowSize size = MainWindowSize.load(properties());

    assertEquals(278, size.body(GameSelectorSide.RIGHT, false).getWidth(), 0);
    assertEquals(708, size.body(GameSelectorSide.LEFT, true).getWidth(), 0);
    assertEquals(245, size.body(GameSelectorSide.RIGHT, true).getHeight(), 0);
    assertEquals(430, size.body(GameSelectorSide.BOTTOM, true).getWidth(), 0);
    assertEquals(627, size.body(GameSelectorSide.BOTTOM, true).getHeight(), 0);
  }

  @Test
  public void resizingChangesTheSelectorWhileOpenAndTheControlsWhileClosed()
  {
    MainWindowSize size = new MainWindowSize();

    size.resize(GameSelectorSide.RIGHT, false, 50, 20);
    size.resize(GameSelectorSide.RIGHT, true, 100, 10);

    assertEquals(306, size.controlsWidth(), 0);
    assertEquals(530, size.sideWidth(), 0);
    assertEquals(275, size.controlsHeight(), 0);

    size.resize(GameSelectorSide.BOTTOM, true, 70, 40);
    assertEquals(500, size.bottomWidth(), 0);
    assertEquals(400, size.bottomHeight(), 0);
    assertEquals(306, size.controlsWidth(), 0);
    assertEquals(275, size.controlsHeight(), 0);
  }

  @Test
  public void neverGoesBelowTheMinimums()
  {
    MainWindowSize size = new MainWindowSize();

    size.resize(GameSelectorSide.RIGHT, false, -1000, -1000);
    size.resize(GameSelectorSide.LEFT, true, -1000, 0);
    size.resize(GameSelectorSide.BOTTOM, true, 0, -1000);

    assertEquals(MainWindowSize.MIN_CONTROLS_WIDTH, size.controlsWidth(), 0);
    assertEquals(MainWindowSize.MIN_CONTROLS_HEIGHT, size.controlsHeight(), 0);
    assertEquals(140, size.sideWidth(), 0);
    assertEquals(180, size.bottomHeight(), 0);
  }

  @Test
  public void shrinksTheSelectorBeforeTheControls()
  {
    MainWindowSize size = new MainWindowSize();
    size.resize(GameSelectorSide.RIGHT, false, 200, 600); // controls 456 x 845
    size.resize(GameSelectorSide.RIGHT, true, 900, 0); // games 1330

    assertTrue(size.shrinkToFit(GameSelectorSide.RIGHT, true, 1000, 700));

    assertEquals(456, size.controlsWidth(), 0);
    assertEquals(522, size.sideWidth(), 0);
    assertEquals(700, size.controlsHeight(), 0);
    assertFalse("now it fits", size.shrinkToFit(GameSelectorSide.RIGHT, true, 1000, 700));

    assertTrue(size.shrinkToFit(GameSelectorSide.RIGHT, true, 600, 700));
    assertEquals(140, size.sideWidth(), 0);
    assertEquals(438, size.controlsWidth(), 0);
  }

  @Test
  public void shrinksAWindowWithTheSelectorBelow()
  {
    MainWindowSize size = new MainWindowSize();
    size.resize(GameSelectorSide.BOTTOM, true, 1000, 500); // 1430 wide, games 860 high

    size.shrinkToFit(GameSelectorSide.BOTTOM, true, 800, 700);

    assertEquals(800, size.body(GameSelectorSide.BOTTOM, true).getWidth(), 0);
    assertEquals(700, size.body(GameSelectorSide.BOTTOM, true).getHeight(), 0);
    assertEquals(245, size.controlsHeight(), 0);
  }

  @Test
  public void savesAndLoadsAndIgnoresNonsense() throws IOException
  {
    VideoCaptureProcessorProperties props = properties();
    MainWindowSize size = new MainWindowSize();
    size.resize(GameSelectorSide.RIGHT, false, 100, 50);
    size.resize(GameSelectorSide.RIGHT, true, 60, 0);
    size.save(props);
    props.storeProperties();

    VideoCaptureProcessorProperties saved = properties();
    saved.loadProperties();
    MainWindowSize loaded = MainWindowSize.load(saved);
    assertEquals(356, loaded.controlsWidth(), 0);
    assertEquals(295, loaded.controlsHeight(), 0);
    assertEquals(490, loaded.sideWidth(), 0);

    saved.setProperty(VideoCaptureProcessorProperty.WINDOW_WIDTH_PROPERTY, "wide");
    saved.setProperty(VideoCaptureProcessorProperty.WINDOW_HEIGHT_PROPERTY, "NaN");
    saved.setProperty(VideoCaptureProcessorProperty.SELECTOR_WIDTH_PROPERTY, "-5");
    MainWindowSize broken = MainWindowSize.load(saved);
    assertEquals(256, broken.controlsWidth(), 0);
    assertEquals(245, broken.controlsHeight(), 0);
    assertEquals(140, broken.sideWidth(), 0);
  }
}
