import games.strategy.engine.framework.startup.ui.panels.main.HeadedServerSetupModel;
import games.strategy.engine.framework.startup.ui.panels.main.MainPanel;
import games.strategy.engine.framework.startup.ui.panels.main.MainPanelBuilder;
import games.strategy.engine.framework.startup.ui.panels.main.game.selector.GameSelectorModel;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import org.triplea.game.client.HeadedGameRunner;

/**
 * Rendert den Einzelspieler-Bildschirm (oder mit "menu" das Startmenü) unsichtbar in ein PNG, mit
 * den echten Klassen des installierten Spiels. So lassen sich Layout und Farben prüfen, ohne den
 * Bildschirm zu steuern.
 *
 * <p>Aufruf (JDK mit Compiler, nicht die mitgelieferte Laufzeit; Arbeitsverzeichnis C:\TripleA):
 *
 * <pre>
 * java --enable-native-access=ALL-UNNAMED -cp bin\triplea.jar ^
 *     C:\TripleA-Code\johnende\tools\SetupFoto.java ausgabe.png 1366 768 [menu] [hell]
 * </pre>
 *
 * "hell" schaltet auf FlatLightLaf um.
 */
public class SetupFoto {
  public static void main(String[] a) throws Exception {
    HeadedGameRunner.initializeClientSettingAndLogging();
    HeadedGameRunner.initializeLookAndFeel();
    final java.util.List<String> flags = java.util.List.of(a).subList(3, a.length);
    if (flags.contains("hell")) {
      SwingUtilities.invokeAndWait(() -> {
        try { javax.swing.UIManager.setLookAndFeel("com.formdev.flatlaf.FlatLightLaf"); }
        catch (Exception e) { throw new RuntimeException(e); }
      });
    }
    final int w = Integer.parseInt(a[1]);
    final int h = Integer.parseInt(a[2]);
    final GameSelectorModel games = new GameSelectorModel();
    final HeadedServerSetupModel setup = new HeadedServerSetupModel(games);
    final MainPanel[] panel = new MainPanel[1];
    SwingUtilities.invokeAndWait(
        () -> {
          panel[0] = new MainPanelBuilder(() -> {}).buildMainPanel(setup, games);
          final JFrame f = new JFrame();
          f.setUndecorated(true);
          f.getContentPane().add(panel[0]);
          f.setSize(w, h);
          f.setLocation(-30000, -30000);
          f.setVisible(true);
        });
    games.loadDefaultGameSameThread();
    SwingUtilities.invokeAndWait(flags.contains("menu") ? setup::showSelectType : setup::showLocal);
    Thread.sleep(6000);
    SwingUtilities.invokeAndWait(
        () -> {
          final BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
          final Graphics2D g = img.createGraphics();
          panel[0].paint(g);
          g.dispose();
          try {
            ImageIO.write(img, "png", new File(a[0]));
          } catch (Exception e) {
            throw new RuntimeException(e);
          }
        });
    System.exit(0);
  }
}
