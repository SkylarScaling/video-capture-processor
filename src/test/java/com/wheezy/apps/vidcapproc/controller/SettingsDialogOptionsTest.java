package com.wheezy.apps.vidcapproc.controller;

import static com.wheezy.apps.vidcapproc.FxTestSupport.onFxThread;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;

import org.junit.BeforeClass;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.wheezy.apps.vidcapproc.FxTestSupport;
import com.wheezy.apps.vidcapproc.FxTestSupport.AppData;
import com.wheezy.apps.vidcapproc.ui.VideoCaptureProcessorResources;
import com.wheezy.apps.vidcapproc.utils.CaptureNameFormat;
import com.wheezy.apps.vidcapproc.utils.file.properties.VideoCaptureProcessorProperties;

import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;

/** The capture file name format and per-game folder choices in the Settings dialog. */
public class SettingsDialogOptionsTest
{
  @Rule
  public TemporaryFolder temp = new TemporaryFolder();

  @BeforeClass
  public static void startToolkit()
  {
    FxTestSupport.startToolkit();
  }

  private FXMLLoader loadDialog() throws Exception
  {
    return onFxThread(() ->
    {
      try
      {
        FXMLLoader loader = new FXMLLoader(getClass().getClassLoader()
            .getResource(VideoCaptureProcessorResources.SETTINGS_DIALOG_FXML));
        loader.load();
        return loader;
      }
      catch (Exception e)
      {
        throw new RuntimeException(e);
      }
    });
  }

  @SuppressWarnings("unchecked")
  private static ComboBox<CaptureNameFormat> formatBox(FXMLLoader loader)
  {
    return (ComboBox<CaptureNameFormat>) ((Parent) loader.getRoot()).lookup("#captureNameFormatComboBox");
  }

  private static CheckBox gameFoldersBox(FXMLLoader loader)
  {
    return (CheckBox) ((Parent) loader.getRoot()).lookup("#gameFoldersCheckBox");
  }

  @Test
  public void startsWithDetectAutomaticallyAndNoGameFolders() throws Exception
  {
    FxTestSupport.useTemporaryAppData(temp.getRoot());
    FXMLLoader loader = loadDialog();

    assertEquals(CaptureNameFormat.AUTOMATIC, formatBox(loader).getValue());
    assertEquals(List_of(CaptureNameFormat.values()), formatBox(loader).getItems());
    assertFalse(gameFoldersBox(loader).isSelected());
  }

  private static java.util.List<CaptureNameFormat> List_of(CaptureNameFormat[] values)
  {
    return java.util.List.of(values);
  }

  @Test
  public void showsWhatWasSaved() throws Exception
  {
    AppData data = FxTestSupport.useTemporaryAppData(temp.getRoot());
    data.properties().setProperty("CaptureNameFormat", "LIVE_GAMER_PORTABLE");
    data.properties().setProperty("GameFolders", "true");

    FXMLLoader loader = loadDialog();

    assertEquals(CaptureNameFormat.LIVE_GAMER_PORTABLE, formatBox(loader).getValue());
    assertTrue(gameFoldersBox(loader).isSelected());
  }

  @Test
  public void savingWithBlankFoldersIsFine() throws Exception
  {
    AppData data = FxTestSupport.useTemporaryAppData(temp.getRoot());
    FXMLLoader loader = loadDialog();

    onFxThread(() -> ((VideoCaptureProcessorSettingsController) loader.getController()).applyToProperties());

    assertEquals("", data.properties().getProperty("CaptureLoc"));
  }

  @Test
  public void showsAndSavesTheSteamGridDbKey() throws Exception
  {
    AppData data = FxTestSupport.useTemporaryAppData(temp.getRoot());
    assertEquals("", data.properties().getSteamGridDbKey());
    data.properties().setProperty("SteamGridDbKey", "abc123");

    FXMLLoader loader = loadDialog();
    javafx.scene.control.PasswordField field = (javafx.scene.control.PasswordField) ((Parent) loader.getRoot())
        .lookup("#steamGridDbKeyField");
    assertEquals("abc123", field.getText());

    onFxThread(() ->
    {
      field.setText("  newkey  ");
      ((VideoCaptureProcessorSettingsController) loader.getController()).applyToProperties();
    });

    assertEquals("newkey", data.properties().getSteamGridDbKey());
  }

  @Test
  @SuppressWarnings("unchecked")
  public void showsAndSavesTheTheme() throws Exception
  {
    AppData data = FxTestSupport.useTemporaryAppData(temp.getRoot());
    assertEquals(com.wheezy.apps.vidcapproc.ui.Theme.SYSTEM, data.properties().getTheme());
    data.properties().setProperty("Theme", "DARK");

    FXMLLoader loader = loadDialog();
    ComboBox<com.wheezy.apps.vidcapproc.ui.Theme> box = (ComboBox<com.wheezy.apps.vidcapproc.ui.Theme>) ((Parent) loader
        .getRoot()).lookup("#themeComboBox");
    assertEquals(com.wheezy.apps.vidcapproc.ui.Theme.DARK, box.getValue());

    onFxThread(() ->
    {
      box.setValue(com.wheezy.apps.vidcapproc.ui.Theme.LIGHT);
      ((VideoCaptureProcessorSettingsController) loader.getController()).applyToProperties();
    });

    assertEquals(com.wheezy.apps.vidcapproc.ui.Theme.LIGHT, data.properties().getTheme());
  }

  @Test
  @SuppressWarnings("unchecked")
  public void showsAndSavesTheSegmentLength() throws Exception
  {
    AppData data = FxTestSupport.useTemporaryAppData(temp.getRoot());
    assertEquals(30, data.properties().getSegmentSeconds());
    data.properties().setProperty("ClipSegmentSeconds", "nonsense");
    assertEquals(30, data.properties().getSegmentSeconds());
    data.properties().setProperty("ClipSegmentSeconds", "45");

    FXMLLoader loader = loadDialog();
    javafx.scene.control.Spinner<Integer> spinner = (javafx.scene.control.Spinner<Integer>) ((Parent) loader
        .getRoot()).lookup("#segmentSecondsSpinner");
    assertEquals(Integer.valueOf(45), spinner.getValue());

    // Typed, and Save pressed without Enter
    onFxThread(() ->
    {
      spinner.getEditor().setText("90");
      ((VideoCaptureProcessorSettingsController) loader.getController()).applyToProperties();
    });
    assertEquals(90, data.properties().getSegmentSeconds());

    onFxThread(() ->
    {
      spinner.getEditor().setText("lots");
      ((VideoCaptureProcessorSettingsController) loader.getController()).applyToProperties();
    });
    assertEquals(90, data.properties().getSegmentSeconds());
  }

  @Test
  public void savesTheChoices() throws Exception
  {
    AppData data = FxTestSupport.useTemporaryAppData(temp.getRoot());
    FXMLLoader loader = loadDialog();

    onFxThread(() ->
    {
      formatBox(loader).setValue(CaptureNameFormat.UNDERSCORES);
      gameFoldersBox(loader).setSelected(true);
      ((VideoCaptureProcessorSettingsController) loader.getController()).applyToProperties();
    });

    assertEquals(CaptureNameFormat.UNDERSCORES, data.properties().getCaptureNameFormat());
    assertTrue(data.properties().isGameFolders());

    VideoCaptureProcessorProperties saved = new VideoCaptureProcessorProperties(
        new File(temp.getRoot(), "CapProcConfig.xml").getPath());
    saved.loadProperties();
    assertEquals(CaptureNameFormat.UNDERSCORES, saved.getCaptureNameFormat());
    assertTrue(saved.isGameFolders());
  }
}
