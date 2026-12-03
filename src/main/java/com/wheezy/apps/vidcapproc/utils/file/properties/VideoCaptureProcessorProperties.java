package com.wheezy.apps.vidcapproc.utils.file.properties;

import com.wheezy.apps.vidcapproc.ui.Theme;
import com.wheezy.apps.vidcapproc.ui.elements.GameSelectorSide;
import com.wheezy.apps.vidcapproc.utils.CaptureNameFormat;
import com.wheezy.apps.vidcapproc.utils.LosslessCutProject;
import com.wheezy.utils.file.properties.PropertiesUtility;

public class VideoCaptureProcessorProperties extends PropertiesUtility
{
  private static final String CONFIG_FILENAME = "CapProcConfig.xml";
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

  public VideoCaptureProcessorProperties()
  {
    super(CONFIG_FILENAME);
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
