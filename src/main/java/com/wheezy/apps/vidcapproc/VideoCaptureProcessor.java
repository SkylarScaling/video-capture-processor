package com.wheezy.apps.vidcapproc;

import com.wheezy.apps.vidcapproc.controller.VideoCaptureProcessorController;
import com.wheezy.apps.vidcapproc.ui.VideoCaptureProcessorResources;
import com.wheezy.apps.vidcapproc.ui.MainWindowTray;
import com.wheezy.apps.vidcapproc.ui.Themes;
import com.wheezy.apps.vidcapproc.ui.WindowSettings;
import com.wheezy.apps.vidcapproc.ui.components.VideoCaptureProcessorStage;
import com.wheezy.apps.vidcapproc.utils.AppLogging;
import com.wheezy.apps.vidcapproc.utils.file.properties.VideoCaptureProcessorProperties;
import com.wheezy.utils.ui.AlertDialog;

import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.application.Application;
import javafx.stage.Stage;

public class VideoCaptureProcessor extends Application
{
  private static final Logger logger = Logger.getLogger(VideoCaptureProcessor.class.getName());

  @Override
  public void start(Stage primaryStage)
  {
    AppLogging.install();

    try
    {
      Themes.install(); // before any window opens, so each one is themed as it appears

      // Creating the stage loads the FXML, and the controller loads the properties file
      primaryStage = new VideoCaptureProcessorStage(VideoCaptureProcessorResources.VIDEO_CAPTURE_PROCESSOR_FXML,
          "Wheezy's VCP", false);

      VideoCaptureProcessorProperties props = VideoCaptureProcessorProperties.getInstance();
      WindowSettings.apply(primaryStage, props);

      // Error dialogs belong to the main window so they can't open behind it when it is always on top
      AlertDialog.setDefaultOwner(primaryStage);

      final Stage mainStage = primaryStage;
      mainStage.setOnHiding(event -> WindowSettings.rememberPosition(mainStage, props));

      primaryStage.show();

      VideoCaptureProcessorController controller = (VideoCaptureProcessorController) ((VideoCaptureProcessorStage) primaryStage)
          .getController();
      MainWindowTray.install(primaryStage, controller::triggerKeepers, controller::triggerClips,
          controller::triggerMarkClip);
    }
    catch (Exception e)
    {
      logger.log(Level.SEVERE, "Unable to start the application", e);
    }
  }

  public static void main(String[] args)
  {
    launch(args);
  }
}
