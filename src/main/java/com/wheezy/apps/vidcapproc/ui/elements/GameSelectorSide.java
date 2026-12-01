package com.wheezy.apps.vidcapproc.ui.elements;

/** The side of the main controls the game selector opens on. */
public enum GameSelectorSide
{
  LEFT("◂", "▸"),
  RIGHT("▸", "◂"),
  BOTTOM("▾", "▴");

  private final String openArrow;
  private final String closeArrow;

  GameSelectorSide(String openArrow, String closeArrow)
  {
    this.openArrow = openArrow;
    this.closeArrow = closeArrow;
  }

  /** The arrow on the handle: which way the panel will open, or which way it will close. */
  String arrow(boolean isExpanded)
  {
    return isExpanded ? closeArrow : openArrow;
  }

  /** @return the saved side, or {@link #RIGHT} if nothing usable was saved */
  public static GameSelectorSide fromSetting(String value)
  {
    for (GameSelectorSide side : values())
    {
      if (side.name().equals(value))
      {
        return side;
      }
    }
    return RIGHT;
  }
}
