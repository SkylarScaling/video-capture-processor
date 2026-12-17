package com.wheezy.apps.vidcapproc.utils.file.properties;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class VideoCaptureProcessorPropertiesTest
{
  @Rule
  public TemporaryFolder temp = new TemporaryFolder();

  @Test
  public void eachComputerStartsWithACopyOfTheSharedSettingsAndKeepsItsOwn() throws IOException
  {
    File shared = new File(temp.getRoot(), "CapProcConfig.xml");
    Files.writeString(shared.toPath(), "shared");

    File desktop = VideoCaptureProcessorProperties.configFile(temp.getRoot(), "DESKTOP-1");

    assertEquals("CapProcConfig-DESKTOP-1.xml", desktop.getName());
    assertEquals("shared", Files.readString(desktop.toPath()));

    Files.writeString(desktop.toPath(), "mine");
    assertEquals("mine", Files.readString(
        VideoCaptureProcessorProperties.configFile(temp.getRoot(), "DESKTOP-1").toPath()));
    assertEquals("shared", Files.readString(shared.toPath()));
  }

  @Test
  public void aNewInstallHasNothingToCopy()
  {
    File file = VideoCaptureProcessorProperties.configFile(temp.getRoot(), "my laptop/2");

    assertEquals("CapProcConfig-my_laptop_2.xml", file.getName());
    assertFalse("loading the settings creates it", file.exists());
  }

  @Test
  public void aComputerWithNoNameUsesTheSharedFile()
  {
    assertEquals("CapProcConfig.xml",
        VideoCaptureProcessorProperties.configFile(temp.getRoot(), null).getName());
  }
}
