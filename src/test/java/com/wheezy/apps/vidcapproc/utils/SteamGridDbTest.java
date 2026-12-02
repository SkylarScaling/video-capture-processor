package com.wheezy.apps.vidcapproc.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import com.wheezy.apps.vidcapproc.utils.FakeSteamGridDb.Reply;
import com.wheezy.apps.vidcapproc.utils.SteamGridDb.GameMatch;
import com.wheezy.apps.vidcapproc.utils.SteamGridDb.Icon;

public class SteamGridDbTest
{
  private FakeSteamGridDb server;
  private SteamGridDb client;

  @Before
  public void startServer() throws IOException
  {
    server = new FakeSteamGridDb();
    client = new SteamGridDb(server.url(), "secret-key");
  }

  @After
  public void stopServer()
  {
    server.close();
  }

  private String icon(String path, int width, int height)
  {
    return "{\"id\":1,\"url\":\"" + server.url() + path + "\",\"width\":" + width + ",\"height\":" + height + "}";
  }

  @Test
  public void searchesForGamesByNameWithTheKey() throws Exception
  {
    server.answer(request -> Reply.json(200,
        "{\"success\":true,\"data\":[{\"id\":7,\"name\":\"Grand Theft Auto VI\",\"verified\":true},"
            + "{\"id\":9,\"name\":\"Other\"}]}"));

    List<GameMatch> matches = client.searchGames("  gta 6/x ");

    assertEquals(List.of(new GameMatch(7, "Grand Theft Auto VI"), new GameMatch(9, "Other")), matches);
    assertEquals("/search/autocomplete/gta%206%2Fx", server.requests.get(0).path());
    assertEquals("Bearer secret-key", server.requests.get(0).authorization());
  }

  @Test
  public void aBaseUrlWithATrailingSlashWorksToo() throws Exception
  {
    server.answer(request -> Reply.json(200, "{\"success\":true,\"data\":[]}"));

    assertTrue(new SteamGridDb(server.url() + "/", "k").searchGames("x").isEmpty());
    assertEquals("/search/autocomplete/x", server.requests.get(0).path());
  }

  @Test
  public void listsOnlySquareIconsTheEditorCanReadAndStopsAtTheLimit() throws Exception
  {
    server.answer(request -> Reply.json(200, "{\"success\":true,\"data\":[" + icon("/a.png", 512, 512) + ","
        + icon("/wide.png", 512, 256) + "," + icon("/b.ico", 256, 256) + "," + icon("/c.webp", 256, 256) + ","
        + icon("/d.jpg", 128, 128) + "," + icon("/e.png", 64, 64) + "]}"));

    List<Icon> icons = client.squareIcons(42, 2);

    assertEquals(List.of(new Icon(server.url() + "/a.png", 512), new Icon(server.url() + "/d.jpg", 128)), icons);
    assertEquals("/icons/game/42", server.requests.get(0).path());
    // The real API rejects the whole request over a mime type that icons don't come in
    assertEquals("nsfw=false&humor=false&mimes=image%2Fpng", server.requests.get(0).query());
  }

  @Test
  public void ignoresIconsFromUntrustedAddresses() throws Exception
  {
    server.answer(request -> Reply.json(200,
        "{\"success\":true,\"data\":[{\"url\":\"http://example.com/a.png\",\"width\":8,\"height\":8},"
            + "{\"url\":\"file:///C:/a.png\",\"width\":8,\"height\":8},"
            + "{\"url\":\"https://example.com/ok.png\",\"width\":8,\"height\":8}]}"));

    assertEquals(List.of(new Icon("https://example.com/ok.png", 8)), client.squareIcons(1, 10));
  }

  @Test
  public void anEmptyAnswerMeansNoIcons() throws Exception
  {
    server.answer(request -> Reply.json(200, "{\"success\":true,\"data\":[]}"));

    assertTrue(client.squareIcons(1, 10).isEmpty());
  }

