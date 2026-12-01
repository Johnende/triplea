package org.triplea.i18n;

import com.google.common.annotations.VisibleForTesting;
import games.strategy.engine.ClientFileSystemHelper;
import games.strategy.triplea.settings.ClientSetting;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.annotation.Nullable;
import lombok.extern.slf4j.Slf4j;

/**
 * Translates the English texts of the user interface into the selected language.
 *
 * <p>Translations are plain CSV tables: the first column {@code en} holds the English text exactly
 * as it is written in the code, every further column is one language, named by its language code
 * (e.g. {@code de}, {@code fr}). A new column is a new language, it shows up in the language
 * selection automatically.
 *
 * <ul>
 *   <li>Built in: the files listed in {@code /i18n/index.txt} on the class path.
 *   <li>Added by the player: every {@code *.csv} in the folder {@code sprachen} of the TripleA user
 *       folder (e.g. {@code %USERPROFILE%\triplea\sprachen}). These win over the built in texts.
 * </ul>
 *
 * <p>Texts without translation stay English and are collected in {@code
 * sprachen/fehlend_<code>.csv}, ready to be filled in.
 *
 * <p>Placeholders: {@code t("Move {0} units", 3)} — the translation uses the same {@code {0}}.
 */
@Slf4j
public final class Texts {
  public static final String ENGLISH = "en";
  public static final String USER_FOLDER = "sprachen";
  private static final String INDEX = "/i18n/index.txt";

  private static final Set<String> reportedMissing = ConcurrentHashMap.newKeySet();

  /** Per {@code fehlend_<code>.csv}: the texts it lists. Guarded by {@code Texts.class}. */
  private static final Map<Path, Set<String>> listedMissing = new HashMap<>();

  @Nullable private static volatile Translations translations;
  @Nullable private static volatile String languageInUse;

  private Texts() {}

  /** A language that can be selected: its code (column name) and its name in that language. */
  public record Language(String code, String name) {
    @Override
    public String toString() {
      return name;
    }
  }

  /**
   * The text in the selected language, or the English text if there is no translation.
   *
   * @param english the English text as written in the code, may contain {@code {0}}, {@code {1}}
   * @param args values for the placeholders
   */
  public static String t(final String english, final Object... args) {
    return fill(translate(english), args);
  }

  /**
   * A text the game logic built in English, e.g. "Russians retreat?" or an HTML report, in the
   * selected language, translated through the template it was built from ("{0} retreat?").
   *
   * <p>The game logic keeps its texts English: they also go over the network, into the history and
   * into saved games. Only what is shown is translated. Names from the map (players, territories,
   * units) stay as the map has them. A text without matching template stays English and, as its
   * names and numbers vary, is not listed as missing. {@code null} stays {@code null}.
   */
  @Nullable
  public static String message(@Nullable final String english) {
    if (english == null || english.isBlank()) {
      return english;
    }
    final String language = currentLanguage();
    if (language.equals(ENGLISH)) {
      return english;
    }
    return translations().templates(language).translate(english);
  }

  /** The languages there are translations for, English first. */
  public static List<Language> availableLanguages() {
    final List<Language> languages = new ArrayList<>();
    languages.add(language(ENGLISH));
    translations().byLanguage.keySet().stream()
        .filter(code -> !code.equals(ENGLISH))
        .sorted()
        .map(Texts::language)
        .forEach(languages::add);
    return languages;
  }

  /**
   * Code of the language in use: the chosen one, else the system language if known, else en. After
   * {@link #fixLanguageForThisRun()} it no longer follows the setting.
   */
  public static String currentLanguage() {
    final String fixed = languageInUse;
    return fixed != null ? fixed : determineLanguage();
  }

  /**
   * Called once at program start, after the client settings are read: a changed language setting
   * then takes effect after a restart, so texts shown before and after the change stay in one
   * language.
   */
  public static void fixLanguageForThisRun() {
    languageInUse = determineLanguage();
  }

  private static String determineLanguage() {
    final String chosen = chosenLanguage();
    final Set<String> known = translations().byLanguage.keySet();
    if (!chosen.isBlank()) {
      return chosen.equals(ENGLISH) || known.contains(chosen) ? chosen : ENGLISH;
    }
    // user.language: the language of the operating system; Locale.getDefault() may have been set to
    // en-US at start-up for the old resource bundles
    final String system = System.getProperty("user.language", Locale.getDefault().getLanguage());
    return known.contains(system) ? system : ENGLISH;
  }

