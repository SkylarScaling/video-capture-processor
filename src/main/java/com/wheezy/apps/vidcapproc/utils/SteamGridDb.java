package com.wheezy.apps.vidcapproc.utils;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

/**
 * Finds game icons on <a href="https://www.steamgriddb.com/">SteamGridDB</a>: looks a game up by
 * name, lists its square icons, and downloads the one the user picks. Needs the user's own API key.
 * <p>
 * This class knows nothing about the screens, so it can run on any thread. Every method blocks until
 * the answer is in, and reports a problem as an {@link IOException} whose message can be shown to the user.
 */
public final class SteamGridDb
{
  public static final String DEFAULT_BASE_URL = "https://www.steamgriddb.com/api/v2";
  /** Where a user makes an API key. */
  public static final String KEY_PAGE_URL = "https://www.steamgriddb.com/profile/preferences";

  /** Larger than any game icon, so a file that big is not an icon. */
  static final int MAX_DOWNLOAD_BYTES = 10 * 1024 * 1024;

  /** The kinds of image the game editor can read (SteamGridDB also has .ico and .webp files). */
  private static final Set<String> READABLE_EXTENSIONS = Set.of("png", "jpg", "jpeg", "gif", "bmp");

  private static final Duration TIMEOUT = Duration.ofSeconds(20);

  /** A game that matches what was searched for. */
  public record GameMatch(int id, String name)
  {
    @Override
    public String toString()
    {
      return name;
    }
  }

  /** One icon: a square image, shown from and downloaded from {@code url}. */
  public record Icon(String url, int size)
  {
  }

  private final String baseUrl;
  private final String key;
  private final HttpClient http = HttpClient.newBuilder().connectTimeout(TIMEOUT)
      .followRedirects(HttpClient.Redirect.NORMAL).build();

  /**
   * @param baseUrl where the API is; tests give the address of a local server
   * @param key     the user's API key
   */
  public SteamGridDb(String baseUrl, String key)
  {
    this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    this.key = key == null ? "" : key.strip();
  }

  public SteamGridDb(String key)
  {
    this(DEFAULT_BASE_URL, key);
  }

  /** Games that match a name, best match first. */
  public List<GameMatch> searchGames(String name) throws IOException, InterruptedException
  {
    JsonArray data = getData("/search/autocomplete/" + encode(name.strip()));
    List<GameMatch> matches = new ArrayList<>();
    try
    {
      for (JsonElement element : data)
      {
        JsonObject game = element.getAsJsonObject();
        if (game.has("id") && game.has("name"))
        {
          matches.add(new GameMatch(game.get("id").getAsInt(), game.get("name").getAsString()));
        }
      }
    }
    catch (RuntimeException e)
    {
      throw unreadable(e);
    }
    return matches;
  }

  /**
   * A game's square icons, in the order SteamGridDB gives them (best rated first).
   *
   * @param limit the most to return
   */
  public List<Icon> squareIcons(int gameId, int limit) throws IOException, InterruptedException
  {
    // Icons come as PNG or ICO only, and asking for any other type (such as JPEG) is refused as an error
    String query = "?nsfw=false&humor=false&mimes=" + encode("image/png");
    JsonArray data = getData("/icons/game/" + gameId + query);

    List<Icon> icons = new ArrayList<>();
    try
    {
      for (JsonElement element : data)
      {
        JsonObject icon = element.getAsJsonObject();
        if (!icon.has("url") || !icon.has("width") || !icon.has("height"))
        {
          continue;
        }
        String url = icon.get("url").getAsString();
        int width = icon.get("width").getAsInt();
        if (width > 0 && width == icon.get("height").getAsInt() && isReadable(url) && isAllowed(url))
        {
          icons.add(new Icon(url, width));
          if (icons.size() == limit)
          {
            break;
          }
        }
      }
    }
    catch (RuntimeException e)
    {
      throw unreadable(e);
    }
    return icons;
  }

  private static IOException unreadable(RuntimeException cause)
  {
    return new IOException("SteamGridDB gave an answer that could not be read.", cause);
  }

