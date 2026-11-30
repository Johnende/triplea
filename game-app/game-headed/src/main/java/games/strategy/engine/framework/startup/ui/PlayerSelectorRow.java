package games.strategy.engine.framework.startup.ui;

import games.strategy.engine.data.GamePlayer;
import games.strategy.engine.data.properties.GameProperties;
import games.strategy.engine.framework.I18nEngineFramework;
import games.strategy.engine.framework.startup.launcher.local.PlayerCountrySelection;
import games.strategy.engine.framework.startup.mc.HeadedPlayerTypes;
import games.strategy.triplea.Constants;
import games.strategy.triplea.EngineImageLoader;
import java.awt.Color;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.Image;
import java.awt.Insets;
import java.awt.image.BufferedImage;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.swing.Icon;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import org.triplea.i18n.Texts;
import org.triplea.i18n.TranslatingListCellRenderer;

/**
 * Represents a player selection row worth of data, during initial setup this is a row where a
 * player can choose to play a country, set it to AI, etc.
 */
public class PlayerSelectorRow implements PlayerCountrySelection {
  private static final int FLAG_SIZE = 24;
  private static final int MIN_TYPE_WIDTH = 200;

  /** Chip colors of alliances; the usual ones get fixed colors, others one by their name. */
  private static final Map<String, Color> ALLIANCE_COLORS =
      Map.of("Axis", new Color(0xD9, 0x53, 0x4F), "Allies", new Color(0x4F, 0x8B, 0xD6));

  private static final List<Color> OTHER_ALLIANCE_COLORS =
      List.of(
          new Color(0xE0, 0xA4, 0x3A),
          new Color(0x59, 0xB3, 0x7A),
          new Color(0x9B, 0x6B, 0xD3),
          new Color(0x3B, 0xB3, 0xB8),
          new Color(0xC7, 0x6E, 0xA8));

  private final JCheckBox enabledCheckBox;
  private final String playerName;
  private final GamePlayer player;
  private final JComboBox<String> playerTypes;
  private final JComponent incomePercentage;
  private final JLabel incomePercentageLabel;
  private final JComponent puIncomeBonus;
  private final JLabel puIncomeBonusLabel;
  private boolean enabled = true;
  private final JLabel name;
  private JButton alliances;

  /** The alliances of the player, as compared between rows; the button shows them without []. */
  private String alliancesKey;

  private final Collection<String> playersThatMayBeDisabled;
  private final SetupPanel parent;
  private final PlayerTypes playerTypesProvider;

  PlayerSelectorRow(
      final List<PlayerSelectorRow> playerRows,
      final GamePlayer player,
      final Map<String, String> reloadSelections,
      final Collection<String> playersThatMayBeDisabled,
      final Map<String, Boolean> playersEnablementListing,
      final Collection<String> playerAlliances,
      final SetupPanel parent,
      final GameProperties gameProperties,
      final PlayerTypes playerTypes) {
    this.playersThatMayBeDisabled = playersThatMayBeDisabled;
    this.parent = parent;
    playerName = player.getName();
    this.player = player;
    name = new JLabel(playerName);
    name.setForeground(LaunchScreenStyle.strongText());
    name.setFont(name.getFont().deriveFont(Font.BOLD, name.getFont().getSize2D() + 3));
    name.setIconTextGap(10);
    flag(playerName).ifPresent(name::setIcon);
    this.playerTypesProvider = playerTypes;

    enabledCheckBox = new JCheckBox();
    enabledCheckBox.addActionListener( // disablePlayerActionListener
        e -> {
          if (enabledCheckBox.isSelected()) {
            enabled = true;
            // the 1st in the list should be human
            PlayerSelectorRow.this.playerTypes.setSelectedItem(HeadedPlayerTypes.HUMAN_PLAYER);
          } else {
            enabled = false;
            // the 2nd in the list should be Weak AI
            PlayerSelectorRow.this.playerTypes.setSelectedItem(PlayerTypes.WEAK_AI);
          }
          PlayerSelectorRow.this.setWidgetActivation();
        });
    enabledCheckBox.setSelected(playersEnablementListing.get(playerName));
    enabledCheckBox.setEnabled(playersThatMayBeDisabled.contains(playerName));

    this.playerTypes = new JComboBox<>(this.playerTypesProvider.getAvailablePlayerLabels());
    this.playerTypes.setFont(
        this.playerTypes.getFont().deriveFont(this.playerTypes.getFont().getSize2D() + 2));
    // the labels identify the player type, so only their display is translated
    this.playerTypes.setRenderer(new TranslatingListCellRenderer());
    final Dimension typeSize = this.playerTypes.getPreferredSize();
    this.playerTypes.setPreferredSize(
        new Dimension(Math.max(typeSize.width, MIN_TYPE_WIDTH), typeSize.height));
    String previousSelection = reloadSelections.get(playerName);
    if (previousSelection.equalsIgnoreCase(PlayerTypes.PLAYER_TYPE_DEFAULT_LABEL)) {
      previousSelection = HeadedPlayerTypes.HUMAN_PLAYER.getLabel();
    }
    if (List.of(this.playerTypesProvider.getAvailablePlayerLabels()).contains(previousSelection)) {
      this.playerTypes.setSelectedItem(previousSelection);
    } else {
      setDefaultPlayerType();
    }

    alliances = null;
    if (!playerAlliances.contains(playerName)) {
      alliancesKey = playerAlliances.toString();
      alliances = new JButton(String.join(", ", playerAlliances));
      alliances.setToolTipText(
          I18nEngineFramework.get()
              .getText("startup.PlayerSelectorRow.btn.Alliances.Tltp", alliancesKey));
      LaunchScreenStyle.styleAsChip(
          alliances, allianceColor(playerAlliances.stream().findFirst().orElse("")));
      final String key = alliancesKey;
      alliances.addActionListener(
          e ->
              playerRows.stream()
                  .filter(row -> row.alliances != null && key.equals(row.alliancesKey))
                  .forEach(row -> row.setPlayerType(HeadedPlayerTypes.HUMAN_PLAYER.getLabel())));
    }

    incomePercentage =
        gameProperties
            .getPlayerPropertyOrThrow(Constants.getPropertyNameIncomePercentageFor(player))
            .getEditorComponent();
    incomePercentageLabel = new JLabel("%");

    puIncomeBonus = gameProperties.ensurePropertyPuIncomeBonusFor(player).getEditorComponent();
    puIncomeBonusLabel = new JLabel(Texts.t("PUs"));

    setWidgetActivation();
  }

