package com.wheezy.apps.vidcapproc.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.function.BiConsumer;

import javax.imageio.ImageIO;

import org.junit.BeforeClass;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.wheezy.apps.vidcapproc.data.Game;

import javafx.application.Platform;
import javafx.scene.image.Image;

public class GameIconsTest
{
  @Rule
  public TemporaryFolder temp = new TemporaryFolder();

  @BeforeClass
  public static void startToolkit()
  {
    // Image loading needs the JavaFX toolkit
    try
    {
      Platform.startup(() -> {});
    }
    catch (IllegalStateException alreadyStarted)
    {
      // fine: another test started it
    }
  }

  private File pngOfSize(String name, int width, int height) throws IOException
  {
    BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = image.createGraphics();
    g.setColor(Color.RED);
    g.fillRect(0, 0, width, height);
    g.dispose();
    File file = temp.newFile(name);
    ImageIO.write(image, "png", file);
    return file;
  }

  private static Game gameWithIcon(String title, String iconPath)
  {
    Game game = new Game();
    game.setGameTitle(title);
    game.setIconImageFilepath(iconPath);
    return game;
  }

  @Test
  public void aMissingOrBlankIconPathShowsTheDefaultIcon()
  {
    Image defaultIcon = GameIcons.defaultIcon();
    for (String path : new String[] { null, "", "   ", "D:\\no\\such\\drive\\Game.png" })
    {
      Image shown = GameIcons.load(path);
      assertFalse(path, shown.isError());
      assertEquals(path, defaultIcon.getWidth(), shown.getWidth(), 0.01);
    }
    assertFalse(GameIcons.load((Game) null).isError());
  }

  @Test
  public void aFileThatIsNotAnImageShowsTheDefaultIcon() throws Exception
  {
    File notAnImage = temp.newFile("notes.png");
    Files.writeString(notAnImage.toPath(), "this is not a picture");

    assertFalse(GameIcons.load(notAnImage.getAbsolutePath()).isError());
  }

  @Test
  public void loadsAnIconWithTwoPixelsForEachUnitShownKeepingTheAspectRatio() throws Exception
  {
    File wide = pngOfSize("wide.png", 400, 200);

    Image loaded = GameIcons.load(wide.getAbsolutePath());
    Image larger = GameIcons.load(gameWithIcon("Wide", wide.getAbsolutePath()), 74);

    assertEquals(128.0, loaded.getWidth(), 0.5);
    assertEquals(64.0, loaded.getHeight(), 0.5);
    assertEquals(148.0, larger.getWidth(), 0.5);
    assertEquals(74.0, larger.getHeight(), 0.5);
  }

  @Test
  public void aSmallIconIsNeitherEnlargedWhenLoadedNorWhenSaved() throws Exception
  {
    File small = pngOfSize("small.png", 48, 32);
    File imagesDir = new File(temp.getRoot(), "images");

    Image loaded = GameIcons.load(small.getAbsolutePath());
    String recorded = GameIcons.saveIcon(small, "Small", List.of(), imagesDir);

    assertEquals(48.0, loaded.getWidth(), 0.01);
    assertEquals(32.0, loaded.getHeight(), 0.01);
    BufferedImage written = ImageIO.read(new File(recorded));
    assertEquals(48, written.getWidth());
    assertEquals(32, written.getHeight());
  }

  @Test
  public void anIconBetweenTheShownAndStoredSizesIsSavedAsItIs() throws Exception
  {
    File source = pngOfSize("medium.png", 200, 200);
    File imagesDir = new File(temp.getRoot(), "images");

    String recorded = GameIcons.saveIcon(source, "Medium", List.of(), imagesDir);

    assertEquals(200, ImageIO.read(new File(recorded)).getWidth());
  }

  @Test
  public void savingALargeIconScalesItDownAndNamesItAfterTheGame() throws Exception
  {
    File source = pngOfSize("big.png", 600, 300);
    File imagesDir = new File(temp.getRoot(), "images");

    String recorded = GameIcons.saveIcon(source, "Battlefield 3", List.of(), imagesDir);

    File saved = new File(imagesDir, "Battlefield_3.png");
    assertTrue(saved.exists());
    assertEquals("outside the working directory, so the full path is recorded", saved.getAbsolutePath(), recorded);
    BufferedImage written = ImageIO.read(saved);
    assertEquals(256, written.getWidth());
    assertEquals(128, written.getHeight());
    assertTrue("the original is untouched", source.exists());
  }

  @Test
  public void anIconInsideTheWorkingDirectoryIsRecordedWithARelativePath() throws Exception
  {
    File source = pngOfSize("a.png", 100, 100);
    File imagesDir = new File("target/test-icons");

    String recorded = GameIcons.saveIcon(source, "Relative Game", List.of(), imagesDir);

    assertEquals("target/test-icons/Relative_Game.png", recorded);
    assertTrue(GameIcons.resolve(recorded).isFile());
  }

