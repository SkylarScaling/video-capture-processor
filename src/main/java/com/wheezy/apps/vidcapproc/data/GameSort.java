package com.wheezy.apps.vidcapproc.data;

/** The orders the game manager and the game selector can show the games in. */
public enum GameSort
{
  TITLE("Title"),
  /** Newest first. */
  DATE_ADDED("Date Added"),
  /** The game a capture was last saved for first; games never saved for follow, newest first. */
  RECENTLY_USED("Recently Used"),
  /** The order the user arranged with the arrows. */
  CUSTOM("Custom");

  private final String label;

  GameSort(String label)
  {
    this.label = label;
  }

  /** @return the order stored as {@code setting}; {@link #CUSTOM} for anything else, including nothing */
  public static GameSort fromSetting(String setting)
  {
    for (GameSort sort : values())
    {
      if (sort.name().equals(setting))
      {
        return sort;
      }
    }
    return CUSTOM;
  }

  @Override
  public String toString()
  {
    return label;
  }
}
