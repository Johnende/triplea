package games.strategy.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import javax.swing.AbstractButton;
import javax.swing.Icon;
import javax.swing.UIManager;

/**
 * The arrows of {@link ScrollableTextField}: one chevron steps by one, two jump to the end. Drawn
 * when painted, so they stay sharp at every display scaling, in the arrow colors of the theme's
 * spinners.
 */
enum ArrowIcon implements Icon {
  UP(1, Direction.UP),
  DOWN(1, Direction.DOWN),
  MAX(2, Direction.UP),
  MIN(2, Direction.DOWN);

  private static final int WIDTH = 16;
  private static final int HEIGHT = 10;
  private static final float HALF_WIDTH = 4.5f;
  private static final float DEPTH = 3.5f;
  private static final float SPACING = 3.25f;
  private static final float STROKE_WIDTH = 1.6f;

  private enum Direction {
    UP,
    DOWN
  }

  private final int chevrons;
  private final Direction direction;

  ArrowIcon(final int chevrons, final Direction direction) {
    this.chevrons = chevrons;
    this.direction = direction;
  }

  @Override
  public void paintIcon(final Component c, final Graphics g, final int x, final int y) {
    final Graphics2D g2 = (Graphics2D) g.create();
    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
    g2.setColor(color(c));
    g2.setStroke(new BasicStroke(STROKE_WIDTH, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    final float centerX = x + WIDTH / 2f;
    final float extent = DEPTH + (chevrons - 1) * SPACING;
    final float top = y + (HEIGHT - extent) / 2f;
    final Path2D.Float path = new Path2D.Float();
    for (int i = 0; i < chevrons; i++) {
      final float tip = direction == Direction.UP ? top + i * SPACING : top + extent - i * SPACING;
      final float arms = direction == Direction.UP ? tip + DEPTH : tip - DEPTH;
      path.moveTo(centerX - HALF_WIDTH, arms);
      path.lineTo(centerX, tip);
      path.lineTo(centerX + HALF_WIDTH, arms);
    }
    g2.draw(path);
    g2.dispose();
  }

  private static Color color(final Component c) {
    if (!c.isEnabled()) {
      return uiColor(
          "Spinner.buttonDisabledArrowColor", uiColor("Label.disabledForeground", Color.GRAY));
    }
    if (c instanceof AbstractButton button) {
      if (button.getModel().isPressed()) {
        return uiColor("Spinner.buttonPressedArrowColor", arrowColor(c));
      }
      if (button.getModel().isRollover()) {
        return uiColor("Spinner.buttonHoverArrowColor", arrowColor(c));
      }
    }
    return arrowColor(c);
  }

  private static Color arrowColor(final Component c) {
    return uiColor("Spinner.buttonArrowColor", c.getForeground());
  }

  private static Color uiColor(final String key, final Color fallback) {
    final Color color = UIManager.getColor(key);
    return color != null ? color : fallback;
  }

  @Override
  public int getIconWidth() {
    return WIDTH;
  }

  @Override
  public int getIconHeight() {
    return HEIGHT;
  }
}
