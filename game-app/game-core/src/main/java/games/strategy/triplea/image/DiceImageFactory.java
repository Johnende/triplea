package games.strategy.triplea.image;

import games.strategy.triplea.ResourceLoader;
import games.strategy.triplea.delegate.Die;
import java.awt.Image;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import javax.annotation.Nullable;
import javax.swing.Icon;
import javax.swing.ImageIcon;

/**
 * Dice for the user interface: the map's own dice images ({@code dice/<value>[_hit|_ignored].png})
 * where it has them, otherwise dice drawn in the colors of the theme ({@link DrawnDie}).
 */
public class DiceImageFactory {
  public static final int DIE_WIDTH = 32;
  public static final int DIE_HEIGHT = 32;

  /** Per die type: value -> the map's image. Values without an image are missing. */
  private final Map<Die.DieType, Map<Integer, Image>> mapImages = new EnumMap<>(Die.DieType.class);

  public DiceImageFactory(@Nullable final ResourceLoader loader, final int diceSides) {
    final int sides = Math.max(6, diceSides);
    final ImageFactory imageFactory = new ImageFactory();
    if (loader != null) {
      imageFactory.setResourceLoader(loader);
    }
    for (final Die.DieType type : Die.DieType.values()) {
      final Map<Integer, Image> images = new HashMap<>();
      if (loader != null) {
        for (int value = 0; value <= sides; value++) {
          final int side = value;
          imageFactory
              .getImage(resourceName(type, side))
              .ifPresent(image -> images.put(side, image));
        }
      }
      mapImages.put(type, images);
    }
  }

  private static String resourceName(final Die.DieType type, final int value) {
    final String suffix =
        switch (type) {
          case MISS -> "";
          case HIT -> "_hit";
          case IGNORED -> "_ignored";
        };
    return "dice/" + value + suffix + ".png";
  }

  /** The die showing {@code value}: the map's image if it has one, else a drawn die. */
  public Icon getDieIcon(final int value, final Die.DieType type) {
    if (value < 0) {
      throw new IllegalArgumentException("Die can't be less than 0, value: " + value);
    }
    final Image image = mapImages.get(type).get(value);
    return image != null ? new ImageIcon(image) : new DrawnDie(value, type);
  }
}