  @Test
  public void anotherGamesIconFileIsNotOverwritten() throws Exception
  {
    File source = pngOfSize("src.png", 80, 80);
    File imagesDir = new File(temp.getRoot(), "images");

    // "A B" and "A_B" would both be named A_B.png
    String first = GameIcons.saveIcon(source, "A B", List.of(), imagesDir);
    Game owner = gameWithIcon("A B", first);
    String second = GameIcons.saveIcon(source, "A_B", List.of(owner), imagesDir);

    assertEquals(new File(imagesDir, "A_B.png").getAbsolutePath(), first);
    assertEquals(new File(imagesDir, "A_B_2.png").getAbsolutePath(), second);
  }

  @Test
  public void aGameMayReplaceItsOwnIconFile() throws Exception
  {
    File source = pngOfSize("src.png", 80, 80);
    File imagesDir = new File(temp.getRoot(), "images");
    String first = GameIcons.saveIcon(source, "Mine", List.of(), imagesDir);

    // Editing "Mine": it is not among the "others", so its own file can be reused
    String again = GameIcons.saveIcon(source, "Mine", List.of(), imagesDir);

    assertEquals(first, again);
  }

  @Test
  public void aTitleWithNothingUsableStillGetsAFilename() throws Exception
  {
    File source = pngOfSize("src.png", 50, 50);
    File imagesDir = new File(temp.getRoot(), "images");

    String recorded = GameIcons.saveIcon(source, "***", List.of(), imagesDir);

    assertTrue(recorded, new File(recorded).getName().endsWith(".png"));
    assertNotEquals(".png", new File(recorded).getName());
  }

  /**
   * A solid red lossless WebP file. Every colour channel has only one value, so the picture
   * is described completely by its header, whatever its size.
   */
  private File redWebpOfSize(String name, int width, int height) throws IOException
  {
    BitSet bits = new BitSet();
    int[] used = { 0 };
    BiConsumer<Integer, Integer> write = (value, count) ->
    {
      for (int i = 0; i < count; i++)
      {
        bits.set(used[0]++, (value >> i & 1) != 0);
      }
    };
    write.accept(width - 1, 14);
    write.accept(height - 1, 14);
    write.accept(0, 4); // no alpha, version 0
    write.accept(0, 3); // no transforms, colour cache or extra code groups
    for (int channelValue : new int[] { 0, 255, 0, 255 }) // green, red, blue, alpha
    {
      write.accept(0b101, 3); // a code of one symbol, written in 8 bits
      write.accept(channelValue, 8);
    }
    write.accept(0b001, 4); // distances: a code of one symbol, 0, written in 1 bit

    // Padded with zeros: the decoder reads ahead, and refuses a file too small to be believable
    // for its dimensions
    byte[] stream = Arrays.copyOf(bits.toByteArray(), 1024);
    int length = 1 + stream.length;
    int padded = length + length % 2;
    ByteBuffer file = ByteBuffer.allocate(20 + padded).order(ByteOrder.LITTLE_ENDIAN);
    file.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(12 + padded);
    file.put("WEBPVP8L".getBytes(StandardCharsets.US_ASCII)).putInt(length);
    file.put((byte) 0x2f).put(stream);

    File result = temp.newFile(name);
    Files.write(result.toPath(), file.array());
    return result;
  }

  @Test
  public void aWebpPictureIsReadEvenUnderAnotherFormatsName() throws Exception
  {
    for (String name : new String[] { "picture.webp", "renamed.jpeg" })
    {
      File source = redWebpOfSize(name, 400, 200);
      File imagesDir = new File(temp.getRoot(), "images-" + name);

      Image loaded = GameIcons.load(source.getAbsolutePath());
      Image preview = GameIcons.loadScaled(source);
      String recorded = GameIcons.saveIcon(source, "Web", List.of(), imagesDir);

      assertEquals(name, 128.0, loaded.getWidth(), 0.5);
      assertEquals(name, 64.0, preview.getHeight(), 0.5);
      BufferedImage written = ImageIO.read(new File(recorded));
      assertEquals(name, 256, written.getWidth());
      assertEquals(name, 128, written.getHeight());
      assertEquals(name, Color.RED.getRGB(), written.getRGB(100, 50));
    }
  }

  @Test
  public void aSmallWebpPictureIsNotEnlarged() throws Exception
  {
    Image loaded = GameIcons.load(redWebpOfSize("tiny.webp", 20, 10).getAbsolutePath());

    assertEquals(20.0, loaded.getWidth(), 0.01);
    assertEquals(10.0, loaded.getHeight(), 0.01);
  }

  @Test
  public void aDamagedWebpFileFailsCleanly() throws Exception
  {
    File damaged = temp.newFile("damaged.webp");
    Files.write(damaged.toPath(), "RIFF\u0010\0\0\0WEBPVP8L\u0004\0\0\0junk".getBytes(StandardCharsets.ISO_8859_1));

    assertThrows(IOException.class, () -> GameIcons.loadScaled(damaged));
    assertFalse(GameIcons.load(damaged.getAbsolutePath()).isError());
  }

  @Test
  public void savingSomethingThatIsNotAnImageFailsCleanly() throws Exception
  {
    File notAnImage = temp.newFile("junk.png");
    Files.writeString(notAnImage.toPath(), "junk");
    File imagesDir = new File(temp.getRoot(), "images");

    assertThrows(IOException.class, () -> GameIcons.saveIcon(notAnImage, "Junk", List.of(), imagesDir));
    assertFalse("nothing was written", new File(imagesDir, "Junk.png").exists());
  }
}
