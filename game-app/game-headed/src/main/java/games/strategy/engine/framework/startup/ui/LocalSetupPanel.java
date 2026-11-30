package games.strategy.engine.framework.startup.ui;

import games.strategy.engine.framework.startup.launcher.ILauncher;
import games.strategy.engine.framework.startup.launcher.LocalLauncher;
import games.strategy.engine.framework.startup.mc.HeadedLaunchAction;
import games.strategy.engine.framework.startup.ui.panels.main.game.selector.GameSelectorModel;
import games.strategy.engine.random.CameraDiceRandomSource;
import games.strategy.engine.random.DiceCamera;
import games.strategy.engine.random.IRandomSource;
import games.strategy.engine.random.PlainRandomSource;
import java.awt.GridBagConstraints;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.List;
import java.util.Observable;
import java.util.Observer;
import java.util.Optional;
import javax.swing.Action;
import javax.swing.JCheckBox;
import org.triplea.game.client.dice.OpenCvDiceCamera;
import org.triplea.game.startup.SetupModel;
import org.triplea.i18n.Texts;
import org.triplea.swing.SwingAction;

/** Setup panel when hosting a local game. */
public class LocalSetupPanel extends SetupPanel implements Observer {
  private static final long serialVersionUID = 2284030734590389060L;

  /** One camera for the whole session, so it stays open between games and rolls. */
  private static final DiceCamera DICE_CAMERA = new OpenCvDiceCamera();

  private final GameSelectorModel gameSelectorModel;
  private final List<PlayerSelectorRow> playerTypes = new ArrayList<>();
  private final JCheckBox cameraDiceCheckBox = new JCheckBox(Texts.t("Real dice via camera"));

  public LocalSetupPanel(final GameSelectorModel model) {
    gameSelectorModel = model;
    cameraDiceCheckBox.setFont(
        cameraDiceCheckBox.getFont().deriveFont(cameraDiceCheckBox.getFont().getSize2D() + 2));
    cameraDiceCheckBox.setIconTextGap(8);
    cameraDiceCheckBox.setToolTipText(
        Texts.t("Roll real dice, recognized by a webcam or a phone connected as webcam"));
    layoutComponents();
    setupListeners();
  }

  private void layoutComponents() {
    layoutPlayerComponents(this, playerTypes, gameSelectorModel.getGameData());
    if (gameSelectorModel.getGameData() != null) {
      // below the player rows, which layoutPlayerComponents places from row 0 on
      add(
          cameraDiceCheckBox,
          new GridBagConstraints(
              0,
              1000,
              GridBagConstraints.REMAINDER,
              1,
              0,
              0,
              GridBagConstraints.WEST,
              GridBagConstraints.NONE,
              new Insets(18, 5, 5, 0),
              0,
              0));
    }
  }

  private void setupListeners() {
    gameSelectorModel.addObserver(this);
  }

  @Override
  public List<Action> getUserActions() {
    return List.of();
  }

  @Override
  public boolean canGameStart() {
    if (gameSelectorModel.getGameData() == null) {
      return false;
    }
    // make sure at least 1 player is enabled
    return playerTypes.stream().anyMatch(PlayerSelectorRow::isPlayerEnabled);
  }

  @Override
  public void postStartGame() {
    SetupModel.clearPbfPbemInformation(gameSelectorModel.getGameData().getProperties());
  }

  @Override
  public void cancel() {
    gameSelectorModel.deleteObserver(this);
  }

  @Override
  public void update(final Observable o, final Object arg) {
    SwingAction.invokeNowOrLater(this::layoutComponents);
  }

  @Override
  public Optional<ILauncher> getLauncher() {
    final IRandomSource randomSource =
        cameraDiceCheckBox.isSelected()
            ? new CameraDiceRandomSource(DICE_CAMERA)
            : new PlainRandomSource();
    return Optional.of(
        LocalLauncher.create(
            gameSelectorModel, playerTypes, this, new HeadedLaunchAction(this), randomSource));
  }
}
