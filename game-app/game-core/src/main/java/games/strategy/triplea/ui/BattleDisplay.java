package games.strategy.triplea.ui;

import static games.strategy.triplea.image.UnitImageFactory.ImageKey;

import com.formdev.flatlaf.util.UIScale;
import com.google.common.annotations.VisibleForTesting;
import com.google.common.base.Preconditions;
import games.strategy.engine.data.GameData;
import games.strategy.engine.data.GamePlayer;
import games.strategy.engine.data.Territory;
import games.strategy.engine.data.TerritoryEffect;
import games.strategy.engine.data.Unit;
import games.strategy.triplea.delegate.DiceRoll;
import games.strategy.triplea.delegate.Die;
import games.strategy.triplea.delegate.EditDelegate;
import games.strategy.triplea.delegate.Matches;
import games.strategy.triplea.delegate.TerritoryEffectHelper;
import games.strategy.triplea.delegate.battle.BattleState;
import games.strategy.triplea.delegate.battle.IBattle.BattleType;
import games.strategy.triplea.delegate.battle.casualty.CasualtyUtil;
import games.strategy.triplea.delegate.data.CasualtyDetails;
import games.strategy.triplea.delegate.data.CasualtyList;
import games.strategy.triplea.settings.ClientSetting;
import games.strategy.triplea.ui.panels.map.MapPanel;
import games.strategy.triplea.util.UnitCategory;
import games.strategy.triplea.util.UnitOwner;
import games.strategy.triplea.util.UnitSeparator;
import games.strategy.ui.Util;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Image;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;
import javax.annotation.Nullable;
import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import javax.swing.table.TableCellRenderer;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.triplea.i18n.Texts;
import org.triplea.java.Interruptibles;
import org.triplea.java.collections.CollectionUtils;
import org.triplea.swing.ScrollableJPanel;
import org.triplea.swing.SwingAction;
import org.triplea.swing.key.binding.KeyCode;
import org.triplea.swing.key.binding.SwingKeyBinding;

/** Displays a running battle. */
@Slf4j
public class BattleDisplay extends JPanel {
  private static final long serialVersionUID = -7939993104972562765L;

  private static final int MY_WIDTH = 112;
  private static final int MY_HEIGHT = 112;

  @VisibleForTesting final JButton actionButton = new JButton();
  private final GamePlayer defender;
  private final GamePlayer attacker;

  @Getter(AccessLevel.PACKAGE)
  private final Territory battleLocation;

  private final GameData gameData;
  private final MapPanel mapPanel;
  private final UiContext uiContext;

  private final BattleModel defenderModel;
  private final BattleModel attackerModel;
  private BattleStepsPanel steps;
  private DicePanel dicePanel;
  private final CasualtyNotificationPanel casualties;
  private final JPanel messagePanel = new JPanel();
  private final JPanel casualtiesInstantPanelDefender = new JPanel();
  private final JPanel casualtiesInstantPanelAttacker = new JPanel();
  private final JLabel labelNoneAttacker = new JLabel(Texts.t("None"));
  private final JLabel labelNoneDefender = new JLabel(Texts.t("None"));
  private final JLabel messageLabel = new JLabel();
  private final Action nullAction = SwingAction.of(" ", e -> {});
  @Getter private final String description;

