package com.wheezy.apps.vidcapproc.utils;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;

import javax.imageio.ImageIO;

/**
 * A tiny web server on this computer that answers like SteamGridDB, for tests. The answers are set
 * with {@link #answer}; what was asked is kept in {@link #requests}. It speaks just enough HTTP for
 * one request per connection.
 */
public class FakeSteamGridDb implements AutoCloseable
{
  /** What the server received. */
  public record Request(String path, String query, String authorization)
  {
  }

  /** What the server replies. */
  public record Reply(int status, String contentType, byte[] body)
  {
    public static Reply json(int status, String json)
    {
      return new Reply(status, "application/json", json.getBytes(StandardCharsets.UTF_8));
    }
  }

  public final List<Request> requests = Collections.synchronizedList(new ArrayList<>());
  private final ServerSocket server;
  private volatile Function<Request, Reply> answer = request -> Reply.json(404, "{\"success\":false}");

  public FakeSteamGridDb() throws IOException
  {
    server = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
    Thread acceptor = new Thread(this::acceptConnections, "fake-steamgriddb");
    acceptor.setDaemon(true);
    acceptor.start();
  }

  /** Decides what to reply to each request. */
  public void answer(Function<Request, Reply> newAnswer)
  {
    answer = newAnswer;
  }

  /** The address of the server, which stands in for the API's address. */
  public String url()
  {
    return "http://localhost:" + server.getLocalPort();
  }

  /** A small square PNG. */
  public static byte[] png(int size)
  {
    try
    {
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      ImageIO.write(new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB), "png", out);
      return out.toByteArray();
    }
    catch (IOException e)
    {
      throw new IllegalStateException(e);
    }
  }

  private void acceptConnections()
  {
    while (!server.isClosed())
    {
      try
      {
        Socket connection = server.accept();
        Thread handler = new Thread(() -> handle(connection), "fake-steamgriddb-request");
        handler.setDaemon(true);
        handler.start();
      }
      catch (IOException e)
      {
        return; // closed
      }
    }
  }

  private void handle(Socket connection)
  {
    try (connection)
    {
      InputStream in = connection.getInputStream();
      String requestLine = readLine(in);
      String authorization = null;
      for (String header = readLine(in); !header.isEmpty(); header = readLine(in))
      {
        if (header.regionMatches(true, 0, "Authorization:", 0, "Authorization:".length()))
        {
          authorization = header.substring("Authorization:".length()).strip();
        }
      }

      String target = requestLine.split(" ")[1];
      int question = target.indexOf('?');
      Request request = new Request(question < 0 ? target : target.substring(0, question),
          question < 0 ? null : target.substring(question + 1), authorization);
      requests.add(request);

      Reply reply = answer.apply(request);
      OutputStream out = connection.getOutputStream();
      out.write(("HTTP/1.1 " + reply.status() + " Test\r\nContent-Type: " + reply.contentType()
          + "\r\nContent-Length: " + reply.body().length + "\r\nConnection: close\r\n\r\n")
          .getBytes(StandardCharsets.ISO_8859_1));
      out.write(reply.body());
      out.flush();
    }
    catch (IOException e)
    {
      // The client hung up, which some tests make it do
    }
  }

  private static String readLine(InputStream in) throws IOException
  {
    StringBuilder line = new StringBuilder();
    for (int next = in.read(); next != -1 && next != '\n'; next = in.read())
    {
      if (next != '\r')
      {
        line.append((char) next);
      }
    }
    return line.toString();
  }

  @Override
  public void close()
  {
    try
    {
      server.close();
    }
    catch (IOException e)
    {
      // Nothing left to stop
    }
  }
}
