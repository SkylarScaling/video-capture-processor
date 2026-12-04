package com.wheezy.apps.vidcapproc.ui;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.imageio.ImageIO;

import com.wheezy.apps.vidcapproc.data.Game;

import javafx.scene.image.Image;
import javafx.scene.image.PixelReader;

/**
 * Loads and stores game icons, always keeping the aspect ratio. An icon is stored at up to
 * {@value #STORED_SIZE} pixels square, and loaded with {@value #PIXELS_PER_UNIT} pixels for
 * each unit it is shown at, so it stays sharp on a scaled display. Neither step enlarges a
 * smaller picture, so a view must set its own fit size. A game whose icon file is missing or
 * unreadable (for example, because the drive it was on is gone) shows the bundled default
 * icon instead of failing.
 */
public final class GameIcons
{
  /** The size icons are usually shown at, in JavaFX units (pixels at 100% display scaling). */
  public static final int ICON_SIZE = 64;

  /** The largest an icon is stored, in pixels. */
  public static final int STORED_SIZE = 256;

  /**
   * Enough for display scaling up to 200%, without shrinking so far while drawing (at 100%)
   * that edges turn jagged.
   */
  public static final int PIXELS_PER_UNIT = 2;

  private static final Logger logger = Logger.getLogger(GameIcons.class.getName());

  private GameIcons()
  {
  }

  /** Where new icons are stored: an {@code images} folder in the working directory. */
  public static File defaultImagesDirectory()
  {
    return new File("images").getAbsoluteFile();
  }

  /** The game's icon, to be shown at {@value #ICON_SIZE} units. */
  public static Image load(Game game)
  {
    return load(game, ICON_SIZE);
  }

  /** The game's icon, to be shown at the given size in JavaFX units. */
  public static Image load(Game game, double shownSize)
  {
    return load(game == null ? null : game.getIconImageFilepath(), shownSize);
  }

  /**
   * @param path an absolute path, or one relative to the working directory; may be null
   * @return the icon, or the default icon if there is no usable file at the path
   */
  public static Image load(String path)
  {
    return load(path, ICON_SIZE);
  }

  private static Image load(String path, double shownSize)
  {
    if (path != null && !path.isBlank())
    {
      File file = resolve(path);
      if (file.isFile())
      {
        Image image = readWithin(file, pixelsFor(shownSize));
        if (!image.isError())
        {
          return image;
        }
        logger.warning("Unable to read the game icon " + file + ": " + image.getException());
      }
    }
    return defaultIcon();
  }

  public static Image defaultIcon()
  {
    // 64 pixels square as bundled
    return new Image(GameIcons.class.getClassLoader().getResourceAsStream(
        VideoCaptureProcessorResources.DEFAULT_GAME_ICON_PATH));
  }

  /**
   * Reads an image file for showing at {@value #ICON_SIZE} units.
   *
   * @throws IOException if the file is not an image this app can read
   */
  public static Image loadScaled(File file) throws IOException
  {
    return require(file, readWithin(file, pixelsFor(ICON_SIZE)));
  }

  /**
   * Saves a chosen image as a game's icon: scaled down to fit {@value #STORED_SIZE} pixels
   * if it is larger, and stored as a PNG named after the game.
   *
   * @param others every other game, so a file one of them uses is not overwritten; the game being
   *               edited should not be included, so it can replace its own icon
   * @param imagesDir where to store the icon
   * @return the path to record in the game: relative to the working directory when the icon is inside it
   * @throws IOException if the image cannot be read or the icon cannot be written
   */
  public static String saveIcon(File source, String title, Collection<Game> others, File imagesDir)
      throws IOException
  {
    BufferedImage icon = toBufferedImage(require(source, readWithin(source, STORED_SIZE)));

    Files.createDirectories(imagesDir.toPath());
    String baseName = title.strip().replaceAll("[^A-Za-z0-9\\-_.]", "_");
    if (baseName.isEmpty())
    {
      baseName = "game";
    }

    File target = new File(imagesDir, baseName + ".png");
    for (int copy = 2; target.exists() && usedByAnother(target, others); copy++)
    {
      target = new File(imagesDir, baseName + "_" + copy + ".png");
    }

    if (!ImageIO.write(icon, "png", target))
    {
      throw new IOException("Unable to write the icon " + target.getAbsolutePath());
    }
    return pathToRecord(target);
  }

  /** Relative paths are resolved against the working directory, like the settings file and clips folder. */
  static File resolve(String path)
  {
    return new File(path).getAbsoluteFile();
  }

  private static int pixelsFor(double shownSize)
  {
    return (int) Math.ceil(shownSize * PIXELS_PER_UNIT);
  }

  /**
   * Reads an image, scaled down to fit a square of the given size if it is larger. The
   * result reports its own errors, as any {@link Image} does.
   */
  private static Image readWithin(File file, int size)
  {
    String url = file.toURI().toString();
    // Asking for a size always scales to it, up or down, so the picture's own size is needed first
    Image whole = new Image(url);
    if (whole.isError() || (whole.getWidth() <= size && whole.getHeight() <= size))
    {
      return whole;
    }
    Image scaled = new Image(url, size, size, true, true);
    if (!scaled.isError())
    {
      return scaled;
    }
    // JavaFX 27 reads formats of its own through javax.imageio (WebP, with the decoder the
    // app includes), but fails when asked to scale them. It can scale a PNG made from one.
    byte[] png = asPng(file);
    return png == null ? scaled : new Image(new ByteArrayInputStream(png), size, size, true, true);
  }

  /** The picture as the bytes of a PNG file, or null if javax.imageio cannot read it. */
  private static byte[] asPng(File file)
  {
    try
    {
      BufferedImage picture = ImageIO.read(file);
      ByteArrayOutputStream png = new ByteArrayOutputStream();
      return picture != null && ImageIO.write(picture, "png", png) ? png.toByteArray() : null;
    }
    catch (IOException | RuntimeException e) // a damaged file can make a decoder throw either
    {
      logger.log(Level.WARNING, "Unable to decode " + file, e);
      return null;
    }
  }

  private static Image require(File file, Image image) throws IOException
  {
    if (image.isError())
    {
      throw new IOException("Unable to read the image " + file.getAbsolutePath(), image.getException());
    }
    return image;
  }

  private static boolean usedByAnother(File target, Collection<Game> others) throws IOException
  {
    for (Game other : others)
    {
      String otherPath = other.getIconImageFilepath();
      if (otherPath != null && !otherPath.isBlank()
          && resolve(otherPath).getCanonicalFile().equals(target.getCanonicalFile()))
      {
        return true;
      }
    }
    return false;
  }

  private static String pathToRecord(File target)
  {
    Path workingDirectory = Path.of("").toAbsolutePath().normalize();
    Path absolute = target.toPath().toAbsolutePath().normalize();
    return absolute.startsWith(workingDirectory)
        ? workingDirectory.relativize(absolute).toString().replace('\\', '/')
        : absolute.toString();
  }

  private static BufferedImage toBufferedImage(Image image)
  {
    int width = (int) image.getWidth();
    int height = (int) image.getHeight();
    PixelReader pixels = image.getPixelReader();
    BufferedImage result = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
    for (int y = 0; y < height; y++)
    {
      for (int x = 0; x < width; x++)
      {
        result.setRGB(x, y, pixels.getArgb(x, y));
      }
    }
    return result;
  }
}
