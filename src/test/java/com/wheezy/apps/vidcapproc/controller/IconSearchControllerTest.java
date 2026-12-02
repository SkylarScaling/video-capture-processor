package com.wheezy.apps.vidcapproc.controller;

import static com.wheezy.apps.vidcapproc.FxTestSupport.onFxThread;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.junit.After;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.wheezy.apps.vidcapproc.FxTestSupport;
import com.wheezy.apps.vidcapproc.ui.VideoCaptureProcessorResources;
import com.wheezy.apps.vidcapproc.utils.FakeSteamGridDb;
import com.wheezy.apps.vidcapproc.utils.FakeSteamGridDb.Reply;
import com.wheezy.apps.vidcapproc.utils.SteamGridDb;

import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.Button;

/** The game icon search window, against a local server that answers like SteamGridDB. */
public class IconSearchControllerTest
{
  @Rule
  public TemporaryFolder temp = new TemporaryFolder();

  private FakeSteamGridDb server;
  private IconSearchController search;

  @BeforeClass
  public static void startToolkit()
  {
    FxTestSupport.startToolkit();
  }

  @Before
  public void openSearch() throws Exception
  {
    FxTestSupport.useTemporaryAppData(temp.getRoot());
    server = new FakeSteamGridDb();
    server.answer(request ->
    {
      if (request.path().startsWith("/search/"))
      {
        return Reply.json(200, "{\"success\":true,\"data\":[{\"id\":7,\"name\":\"Game Seven\"},"
            + "{\"id\":8,\"name\":\"Game Eight\"}]}");
      }
      if (request.path().equals("/icons/game/7"))
      {
        return Reply.json(200, icons(3));
      }
      if (request.path().equals("/icons/game/8"))
      {
        return Reply.json(200, icons(1));
      }
      if (request.path().startsWith("/img/"))
      {
        return new Reply(200, "image/png", FakeSteamGridDb.png(32));
      }
      return Reply.json(404, "{\"success\":false}");
    });

    search = onFxThread(() ->
    {
      try
      {
        FXMLLoader loader = new FXMLLoader(
            getClass().getClassLoader().getResource(VideoCaptureProcessorResources.ICON_SEARCH_FXML));
        loader.load();
        IconSearchController controller = loader.getController();
        controller.useClient(new SteamGridDb(server.url(), "key"));
        return controller;
      }
      catch (Exception e)
      {
        throw new RuntimeException(e);
      }
    });
  }

  @After
  public void stopServer()
  {
    server.close();
  }

  private String icons(int count)
  {
    StringBuilder json = new StringBuilder("{\"success\":true,\"data\":[");
    for (int i = 0; i < count; i++)
    {
      json.append(i == 0 ? "" : ",").append("{\"url\":\"").append(server.url()).append("/img/").append(i)
          .append(".png\",\"width\":32,\"height\":32}");
    }
    return json.append("]}").toString();
  }

  /** Waits for something the background threads do, then for the FX thread to show it. */
  private static void waitFor(Supplier<Boolean> condition) throws Exception
  {
    long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
    while (!onFxThread(condition))
    {
      if (System.nanoTime() > end)
      {
        throw new AssertionError("Timed out waiting");
      }
      Thread.sleep(20);
    }
  }

  @Test
  public void showsTheBestMatchesSquareIconsAndTheOtherMatches() throws Exception
  {
    onFxThread(() -> search.runSearch("game"));
    waitFor(() -> search.tileCount() == 3);

    assertTrue(onFxThread(() -> search.matchesShown()));
    assertEquals("Pick an icon for Game Seven.", onFxThread(() -> search.status()));
    assertFalse(onFxThread(() -> search.canUseIcon()));
    assertEquals("Bearer key", server.requests.get(0).authorization());
  }

  @Test
  public void choosingAnotherMatchShowsItsIcons() throws Exception
  {
    onFxThread(() -> search.runSearch("game"));
    waitFor(() -> search.tileCount() == 3);

    onFxThread(() -> search.chooseMatch(1));
    waitFor(() -> search.tileCount() == 1);

    assertEquals("Pick an icon for Game Eight.", onFxThread(() -> search.status()));
  }

  @Test
  public void pickingAnIconEnablesUseAndDownloadsIt() throws Exception
  {
    onFxThread(() -> search.runSearch("game"));
    waitFor(() -> search.tileCount() == 3);

    onFxThread(() -> search.tile(1).setSelected(true));
    assertTrue(onFxThread(() -> search.canUseIcon()));

    onFxThread(() -> search.useSelected(null));
    waitFor(() -> search.chosenIcon() != null);

    Path icon = search.chosenIcon();
    assertTrue(Files.size(icon) > 0);
    assertTrue(server.requests.stream().anyMatch(request -> request.path().equals("/img/1.png")));
    Files.delete(icon);
  }

  @Test
  public void saysSoWhenNoGameMatches() throws Exception
  {
    server.answer(request -> Reply.json(200, "{\"success\":true,\"data\":[]}"));

    onFxThread(() -> search.runSearch("zzz"));
    waitFor(() -> search.status().startsWith("No game called"));

    assertEquals(0, (int) onFxThread(() -> search.tileCount()));
    assertFalse(onFxThread(() -> search.matchesShown()));
  }

  @Test
  public void saysSoWhenTheGameHasNoSquareIcons() throws Exception
  {
    server.answer(request -> request.path().startsWith("/search/")
        ? Reply.json(200, "{\"success\":true,\"data\":[{\"id\":7,\"name\":\"Game Seven\"}]}")
        : Reply.json(200, "{\"success\":true,\"data\":[]}"));

    onFxThread(() -> search.runSearch("game"));
    waitFor(() -> search.status().startsWith("SteamGridDB has no square icons"));

    assertFalse(onFxThread(() -> search.matchesShown())); // one match needs no list
  }

  @Test
  public void showsWhyASearchFailed() throws Exception
  {
    server.answer(request -> Reply.json(401, "{\"success\":false}"));

    onFxThread(() -> search.runSearch("game"));
    waitFor(() -> search.status().contains("API key"));
  }

  @Test
  public void aSlowOldSearchDoesNotReplaceANewerOne() throws Exception
  {
    onFxThread(() ->
    {
      search.runSearch("first");
      search.showIcons(new SteamGridDb.GameMatch(8, "Game Eight")); // the newer search: one icon
    });
    waitFor(() -> search.status().startsWith("Pick an icon for Game Eight"));
    Thread.sleep(300); // time for the older answer to arrive

    assertEquals(1, (int) onFxThread(() -> search.tileCount()));
    assertEquals("Pick an icon for Game Eight.", onFxThread(() -> search.status()));
  }

  @Test
  public void theGameEditorOffersBothWaysToFindAnIcon() throws Exception
  {
    Parent editor = onFxThread(() ->
    {
      try
      {
        return new FXMLLoader(getClass().getClassLoader()
            .getResource(VideoCaptureProcessorResources.GAME_EDITOR_FXML)).load();
      }
      catch (Exception e)
      {
        throw new RuntimeException(e);
      }
    });

    assertNotNull(onFxThread(() -> (Button) editor.lookup("#searchOnlineButton")));
    assertNotNull(onFxThread(() -> (Button) editor.lookup("#findInBrowserButton")));
  }
}
