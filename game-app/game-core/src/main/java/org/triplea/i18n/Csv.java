package org.triplea.i18n;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;

/**
 * Minimal CSV reader for translation tables, as Excel and LibreOffice write them: fields separated
 * by {@code ;} (or {@code ,} if the first line has no {@code ;}), fields may be quoted with {@code
 * "} and then contain separators, line breaks and doubled quotes.
 */
final class Csv {
  private Csv() {}

  static List<List<String>> read(final Reader reader) throws IOException {
    final String text = readAll(reader);
    final char separator = firstLine(text).indexOf(';') >= 0 ? ';' : ',';
    final List<List<String>> rows = new ArrayList<>();
    List<String> row = new ArrayList<>();
    final StringBuilder field = new StringBuilder();
    boolean quoted = false;
    boolean fieldStarted = false;
    for (int i = 0; i < text.length(); i++) {
      final char c = text.charAt(i);
      if (c == '\r') {
        // Windows line ends (git checkout, Excel), also inside quoted multi-line texts: the code
        // uses \n only
        continue;
      }
      if (quoted) {
        if (c == '"') {
          if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
            field.append('"');
            i++;
          } else {
            quoted = false;
          }
        } else {
          field.append(c);
        }
      } else if (c == '"' && field.isEmpty()) {
        quoted = true;
        fieldStarted = true;
      } else if (c == separator) {
        row.add(field.toString());
        field.setLength(0);
        fieldStarted = true;
      } else if (c == '\n') {
        if (fieldStarted || !field.isEmpty() || !row.isEmpty()) {
          row.add(field.toString());
          rows.add(row);
        }
        row = new ArrayList<>();
        field.setLength(0);
        fieldStarted = false;
      } else {
        field.append(c);
        fieldStarted = true;
      }
    }
    if (fieldStarted || !field.isEmpty() || !row.isEmpty()) {
      row.add(field.toString());
      rows.add(row);
    }
    return rows;
  }

  /** A field for a {@code ;} separated file, quoted if needed. */
  static String quote(final String value) {
    if (value.contains(";") || value.contains("\"") || value.contains("\n")) {
      return '"' + value.replace("\"", "\"\"") + '"';
    }
    return value;
  }

  private static String readAll(final Reader reader) throws IOException {
    final StringBuilder text = new StringBuilder();
    final char[] buffer = new char[8192];
    int read;
    while ((read = reader.read(buffer)) != -1) {
      text.append(buffer, 0, read);
    }
    // byte order mark written by Excel
    return !text.isEmpty() && text.charAt(0) == '﻿' ? text.substring(1) : text.toString();
  }

  private static String firstLine(final String text) {
    final int end = text.indexOf('\n');
    return end < 0 ? text : text.substring(0, end);
  }
}