  BattleDisplay(
      final GameData data,
      final Territory territory,
      final GamePlayer attacker,
      final GamePlayer defender,
      final Collection<Unit> attackingUnits,
      final Collection<Unit> defendingUnits,
      final Collection<Unit> killedUnits,
      final Collection<Unit> attackingWaitingToDie,
      final Collection<Unit> defendingWaitingToDie,
      final MapPanel mapPanel,
      final BattleType battleType) {
    this.defender = defender;
    this.attacker = attacker;
    this.battleLocation = territory;
    this.gameData = data;
    this.mapPanel = mapPanel;
    this.uiContext = mapPanel.getUiContext();

    final String battleStr =
        (battleType == BattleType.NORMAL)
            ? ""
            : String.format("  (%s)", Texts.t(battleType.toDisplayText()));
    this.description =
        Texts.t(
                "{0} attacks {1} in {2}",
                attacker.getName(), defender.getName(), battleLocation.getName())
            + battleStr;

    final Collection<TerritoryEffect> territoryEffects =
        TerritoryEffectHelper.getEffects(territory);
    defenderModel =
        new BattleModel(
            defendingUnits,
            BattleState.Side.DEFENSE,
            battleType,
            gameData,
            territoryEffects,
            uiContext);
    attackerModel =
        new BattleModel(
            attackingUnits,
            BattleState.Side.OFFENSE,
            battleType,
            gameData,
            territoryEffects,
            uiContext);
    defenderModel.setEnemyBattleModel(attackerModel);
    attackerModel.setEnemyBattleModel(defenderModel);
    defenderModel.refresh();
    attackerModel.refresh();
    casualties = new CasualtyNotificationPanel(uiContext);
    if (!killedUnits.isEmpty()
        || !attackingWaitingToDie.isEmpty()
        || !defendingWaitingToDie.isEmpty()) {
      List<List<Unit>> unitPartitionsByOwner =
          CollectionUtils.partitionBy(
              killedUnits,
              List.of(Matches.unitIsOwnedBy(attacker), Matches.unitIsOwnedBy(defender)));
      final Collection<Unit> attackerUnitsKilled = unitPartitionsByOwner.getFirst();
      attackerUnitsKilled.addAll(attackingWaitingToDie);
      if (!attackerUnitsKilled.isEmpty()) {
        updateKilledUnits(attackerUnitsKilled, attacker);
      }
      final Collection<Unit> defenderUnitsKilled = unitPartitionsByOwner.getLast();
      defenderUnitsKilled.addAll(defendingWaitingToDie);
      if (!defenderUnitsKilled.isEmpty()) {
        updateKilledUnits(defenderUnitsKilled, defender);
      }
    }
    initLayout();
  }

  void cleanUp() {
    actionButton.setAction(nullAction);
    steps.wakeAll();
    uiContext.removeShutdownHook(steps::wakeAll);
    steps = null;
  }

  void takeFocus() {
    // we want a component on this frame to take focus so that pressing space will work (since it
    // requires in focused window). Only seems to be an issue on Windows.
    actionButton.requestFocus();
  }

  void bombingResults(final List<Die> dice, final int cost) {
    dicePanel.setDiceRollForBombing(dice, cost);
    casualties.setVisible(false);
  }

  /**
   * updates the panel content according to killed units for the player.
   *
   * @param killedUnits list of units killed
   * @param gamePlayer player kills belongs to
   */
  private Collection<Unit> updateKilledUnits(
      final Collection<Unit> killedUnits, final GamePlayer gamePlayer) {
    final JPanel casualtyPanel;
    if (gamePlayer.equals(defender)) {
      casualtyPanel = casualtiesInstantPanelDefender;
      if (!killedUnits.isEmpty()) {
        casualtyPanel.remove(labelNoneDefender);
      }
    } else {
      casualtyPanel = casualtiesInstantPanelAttacker;
      if (!killedUnits.isEmpty()) {
        casualtyPanel.remove(labelNoneAttacker);
      }
    }
    final Map<Unit, Collection<Unit>> dependentsMap;

    try (GameData.Unlocker ignored = gameData.acquireReadLock()) {
      dependentsMap = CasualtyUtil.getDependents(killedUnits);
    }
    final Collection<Unit> dependentUnitsReturned = new ArrayList<>();
    for (final Collection<Unit> dependentCollection : dependentsMap.values()) {
      dependentUnitsReturned.addAll(dependentCollection);
    }

    List<UnitCategory> unitCategories =
        UnitSeparator.getSortedUnitCategories(killedUnits, gameData, uiContext.getMapData());
    for (final UnitCategory category : unitCategories) {
      final JPanel panel = new JPanel();
      panel.setOpaque(false);
      JLabel unit = uiContext.newUnitImageLabel(category.getType(), category.getOwner());
      panel.add(unit);
      panel.add(new JLabel("x " + category.getUnits().size()));
      for (final UnitOwner owner : category.getDependents()) {
        unit = uiContext.newUnitImageLabel(owner.getType(), owner.getOwner());
        panel.add(unit);
        // TODO this size is of the transport collection size, not the transportED collection size.
        panel.add(new JLabel("x " + category.getUnits().size()));
      }
      casualtyPanel.add(panel);
    }
    return dependentUnitsReturned;
  }

