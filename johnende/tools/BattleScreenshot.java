import games.strategy.engine.data.GameData;
import games.strategy.engine.data.GamePlayer;
import games.strategy.engine.data.Territory;
import games.strategy.engine.data.Unit;
import games.strategy.engine.data.UnitType;
import games.strategy.engine.framework.startup.ui.panels.main.game.selector.GameSelectorModel;
import games.strategy.triplea.delegate.DiceRoll;
import games.strategy.triplea.delegate.Die;
import games.strategy.triplea.delegate.battle.IBattle;
import games.strategy.triplea.delegate.data.CasualtyList;
import games.strategy.triplea.ui.BattleDisplay;
import games.strategy.triplea.ui.CasualtySelection;
import games.strategy.triplea.ui.UiContext;
import games.strategy.triplea.ui.panels.map.MapPanel;
import games.strategy.ui.ImageScrollModel;
import games.strategy.ui.ImageScrollerSmallView;
import java.awt.Component;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import org.triplea.game.client.HeadedGameRunner;

/**
 * Renders the battle window (and the "select casualties" dialog) off screen into PNGs, with the real
 * classes of the installed game and the default map, to check layout and colors without playing.
 *
 * <p>Usage (a JDK with compiler, working directory C:\TripleA):
 *
 * <pre>
 * java --enable-native-access=ALL-UNNAMED -cp bin\triplea.jar ^
 *     path\to\johnende\tools\BattleScreenshot.java battle.png dialog.png [1500 880] [light]
 * </pre>
 *
 * <p>"light" switches to FlatLightLaf.
 */
