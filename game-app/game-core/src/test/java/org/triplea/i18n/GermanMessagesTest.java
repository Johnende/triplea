package org.triplea.i18n;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Texts the game logic builds, translated with the built-in German tables of the game logic ({@code
 * meldungen*.csv}), as {@link Texts#message} does.
 */
class GermanMessagesTest {
  private static MessageTemplates german;

  @BeforeAll
  static void loadBuiltInTables() throws IOException {
    final Map<String, String> texts = new HashMap<>();
    for (final String file : read("/i18n/index.txt").lines().toList()) {
      if (file.strip().startsWith("texte/meldungen")) {
        texts.putAll(
            Texts.parse(new StringReader(read("/i18n/" + file.strip())))
                .getOrDefault("de", Map.of()));
      }
    }
    german = new MessageTemplates(texts);
  }

  private static String read(final String resource) throws IOException {
    try (InputStream in = GermanMessagesTest.class.getResourceAsStream(resource)) {
      assertThat(in).as(resource).isNotNull();
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      textBlock =
          """
          Germans notify casualties | Germans: Verluste bekanntgeben
          Russians fire | Russians feuert
          Germans select casualties | Germans: Verluste auswählen
          Russians retreat? | Russians: Rückzug?
          Hits from units, | Treffer durch Einheiten,
          Income Summary for Russians | Einkommensübersicht für Russians
          Russians collect 27 PUs; end with 27 PUs | Russians erhält 27 PUs und hat danach 27 PUs
          Not all units have enough movement | Nicht alle Einheiten haben genug Bewegungspunkte
          Hits from naval bombardment, | Treffer durch Seebeschuss,
          Must finish Battle in Berlin first | Die Schlacht in Berlin muss zuerst beendet werden
          Cannot blitz on that route; 2 errors not shown | Auf dieser Route kann nicht geblitzt werden; 2 Fehler nicht angezeigt
          """)
  void textsSeenInTheGameAreTranslated(final String english, final String expected) {
    assertThat(german.translate(english)).isEqualTo(expected);
  }

  /** Maps are not translated: their names, step names and own texts stay as the map has them. */
  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      textBlock =
          """
          infantry
          Germany
          Soviet Union
          The Allies win
          Purchase Units
          Conduct Combat
          None
          """)
  void textsOfMapsStayAsTheyAre(final String name) {
    assertThat(german.translate(name)).isEqualTo(name);
  }
}
