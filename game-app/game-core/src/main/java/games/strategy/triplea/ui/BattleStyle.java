package games.strategy.triplea.ui;

import games.strategy.engine.framework.lookandfeel.LookAndFeel;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.util.Locale;
import javax.annotation.Nullable;
import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.UIManager;
import lombok.experimental.UtilityClass;

/**
 * Colors, fonts and spacing of the battle window. A theme sets them with keys {@code
 * TripleA.Battle.*} (see {@code TripleaDarkLaf.properties}); other looks and feels get values that
 * suit their dark or light colors.
 */
@UtilityClass
class BattleStyle {
  private static final String PREFIX = "TripleA.Battle.";

  /** Fill of the cards that hold the parts of the window. */
  static Color cardBackground() {
    return color("cardBackground", dark() ? new Color(0x1B1F26) : new Color(0xF4F5F7));
  }

  static Color cardBorder() {
    return color("cardBorderColor", dark() ? new Color(0x2C313B) : new Color(0xD6DAE0));
  }

  static Color attacker() {
    return color("attackerColor", new Color(0xD9534F));
  }

  static Color defender() {
    return color("defenderColor", new Color(0x4F8BD6));
  }

  /** Secondary text: column heads, finished steps, "none". */
  static Color muted() {
    return color("mutedForeground", dark() ? new Color(0x8A93A0) : new Color(0x5F6875));
  }

  /** Behind the current step; neutral, so its accent dot stands out in every theme. */
  static Color currentStep() {
    return color("currentStepBackground", dark() ? new Color(0x262B34) : new Color(0xE4E7EC));
  }

  /**
   * The tile under a map's own dice images, light so black dice read on a dark window. Drawn dice
   * have their own colors, see {@link games.strategy.triplea.image.DrawnDie}.
   */
  static Color dieTile() {
    return color("dieTileBackground", new Color(0xE6E9EE));
  }

  static Color hit() {
    return color("hitColor", new Color(0xE5484D));
  }

  /** Space around the window's content. */
  static Insets padding() {
    final Insets insets = UIManager.getInsets(PREFIX + "padding");
    return insets != null ? insets : new Insets(14, 16, 14, 16);
  }

  /** Space between the cards and inside them. */
  static int gap() {
    final int gap = UIManager.getInt(PREFIX + "gap");
    return gap > 0 ? gap : 12;
  }

  /** Player names above their units. */
  static Font titleFont(final Font base) {
    return font("titleFont", base.deriveFont(Font.BOLD, base.getSize2D() + 5));
  }

  /** The steps of the battle. */
  static Font stepFont(final Font base) {
    return font("stepFont", base.deriveFont(base.getSize2D() + 1));
  }

  /** Small upper-case headings of the parts of the window. */
  static Font sectionFont(final Font base) {
    return font("sectionFont", base.deriveFont(Font.BOLD, base.getSize2D() - 1));
  }

  /** A small upper-case heading, eg "Casualties", in the muted color. */
  static JLabel sectionTitle(final String text) {
    final JLabel title = new JLabel(text.toUpperCase(Locale.ROOT));
    title.setFont(sectionFont(title.getFont()));
    title.setForeground(muted());
    title.setBorder(BorderFactory.createEmptyBorder(0, 2, 6, 0));
    return title;
  }

  private static Color color(final String key, final Color fallback) {
    final Color color = UIManager.getColor(PREFIX + key);
    return color != null ? color : fallback;
  }

  private static Font font(final String key, final Font fallback) {
    final Font font = UIManager.getFont(PREFIX + key);
    return font != null ? font : fallback;
  }

  private static boolean dark() {
    return LookAndFeel.isCurrentLookAndFeelDark();
  }

  /**
   * A rounded panel that holds a part of the battle window, with an optional bar in the color of a
   * side along its left edge.
   */
  static final class Card extends JPanel {
    private static final long serialVersionUID = -2193612542049935017L;
    private static final int ARC = 14;
    private static final int BAR_WIDTH = 4;

    @Nullable private final Color bar;

    Card(final LayoutManager layout, @Nullable final Color bar) {
      super(layout);
      this.bar = bar;
      setOpaque(false);
      final int gap = gap();
      setBorder(
          BorderFactory.createEmptyBorder(gap, gap + (bar == null ? 0 : BAR_WIDTH), gap, gap));
    }

    @Override
    protected void paintComponent(final Graphics g) {
      final Graphics2D g2 = (Graphics2D) g.create();
      g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      final RoundRectangle2D shape =
          new RoundRectangle2D.Float(0.5f, 0.5f, getWidth() - 1f, getHeight() - 1f, ARC, ARC);
      g2.setColor(cardBackground());
      g2.fill(shape);
      if (bar != null) {
        g2.clip(shape);
        g2.setColor(bar);
        g2.fillRect(0, 0, BAR_WIDTH, getHeight());
        g2.setClip(null);
      }
      g2.setColor(cardBorder());
      g2.setStroke(new BasicStroke(1f));
      g2.draw(shape);
      g2.dispose();
    }
  }

  /** The face of a die with {@code value} pips, drawn in the muted color; above 6 the number. */
  static final class DieFace implements Icon {
    private static final int SIZE = 22;
    private final int value;

    DieFace(final int value) {
      this.value = value;
    }

    @Override
    public void paintIcon(final Component c, final Graphics g, final int x, final int y) {
      final Graphics2D g2 = (Graphics2D) g.create();
      g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g2.translate(x, y);
      g2.setColor(muted());
      g2.setStroke(new BasicStroke(1.2f));
      g2.drawRoundRect(1, 1, SIZE - 3, SIZE - 3, 6, 6);
      if (value > 6) {
        g2.setFont(c.getFont().deriveFont(Font.BOLD, 10f));
        final String text = Integer.toString(value);
        final int width = g2.getFontMetrics().stringWidth(text);
        g2.drawString(text, (SIZE - width) / 2f, SIZE / 2f + 4);
      } else {
        for (final int[] pip : pips(value)) {
          g2.fill(new Ellipse2D.Float(pip[0] - 1.7f, pip[1] - 1.7f, 3.4f, 3.4f));
        }
      }
      g2.dispose();
    }

    private static int[][] pips(final int value) {
      final int low = 6;
      final int mid = SIZE / 2 - 1;
      final int high = SIZE - 8;
      return switch (value) {
        case 1 -> new int[][] {{mid, mid}};
        case 2 -> new int[][] {{low, low}, {high, high}};
        case 3 -> new int[][] {{low, low}, {mid, mid}, {high, high}};
        case 4 -> new int[][] {{low, low}, {high, low}, {low, high}, {high, high}};
        case 5 -> new int[][] {{low, low}, {high, low}, {mid, mid}, {low, high}, {high, high}};
        case 6 ->
            new int[][] {
              {low, low}, {high, low}, {low, mid}, {high, mid}, {low, high}, {high, high}
            };
        default -> new int[0][];
      };
    }

    @Override
    public int getIconWidth() {
      return SIZE;
    }

    @Override
    public int getIconHeight() {
      return SIZE;
    }
  }
}
