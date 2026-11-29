package org.triplea.game.client.ui.swing.laf;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.fonts.inter.FlatInterFont;

/**
 * Modern dark theme on top of FlatDarkLaf with a warm accent color and the Inter font. The colors
 * and shapes are defined in {@code TripleaDarkLaf.properties} next to this class.
 */
public class TripleaDarkLaf extends FlatDarkLaf {
  public static final String NAME = "TripleA Dark";

  public TripleaDarkLaf() {
    FlatInterFont.installLazy();
  }

  @Override
  public String getName() {
    return NAME;
  }
}