  void layout(final int row, final Container container) {
    int gridx = 0;
    if (!playersThatMayBeDisabled.isEmpty()) {
      container.add(
          enabledCheckBox,
          new GridBagConstraints(
              gridx++,
              row,
              1,
              1,
              0,
              0,
              GridBagConstraints.WEST,
              GridBagConstraints.NONE,
              new Insets(0, 5, 5, 0),
              0,
              0));
    }
    container.add(
        name,
        new GridBagConstraints(
            gridx++,
            row,
            1,
            1,
            0,
            0,
            GridBagConstraints.WEST,
            GridBagConstraints.NONE,
            new Insets(5, 5, 5, 12),
            0,
            0));
    container.add(
        playerTypes,
        new GridBagConstraints(
            gridx++,
            row,
            1,
            1,
            0,
            0,
            GridBagConstraints.WEST,
            GridBagConstraints.NONE,
            new Insets(0, 5, 5, 0),
            0,
            0));
    if (alliances != null) {
      container.add(
          alliances,
          new GridBagConstraints(
              gridx,
              row,
              1,
              1,
              0,
              0,
              GridBagConstraints.WEST,
              GridBagConstraints.NONE,
              new Insets(0, 7, 5, 5),
              0,
              0));
    }
    gridx++;
    container.add(
        incomePercentage,
        new GridBagConstraints(
            gridx++,
            row,
            1,
            1,
            0,
            0,
            GridBagConstraints.WEST,
            GridBagConstraints.NONE,
            new Insets(0, 20, 2, 0),
            0,
            0));
    container.add(
        incomePercentageLabel,
        new GridBagConstraints(
            gridx++,
            row,
            1,
            1,
            0,
            0,
            GridBagConstraints.WEST,
            GridBagConstraints.NONE,
            new Insets(0, 5, 5, 5),
            0,
            0));
    container.add(
        puIncomeBonus,
        new GridBagConstraints(
            gridx++,
            row,
            1,
            1,
            0,
            0,
            GridBagConstraints.WEST,
            GridBagConstraints.NONE,
            new Insets(0, 20, 2, 0),
            0,
            0));
    container.add(
        puIncomeBonusLabel,
        new GridBagConstraints(
            gridx,
            row,
            1,
            1,
            0,
            0,
            GridBagConstraints.WEST,
            GridBagConstraints.NONE,
            new Insets(0, 5, 5, 5),
            0,
            0));
  }

  private static Color allianceColor(final String alliance) {
    final Color known = ALLIANCE_COLORS.get(alliance);
    return known != null
        ? known
        : OTHER_ALLIANCE_COLORS.get(
            Math.floorMod(alliance.hashCode(), OTHER_ALLIANCE_COLORS.size()));
  }

  /** The flag of the nation from the game's assets, if there is one by its name. */
  private static Optional<Icon> flag(final String playerName) {
    for (final String file : List.of(playerName + "_large.png", playerName + ".png")) {
      try {
        final BufferedImage image = EngineImageLoader.loadImage("flags", file);
        if (image != null) {
          return Optional.of(
              new ImageIcon(image.getScaledInstance(FLAG_SIZE, FLAG_SIZE, Image.SCALE_SMOOTH)));
        }
      } catch (final RuntimeException notThere) {
        // try the next name
      }
    }
    return Optional.empty();
  }

  void setResourceModifiersVisible(final boolean isVisible) {
    incomePercentage.setVisible(isVisible);
    incomePercentageLabel.setVisible(isVisible);
    puIncomeBonus.setVisible(isVisible);
    puIncomeBonusLabel.setVisible(isVisible);
  }

  void setPlayerType(final String playerType) {
    if (enabled && !player.isHidden()) {
      playerTypes.setSelectedItem(playerType);
    }
  }

  void setDefaultPlayerType() {
    if (player.isDefaultTypeAi()) {
      playerTypes.setSelectedItem(PlayerTypes.PRO_AI.getLabel());
    } else if (player.isDefaultTypeDoesNothing()) {
      playerTypes.setSelectedItem(PlayerTypes.DOES_NOTHING_PLAYER_LABEL);
    } else {
      playerTypes.setSelectedItem(HeadedPlayerTypes.HUMAN_PLAYER.getLabel());
    }
  }

  @Override
  public String getPlayerName() {
    return playerName;
  }

  @Override
  public PlayerTypes.Type getPlayerType() {
    return this.playerTypesProvider.fromLabel(String.valueOf(this.playerTypes.getSelectedItem()));
  }

  @Override
  public boolean isPlayerEnabled() {
    return enabledCheckBox.isSelected();
  }

  private void setWidgetActivation() {
    name.setEnabled(enabled);
    if (alliances != null) {
      alliances.setEnabled(enabled);
    }
    enabledCheckBox.setEnabled(playersThatMayBeDisabled.contains(playerName));
    incomePercentage.setEnabled(enabled);
    puIncomeBonus.setEnabled(enabled);
    parent.fireListener();
  }
}
