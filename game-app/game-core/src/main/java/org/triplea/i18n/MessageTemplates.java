package org.triplea.i18n;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Translates texts the game logic built in English, e.g. "Russians retreat?", through the template
 * they were built from, e.g. "{0} retreat?" in the translation tables.
 *
 * <p>A text is looked up as a whole first. Otherwise every table entry with placeholders is tried
 * as a pattern that has to match the whole text, the most specific one (most fixed characters)
 * first. The parts that fill the placeholders are mostly names from the map (players, territories,
 * units): they are put into the translation unchanged, maps are not translated. Only a part that is
 * itself a whole sentence of the table (several words, eg the error before "; 2 errors not shown")
 * is translated. HTML is translated text run by text run, line by line; tags, line breaks and the
 * white space around a run stay as they are.
 */
final class MessageTemplates {
  private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\d+)}");
  private static final Pattern SEPARATOR = Pattern.compile("<[^>]*>|\\R");

  /** Templates with fewer fixed letters, e.g. "{0}: {1}", would match almost anything. */
  private static final int MIN_FIXED_LETTERS = 3;

  /** Texts vary with numbers and names; the cache is emptied rather than growing without end. */
  private static final int MAX_CACHED = 2000;

  private final Map<String, String> texts;
  private final List<Template> templates;
  private final Map<String, String> cache = new ConcurrentHashMap<>();

  /**
   * @param texts English text or template -> translation, all of one language
   */
  MessageTemplates(final Map<String, String> texts) {
    this.texts = Map.copyOf(texts);
    this.templates =
        texts.entrySet().stream()
            .map(entry -> Template.of(entry.getKey(), entry.getValue()))
            .flatMap(Optional::stream)
            .sorted(Comparator.comparingInt(Template::fixedCharacters).reversed())
            .toList();
  }

  String translate(final String english) {
    final String cached = cache.get(english);
    if (cached != null) {
      return cached;
    }
    final String translated = translateText(english);
    if (cache.size() >= MAX_CACHED) {
      cache.clear();
    }
    cache.put(english, translated);
    return translated;
  }

  private String translateText(final String english) {
    final String exact = texts.get(english);
    if (exact != null) {
      return exact;
    }
    final StringBuilder result = new StringBuilder();
    final Matcher separator = SEPARATOR.matcher(english);
    int runStart = 0;
    while (separator.find()) {
      result.append(translateRun(english.substring(runStart, separator.start())));
      result.append(separator.group());
      runStart = separator.end();
    }
    return result.append(translateRun(english.substring(runStart))).toString();
  }

  /** A piece of text without tags or line breaks; the white space around it is kept. */
  private String translateRun(final String run) {
    final String core = run.strip();
    if (core.isEmpty()) {
      return run;
    }
    final int start = run.indexOf(core);
    return run.substring(0, start) + translateSentence(core) + run.substring(start + core.length());
  }

  private String translateSentence(final String english) {
    final String exact = texts.get(english);
    if (exact != null) {
      return exact;
    }
    for (final Template template : templates) {
      final Optional<String> translated = template.fill(english, this::translateValue);
      if (translated.isPresent()) {
        return translated.get();
      }
    }
    return english;
  }

  /** A name stays as it is; a whole sentence of the table (with a space) is translated. */
  private String translateValue(final String value) {
    return value.indexOf(' ') > 0 ? texts.getOrDefault(value, value) : value;
  }

  /** One table entry with placeholders, as a pattern over the English text. */
  private record Template(
      Pattern pattern, List<String> placeholderOfGroup, String translation, int fixedCharacters) {

    static Optional<Template> of(final String english, final String translation) {
      final Matcher placeholder = PLACEHOLDER.matcher(english);
      final StringBuilder regex = new StringBuilder();
      final StringBuilder fixed = new StringBuilder();
      final List<String> placeholderOfGroup = new ArrayList<>();
      final Map<String, Integer> groupOfPlaceholder = new HashMap<>();
      int fixedStart = 0;
      while (placeholder.find()) {
        final String fixedText = english.substring(fixedStart, placeholder.start());
        regex.append(Pattern.quote(fixedText));
        fixed.append(fixedText);
        final Integer group = groupOfPlaceholder.get(placeholder.group(1));
        if (group == null) {
          placeholderOfGroup.add(placeholder.group(1));
          groupOfPlaceholder.put(placeholder.group(1), placeholderOfGroup.size());
          regex.append("(.+?)");
        } else {
          // the same placeholder twice stands for the same text twice
          regex.append('\\').append(group);
        }
        fixedStart = placeholder.end();
      }
      if (placeholderOfGroup.isEmpty()) {
        return Optional.empty();
      }
      final String fixedText = english.substring(fixedStart);
      regex.append(Pattern.quote(fixedText));
      fixed.append(fixedText);
      if (fixed.codePoints().filter(Character::isLetter).count() < MIN_FIXED_LETTERS) {
        return Optional.empty();
      }
      return Optional.of(
          new Template(
              Pattern.compile(regex.toString(), Pattern.DOTALL),
              List.copyOf(placeholderOfGroup),
              translation,
              (int) fixed.codePoints().filter(c -> !Character.isWhitespace(c)).count()));
    }

    /** The translation with the parts of {@code english}, if this template built it. */
    Optional<String> fill(final String english, final UnaryOperator<String> translateValue) {
      final Matcher match = pattern.matcher(english);
      if (!match.matches()) {
        return Optional.empty();
      }
      final Map<String, String> values = new HashMap<>();
      for (int group = 1; group <= placeholderOfGroup.size(); group++) {
        values.put(placeholderOfGroup.get(group - 1), translateValue.apply(match.group(group)));
      }
      // in one pass, so a value that itself looks like "{1}" is not filled again
      final Matcher placeholder = PLACEHOLDER.matcher(translation);
      final StringBuilder result = new StringBuilder();
      while (placeholder.find()) {
        final String value = values.getOrDefault(placeholder.group(1), placeholder.group());
        placeholder.appendReplacement(result, Matcher.quoteReplacement(value));
      }
      placeholder.appendTail(result);
      return Optional.of(result.toString());
    }
  }
}