  void casualtyNotification(
      final String step,
      final DiceRoll dice,
      final GamePlayer player,
      final Collection<Unit> killed,
      final Collection<Unit> damaged,
      final Map<Unit, Collection<Unit>> dependents) {
    setStep(step);
    final boolean isEditMode = (dice == null);
    if (!isEditMode) {
      dicePanel.setDiceRoll(dice);
    }
    casualties.setNotification(killed, damaged, dependents);
    killed.addAll(updateKilledUnits(killed, player));
    if (player.equals(defender)) {
      defenderModel.removeCasualties(killed);
    } else {
      attackerModel.removeCasualties(killed);
    }
    casualties.setVisible(true);
  }

  void deadUnitNotification(
      final GamePlayer player,
      final Collection<Unit> killed,
      final Map<Unit, Collection<Unit>> dependents) {
    casualties.setNotificationShort(killed, dependents);
    killed.addAll(updateKilledUnits(killed, player));
    if (player.equals(defender)) {
      defenderModel.removeCasualties(killed);
    } else {
      attackerModel.removeCasualties(killed);
    }
    casualties.setVisible(true);
  }

  void changedUnitsNotification(
      final GamePlayer player,
      final Collection<Unit> removedUnits,
      final Collection<Unit> addedUnits) {
    if (player.equals(defender)) {
      if (removedUnits != null) {
        defenderModel.removeCasualties(removedUnits);
      }
      if (addedUnits != null) {
        defenderModel.addUnits(addedUnits);
      }
    } else {
      if (removedUnits != null) {
        attackerModel.removeCasualties(removedUnits);
      }
      if (addedUnits != null) {
        attackerModel.addUnits(addedUnits);
      }
    }
  }

  void waitForConfirmation(final String message) {
    Util.ensureNotOnEventDispatchThread();

    final CountDownLatch continueLatch = new CountDownLatch(1);
    final Action buttonAction = SwingAction.of(Texts.t(message), e -> continueLatch.countDown());
    SwingUtilities.invokeLater(() -> actionButton.setAction(buttonAction));
    uiContext.addShutdownLatch(continueLatch);

    // Set an auto-wait expiration if the option is set or
    // waits for the button to be pressed otherwise.
    if (!ClientSetting.confirmDefensiveRolls.getValueOrThrow()) {
      final int maxWaitTime = 1500;
      Interruptibles.await(() -> continueLatch.await(maxWaitTime, TimeUnit.MILLISECONDS));
    } else {
      Interruptibles.await(continueLatch);
    }

    uiContext.removeShutdownLatch(continueLatch);
    SwingUtilities.invokeLater(() -> actionButton.setAction(nullAction));
  }

  void endBattle(final String message, final Window enclosingFrame) {
    steps.walkToLastStep();
    final Action close =
        SwingAction.of(
            Texts.t("{0} : (Press Space to Close)", translateEndMessage(message)),
            e -> enclosingFrame.setVisible(false));
    SwingUtilities.invokeLater(() -> actionButton.setAction(close));
  }

  private static String translateEndMessage(final String message) {
    final String winSuffix = " win";
    if (message.endsWith(winSuffix)) {
      return Texts.t("{0} win", message.substring(0, message.length() - winSuffix.length()));
    }
    return Texts.t(message);
  }

  void notifyRetreat(final Collection<Unit> retreating) {
    defenderModel.notifyRetreat(retreating);
    attackerModel.notifyRetreat(retreating);
  }

  Optional<Territory> getRetreat(
      final String englishMessage, final Collection<Territory> possible, final boolean submerge) {
    // built by the game logic, eg "Russians retreat?"
    final String message = Texts.message(englishMessage);
    Util.ensureNotOnEventDispatchThread();
    final String title;
    final Supplier<RetreatResult> supplier;
    if (!submerge || possible.size() > 1) {
      title = Texts.t("Retreat?");
      supplier = () -> showRetreatDialog(message, possible);
    } else {
      title = Texts.t("Submerge Subs?");
      supplier = () -> showSubmergeDialog(message);
    }
    final CompletableFuture<Territory> future = new CompletableFuture<>();
    final Action action = getPlayerAction(title, supplier, future);
    SwingUtilities.invokeLater(
        () -> {
          actionButton.setAction(action);
          action.actionPerformed(null);
        });

    return uiContext.awaitUserInput(future);
  }