  /**
   * Downloads an image to a temporary file, which is deleted when the app exits.
   *
   * @throws IOException if the address is not one to trust, the download fails, or the file is too big
   */
  public Path download(String url) throws IOException, InterruptedException
  {
    if (!isAllowed(url))
    {
      throw new IOException("Refusing to download from " + url);
    }
    HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(TIMEOUT).header("User-Agent", userAgent())
        .GET().build();
    HttpResponse<InputStream> response = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
    try (InputStream body = response.body())
    {
      if (response.statusCode() != 200)
      {
        throw new IOException("The icon could not be downloaded (error " + response.statusCode() + ").");
      }
      byte[] bytes = body.readNBytes(MAX_DOWNLOAD_BYTES + 1);
      if (bytes.length > MAX_DOWNLOAD_BYTES)
      {
        throw new IOException("The icon is too big to be an icon.");
      }
      Path file = Files.createTempFile("game-icon-", extensionOf(url));
      file.toFile().deleteOnExit();
      Files.write(file, bytes);
      return file;
    }
  }

  /** Whether the editor can read this kind of image, judging by the end of its address. */
  static boolean isReadable(String url)
  {
    return READABLE_EXTENSIONS.contains(extensionOf(url).substring(1));
  }

  /** Only secure addresses, except for the computer's own, which the tests use. */
  static boolean isAllowed(String url)
  {
    try
    {
      URI uri = URI.create(url);
      String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
      return scheme.equals("https")
          || scheme.equals("http") && ("localhost".equals(uri.getHost()) || "127.0.0.1".equals(uri.getHost()));
    }
    catch (IllegalArgumentException e)
    {
      return false;
    }
  }

  /** The dot and extension that end an address's path, such as ".png", or ".img" if there is none. */
  static String extensionOf(String url)
  {
    String path;
    try
    {
      path = URI.create(url).getPath();
    }
    catch (IllegalArgumentException e)
    {
      path = null;
    }
    if (path != null)
    {
      int dot = path.lastIndexOf('.');
      if (dot >= 0 && dot > path.lastIndexOf('/') && path.length() - dot <= 5)
      {
        return path.substring(dot).toLowerCase(Locale.ROOT);
      }
    }
    return ".img";
  }

  private JsonArray getData(String path) throws IOException, InterruptedException
  {
    if (key.isEmpty())
    {
      throw new IOException("There is no SteamGridDB API key. Add one in Settings.");
    }
    HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + path)).timeout(TIMEOUT)
        .header("Authorization", "Bearer " + key).header("User-Agent", userAgent()).GET().build();
    HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

    if (response.statusCode() == 401 || response.statusCode() == 403)
    {
      throw new IOException("SteamGridDB did not accept the API key. Check it in Settings.");
    }
    JsonObject answer;
    try
    {
      answer = JsonParser.parseString(response.body()).getAsJsonObject();
    }
    catch (JsonParseException | IllegalStateException e)
    {
      throw new IOException("SteamGridDB gave an answer that could not be read (error " + response.statusCode() + ").",
          e);
    }
    if (response.statusCode() != 200 || !answer.has("success") || !answer.get("success").getAsBoolean())
    {
      throw new IOException(errorsOf(answer, response.statusCode()));
    }
    return answer.has("data") && answer.get("data").isJsonArray() ? answer.getAsJsonArray("data") : new JsonArray();
  }

  private static String errorsOf(JsonObject answer, int status)
  {
    if (answer.has("errors") && answer.get("errors").isJsonArray() && !answer.getAsJsonArray("errors").isEmpty())
    {
      List<String> messages = new ArrayList<>();
      answer.getAsJsonArray("errors").forEach(error -> messages.add(error.toString().replace("\"", "")));
      return "SteamGridDB said: " + String.join(", ", messages);
    }
    return "SteamGridDB could not be searched (error " + status + ").";
  }

  private static String encode(String text)
  {
    // URLEncoder writes a space as +, which is only right in a query, so use %20 in a path too
    return URLEncoder.encode(text, StandardCharsets.UTF_8).replace("+", "%20");
  }

  private static String userAgent()
  {
    return "VideoCaptureProcessor";
  }
}
