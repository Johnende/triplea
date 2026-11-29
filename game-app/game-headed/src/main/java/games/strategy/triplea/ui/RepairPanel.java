package games.strategy.triplea.ui;

import games.strategy.engine.data.GameData;
import games.strategy.engine.data.GamePlayer;
import games.strategy.engine.data.RepairRule;
import games.strategy.engine.data.Unit;
import games.strategy.triplea.ui.panels.map.MapPanel;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import org.triplea.i18n.Texts;
import org.triplea.java.collections.IntegerMap;
import org.triplea.swing.SwingComponents;

class RepairPanel extends ActionPanel {
  private static final long serialVersionUID = 3045997038627313714L;
  private static final String CHANGE = "Change...";
  private static final String BUY = "Repair...";
  private Map<Unit, IntegerMap<RepairRule>> repair;
  private boolean bid;
  private Collection<GamePlayer> allowedPlayersToRepair;
  private final SimpleUnitPanel unitsPanel;
  private final JLabel repairedSoFar = createIndentedLabel();
  private final JButton buyButton;

  private final ActionListener purchaseAction =
      new ActionListener() {
        @Override
        public void actionPerformed(final ActionEvent e) {
          final GamePlayer player = getCurrentPlayer();
          final GameData data = getData();
          repair =
              ProductionRepairPanel.getProduction(
                  player,
                  allowedPlayersToRepair,
                  (JFrame) getTopLevelAncestor(),
                  data,
                  bid,
                  repair,
                  getMap().getUiContext());
          unitsPanel.setUnitsFromRepairRuleMap(repair, player, data);
          final int totalValues = getTotalValues(repair);
          if (totalValues == 0) {
            repairedSoFar.setText("");
            buyButton.setText(Texts.t(BUY));
          } else {
            buyButton.setText(Texts.t(CHANGE));
            repairedSoFar.setText(
                totalValues == 1
                    ? Texts.t("{0} unit to be repaired:", totalValues)
                    : Texts.t("{0} units to be repaired:", totalValues));
          }
        }
      };

  RepairPanel(final GameData data, final MapPanel map) {
    super(data, map);
    unitsPanel = new SimpleUnitPanel(map.getUiContext());
    buyButton = new JButton(Texts.t(BUY));
    buyButton.addActionListener(purchaseAction);
  }

  @Override
  public void display(final GamePlayer gamePlayer) {
    super.display(gamePlayer);
    repair = new HashMap<>();
    SwingUtilities.invokeLater(
        () -> {
          removeAll();
          actionLabel.setText(Texts.t("{0} repair", gamePlayer.getName()));
          add(SwingComponents.leftBox(actionLabel));

          buyButton.setText(Texts.t(BUY));
          add(createButtonsPanel(buyButton, createDoneButton()));

          repairedSoFar.setText("");
          add(Box.createVerticalStrut(9));
          add(repairedSoFar);
          add(Box.createVerticalStrut(4));
          unitsPanel.setUnitsFromRepairRuleMap(Map.of(), gamePlayer, getData());
          add(unitsPanel);
          add(Box.createVerticalGlue());
          refresh.run();
        });
  }

  @Override
  public void performDone() {
    final boolean hasPurchased = getTotalValues(repair) != 0;
    if (!hasPurchased) {
      final int selectedOption =
          JOptionPane.showConfirmDialog(
              JOptionPane.getFrameForComponent(RepairPanel.this),
              Texts.t("Are you sure you don't want to repair anything?"),
              Texts.t("End Purchase"),
              JOptionPane.YES_NO_OPTION);
      if (selectedOption != JOptionPane.YES_OPTION) {
        return;
      }
    }
    release();
  }

  Map<Unit, IntegerMap<RepairRule>> waitForRepair(
      final boolean bid, final Collection<GamePlayer> allowedPlayersToRepair) {
    this.bid = bid;
    this.allowedPlayersToRepair = allowedPlayersToRepair;

    // automatically "click" the buy button for us!
    SwingUtilities.invokeLater(
        () -> {
          refreshActionLabelText();
          purchaseAction.actionPerformed(null);
        });
    waitForRelease();
    return repair;
  }

  private void refreshActionLabelText() {
    actionLabel.setText(
        bid
            ? Texts.t("{0} repair for bid", getCurrentPlayer().getName())
            : Texts.t("{0} repair", getCurrentPlayer().getName()));
  }

  // Spin through the territories to get this.
  private static int getTotalValues(final Map<Unit, IntegerMap<RepairRule>> repair) {
    return repair.values().stream().mapToInt(IntegerMap::totalValues).sum();
  }

  @Override
  public String toString() {
    return "RepairPanel";
  }
}