  private Action getPlayerAction(
      final String title,
      final Supplier<RetreatResult> showDialog,
      final CompletableFuture<Territory> future) {
    return SwingAction.of(
        title,
        e -> {
          actionButton.setEnabled(false);
          final RetreatResult retreatResult = showDialog.get();
          if (retreatResult.isConfirmed()) {
            future.complete(retreatResult.getTarget());
            actionButton.setAction(nullAction);
          }
          actionButton.setEnabled(true);
        });
  }

  private RetreatResult showSubmergeDialog(final String message) {
    final String ok = Texts.t("Submerge");
    final String cancel = Texts.t("Don't Submerge");
    final String wait = Texts.t("Ask Me Later");
    final String[] options = {ok, cancel, wait};
    final int choice =
        JOptionPane.showOptionDialog(
            BattleDisplay.this,
            message,
            Texts.t("Submerge Subs?"),
            JOptionPane.OK_CANCEL_OPTION,
            JOptionPane.PLAIN_MESSAGE,
            null,
            options,
            cancel);
    // dialog dismissed
    if (choice == JOptionPane.CLOSED_OPTION || choice == JOptionPane.CANCEL_OPTION) {
      return RetreatResult.noResult();
    }
    // remain
    if (choice == JOptionPane.NO_OPTION) {
      return RetreatResult.remain();
    }
    // submerge
    return RetreatResult.retreatTo(battleLocation);
  }

  private RetreatResult showRetreatDialog(
      final String message, final Collection<Territory> possible) {
    final String yes =
        possible.size() == 1
            ? Texts.t("Retreat to {0}", CollectionUtils.getAny(possible).getName())
            : Texts.t("Retreat");
    final String no = Texts.t("Remain");
    final String cancel = Texts.t("Ask Me Later");
    final String[] options = {yes, no, cancel};
    final int choice =
        JOptionPane.showOptionDialog(
            BattleDisplay.this,
            message,
            Texts.t("Retreat?"),
            JOptionPane.YES_NO_CANCEL_OPTION,
            JOptionPane.PLAIN_MESSAGE,
            null,
            options,
            no);
    // dialog dismissed
    if (choice == JOptionPane.CLOSED_OPTION || choice == JOptionPane.CANCEL_OPTION) {
      return RetreatResult.noResult();
    }
    // remain
    if (choice == JOptionPane.NO_OPTION) {
      return RetreatResult.remain();
    }

    // retreat
    if (possible.size() == 1) {
      return RetreatResult.retreatTo(CollectionUtils.getAny(possible));
    }

    return showRetreatOptions(message, possible);
  }

  private RetreatResult showRetreatOptions(
      final String message, final Collection<Territory> possible) {
    final SelectTerritoryComponent comp =
        new SelectTerritoryComponent(battleLocation, possible, mapPanel);
    final int option =
        JOptionPane.showConfirmDialog(
            BattleDisplay.this,
            comp,
            message,
            JOptionPane.OK_CANCEL_OPTION,
            JOptionPane.PLAIN_MESSAGE,
            null);
    return option == JOptionPane.OK_OPTION && comp.getSelection() != null
        ? RetreatResult.retreatTo(comp.getSelection())
        : RetreatResult.noResult();
  }

  CasualtyDetails getCasualties(
      final Collection<Unit> selectFrom,
      final Map<Unit, Collection<Unit>> dependents,
      final int count,
      final String message,
      final DiceRoll dice,
      final GamePlayer hit,
      final CasualtyList defaultCasualties,
      final boolean allowMultipleHitsPerUnit) {
    Util.ensureNotOnEventDispatchThread();
    final AtomicReference<CasualtyDetails> casualtyDetails =
        new AtomicReference<>(new CasualtyDetails());
    final CountDownLatch continueLatch = new CountDownLatch(1);

    SwingUtilities.invokeLater(
        () -> {
          final boolean isEditMode = EditDelegate.getEditMode(gameData.getProperties());
          if (!isEditMode) {
            dicePanel.setDiceRoll(dice);
            casualties.setVisible(false);
          }
          final String btnText;
          if (isEditMode) {
            btnText = Texts.t("{0} select casualties", hit.getName());
          } else if (count > 1) {
            btnText = Texts.t("{0} select {1} casualties", hit.getName(), count);
          } else {
            btnText = Texts.t("{0} select {1} casualty", hit.getName(), count);
          }
          final var casualtySelection =
              new CasualtySelection(
                  selectFrom,
                  dependents,
                  count,
                  Texts.message(message).strip() + " " + btnText + ".",
                  hit,
                  defaultCasualties,
                  allowMultipleHitsPerUnit,
                  uiContext,
                  BattleDisplay.this,
                  isEditMode);

          actionButton.setAction(
              new AbstractAction(btnText) {
                @Override
                public void actionPerformed(final ActionEvent e) {
                  actionButton.setEnabled(false);

                  final CasualtyDetails selectedCasualties =
                      casualtySelection.showModalDialog().orElse(null);

                  if (selectedCasualties != null) {
                    casualtyDetails.set(selectedCasualties);
                    dicePanel.removeAll();
                    continueLatch.countDown();
                    actionButton.setAction(nullAction);
                    actionButton.setEnabled(false);
                  } else {
                    actionButton.setEnabled(true);
                  }
                }
              });
        });

    uiContext.addShutdownLatch(continueLatch);
    Interruptibles.await(continueLatch);
    uiContext.removeShutdownLatch(continueLatch);
    return casualtyDetails.get();
  }

