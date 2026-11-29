package org.triplea.debug.error.reporting;

import feign.FeignException;
import games.strategy.triplea.UrlConstants;
import java.net.URI;
import javax.swing.SwingUtilities;
import org.triplea.i18n.Texts;
import org.triplea.swing.SwingComponents;
import org.triplea.swing.SwingComponents.DialogWithLinksParams;
import org.triplea.swing.SwingComponents.DialogWithLinksTypes;

/**
 * This controller is responsible for showing success/failure confirmation dialogs after an error
 * report has been submitted.
 */
final class ConfirmationDialogController {
  private ConfirmationDialogController() {}

  static void showFailureConfirmation(final FeignException exception) {
    SwingUtilities.invokeLater(() -> doShowFailureConfirmation(exception));
  }

  private static void doShowFailureConfirmation(final FeignException response) {
    SwingComponents.showDialogWithLinks(
        DialogWithLinksParams.builder()
            .title(Texts.t("Report Upload Failed"))
            .dialogType(DialogWithLinksTypes.ERROR)
            .dialogText(
                Texts.t(
                        "Failure uploading report, please try again or <a href='{0}'>contact"
                            + " support</a>.<br/><br/>",
                        UrlConstants.GITHUB_ISSUES)
                    + response.getMessage())
            .build());
  }

  static void showSuccessConfirmation(final URI reportLinkCreated) {
    SwingUtilities.invokeLater(() -> doShowSuccessConfirmation(reportLinkCreated));
  }

  private static void doShowSuccessConfirmation(final URI reportLinkCreated) {
    SwingComponents.showDialogWithLinks(
        DialogWithLinksParams.builder()
            .title(Texts.t("Report Uploaded Successfully"))
            .dialogType(DialogWithLinksTypes.INFO)
            .dialogText(
                String.format(
                    Texts.t("Upload success, report created:<br/><br/><a href='%s'>%s</a>"),
                    reportLinkCreated,
                    reportLinkCreated))
            .build());
  }
}
