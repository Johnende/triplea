package org.triplea.debug.error.reporting;

import games.strategy.triplea.EngineImageLoader;
import java.awt.Component;
import javax.annotation.Nullable;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import org.triplea.http.client.error.report.ErrorReportClient;
import org.triplea.i18n.Texts;
import org.triplea.swing.JButtonBuilder;
import org.triplea.swing.JFrameBuilder;
import org.triplea.swing.JLabelBuilder;
import org.triplea.swing.JTextAreaBuilder;
import org.triplea.swing.jpanel.JPanelBuilder;

class StackTraceReportSwingView implements StackTraceReportView {

  private static String helpText() {
    return Texts.t(
        "<html>Any data entered is optional, please use<br/>"
            + "this form to help TripleA support know<br/>"
            + "precisely where and how the error occurred.<br/><br/>"
            + "Uploaded data will be used to create a publicly visible bug report");
  }

  private final JFrame window =
      JFrameBuilder.builder()
          .title(Texts.t("Upload Error Report to TripleA Support"))
          .iconImage(EngineImageLoader.loadFrameIcon())
          .size(600, 450)
          .minSize(300, 350)
          .alwaysOnTop()
          .build();

  private final JTextArea userDescriptionField =
      JTextAreaBuilder.builder().toolTip(helpText()).build();

  private final JButton submitButton =
      new JButtonBuilder()
          .title(Texts.t("Upload"))
          .biggerFont()
          .toolTip(Texts.t("Uploads error report to TripleA support"))
          .build();

  private final JButton previewButton =
      new JButtonBuilder()
          .title(Texts.t("Preview"))
          .toolTip(Texts.t("Shows a preview of the error report"))
          .build();

  private final JButton cancelButton =
      new JButtonBuilder().title(Texts.t("Cancel")).toolTip(Texts.t("Closes this window")).build();

  StackTraceReportSwingView(@Nullable final Component parentWindow) {
    window.setLocationRelativeTo(parentWindow);
    window
        .getContentPane()
        .add(
            new JPanelBuilder()
                .borderLayout()
                .addNorth(
                    new JPanelBuilder()
                        .borderLayout()
                        .addWest(
                            JLabelBuilder.builder()
                                .border(5)
                                .html(
                                    Texts.t(
                                        "You may submit up to {0} error reports per day.<br/>"
                                            + "Please describe the error, where and how it"
                                            + " happened:",
                                        ErrorReportClient.MAX_REPORTS_PER_DAY))
                                .toolTip(helpText())
                                .build())
                        .addEast(
                            new JPanelBuilder()
                                .add(
                                    new JButtonBuilder()
                                        .title("(?)")
                                        .actionListener(
                                            () -> JOptionPane.showMessageDialog(window, helpText()))
                                        .build())
                                .build())
                        .build())
                .addCenter(userDescriptionField)
                .addSouth(buttonPanel())
                .build());
  }

  private JPanel buttonPanel() {
    return new JPanelBuilder()
        .border(10)
        .add(
            new JPanelBuilder()
                .borderLayout()
                .addWest(
                    new JPanelBuilder()
                        .boxLayoutHorizontal()
                        .add(submitButton)
                        .add(Box.createHorizontalStrut(30))
                        .add(previewButton)
                        .build())
                .addEast(
                    new JPanelBuilder()
                        .boxLayoutHorizontal()
                        .add(Box.createHorizontalStrut(70))
                        .add(cancelButton)
                        .build())
                .build())
        .build();
  }

  @Override
  public void bindActions(final StackTraceReportModel viewModel) {
    submitButton.addActionListener(e -> viewModel.submitAction());
    previewButton.addActionListener(e -> viewModel.previewAction());
    cancelButton.addActionListener(e -> viewModel.cancelAction());
  }

  @Override
  public void show() {
    window.setVisible(true);
  }

  @Override
  public void close() {
    window.dispose();
  }

  @Override
  public String readUserDescription() {
    return userDescriptionField.getText();
  }
}
