package games.strategy.triplea.image;

import games.strategy.engine.framework.lookandfeel.LookAndFeel;
import games.strategy.triplea.delegate.Die;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import javax.swing.Icon;
import javax.swing.UIManager;

/**
 * A die drawn when painted, for maps without dice images: sharp at every display scaling and in the
 * colors of the theme ({@code TripleA.Battle.die*} keys, see {@code TripleaDarkLaf.properties}). A
 * hit is a die in the hit color, an ignored die only an outline.
 */
public final class DrawnDie implements Icon {
  private static final String PREFIX = "TripleA.Battle.";
  private static final int SIZE = DiceImageFactory.DIE_WIDTH;
  private static final float ARC = 9f;
  private static final float PIP_DIAMETER = 6f;
  private static final float NEAR = 9.5f;
  private static final float MIDDLE = SIZE / 2f;
  private static final float FAR = SIZE - NEAR;

  private final int value;
  private final Die.DieType type;

  public DrawnDie(final int value, final Die.DieType type) {
    this.value = value;
    this.type = type;
  }

  @Override
  public void paintIcon(final Component c, final Graphics g, final int x, final int y) {
    final Graphics2D g2 = (Graphics2D) g.create();
    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
    g2.setRenderingHint(
        RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g2.translate(x, y);
    final RoundRectangle2D body =
        new RoundRectangle2D.Float(1f, 1f, SIZE - 2f, SIZE - 2f, ARC, ARC);
    switch (type) {
      case HIT -> {
        g2.setColor(hit());
        g2.fill(body);
        g2.setColor(hitPip());
      }
      case IGNORED -> {
        g2.setColor(border());
        g2.setStroke(new BasicStroke(1.2f));
        g2.draw(body);
        g2.setColor(muted());
      }
      default -> {
        g2.setColor(face());
        g2.fill(body);
        g2.setColor(border());
        g2.setStroke(new BasicStroke(1f));
        g2.draw(body);
        g2.setColor(pip());
      }
    }
    if (value > 6) {
      drawNumber(g2, c);
    } else {
      for (final float[] pip : pips(value)) {
        g2.fill(
            new Ellipse2D.Float(
                pip[0] - PIP_DIAMETER / 2, pip[1] - PIP_DIAMETER / 2, PIP_DIAMETER, PIP_DIAMETER));
      }
    }
    g2.dispose();
  }

  private void drawNumber(final Graphics2D g2, final Component c) {
    final Font base = c != null ? c.getFont() : g2.getFont();
    final Font font = base.deriveFont(Font.BOLD, 14f);
    final FontRenderContext context = g2.getFontRenderContext();
    final GlyphVector glyphs = font.createGlyphVector(context, Integer.toString(value));
    final Rectangle2D bounds = glyphs.getVisualBounds();
    g2.drawGlyphVector(
        glyphs, (float) (MIDDLE - bounds.getCenterX()), (float) (MIDDLE - bounds.getCenterY()));
  }

  private static float[][] pips(final int value) {
    return switch (value) {
      case 1 -> new float[][] {{MIDDLE, MIDDLE}};
      case 2 -> new float[][] {{NEAR, NEAR}, {FAR, FAR}};
      case 3 -> new float[][] {{NEAR, NEAR}, {MIDDLE, MIDDLE}, {FAR, FAR}};
      case 4 -> new float[][] {{NEAR, NEAR}, {FAR, NEAR}, {NEAR, FAR}, {FAR, FAR}};
      case 5 ->
          new float[][] {{NEAR, NEAR}, {FAR, NEAR}, {MIDDLE, MIDDLE}, {NEAR, FAR}, {FAR, FAR}};
      case 6 ->
          new float[][] {
            {NEAR, NEAR}, {FAR, NEAR}, {NEAR, MIDDLE}, {FAR, MIDDLE}, {NEAR, FAR}, {FAR, FAR}
          };
      default -> new float[0][];
    };
  }

  private static Color face() {
    return color("dieBackground", dark() ? new Color(0x2A303A) : Color.WHITE);
  }

  private static Color border() {
    return color("dieBorderColor", dark() ? new Color(0x454C59) : new Color(0xC3C9D2));
  }

  private static Color pip() {
    return color("diePipColor", dark() ? new Color(0xE3E6EB) : new Color(0x1B1F26));
  }

  private static Color hit() {
    return color("hitColor", new Color(0xE5484D));
  }

  private static Color hitPip() {
    return color("hitPipColor", Color.WHITE);
  }

  private static Color muted() {
    return color("mutedForeground", dark() ? new Color(0x8A93A0) : new Color(0x5F6875));
  }

  private static Color color(final String key, final Color fallback) {
    final Color color = UIManager.getColor(PREFIX + key);
    return color != null ? color : fallback;
  }

  private static boolean dark() {
    return LookAndFeel.isCurrentLookAndFeelDark();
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
