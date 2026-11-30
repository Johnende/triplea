package org.triplea.swing;

import java.util.function.UnaryOperator;

/**
 * Translates the few texts swing-lib shows on its own (confirmations, the help button). This
 * library does not know the game's translations, so the application sets the translator at
 * start-up; until then the texts stay English.
 */
public final class SwingTexts {
  private static volatile UnaryOperator<String> translator = UnaryOperator.identity();

  private SwingTexts() {}

  /** Sets the function that turns an English text into the text shown to the player. */
  public static void setTranslator(final UnaryOperator<String> newTranslator) {
    translator = newTranslator;
  }

  /** The English text translated, or unchanged if no translator is set. */
  public static String t(final String english) {
    return translator.apply(english);
  }
}