  /**
   * Cards over the window: above, each side with its units on the scale of their strength, the
   * territory between them; in the middle the steps of the battle and the dice; below the
   * casualties so far and the button for the next action. Colors, fonts and spacing come from
   * {@link BattleStyle}, a theme can change them.
   */
  private void initLayout() {
    final int gap = BattleStyle.gap();
    final int unitIconHeight = uiContext.getUnitImageFactory().getUnitImageHeight();
    final JTable attackerTable = new BattleTable(attackerModel, unitIconHeight);
    final JTable defenderTable = new BattleTable(defenderModel, unitIconHeight);
    final JPanel north = new JPanel(new GridBagLayout());
    north.setOpaque(false);
    north.add(
        sideCard(attacker, attackerTable, BattleStyle.attacker()),
        cell(0, 1.0, new Insets(0, 0, 0, gap)));
    north.add(getTerritoryComponent(), cell(1, 0.0, new Insets(0, 0, 0, gap)));
    north.add(
        sideCard(defender, defenderTable, BattleStyle.defender()),
        cell(2, 1.0, new Insets(0, 0, 0, 0)));

    steps = new BattleStepsPanel();
    uiContext.addShutdownHook(steps::wakeAll);
    final BattleStyle.Card stepsCard = new BattleStyle.Card(new BorderLayout(), null);
    stepsCard.add(BattleStyle.sectionTitle(Texts.t("Battle steps")), BorderLayout.NORTH);
    stepsCard.add(steps, BorderLayout.CENTER);

    dicePanel = new DicePanel(uiContext, gameData);
    final JScrollPane diceScroll = new JScrollPane(dicePanel);
    diceScroll.setBorder(null);
    diceScroll.setOpaque(false);
    diceScroll.getViewport().setOpaque(false);
    diceScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
    diceScroll.setVerticalScrollBarPolicy(ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED);
    final JPanel actionPanel = new ScrollableJPanel();
    actionPanel.setOpaque(false);
    actionPanel.setLayout(new BorderLayout());
    actionPanel.add(diceScroll, BorderLayout.CENTER);
    casualties.setVisible(false);
    actionPanel.add(casualties, BorderLayout.SOUTH);
    final BattleStyle.Card diceCard = new BattleStyle.Card(new BorderLayout(), null);
    diceCard.add(actionPanel, BorderLayout.CENTER);

    final JPanel middle = new JPanel(new BorderLayout(gap, 0));
    middle.setOpaque(false);
    middle.setBorder(new EmptyBorder(gap, 0, gap, 0));
    middle.add(stepsCard, BorderLayout.WEST);
    middle.add(diceCard, BorderLayout.CENTER);

    final JPanel bottom = new JPanel(new BorderLayout(0, gap));
    bottom.setOpaque(false);
    bottom.add(casualtiesSoFarCard(), BorderLayout.CENTER);
    styleActionButton();
    bottom.add(actionButton, BorderLayout.SOUTH);

    setLayout(new BorderLayout());
    setBorder(new EmptyBorder(BattleStyle.padding()));
    add(north, BorderLayout.NORTH);
    add(middle, BorderLayout.CENTER);
    add(bottom, BorderLayout.SOUTH);
    actionButton.setEnabled(false);
    setDefaultWidths(defenderTable);
    setDefaultWidths(attackerTable);

    // press space to continue
    SwingKeyBinding.addKeyBinding(
        this,
        KeyCode.SPACE,
        () ->
            Optional.ofNullable(actionButton.getAction()) //
                .ifPresent(a -> a.actionPerformed(null)));
  }

