package org.triplea.i18n;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class MessageTemplatesTest {
  private final MessageTemplates templates =
      new MessageTemplates(
          Map.ofEntries(
              Map.entry("Retreat?", "Rückzug?"),
              Map.entry("{0} retreat?", "{0}: Rückzug?"),
              Map.entry("{0} fire", "{0} feuert"),
              Map.entry("{0} first strike units fire", "{0}: Erstschlag-Einheiten feuern"),
              Map.entry("{0} collect {1}; end with {2}", "{0} nehmen {1} ein, jetzt {2}"),
              Map.entry("Income Summary for {0}", "Einkommensübersicht für {0}"),
              Map.entry("{0} attacks {1} from {0}", "{0} greift {1} von {0} aus an"),
              Map.entry("{0}: {1}", "{1} – {0}"),
              Map.entry("infantry", "Infanterie"),
              Map.entry("{0}; {1} errors not shown", "{0}; {1} Fehler nicht angezeigt"),
              Map.entry("Not enough units", "Nicht genug Einheiten")));

  @Test
  void wholeTextsAreLookedUpFirst() {
    assertThat(templates.translate("Retreat?")).isEqualTo("Rückzug?");
  }

  @Test
  void aBuiltTextIsTranslatedThroughItsTemplate() {
    assertThat(templates.translate("Russians retreat?")).isEqualTo("Russians: Rückzug?");
    assertThat(templates.translate("Soviet Union collect 27 PUs; end with 30 PUs"))
        .isEqualTo("Soviet Union nehmen 27 PUs ein, jetzt 30 PUs");
  }

  @Test
  void theMostSpecificTemplateWins() {
    assertThat(templates.translate("Germans first strike units fire"))
        .isEqualTo("Germans: Erstschlag-Einheiten feuern");
    assertThat(templates.translate("Germans fire")).isEqualTo("Germans feuert");
  }

  @Test
  void namesFromTheMapStayAsTheyAre() {
    assertThat(templates.translate("infantry retreat?")).isEqualTo("infantry: Rückzug?");
  }

  @Test
  void aPartThatIsAWholeSentenceOfTheTableIsTranslated() {
    assertThat(templates.translate("Not enough units; 2 errors not shown"))
        .isEqualTo("Nicht genug Einheiten; 2 Fehler nicht angezeigt");
  }

  @Test
  void aRepeatedPlaceholderNeedsTheSameTextTwice() {
    assertThat(templates.translate("Germans attacks Paris from Germans"))
        .isEqualTo("Germans greift Paris von Germans aus an");
    assertThat(templates.translate("Germans attacks Paris from Italians"))
        .isEqualTo("Germans attacks Paris from Italians");
  }

  @Test
  void templatesWithoutEnoughFixedTextAreNotUsed() {
    assertThat(templates.translate("Note: something")).isEqualTo("Note: something");
  }

  @Test
  void htmlIsTranslatedRunByRunKeepingTagsAndSpaces() {
    assertThat(
            templates.translate(
                "<html><b> Income Summary for Russians</b><br /><br />"
                    + "Russians collect 27 PUs; end with 27 PUs<br /></html>"))
        .isEqualTo(
            "<html><b> Einkommensübersicht für Russians</b><br /><br />"
                + "Russians nehmen 27 PUs ein, jetzt 27 PUs<br /></html>");
  }

  @Test
  void linesAreTranslatedOneByOne() {
    assertThat(templates.translate("Russians retreat?\nGermans fire"))
        .isEqualTo("Russians: Rückzug?\nGermans feuert");
  }

  @Test
  void valuesLookingLikePlaceholdersAreNotFilledAgain() {
    assertThat(templates.translate("{1} retreat?")).isEqualTo("{1}: Rückzug?");
  }

  @Test
  void unknownTextsStayEnglish() {
    assertThat(templates.translate("Something else entirely")).isEqualTo("Something else entirely");
  }
}
