package com.wheezy.apps.vidcapproc.data;

import java.io.StringReader;
import java.io.StringWriter;

import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.Marshaller;
import jakarta.xml.bind.Unmarshaller;
import jakarta.xml.bind.annotation.XmlElement;
import jakarta.xml.bind.annotation.XmlRootElement;
import jakarta.xml.bind.annotation.XmlTransient;

@XmlRootElement
public class Game
{
  private String gameTitle;
  private String filenameLabel;
  private String iconImageFilepath;
  private boolean isDisplayed;
  private Long dateAdded;
  private Long lastUsed;
  private Boolean archived;

  public Game()
  {
  }

  @XmlElement
  public String getGameTitle()
  {
    return gameTitle;
  }

  public void setGameTitle(String gameTitle)
  {
    this.gameTitle = gameTitle;
  }

  @XmlElement
  public String getFilenameLabel()
  {
    return filenameLabel;
  }

  public void setFilenameLabel(String filenameLabel)
  {
    this.filenameLabel = filenameLabel;
  }

  @XmlElement
  public String getIconImageFilepath()
  {
    return iconImageFilepath;
  }

  public void setIconImageFilepath(String iconImageFilepath)
  {
    this.iconImageFilepath = iconImageFilepath;
  }

  @XmlElement
  public boolean isDisplayed()
  {
    return isDisplayed;
  }

  public void setDisplayed(boolean isDisplayed)
  {
    this.isDisplayed = isDisplayed;
  }

  /**
   * When the game was added, in milliseconds since 1970. Games from a file without dates
   * have small numbers that only keep their order. Null until the game is in a catalog.
   */
  @XmlElement
  public Long getDateAdded()
  {
    return dateAdded;
  }

  public void setDateAdded(Long dateAdded)
  {
    this.dateAdded = dateAdded;
  }

  /** When a capture was last saved for the game, in milliseconds since 1970, or null if never. */
  @XmlElement
  public Long getLastUsed()
  {
    return lastUsed;
  }

  public void setLastUsed(Long lastUsed)
  {
    this.lastUsed = lastUsed;
  }

  /**
   * Put away: not offered in the game selector, and listed by the game manager only when
   * asked. Whether it is displayed is kept for when it comes back.
   */
  @XmlTransient
  public boolean isArchived()
  {
    return archived != null && archived;
  }

  public void setArchived(boolean isArchived)
  {
    archived = isArchived ? Boolean.TRUE : null;
  }

  /** The stored form, which leaves games that are not archived as they were. */
  @XmlElement(name = "archived")
  Boolean getArchivedElement()
  {
    return archived;
  }

  void setArchivedElement(Boolean element)
  {
    archived = element;
  }

  @Override
  public boolean equals(Object obj)
  {
    if (obj instanceof Game && ((Game) obj).getGameTitle() != null)
    {
      if (gameTitle != null)
      {
        return gameTitle.equalsIgnoreCase(((Game) obj).getGameTitle());
      }
    }
    return false;
  }

  @Override
  public int hashCode()
  {
    if (gameTitle != null)
    {
      // Must agree with equals(), which ignores case
      return gameTitle.toLowerCase(java.util.Locale.ROOT).hashCode();
    }

    return super.hashCode();
  }

  @Override
  public String toString()
  {
    return "Game Title [" + this.gameTitle + "], Filename Label [" + this.filenameLabel + "], Icon Image Filepath ["
        + this.iconImageFilepath + "]";
  }

  public static void main(String[] args) throws Throwable
  {
    // =============================================================================================================
    // Setup JAXB
    // =============================================================================================================

    // Create a JAXB context passing in the class of the object we want to
    // marshal/unmarshal
    JAXBContext context = JAXBContext.newInstance(Game.class);

    // =============================================================================================================
    // Marshalling OBJECT to XML
    // =============================================================================================================

    // Create the marshaller, this is the nifty little thing that will actually
    // transform the object into XML
    Marshaller marshaller = context.createMarshaller();

    // Create a stringWriter to hold the XML
    StringWriter stringWriter = new StringWriter();

    // Create the sample object we wish to transform into XML
    Game game = new Game();
    game.setGameTitle("Black Ops");
    game.setFilenameLabel("BO");
    game.setIconImageFilepath("/images/BlackOps.jpg");

    // Marshal the javaObject and write the XML to the stringWriter
    marshaller.marshal(game, stringWriter);

    // Print out the contents of the stringWriter
    System.out.println(stringWriter.toString());

    // =============================================================================================================
    // Unmarshalling XML to OBJECT
    // =============================================================================================================

    // Create the unmarshaller, this is the nifty little thing that will actually
    // transform the XML back into an object
    Unmarshaller unmarshaller = context.createUnmarshaller();

    // Unmarshal the XML in the stringWriter back into an object
    Game javaObject2 = (Game) unmarshaller.unmarshal(new StringReader(stringWriter.toString()));

    // Print out the contents of the JavaObject we just unmarshalled from the XML
    System.out.println(javaObject2.toString());
  }
}
