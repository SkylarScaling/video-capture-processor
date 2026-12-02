package com.wheezy.apps.vidcapproc.utils;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class WebLinksTest
{
  @Test
  public void searchesGoogleImagesForSquarePicturesOfTheGame()
  {
    assertEquals("https://www.google.com/search?q=gta6+icon&imgar=s&udm=2", WebLinks.squareImageSearch("gta6"));
  }

  @Test
  public void encodesWhatIsTyped()
  {
    assertEquals("https://www.google.com/search?q=Tom+%26+Jerry%3A+100%25+icon&imgar=s&udm=2",
        WebLinks.squareImageSearch("  Tom & Jerry: 100% "));
  }
}
