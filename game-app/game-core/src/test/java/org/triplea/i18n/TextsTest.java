package org.triplea.i18n;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TextsTest {

  @Test
  void parseReadsOneColumnPerLanguage() throws IOException {
    final var table =
        Texts.parse(new StringReader("en;de;fr\nYes;Ja;Oui\nNo;Nein;\n# comment;x;y\n"));

    assertThat(table).containsOnlyKeys("de", "fr");
    assertThat(table.get("de"))
        .containsExactlyInAnyOrderEntriesOf(Map.of("Yes", "Ja", "No", "Nein"));
    assertThat(table.get("fr")).containsExactlyInAnyOrderEntriesOf(Map.of("Yes", "Oui"));
  }

  @Test
  void parseHandlesQuotesSeparatorsLineBreaksAndByteOrderMark() throws IOException {
    final var table =
        Texts.parse(
            new StringReader(
                "﻿en;de\n\"A; B\";\"C; D\"\n\"Say \"\"hi\"\"\";\"Sag \"\"hallo\"\"\"\n"
                    + "\"two\nlines\";\"zwei\nZeilen\"\n"));

    assertThat(table.get("de"))
        .containsEntry("A; B", "C; D")
        .containsEntry("Say \"hi\"", "Sag \"hallo\"")
        .containsEntry("two\nlines", "zwei\nZeilen");
  }

  @Test
  void parseIgnoresWindowsLineEndsAlsoInsideQuotedTexts() throws IOException {
    final var table =
        Texts.parse(new StringReader("en;de\r\nYes;Ja\r\n\"two\r\nlines\";\"zwei\r\nZeilen\"\r\n"));

    assertThat(table.get("de"))
        .containsExactlyInAnyOrderEntriesOf(Map.of("Yes", "Ja", "two\nlines", "zwei\nZeilen"));
  }

  @Test
  void parseAcceptsCommaSeparatedFiles() throws IOException {
    assertThat(Texts.parse(new StringReader("en,de\nYes,Ja\n")).get("de"))
        .containsEntry("Yes", "Ja");
  }

  @Test
  void parseRequiresEnglishFirst() {
    assertThatThrownBy(() -> Texts.parse(new StringReader("de;en\nJa;Yes\n")))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void placeholdersAreFilled() {
    assertThat(Texts.fill("Wurf {0} von {1}", 2, 3)).isEqualTo("Wurf 2 von 3");
  }

  @Test
  void withoutClientSettingsTheTextStaysEnglish() {
    assertThat(Texts.t("Yes")).isEqualTo("Yes");
    assertThat(Texts.t("Roll {0} of {1}", 1, 2)).isEqualTo("Roll 1 of 2");
  }

  @Test
  void missingTextIsListedOnceAlsoWhenEarlierRunsListedIt(@TempDir final Path folder)
      throws IOException {
    final Path file = folder.resolve("fehlend_de.csv");
    Files.writeString(file, "en;de\nAlready listed;\n\"A; B\";\n", StandardCharsets.UTF_8);

    Texts.noteMissing(file, "de", "Already listed");
    Texts.noteMissing(file, "de", "A; B");
    Texts.noteMissing(file, "de", "New text");
    Texts.noteMissing(file, "de", "New text");

    final var rows = Csv.read(new StringReader(Files.readString(file, StandardCharsets.UTF_8)));
    assertThat(rows.stream().map(List::getFirst))
        .containsExactly("en", "Already listed", "A; B", "New text");
  }

  @Test
  void missingTextFileStartsWithHeader(@TempDir final Path folder) throws IOException {
    final Path file = folder.resolve("sprachen").resolve("fehlend_fr.csv");

    Texts.noteMissing(file, "fr", "Yes");

    assertThat(Files.readAllLines(file, StandardCharsets.UTF_8)).containsExactly("en;fr", "Yes;");
  }

  @Test
  void everyBuiltInFileIsValidAndHasGerman() throws IOException {
    final List<String> files;
    try (InputStream index = Texts.class.getResourceAsStream("/i18n/index.txt")) {
      files =
          new String(index.readAllBytes(), StandardCharsets.UTF_8)
              .lines()
              .map(String::strip)
              .filter(line -> !line.isEmpty() && !line.startsWith("#"))
              .toList();
    }
    assertThat(files).isNotEmpty();
    for (final String file : files) {
      try (InputStream in = Texts.class.getResourceAsStream("/i18n/" + file)) {
        assertThat(in).as(file).isNotNull();
        final var table =
            Texts.parse(new StringReader(new String(in.readAllBytes(), StandardCharsets.UTF_8)));
        assertThat(table).as(file).containsKey("de");
      }
    }
  }
}