  public static Locale currentLocale() {
    return Locale.forLanguageTag(currentLanguage());
  }

  private static Language language(final String code) {
    final Locale locale = Locale.forLanguageTag(code);
    final String name = locale.getDisplayLanguage(locale);
    return new Language(
        code, name.isBlank() ? code : name.substring(0, 1).toUpperCase(locale) + name.substring(1));
  }

  private static String chosenLanguage() {
    try {
      return ClientSetting.language.getValue().orElse("");
    } catch (final RuntimeException notInitialized) {
      // tests, headless bots, early start-up: no client settings
      return ENGLISH;
    }
  }

  private static String translate(final String english) {
    final String language = currentLanguage();
    if (english == null || english.isEmpty() || language.equals(ENGLISH)) {
      return english;
    }
    final Map<String, String> texts = translations().byLanguage.getOrDefault(language, Map.of());
    final String translated = texts.get(english);
    if (translated != null) {
      return translated;
    }
    reportMissing(language, english);
    return english;
  }

  @VisibleForTesting
  static String fill(final String text, final Object... args) {
    String result = text;
    for (int i = 0; i < args.length; i++) {
      result = result.replace("{" + i + "}", String.valueOf(args[i]));
    }
    return result;
  }

  private static Translations translations() {
    Translations loaded = translations;
    if (loaded == null) {
      synchronized (Texts.class) {
        loaded = translations;
        if (loaded == null) {
          loaded = load();
          translations = loaded;
        }
      }
    }
    return loaded;
  }

  /** Reads the built in and the player's translation files again. */
  public static void reload() {
    synchronized (Texts.class) {
      translations = load();
    }
  }