  @Test
  public void sayssoWhenTheKeyIsRefused() throws Exception
  {
    server.answer(request -> Reply.json(401, "{\"success\":false,\"errors\":[\"Unauthorized\"]}"));

    IOException e = assertThrows(IOException.class, () -> client.searchGames("x"));
    assertTrue(e.getMessage(), e.getMessage().contains("API key"));
  }

  @Test
  public void passesOnWhatSteamGridDbSaysWentWrong() throws Exception
  {
    server.answer(request -> Reply.json(404, "{\"success\":false,\"errors\":[\"Game not found\"]}"));

    IOException e = assertThrows(IOException.class, () -> client.squareIcons(1, 10));
    assertTrue(e.getMessage(), e.getMessage().contains("Game not found"));
  }

  @Test
  public void anAnswerThatIsNotJsonIsReportedNotThrownRaw() throws Exception
  {
    server.answer(request -> new Reply(502, "text/html", "<html>Bad gateway</html>".getBytes()));

    IOException e = assertThrows(IOException.class, () -> client.searchGames("x"));
    assertTrue(e.getMessage(), e.getMessage().contains("502"));
  }

  @Test
  public void anAnswerWithTheWrongShapeIsReported() throws Exception
  {
    server.answer(request -> Reply.json(200, "{\"success\":true,\"data\":[\"not an object\"]}"));

    assertThrows(IOException.class, () -> client.searchGames("x"));
  }

  @Test
  public void withoutAKeyItDoesNotAsk() throws Exception
  {
    IOException e = assertThrows(IOException.class, () -> new SteamGridDb(server.url(), "  ").searchGames("x"));

    assertTrue(e.getMessage(), e.getMessage().contains("API key"));
    assertTrue(server.requests.isEmpty());
  }

  @Test
  public void downloadsAnImageToATemporaryFileWithoutSendingTheKey() throws Exception
  {
    byte[] png = FakeSteamGridDb.png(4);
    server.answer(request -> new Reply(200, "image/png", png));

    Path file = client.download(server.url() + "/grid/abc.png");

    assertTrue(file.getFileName().toString().endsWith(".png"));
    assertEquals(png.length, Files.size(file));
    assertEquals(null, server.requests.get(0).authorization());
    Files.delete(file);
  }

  @Test
  public void refusesToDownloadFromAnUntrustedAddress() throws Exception
  {
    assertThrows(IOException.class, () -> client.download("http://example.com/a.png"));
    assertThrows(IOException.class, () -> client.download("file:///C:/Windows/win.ini"));
    assertTrue(server.requests.isEmpty());
  }

  @Test
  public void aFailedDownloadIsReported() throws Exception
  {
    server.answer(request -> new Reply(404, "text/plain", new byte[0]));

    IOException e = assertThrows(IOException.class, () -> client.download(server.url() + "/gone.png"));
    assertTrue(e.getMessage(), e.getMessage().contains("404"));
  }

  @Test
  public void refusesAnImageThatIsTooBigToBeAnIcon() throws Exception
  {
    server.answer(request -> new Reply(200, "image/png", new byte[SteamGridDb.MAX_DOWNLOAD_BYTES + 1]));

    assertThrows(IOException.class, () -> client.download(server.url() + "/huge.png"));
  }

  @Test
  public void readsTheKindOfImageFromTheEndOfTheAddress()
  {
    assertEquals(".png", SteamGridDb.extensionOf("https://cdn.example.com/icon/abc.PNG?x=1"));
    assertEquals(".img", SteamGridDb.extensionOf("https://cdn.example.com/icon/abc"));
    assertEquals(".img", SteamGridDb.extensionOf("https://cdn.example.com/a.b/abc"));
    assertTrue(SteamGridDb.isReadable("https://x.com/a.jpeg"));
    assertFalse(SteamGridDb.isReadable("https://x.com/a.ico"));
    assertFalse(SteamGridDb.isReadable("https://x.com/a"));
  }
}
