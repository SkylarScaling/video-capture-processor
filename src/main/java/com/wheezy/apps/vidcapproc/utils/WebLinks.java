package com.wheezy.apps.vidcapproc.utils;

import java.awt.Desktop;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Addresses the app opens in the user's own web browser. */
public final class WebLinks
{
  private static final Logger logger = Logger.getLogger(WebLinks.class.getName());

  private WebLinks()
  {
  }

  /** A Google Images search for a game's icon, showing only square images. */
  public static String squareImageSearch(String gameTitle)
  {
    String search = URLEncoder.encode(gameTitle.strip() + " icon", StandardCharsets.UTF_8);
    return "https://www.google.com/search?q=" + search + "&imgar=s&udm=2";
  }

  /**
   * Opens an address in the default browser, without waiting for it.
   *
   * @return false if this computer has no way to open one (some Linux desktops), so the caller can say so
   */
  public static boolean open(String address)
  {
    if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.BROWSE))
    {
      return false;
    }
    // Some desktops take a while to answer, which must not freeze the window
    Thread opener = new Thread(() ->
    {
      try
      {
        Desktop.getDesktop().browse(URI.create(address));
      }
      catch (Exception e)
      {
        logger.log(Level.WARNING, "Unable to open " + address, e);
      }
    }, "open-browser");
    opener.setDaemon(true);
    opener.start();
    return true;
  }
}