  private static GridBagConstraints cell(final int x, final double weight, final Insets insets) {
    return new GridBagConstraints(
        x, 0, 1, 1, weight, 1.0, GridBagConstraints.CENTER, GridBagConstraints.BOTH, insets, 0, 0);
  }

  /** A side of the battle: flag and name in a bar of its color, its units on the dice scale. */
  private JComponent sideCard(final GamePlayer player, final JTable table, final Color color) {
    final BattleStyle.Card card =
        new BattleStyle.Card(new BorderLayout(0, BattleStyle.gap() / 2), color);
    final JLabel name = new JLabel(player.getName());
    name.setFont(BattleStyle.titleFont(name.getFont()));
    name.setIcon(flag(player));
    name.setIconTextGap(10);
    card.add(name, BorderLayout.NORTH);
    final JPanel units = new JPanel(new BorderLayout());
    units.setOpaque(false);
    units.add(table, BorderLayout.CENTER);
    units.add(table.getTableHeader(), BorderLayout.SOUTH);
    card.add(units, BorderLayout.CENTER);
    return card;
  }

  /** The flag of the side, about as high as its name. */
  private Icon flag(final GamePlayer player) {
    final Image flag = uiContext.getFlagImageFactory().getFlag(player);
    final int height = 22;
    final int width = Math.max(1, flag.getWidth(null) * height / Math.max(1, flag.getHeight(null)));
    return new ImageIcon(flag.getScaledInstance(width, height, Image.SCALE_SMOOTH));
  }

  /** The units each side lost so far, the attacker's left, the defender's right. */
  private JComponent casualtiesSoFarCard() {
    final BattleStyle.Card card = new BattleStyle.Card(new GridBagLayout(), null);
    final GridBagConstraints title = cellConstraints(0, 0, 2);
    card.add(BattleStyle.sectionTitle(Texts.t("Casualties")), title);
    for (final JLabel none : List.of(labelNoneAttacker, labelNoneDefender)) {
      none.setForeground(BattleStyle.muted());
    }
    sideOfCasualties(casualtiesInstantPanelAttacker, labelNoneAttacker, BattleStyle.attacker());
    sideOfCasualties(casualtiesInstantPanelDefender, labelNoneDefender, BattleStyle.defender());
    final GridBagConstraints left = cellConstraints(0, 1, 1);
    left.insets = new Insets(0, 0, 0, BattleStyle.gap());
    card.add(casualtiesInstantPanelAttacker, left);
    card.add(casualtiesInstantPanelDefender, cellConstraints(1, 1, 1));
    return card;
  }