public class BattleScreenshot {
  public static void main(final String[] a) throws Exception {
    HeadedGameRunner.initializeClientSettingAndLogging();
    HeadedGameRunner.initializeLookAndFeel();
    // "light": the light look and feel instead of the chosen one
    if (List.of(a).contains("light")) {
      SwingUtilities.invokeAndWait(
          () -> {
            try {
              javax.swing.UIManager.setLookAndFeel("com.formdev.flatlaf.FlatLightLaf");
            } catch (final Exception e) {
              throw new IllegalStateException(e);
            }
          });
    }
    final int w = a.length > 2 && a[2].matches("\\d+") ? Integer.parseInt(a[2]) : 1500;
    final int h = a.length > 3 && a[3].matches("\\d+") ? Integer.parseInt(a[3]) : 880;

    final GameSelectorModel games = new GameSelectorModel();
    games.loadDefaultGameSameThread();
    final GameData data = games.getGameData();
    final List<GamePlayer> players = data.getPlayerList().getPlayers();
    final GamePlayer attacker = player(players, "Russians", 0);
    final GamePlayer defender = player(players, "Germans", 1);
    final Territory territory =
        data.getMap().getTerritories().stream()
            .filter(t -> t.getName().startsWith("Ukraine"))
            .findFirst()
            .orElseGet(
                () ->
                    data.getMap().getTerritories().stream()
                        .filter(t -> !t.isWater())
                        .findFirst()
                        .orElseThrow());

    final Constructor<UiContext> uiContextConstructor =
        UiContext.class.getDeclaredConstructor(GameData.class);
    uiContextConstructor.setAccessible(true);
    final UiContext uiContext = uiContextConstructor.newInstance(data);

    final List<Unit> attacking = new ArrayList<>();
    attacking.addAll(units(data, "infantry", 3, attacker));
    attacking.addAll(units(data, "armour", 1, attacker));
    attacking.addAll(units(data, "fighter", 1, attacker));
    final List<Unit> defending = new ArrayList<>();
    defending.addAll(units(data, "infantry", 3, defender));
    defending.addAll(units(data, "armour", 2, defender));
    defending.addAll(units(data, "fighter", 1, defender));

    final BattleDisplay[] display = new BattleDisplay[1];
    final JFrame[] frame = new JFrame[1];
    SwingUtilities.invokeAndWait(
        () -> {
          try {
            final ImageScrollModel model = new ImageScrollModel();
            final MapPanel mapPanel =
                new MapPanel(
                    data,
                    new ImageScrollerSmallView(
                        uiContext.getMapImage().getSmallMapImage(), model, uiContext.getMapData()),
                    uiContext,
                    model,
                    () -> 1);
            final Constructor<?> constructor = BattleDisplay.class.getDeclaredConstructors()[0];
            constructor.setAccessible(true);
            display[0] =
                (BattleDisplay)
                    constructor.newInstance(
                        data,
                        territory,
                        attacker,
                        defender,
                        attacking,
                        defending,
                        List.of(),
                        List.of(),
                        List.of(),
                        mapPanel,
                        IBattle.BattleType.NORMAL);
            call(
                display[0],
                "listBattle",
                new Class<?>[] {List.class},
                // a mutable list as in the game: the panel asks contains(null)
                new ArrayList<>(
                    List.of(
                    "Russians fire",
                    "Germans select casualties",
                    "Germans notify casualties",
                    "Germans fire",
                    "Russians select casualties",
                    "Russians notify casualties",
                    "Remove casualties",
                    "Russians withdraw?")));
            frame[0] = new JFrame(display[0].getDescription());
            frame[0].setUndecorated(true);
            frame[0].getContentPane().add(display[0]);
            frame[0].setSize(w, h);
            frame[0].setLocation(-30000, -30000);
            frame[0].setVisible(true);
          } catch (final Exception e) {
            throw new IllegalStateException(e);
          }
        });

    final Constructor<Die> dieConstructor =
        Die.class.getDeclaredConstructor(int.class, int.class, Die.DieType.class);
    dieConstructor.setAccessible(true);
    final List<Die> dice =
        List.of(
            dieConstructor.newInstance(5, 1, Die.DieType.MISS),
            dieConstructor.newInstance(0, 1, Die.DieType.HIT),
            dieConstructor.newInstance(3, 1, Die.DieType.MISS),
            dieConstructor.newInstance(4, 3, Die.DieType.MISS),
            dieConstructor.newInstance(0, 3, Die.DieType.HIT));
    final DiceRoll roll = new DiceRoll(dice, 2, 1.4, attacker.getName());
    SwingUtilities.invokeAndWait(
        () ->
            call(
                display[0],
                "battleInfo",
                new Class<?>[] {DiceRoll.class, String.class},
                roll,
                "Germans select casualties"));
    // the button as in the game while the player has to choose (sample texts as the German
    // interface shows them)
    SwingUtilities.invokeAndWait(
        () -> {
          try {
            final Field button = BattleDisplay.class.getDeclaredField("actionButton");
            button.setAccessible(true);
            final javax.swing.JButton actionButton = (javax.swing.JButton) button.get(display[0]);
            actionButton.setAction(
                new javax.swing.AbstractAction("Germans: 2 Verluste auswählen") {
                  @Override
                  public void actionPerformed(final java.awt.event.ActionEvent e) {}
                });
            actionButton.setEnabled(true);
          } catch (final ReflectiveOperationException e) {
            throw new IllegalStateException(e);
          }
        });
    Thread.sleep(2500);
    SwingUtilities.invokeAndWait(() -> snapshot(frame[0].getContentPane(), w, h, a[0]));

    if (a.length > 1) {
      SwingUtilities.invokeAndWait(
          () -> {
            try {
              final CasualtySelection selection =
                  new CasualtySelection(
                      defending,
                      Map.of(),
                      2,
                      "Hits from units, "
                          .strip()
                          .concat(" Germans: 2 Verluste auswählen."),
                      defender,
                      new CasualtyList(List.of(defending.get(0), defending.get(1)), List.of()),
                      false,
                      uiContext,
                      frame[0],
                      false);
              final Field dialogField = CasualtySelection.class.getDeclaredField("dialog");
              dialogField.setAccessible(true);
              final JDialog dialog = (JDialog) dialogField.get(selection);
              dialog.pack();
              dialog.setLocation(-30000, -30000);
              dialog.setVisible(false);
              dialog.addNotify();
              dialog.validate();
              final java.awt.Dimension size = dialog.getSize();
              snapshot(dialog.getRootPane(), size.width, size.height, a[1]);
            } catch (final Exception e) {
              throw new IllegalStateException(e);
            }
          });
    }
    System.exit(0);
  }

  private static GamePlayer player(
      final List<GamePlayer> players, final String name, final int fallback) {
    return players.stream()
        .filter(p -> p.getName().equals(name))
        .findFirst()
        .orElse(players.get(fallback));
  }

  private static Collection<Unit> units(
      final GameData data, final String type, final int count, final GamePlayer owner) {
    final UnitType unitType =
        data.getUnitTypeList().getAllUnitTypes().stream()
            .filter(t -> t.getName().equalsIgnoreCase(type) || t.getName().startsWith(type))
            .findFirst()
            .orElseThrow();
    return unitType.createTemp(count, owner);
  }

  private static void call(
      final Object target, final String name, final Class<?>[] types, final Object... args) {
    try {
      final Method method = target.getClass().getDeclaredMethod(name, types);
      method.setAccessible(true);
      method.invoke(target, args);
    } catch (final Exception e) {
      throw new IllegalStateException(e);
    }
  }

  private static void snapshot(final Component c, final int w, final int h, final String out) {
    c.setSize(w, h);
    c.validate();
    final BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
    final Graphics2D g = img.createGraphics();
    c.paint(g);
    g.dispose();
    try {
      ImageIO.write(img, "png", new File(out));
    } catch (final Exception e) {
      throw new IllegalStateException(e);
    }
  }
}
