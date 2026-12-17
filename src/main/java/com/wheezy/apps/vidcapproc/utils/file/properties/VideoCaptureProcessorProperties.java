package com.wheezy.apps.vidcapproc.utils.file.properties;

import java.io.File;
import java.io.IOException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.file.Files;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.wheezy.apps.vidcapproc.ui.Theme;
import com.wheezy.apps.vidcapproc.ui.elements.GameSelectorSide;
import com.wheezy.apps.vidcapproc.utils.CaptureNameFormat;
import com.wheezy.apps.vidcapproc.utils.LosslessCutProject;
import com.wheezy.utils.file.properties.PropertiesUtility;

public class VideoCaptureProcessorProperties extends PropertiesUtility
{
  /** The settings file every computer shared, before each had its own. */
  private static final String SHARED_FILENAME = "CapProcConfig.xml";
  private static final Logger logger = Logger.getLogger(VideoCaptureProcessorProperties.class.getName());
  private static VideoCaptureProcessorProperties instance;

  public String getProperty(VideoCaptureProcessorProperty property)
  {
    return this.getProperty(property.getName());
  }
  
  public void setProperty(VideoCaptureProcessorProperty property, String value)
  {
    this.setProperty(property.getName(), value);
  }
  
  /** Whether the main window stays on top. Defaults to true until the user changes it. */
  public boolean isAlwaysOnTop()
  {
    String value = getProperty(VideoCaptureProcessorProperty.ALWAYS_ON_TOP_PROPERTY);
    return value == null || Boolean.parseBoolean(value);
  }

  /** How capture files are named, for reading their start time. Detected automatically until chosen. */
  public CaptureNameFormat getCaptureNameFormat()
  {
    return CaptureNameFormat.fromSetting(getProperty(VideoCaptureProcessorProperty.CAPTURE_NAME_FORMAT_PROPERTY));
  }

  /** Whether each game gets its own folder inside Keepers and Clips. Off until chosen. */
  public boolean isGameFolders()
  {
    return Boolean.parseBoolean(getProperty(VideoCaptureProcessorProperty.GAME_FOLDERS_PROPERTY));
  }

  /** The longest a LosslessCut segment can be set to: an hour. */
  public static final int MAX_SEGMENT_SECONDS = 3600;

  /** How long each segment of a LosslessCut project is, in seconds. 30 until chosen. */
  public int getSegmentSeconds()
  {
    String value = getProperty(VideoCaptureProcessorProperty.SEGMENT_SECONDS_PROPERTY);
    try
    {
      return value == null ? LosslessCutProject.DEFAULT_SEGMENT_SECONDS
          : Math.clamp(Integer.parseInt(value.strip()), 1, MAX_SEGMENT_SECONDS);
    }
    catch (NumberFormatException e)
    {
      return LosslessCutProject.DEFAULT_SEGMENT_SECONDS;
    }
  }

  /** Which side of the window the game selector opens on. The right until chosen. */
  public GameSelectorSide getGameSelectorSide()
  {
    return GameSelectorSide.fromSetting(getProperty(VideoCaptureProcessorProperty.GAME_SELECTOR_SIDE_PROPERTY));
  }

  /** The user's SteamGridDB API key for the game icon search, or an empty string if there is none. */
  public String getSteamGridDbKey()
  {
    String key = getProperty(VideoCaptureProcessorProperty.STEAM_GRID_DB_KEY_PROPERTY);
    return key == null ? "" : key.strip();
  }

  /** Light, dark, or the system's setting, which is what it follows until chosen. */
  public Theme getTheme()
  {
    return Theme.fromSetting(getProperty(VideoCaptureProcessorProperty.THEME_PROPERTY));
  }

  /**
   * The settings of this computer. The app folder may be synced between computers, which have their own screens
   * and folders, so each has its own file.
   */
  public VideoCaptureProcessorProperties()
  {
    super(configFile(new File(""), computerName()).getPath());
  }

  /**
   * @param directory the folder the settings are kept in
   * @return the settings file of a computer. A computer without one starts with a copy of the file that was shared
   *         by all, if there is one.
   */
  static File configFile(File directory, String computerName)
  {
    String name = computerName == null ? "" : computerName.strip().replaceAll("[^\\p{L}\\p{N}_-]", "_");
    File shared = new File(directory.getPath().isEmpty() ? null : directory, SHARED_FILENAME);
    if (name.isEmpty())
    {
      return shared;
    }
    File own = new File(shared.getParentFile(), "CapProcConfig-" + name + ".xml");
    if (!own.exists() && shared.isFile())
    {
      try
      {
        Files.copy(shared.toPath(), own.toPath());
      }
      catch (IOException e)
      {
        logger.log(Level.WARNING, "Unable to copy " + shared + " to " + own, e);
      }
    }
    return own;
  }

  private static String computerName()
  {
    String name = System.getenv("COMPUTERNAME"); // Windows
    if (name != null && !name.isBlank())
    {
      return name;
    }
    try
    {
      // Without the domain, which changes with the network
      return InetAddress.getLocalHost().getHostName().split("\\.")[0];
    }
    catch (UnknownHostException e)
    {
      logger.log(Level.WARNING, "Unable to find the computer's name", e);
      return null;
    }
  }

  /** Uses a different file than the app's own, which tests use to avoid touching the real settings. */
  public VideoCaptureProcessorProperties(String filename)
  {
    super(filename);
  }

  public static synchronized VideoCaptureProcessorProperties getInstance()
  {
    if (instance == null)
    {
      instance = new VideoCaptureProcessorProperties();
    }
    return instance;
  }

  /** Replaces the app's settings. Tests use this so that they never read or change the real settings file. */
  public static synchronized void setInstance(VideoCaptureProcessorProperties properties)
  {
    instance = properties;
  }
}