  private static void sideOfCasualties(final JPanel panel, final JLabel none, final Color color) {
    panel.setLayout(new FlowLayout(FlowLayout.LEFT, 6, 2));
    panel.setOpaque(false);
    // a thin line in the color of the side, like the bar of its card above
    panel.setBorder(
        BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 3, 0, 0, color),
            BorderFactory.createEmptyBorder(2, 8, 2, 0)));
    panel.add(none);
  }

  private static GridBagConstraints cellConstraints(final int x, final int y, final int width) {
    return new GridBagConstraints(
        x,
        y,
        width,
        1,
        1.0,
        0.0,
        GridBagConstraints.WEST,
        GridBagConstraints.HORIZONTAL,
        new Insets(0, 0, 0, 0),
        0,
        0);
  }

  /** The main action of the window, eg selecting casualties: the accent button of the theme. */
  private void styleActionButton() {
    actionButton.setFont(
        actionButton.getFont().deriveFont(Font.BOLD, actionButton.getFont().getSize2D() + 2));
    // FlatLaf: filled with the accent color of the theme while enabled; other looks ignore it
    actionButton.putClientProperty(
        "FlatLaf.style",
        "margin: 10,24,10,24; arc: 12;"
            + " background: $Button.default.background;"
            + " foreground: $Button.default.foreground;"
            + " hoverBackground: $Button.default.hoverBackground;"
            + " pressedBackground: $Button.default.pressedBackground;"
            + " borderColor: $Button.default.borderColor;"
            + " focusedBorderColor: $Button.default.focusedBorderColor");
  }

  /** Shorten columns with no units. */
  private static void setDefaultWidths(final JTable table) {
    for (int column = 0; column < table.getColumnCount(); column++) {
      boolean hasData = false;
      for (int row = 0; row < table.getRowCount(); row++) {
        hasData |= (table.getValueAt(row, column) != BattleModel.TableData.NULL);
      }
      if (!hasData) {
        // still wide enough for the die face in the head of the column
        table.getColumnModel().getColumn(column).setPreferredWidth(28);
      }
    }
  }

  public void setStep(final String step) {
    steps.setStep(step);
  }

  void battleInfo(final DiceRoll message, final String step) {
    setStep(step);
    dicePanel.setDiceRoll(message);
    casualties.setVisible(false);
  }

  void battleInfo(final String message, final String step) {
    messageLabel.setText(Texts.message(message));
    setStep(step);
    casualties.setVisible(false);
  }

  void listBattle(final List<String> steps) {
    this.steps.listBattle(steps);
  }

  static JComponent getPlayerComponent(final GamePlayer gamePlayer) {
    final JLabel player = new JLabel(gamePlayer.getName());
    player.setBorder(new EmptyBorder(5, 5, 5, 5));
    player.setFont(player.getFont().deriveFont(UIScale.scale(14f)));
    return player;
  }

  /** The territory as on the map, with rounded corners, and its name below. */
  private JComponent getTerritoryComponent() {
    final BufferedImage finalImage =
        new BufferedImage(MY_WIDTH, MY_HEIGHT, BufferedImage.TYPE_INT_ARGB);
    final Image territory = mapPanel.getTerritoryImage(battleLocation);
    final Graphics2D g = finalImage.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setClip(new RoundRectangle2D.Float(0, 0, MY_WIDTH, MY_HEIGHT, 12, 12));
    g.drawImage(territory, 0, 0, MY_WIDTH, MY_HEIGHT, this);
    g.dispose();
    final BattleStyle.Card card = new BattleStyle.Card(new BorderLayout(0, 6), null);
    card.add(new JLabel(new ImageIcon(finalImage)), BorderLayout.CENTER);
    final JLabel name = new JLabel(battleLocation.getName(), SwingConstants.CENTER);
    name.setForeground(BattleStyle.muted());
    card.add(name, BorderLayout.SOUTH);
    return card;
  }

  private static final class BattleTable extends JTable {
    private static final long serialVersionUID = 6737857639382012817L;

    BattleTable(final BattleModel model, final int unitIconHeight) {
      super(model);
      setDefaultRenderer(Object.class, new Renderer());
      setRowHeight(unitIconHeight + 8);
      // lies on its card
      setOpaque(false);
      setShowGrid(false);
      setIntercellSpacing(new Dimension(0, 0));
      setFocusable(false);
      setRowSelectionAllowed(false);
      getTableHeader().setReorderingAllowed(false);
      getTableHeader().setOpaque(false);
      getTableHeader().setDefaultRenderer(new DieFaceHeader());
      getTableHeader()
          .setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, BattleStyle.cardBorder()));
    }
  }

  /** The heads of the columns, the strength the units there hit at, as faces of a die. */
  private static final class DieFaceHeader implements TableCellRenderer {
    private final JLabel face = new JLabel();

    DieFaceHeader() {
      face.setHorizontalAlignment(SwingConstants.CENTER);
      face.setBorder(BorderFactory.createEmptyBorder(6, 0, 2, 0));
    }

    @Override
    public Component getTableCellRendererComponent(
        final JTable table,
        final Object value,
        final boolean isSelected,
        final boolean hasFocus,
        final int row,
        final int column) {
      // column 0 holds units without strength
      face.setIcon(column == 0 ? null : new BattleStyle.DieFace(column));
      return face;
    }
  }

  private static final class Renderer implements TableCellRenderer {
    final JLabel stamp = new JLabel();

    Renderer() {
      stamp.setHorizontalAlignment(SwingConstants.CENTER);
      stamp.setFont(stamp.getFont().deriveFont(Font.BOLD));
      stamp.setIconTextGap(4);
    }

    @Override
    public Component getTableCellRendererComponent(
        final JTable table,
        final Object value,
        final boolean isSelected,
        final boolean hasFocus,
        final int row,
        final int column) {
      if (value != null) {
        ((BattleModel.TableData) value).updateStamp(stamp);
      }
      return stamp;
    }
  }

  private static final class CasualtyNotificationPanel extends JPanel {
    private static final long serialVersionUID = -8254027929090027450L;
    private final JPanel killed = new JPanel();
    private final JPanel damaged = new JPanel();
    private final UiContext uiContext;

    CasualtyNotificationPanel(final UiContext uiContext) {
      this.uiContext = uiContext;
      setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
      setOpaque(false);
      killed.setOpaque(false);
      damaged.setOpaque(false);
      add(killed);
      add(damaged);
    }

    void setNotification(
        final Collection<Unit> killed,
        final Collection<Unit> damaged,
        final Map<Unit, Collection<Unit>> dependents) {
      this.killed.removeAll();
      this.damaged.removeAll();
      if (!killed.isEmpty()) {
        this.killed.add(new JLabel(Texts.t("Killed")));
      }
      final Iterable<UnitCategory> killedIter =
          UnitSeparator.categorize(
              killed, UnitSeparator.SeparatorCategories.builder().dependents(dependents).build());
      categorizeUnits(killedIter, false, false);
      damaged.removeAll(killed);
      if (!damaged.isEmpty()) {
        this.damaged.add(new JLabel(Texts.t("Damaged")));
      }
      final Iterable<UnitCategory> damagedIter =
          UnitSeparator.categorize(
              damaged, UnitSeparator.SeparatorCategories.builder().dependents(dependents).build());
      categorizeUnits(damagedIter, true, true);
      invalidate();
      validate();
    }

    void setNotificationShort(
        final Collection<Unit> killed, final Map<Unit, Collection<Unit>> dependents) {
      this.killed.removeAll();
      if (!killed.isEmpty()) {
        this.killed.add(new JLabel(Texts.t("Killed")));
      }
      final Iterable<UnitCategory> killedIter =
          UnitSeparator.categorize(
              killed, UnitSeparator.SeparatorCategories.builder().dependents(dependents).build());
      categorizeUnits(killedIter, false, false);
      invalidate();
      validate();
    }

    private void categorizeUnits(
        final Iterable<UnitCategory> categoryIter, final boolean damaged, final boolean disabled) {
      final List<UnitCategory> unitCategories =
          StreamSupport.stream(categoryIter.spliterator(), false).collect(Collectors.toList());
      if (unitCategories.isEmpty()) {
        return;
      }
      final GameData gameData = unitCategories.get(0).getUnitAttachment().getData();
      UnitSeparator.sortUnitCategories(unitCategories, gameData);
      for (final UnitCategory category : unitCategories) {
        final JPanel panel = new JPanel();
        panel.setOpaque(false);
        final ImageIcon unitImage =
            uiContext
                .getUnitImageFactory()
                .getIcon(
                    ImageKey.builder()
                        .player(category.getOwner())
                        .type(category.getType())
                        .damaged(damaged && category.hasDamageOrBombingUnitDamage())
                        .disabled(disabled && category.getDisabled())
                        .build());
        final JLabel unit = new JLabel(unitImage);
        panel.add(unit);
        // Add a tooltip, with a count of 1 so that the tooltip doesn't have a number label (so it
        // won't get out of date
        // when units are killed.)
        MapUnitTooltipManager.setUnitTooltip(
            unit, category.getType(), category.getOwner(), 1, uiContext);
        for (final UnitOwner owner : category.getDependents()) {
          unit.add(uiContext.newUnitImageLabel(owner.getType(), owner.getOwner()));
        }
        panel.add(new JLabel("x " + category.getUnits().size()));
        if (damaged) {
          this.damaged.add(panel);
        } else {
          killed.add(panel);
        }
      }
    }
  }

  @AllArgsConstructor(access = AccessLevel.PRIVATE)
  @Getter
  private static class RetreatResult {
    private final boolean confirmed;
    @Nullable private final Territory target;

    static RetreatResult noResult() {
      return new RetreatResult(false, null);
    }

    static RetreatResult remain() {
      return new RetreatResult(true, null);
    }

    static RetreatResult retreatTo(final Territory territory) {
      return new RetreatResult(true, Preconditions.checkNotNull(territory));
    }
  }
}
