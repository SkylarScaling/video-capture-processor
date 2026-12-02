package com.wheezy.apps.vidcapproc.ui;

/** The user's choice of colors: light, dark, or whichever the system is set to. */
public enum Theme
{
  SYSTEM("Follow the system"), LIGHT("Light"), DARK("Dark");

  private final String description;

  Theme(String description)
  {
    this.description = description;
  }

  /** @return the theme stored under a name, or {@link #SYSTEM} if there is none or it is unknown */
  public static Theme fromSetting(String name)
  {
    for (Theme theme : values())
    {
      if (theme.name().equals(name))
      {
        return theme;
      }
    }
    return SYSTEM;
  }

  @Override
  public String toString()
  {
    return description;
  }
}