  private static Translations load() {
    final Translations result = new Translations();
    builtInFiles().forEach(name -> readResource(name, result));
    userFolder()
        .filter(Files::isDirectory)
        .ifPresent(
            folder -> {
              try (Stream<Path> files = Files.list(folder)) {
                files
                    .filter(
                        file ->
                            file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".csv"))
                    .filter(file -> !file.getFileName().toString().startsWith("fehlend_"))
                    .sorted()
                    .forEach(file -> readFile(file, result));
              } catch (final IOException e) {
                log.warn("Could not list translation files in {}", folder, e);
              }
            });
    return result;
  }

  private static List<String> builtInFiles() {
    try (InputStream index = Texts.class.getResourceAsStream(INDEX)) {
      if (index == null) {
        return List.of();
      }
      return new String(index.readAllBytes(), StandardCharsets.UTF_8)
          .lines()
          .map(String::strip)
          .filter(line -> !line.isEmpty() && !line.startsWith("#"))
          .toList();
    } catch (final IOException e) {
      log.warn("Could not read {}", INDEX, e);
      return List.of();
    }
  }

  /**
   * Tables named {@code messages*.csv} hold the texts and templates of the game logic, the only
   * ones {@link #message} uses: the other tables have templates of the user interface, such as "{0}
   * win", that would also match texts a map brings. Players' tables named {@code meldungen*.csv}
   * (the earlier name) count as well.
   */
  private static TableKind tableKind(final String fileName) {
    final String name = fileName.substring(fileName.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
    return name.startsWith("messages") || name.startsWith("meldungen")
        ? TableKind.GAME_LOGIC
        : TableKind.USER_INTERFACE;
  }

  private enum TableKind {
    USER_INTERFACE,
    GAME_LOGIC
  }

  private static void readResource(final String name, final Translations into) {
    try (InputStream in = Texts.class.getResourceAsStream("/i18n/" + name)) {
      if (in == null) {
        log.warn("Translation file /i18n/{} not found", name);
        return;
      }
      into.add(
          parse(new StringReader(new String(in.readAllBytes(), StandardCharsets.UTF_8))),
          tableKind(name));
    } catch (final IOException | IllegalArgumentException e) {
      log.warn("Could not read translation file /i18n/{}", name, e);
    }
  }

  private static void readFile(final Path file, final Translations into) {
    try {
      into.add(
          parse(new StringReader(Files.readString(file, StandardCharsets.UTF_8))),
          tableKind(file.getFileName().toString()));
    } catch (final IOException | IllegalArgumentException e) {
      log.warn("Could not read translation file {}", file, e);
    }
  }

  /**
   * Parses one translation table.
   *
   * @return language code -> (English text -> translation)
   */
  @VisibleForTesting
  static Map<String, Map<String, String>> parse(final Reader reader) throws IOException {
    final List<List<String>> rows = Csv.read(reader);
    if (rows.isEmpty()) {
      return Map.of();
    }
    final List<String> header = rows.getFirst().stream().map(String::strip).toList();
    if (header.isEmpty() || !header.getFirst().equalsIgnoreCase(ENGLISH)) {
      throw new IllegalArgumentException("First column must be 'en', is: " + header);
    }
    final Map<String, Map<String, String>> result = new LinkedHashMap<>();
    for (int column = 1; column < header.size(); column++) {
      result.put(header.get(column).toLowerCase(Locale.ROOT), new HashMap<>());
    }
    for (final List<String> row : rows.subList(1, rows.size())) {
      // "# ..." is a comment line; "#Rounds" is a text
      if (row.isEmpty() || row.getFirst().isEmpty() || row.getFirst().startsWith("# ")) {
        continue;
      }
      for (int column = 1; column < Math.min(row.size(), header.size()); column++) {
        final String translation = row.get(column);
        if (!translation.isEmpty()) {
          result.get(header.get(column).toLowerCase(Locale.ROOT)).put(row.getFirst(), translation);
        }
      }
    }
    return result;
  }

  private static Optional<Path> userFolder() {
    try {
      return Optional.of(ClientFileSystemHelper.getUserRootFolder().resolve(USER_FOLDER));
    } catch (final RuntimeException notAvailable) {
      return Optional.empty();
    }
  }

  private static void reportMissing(final String language, final String english) {
    // only while the game runs (fixLanguageForThisRun was called): tests on a German system would
    // otherwise write unit names of their test maps into the player's folder
    if (languageInUse == null || !reportedMissing.add(language + '\u0000' + english)) {
      return;
    }
    userFolder()
        .ifPresent(
            folder ->
                noteMissing(folder.resolve("fehlend_" + language + ".csv"), language, english));
  }

  /**
   * Appends {@code english} to the list of missing texts in {@code file}, unless an earlier run
   * already listed it there.
   */
  @VisibleForTesting
  static synchronized void noteMissing(
      final Path file, final String language, final String english) {
    try {
      final Set<String> listed = listedMissing.computeIfAbsent(file, Texts::readListedMissing);
      if (!listed.add(english)) {
        return;
      }
      Files.createDirectories(file.toAbsolutePath().getParent());
      final String line =
          (Files.exists(file) ? "" : "en;" + language + System.lineSeparator())
              + Csv.quote(english)
              + ";"
              + System.lineSeparator();
      Files.writeString(
          file, line, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    } catch (final IOException | UncheckedIOException e) {
      log.debug("Could not note missing translation", e);
    }
  }

  /** The English texts {@code file} already lists, empty if it does not exist yet. */
  private static Set<String> readListedMissing(final Path file) {
    if (!Files.exists(file)) {
      return new HashSet<>();
    }
    try {
      return Csv.read(new StringReader(Files.readString(file, StandardCharsets.UTF_8))).stream()
          .skip(1)
          .filter(row -> !row.isEmpty())
          .map(List::getFirst)
          .collect(Collectors.toCollection(HashSet::new));
    } catch (final IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** All loaded tables merged; later files win. */
  private static final class Translations {
    private final Map<String, Map<String, String>> byLanguage = new LinkedHashMap<>();

    /** Only the tables of the game logic, see {@link #tableKind}. */
    private final Map<String, Map<String, String>> gameLogicByLanguage = new HashMap<>();

    private final Map<String, MessageTemplates> templatesByLanguage = new ConcurrentHashMap<>();

    void add(final Map<String, Map<String, String>> table, final TableKind kind) {
      table.forEach(
          (language, texts) -> {
            byLanguage.computeIfAbsent(language, code -> new HashMap<>()).putAll(texts);
            if (kind == TableKind.GAME_LOGIC) {
              gameLogicByLanguage.computeIfAbsent(language, code -> new HashMap<>()).putAll(texts);
            }
          });
    }

    /** Built on first use, after all tables are added. */
    MessageTemplates templates(final String language) {
      return templatesByLanguage.computeIfAbsent(
          language, code -> new MessageTemplates(gameLogicByLanguage.getOrDefault(code, Map.of())));
    }
  }

  /** Language codes with a column, for tests. */
  @VisibleForTesting
  static Set<String> loadedLanguages() {
    return Collections.unmodifiableSet(translations().byLanguage.keySet());
  }
}
