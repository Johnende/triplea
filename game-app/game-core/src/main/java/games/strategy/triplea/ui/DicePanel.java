package games.strategy.triplea.ui;

import games.strategy.engine.data.GameData;
import games.strategy.engine.framework.lookandfeel.LookAndFeel;
import games.strategy.triplea.delegate.DiceRoll;
import games.strategy.triplea.delegate.Die;
import games.strategy.triplea.image.DrawnDie;
import java.awt.BasicStroke;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSeparator;
import javax.swing.SwingConstants;
import org.triplea.i18n.Texts;
import org.triplea.swing.SwingComponents;
import org.triplea.swing.WrapLayout;

/**
 * A UI component used to display a roll of dice. One image is displayed per die in a horizontal
 * layout.
 */
public class DicePanel extends JPanel {
  private static final long serialVersionUID = -7544999867518263506L;

  private final UiContext uiContext;
  private final GameData data;

  public DicePanel(final UiContext uiContext, final GameData data) {
    this.uiContext = uiContext;
    this.data = data;
    setLayout(new GridBagLayout());
    setOpaque(false);
    setBorder(BorderFactory.createEmptyBorder(2, 4, 0, 0));
  }

  void setDiceRollForBombing(final List<Die> dice, final int cost) {
    removeAll();
    add(new JLabel(Texts.t("Cost: {0}", cost), SwingConstants.LEFT));
    add(create(dice));
    addBottomSpacing();
  }

  /** Sets the dice roll to display. */
  public void setDiceRoll(final DiceRoll diceRoll) {
    removeAll();
    final String hitsString = colorizeHitString(diceRoll.getHits());
    add(
        new JLabel(
            Texts.t("<html><b><font style='font-size:150%'>Total hits: {0}", hitsString),
            SwingConstants.LEFT));
    add(new JSeparator());

    for (int i = 1; i <= data.getDiceSides(); i++) {
      final List<Die> dice = diceRoll.getRolls(i);
      if (dice.isEmpty()) {
        continue;
      }
      add(makeDiceRolledLabel(dice, i));
      add(create(dice));
    }
    addBottomSpacing();
    SwingComponents.redraw(this);
  }

  private JLabel makeDiceRolledLabel(final List<Die> dice, final int value) {
    final long hits = dice.stream().map(Die::getType).filter(Die.DieType.HIT::equals).count();
    final String countString =
        dice.size() == 1 ? Texts.t("1 die") : Texts.t("{0} dice", dice.size());
    final String hitsString =
        colorizeHitString(hits == 1 ? Texts.t("1 hit") : Texts.t("{0} hits", hits));
    return new JLabel(Texts.t("<html><b>Rolled {0} at {1} ({2}):", countString, value, hitsString));
  }

  private static String colorizeHitString(final Object hitsString) {
    return "<font color='" + LookAndFeel.getLookAndFeelColorRed() + "'>" + hitsString + "</font>";
  }

  private void add(final JComponent component) {
    final GridBagConstraints constraints = new GridBagConstraints();
    constraints.fill = GridBagConstraints.HORIZONTAL;
    constraints.weightx = 1;
    constraints.gridx = 0;
    // a heading starts a new group of dice
    constraints.insets = new Insets(component instanceof JLabel ? 10 : 0, 0, 0, 0);
    add(component, constraints);
  }

  private void addBottomSpacing() {
    final GridBagConstraints constraints = new GridBagConstraints();
    constraints.fill = GridBagConstraints.BOTH;
    constraints.weightx = 1;
    constraints.weighty = 1;
    constraints.gridx = 0;
    add(Box.createVerticalGlue(), constraints);
  }

  private JComponent create(final List<Die> dice) {
    final JPanel dicePanel = new JPanel();
    dicePanel.setOpaque(false);
    dicePanel.setBorder(BorderFactory.createEmptyBorder(4, 0, 2, 0));
    dicePanel.setLayout(new WrapLayout(WrapLayout.LEFT, 6, 4));
    for (final Die die : dice) {
      final int roll = die.getValue() + 1;
      final Icon icon = uiContext.getDiceImageFactory().getDieIcon(roll, die.getType());
      // drawn dice already have the theme's colors; the maps' images need a light background
      dicePanel.add(
          new JLabel(
              icon instanceof DrawnDie
                  ? icon
                  : new DieTile(icon, die.getType() == Die.DieType.HIT)));
    }
    return dicePanel;
  }

  /**
   * A die image of the map on a light rounded tile, so dark dice read on a dark window too; a hit
   * gets a ring in the hit color.
   */
  private record DieTile(Icon die, boolean hit) implements Icon {
    private static final int PADDING = 4;

    @Override
    public void paintIcon(final Component c, final Graphics g, final int x, final int y) {
      final Graphics2D g2 = (Graphics2D) g.create();
      g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      final RoundRectangle2D tile =
          new RoundRectangle2D.Float(
              x + 1f, y + 1f, getIconWidth() - 2f, getIconHeight() - 2f, 10, 10);
      g2.setColor(BattleStyle.dieTile());
      g2.fill(tile);
      if (hit) {
        g2.setColor(BattleStyle.hit());
        g2.setStroke(new BasicStroke(2.5f));
        g2.draw(tile);
      }
      g2.dispose();
      die.paintIcon(c, g, x + PADDING, y + PADDING);
    }

    @Override
    public int getIconWidth() {
      return die.getIconWidth() + 2 * PADDING;
    }

    @Override
    public int getIconHeight() {
      return die.getIconHeight() + 2 * PADDING;
    }
  }
}
