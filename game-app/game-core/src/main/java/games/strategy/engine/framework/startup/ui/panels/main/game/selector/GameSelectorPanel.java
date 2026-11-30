package games.strategy.engine.framework.startup.ui.panels.main.game.selector;

import static org.triplea.swing.SwingComponents.DialogWithLinksParams;
import static org.triplea.swing.SwingComponents.DialogWithLinksTypes;

import games.strategy.engine.data.GameData;
import games.strategy.engine.data.properties.IEditableProperty;
import games.strategy.engine.data.properties.PropertiesUi;
import games.strategy.engine.framework.lookandfeel.LookAndFeel;
import games.strategy.engine.framework.map.download.DownloadMapsWindow;
import games.strategy.engine.framework.map.file.system.loader.InstalledMapsListing;
import games.strategy.engine.framework.startup.mc.ClientModel;
import games.strategy.engine.framework.startup.ui.FileBackedGamePropertiesCache;
import games.strategy.engine.framework.startup.ui.IGamePropertiesCache;
import games.strategy.engine.framework.system.SystemProperties;
import games.strategy.engine.framework.ui.GameChooser;
import games.strategy.engine.framework.ui.background.BackgroundTaskRunner;
import games.strategy.engine.framework.ui.background.TaskRunner;
import games.strategy.triplea.Constants;
import games.strategy.triplea.EngineImageLoader;
import games.strategy.triplea.UrlConstants;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.font.TextAttribute;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Observable;
import java.util.Observer;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;
import javax.annotation.Nullable;
import javax.imageio.ImageIO;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import org.triplea.config.product.ProductVersionReader;
import org.triplea.i18n.Texts;
import org.triplea.swing.DialogBuilder;
import org.triplea.swing.JButtonBuilder;
import org.triplea.swing.SwingAction;
import org.triplea.swing.SwingComponents;
import org.triplea.swing.jpanel.GridBagConstraintsAnchor;
import org.triplea.swing.jpanel.GridBagConstraintsBuilder;
import org.triplea.swing.jpanel.GridBagConstraintsFill;

/**
 * Left hand side panel of the launcher screen: the selected game with a preview of its map, the
 * entries to change it, and the engine version.
 */
@Slf4j
public final class GameSelectorPanel extends JPanel implements Observer {
  private static final long serialVersionUID = -4598107601238030020L;

  /** Width of the map preview; the panel is about as wide. */
  private static final int PREVIEW_WIDTH = 340;

  private static final int PREVIEW_MAX_HEIGHT = 230;

  /**
   * The panel has no padding on the left; its rows are indented by this much, its entries not, as
   * styled entries indent their own text this much.
   */
  private static final int ENTRY_TEXT_INDENT = 22;

  // text colors for the dark and the light look of the launch screens
  private static final Color TITLE_ON_DARK = new Color(0xF2, 0xF4, 0xF7);
  private static final Color TITLE_ON_LIGHT = new Color(0x1F, 0x23, 0x29);
  private static final Color DETAIL_ON_DARK = new Color(0xB4, 0xBC, 0xC7);
  private static final Color DETAIL_ON_LIGHT = new Color(0x4A, 0x52, 0x5E);
  private static final Color MUTED_ON_DARK = new Color(0x8A, 0x93, 0xA0);
  private static final Color MUTED_ON_LIGHT = new Color(0x5F, 0x68, 0x75);

  /** One background thread for the previews; a newer request makes older results obsolete. */
  private static final ExecutorService PREVIEW_LOADER =
      Executors.newSingleThreadExecutor(
          task -> {
            final Thread thread = new Thread(task, "Map preview");
            thread.setDaemon(true);
            return thread;
          });

  private final GameSelectorModel model;
  private final IGamePropertiesCache gamePropertiesCache = new FileBackedGamePropertiesCache();
  private final Map<String, Object> originalPropertiesMap = new HashMap<>();
  private final JLabel nameText = new ShrinkingLabel("");
  private final JLabel detailsText = new ShrinkingLabel("");
  private final MapPreview preview = new MapPreview();
  @Nullable private String previewMapName;

  private final JButton loadNewGame =
      new JButtonBuilder()
          .title(Texts.t("Select Game"))
          .toolTip(Texts.t("Start a new game (autosaves on bot servers will appear here)"))
          .build();

  private final JButton loadSavedGame =
      new JButtonBuilder()
          .title(Texts.t("Saved Game"))
          .toolTip(Texts.t("Open a game saved on your computer."))
          .build();

  private final JButton mapOptions =
      new JButtonBuilder()
          .title(Texts.t("Game Options"))
          .toolTip(
              Texts.t(
                  "<html>Set options for the currently selected game, <br>such as "
                      + "enabling/disabling Low Luck, or Technology</html>"))
          .build();

  public GameSelectorPanel(final GameSelectorModel model) {
    this(model, button -> button);
  }

  /**
   * A panel showing the selected game: a preview of its map, its name and round, and the entries to
   * choose another game, load a saved game, download maps and set the game options.
   *
   * @param entryStyle turns each of those buttons into the component shown, eg a styled menu entry
   */
  public GameSelectorPanel(
      final GameSelectorModel model, final Function<JButton, JComponent> entryStyle) {
    this.model = model;
    final GameData data = model.getGameData();
    if (data != null) {
      setOriginalPropertiesMap(data);
      gamePropertiesCache.loadCachedGamePropertiesInto(data);
    }

    setLayout(new GridBagLayout());
    setOpaque(false);

    int row = 0;
    add(sectionTitle(Texts.t("Map")), fullRow(row++, new Insets(0, 0, 10, 0)));

    // the only row that gives way when the panel is lower than it wants to be
    add(
        preview,
        new GridBagConstraintsBuilder(0, row++)
            .anchor(GridBagConstraintsAnchor.NORTHWEST)
            .fill(GridBagConstraintsFill.BOTH)
            .weightX(1)
            .weightY(1)
            .insets(new Insets(0, ENTRY_TEXT_INDENT, 16, 0))
            .build());

    nameText.setForeground(dark() ? TITLE_ON_DARK : TITLE_ON_LIGHT);
    nameText.setFont(nameText.getFont().deriveFont(Font.BOLD, nameText.getFont().getSize2D() + 9));
    add(nameText, fullRow(row++, new Insets(0, 0, 4, 0)));

    detailsText.setForeground(dark() ? DETAIL_ON_DARK : DETAIL_ON_LIGHT);
    detailsText.setFont(detailsText.getFont().deriveFont(detailsText.getFont().getSize2D() + 1));
    add(detailsText, fullRow(row++, new Insets(0, 0, 22, 0)));

    final JButton downloadMapButton =
        new JButtonBuilder()
            .title(Texts.t("Download Maps"))
            .toolTip(Texts.t("Click this button to install additional maps"))
            .actionListener(DownloadMapsWindow::showDownloadMapsWindow)
            .build();
    // styled entries indent their text for a highlight bar; they reach to the left edge, so their
    // text lines up with the indented rows above and the bar sits at the edge
    for (final JButton button : List.of(loadNewGame, loadSavedGame, downloadMapButton)) {
      add(entryStyle.apply(button), fullRow(row++, new Insets(0, -ENTRY_TEXT_INDENT, 0, 0)));
    }
    add(entryStyle.apply(mapOptions), fullRow(row++, new Insets(14, -ENTRY_TEXT_INDENT, 0, 0)));

    final JLabel versions =
        new ShrinkingLabel(
            Texts.t(
                "TripleA {0} · Java {1}",
                ProductVersionReader.getCurrentVersion(), SystemProperties.getJavaVersion()));
    versions.setForeground(mutedText());
    versions.setFont(versions.getFont().deriveFont(versions.getFont().getSize2D() - 1));
    add(versions, fullRow(row, new Insets(12, 0, 0, 0)));

    loadNewGame.addActionListener(
        e -> {
          if (canSelectLocalGameData()) {
            selectGameFile();
          } else if (canChangeHostBotGameData()) {
            final ClientModel clientModelForHostBots = model.getClientModelForHostBots();
            if (clientModelForHostBots != null) {
              clientModelForHostBots.setMap(this);
            }
          }
        });

    loadSavedGame.addActionListener(
        e -> {
          if (canSelectLocalGameData()) {
            selectSavedGameFile();
          } else if (canChangeHostBotGameData()) {
            final ClientModel clientModelForHostBots = model.getClientModelForHostBots();
            if (clientModelForHostBots != null) {
              clientModelForHostBots.executeChangeGameToSaveGameClientAction(
                  JOptionPane.getFrameForComponent(this));
            }
          }
        });

    mapOptions.addActionListener(
        e -> {
          if (canSelectLocalGameData()) {
            selectGameOptions();
          } else if (canChangeHostBotGameData()) {
            final ClientModel clientModelForHostBots = model.getClientModelForHostBots();
            if (clientModelForHostBots != null) {
              clientModelForHostBots.changeGameOptions(this);
            }
          }
        });

    updateGameData();
  }

  /** A row across the panel, indented by {@link #ENTRY_TEXT_INDENT} plus {@code insets.left}. */
  private static GridBagConstraints fullRow(final int row, final Insets insets) {
    return new GridBagConstraintsBuilder(0, row)
        .anchor(GridBagConstraintsAnchor.WEST)
        .fill(GridBagConstraintsFill.HORIZONTAL)
        .weightX(1.0)
        .insets(
            new Insets(insets.top, ENTRY_TEXT_INDENT + insets.left, insets.bottom, insets.right))
        .build();
  }

  private static JLabel sectionTitle(final String text) {
    final JLabel title = new JLabel(text.toUpperCase(Locale.ROOT));
    title.setForeground(mutedText());
    final Font font = title.getFont();
    title.setFont(
        font.deriveFont(Font.BOLD, font.getSize2D() - 1)
            .deriveFont(Map.of(TextAttribute.TRACKING, 0.12f)));
    return title;
  }

  private String details() {
    if ("-".equals(model.getGameName())) {
      return Texts.t("No game selected");
    }
    final String file = model.getFileName();
    return "-".equals(file)
        ? Texts.t("Round {0} · New game", model.getGameRound())
        : Texts.t("Round {0} · {1}", model.getGameRound(), file);
  }

  /** Shows the small map of the selected game, read in the background; the logo without one. */
  private void updatePreview() {
    final GameData data = model.getGameData();
    final String mapName = data == null ? null : data.getMapName();
    if (mapName != null && mapName.equals(previewMapName)) {
      return;
    }
    previewMapName = mapName;
    showPreview(null);
    if (mapName == null) {
      return;
    }
    PREVIEW_LOADER.execute(
        () -> {
          final Optional<BufferedImage> image = loadPreview(mapName);
          SwingUtilities.invokeLater(
              () -> {
                if (mapName.equals(previewMapName)) {
                  showPreview(image.orElse(null));
                }
              });
        });
  }

  /** Whether the launch screens are dark: they follow the look and feel. */
  private static boolean dark() {
    return LookAndFeel.isCurrentLookAndFeelDark();
  }

  private static Color mutedText() {
    return dark() ? MUTED_ON_DARK : MUTED_ON_LIGHT;
  }

  private void showPreview(@Nullable final BufferedImage image) {
    preview.show(image != null ? image : logoPreview());
  }

  private static Optional<BufferedImage> loadPreview(final String mapName) {
    try {
      return InstalledMapsListing.searchAllMapsForMapName(mapName)
          .flatMap(GameSelectorPanel::readSmallMap)
          .map(GameSelectorPanel::rounded);
    } catch (final RuntimeException e) {
      log.info("No map preview for {}: {}", mapName, e.toString());
      return Optional.empty();
    }
  }

  private static Optional<BufferedImage> readSmallMap(final Path mapContentRoot) {
    for (final String extension : Constants.SMALL_MAP_EXTENSIONS) {
      final Path file = mapContentRoot.resolve(Constants.SMALL_MAP_FILENAME + "." + extension);
      if (Files.isRegularFile(file)) {
        try {
          return Optional.ofNullable(ImageIO.read(file.toFile()));
        } catch (final IOException e) {
          return Optional.empty();
        }
      }
    }
    return Optional.empty();
  }

  /** The small map scaled to the preview width (cropped if very tall), with rounded corners. */
  private static BufferedImage rounded(final BufferedImage map) {
    final double scale = (double) PREVIEW_WIDTH / map.getWidth();
    final int height = Math.min(PREVIEW_MAX_HEIGHT, (int) Math.round(map.getHeight() * scale));
    final BufferedImage result =
        new BufferedImage(PREVIEW_WIDTH, height, BufferedImage.TYPE_INT_ARGB);
    final Graphics2D g = result.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(
        RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    g.setColor(Color.WHITE);
    g.fill(new RoundRectangle2D.Float(0, 0, PREVIEW_WIDTH, height, 16, 16));
    g.setComposite(AlphaComposite.SrcIn);
    final int drawnHeight = (int) Math.round(map.getHeight() * scale);
    g.drawImage(map, 0, (height - drawnHeight) / 2, PREVIEW_WIDTH, drawnHeight, null);
    g.setComposite(AlphaComposite.SrcOver);
    if (dark()) {
      // a little darker, so the often bright small maps sit calmly on the dark screen
      g.setColor(new Color(0x0E, 0x12, 0x18, 60));
      g.fill(new RoundRectangle2D.Float(0, 0, PREVIEW_WIDTH, height, 16, 16));
    }
    g.setColor(dark() ? new Color(255, 255, 255, 30) : new Color(0, 0, 0, 30));
    g.draw(new RoundRectangle2D.Float(0.5f, 0.5f, PREVIEW_WIDTH - 1f, height - 1f, 16, 16));
    g.dispose();
    return result;
  }

  /** A dim rounded box with the logo, while there is no map preview. */
  private static BufferedImage logoPreview() {
    final int height = PREVIEW_WIDTH * 9 / 16;
    final BufferedImage result =
        new BufferedImage(PREVIEW_WIDTH, height, BufferedImage.TYPE_INT_ARGB);
    final Graphics2D g = result.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(
        RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    g.setColor(dark() ? new Color(255, 255, 255, 14) : new Color(0, 0, 0, 12));
    g.fill(new RoundRectangle2D.Float(0, 0, PREVIEW_WIDTH, height, 16, 16));
    try {
      final BufferedImage logo = EngineImageLoader.loadImage("launch_screens", "triplea-logo.png");
      final int logoHeight = height * 2 / 3;
      final int logoWidth = logo.getWidth() * logoHeight / logo.getHeight();
      g.drawImage(
          logo,
          (PREVIEW_WIDTH - logoWidth) / 2,
          (height - logoHeight) / 2,
          logoWidth,
          logoHeight,
          null);
    } catch (final RuntimeException missingAsset) {
      // the box alone
    }
    g.dispose();
    return result;
  }

  /** A label that can get narrower than its text when the panel does; it then ends in "...". */
  private static final class ShrinkingLabel extends JLabel {
    private static final long serialVersionUID = -2786322411235245213L;

    ShrinkingLabel(final String text) {
      super(text);
    }

    @Override
    public Dimension getMinimumSize() {
      return new Dimension(0, getPreferredSize().height);
    }
  }

  /**
   * The map preview: as large as its image where there is room, scaled down where the panel is
   * lower, and left out where it would only be a strip.
   */
  private static final class MapPreview extends JComponent {
    private static final long serialVersionUID = 4212516712245911452L;
    private static final int MIN_SHOWN_HEIGHT = 60;

    @Nullable private transient BufferedImage image;

    void show(final BufferedImage image) {
      this.image = image;
      revalidate();
      repaint();
    }

    @Override
    public Dimension getPreferredSize() {
      return new Dimension(
          PREVIEW_WIDTH, image == null ? PREVIEW_WIDTH * 9 / 16 : image.getHeight());
    }

    @Override
    public Dimension getMinimumSize() {
      return new Dimension(0, 0);
    }

    @Override
    protected void paintComponent(final Graphics g) {
      if (image == null) {
        return;
      }
      final double scale =
          Math.min(
              1.0,
              Math.min(
                  (double) getWidth() / image.getWidth(),
                  (double) getHeight() / image.getHeight()));
      final int width = (int) Math.round(image.getWidth() * scale);
      final int height = (int) Math.round(image.getHeight() * scale);
      if (height < MIN_SHOWN_HEIGHT) {
        return;
      }
      final Graphics2D g2 = (Graphics2D) g.create();
      g2.setRenderingHint(
          RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
      g2.drawImage(image, 0, 0, width, height, null);
      g2.dispose();
    }
  }

  private void setOriginalPropertiesMap(final GameData data) {
    originalPropertiesMap.clear();
    if (data != null) {
      for (final IEditableProperty<?> property : data.getProperties().getEditableProperties()) {
        originalPropertiesMap.put(property.getName(), property.getValue());
      }
    }
  }

  private void selectGameOptions() {
    // backup current game properties before showing dialog
    final Map<String, Object> currentPropertiesMap = new HashMap<>();
    for (final IEditableProperty<?> property :
        model.getGameData().getProperties().getEditableProperties()) {
      currentPropertiesMap.put(property.getName(), property.getValue());
    }
    final PropertiesUi panel = new PropertiesUi(model.getGameData().getProperties(), true);
    final JScrollPane scroll = new JScrollPane(panel);
    scroll.setBorder(null);
    scroll.getViewport().setBorder(null);
    final JOptionPane pane = new JOptionPane(scroll, JOptionPane.PLAIN_MESSAGE);
    final String ok = Texts.t("OK");
    final String cancel = Texts.t("Cancel");
    final String makeDefault = Texts.t("Make Default");
    final String reset = Texts.t("Reset");
    pane.setOptions(new Object[] {ok, makeDefault, reset, cancel});
    final JDialog window =
        pane.createDialog(JOptionPane.getFrameForComponent(this), Texts.t("Game Options"));
    window.setVisible(true);
    final Object buttonPressed = pane.getValue();
    if (buttonPressed == null || buttonPressed.equals(cancel)) {
      // restore properties, if cancel was pressed, or window was closed
      for (final IEditableProperty<?> property :
          model.getGameData().getProperties().getEditableProperties()) {
        property.validateAndSet(currentPropertiesMap.get(property.getName()));
      }
    } else if (buttonPressed.equals(reset)) {
      if (!originalPropertiesMap.isEmpty()) {
        // restore properties, if cancel was pressed, or window was closed
        for (final IEditableProperty<?> property :
            model.getGameData().getProperties().getEditableProperties()) {
          property.validateAndSet(originalPropertiesMap.get(property.getName()));
        }
        selectGameOptions();
      }
    } else if (buttonPressed.equals(makeDefault)) {
      gamePropertiesCache.cacheGameProperties(model.getGameData());
    }
  }

  private void updateGameData() {
    SwingAction.invokeNowOrLater(
        () -> {
          nameText.setText(model.getGameName());
          detailsText.setText(details());
          updatePreview();

          final boolean canSelectGameData = canSelectLocalGameData();
          final boolean canChangeHostBotGameData = canChangeHostBotGameData();
          loadSavedGame.setEnabled(canSelectGameData || canChangeHostBotGameData);
          loadNewGame.setEnabled(canSelectGameData || canChangeHostBotGameData);
          // Disable game options if there are none.
          mapOptions.setEnabled(
              canChangeHostBotGameData
                  || (canSelectGameData
                      && model.getGameData() != null
                      && !model.getGameData().getProperties().getEditableProperties().isEmpty()));
        });
  }

  private boolean canSelectLocalGameData() {
    return model != null && model.isCanSelect();
  }

  private boolean canChangeHostBotGameData() {
    return model != null && model.isHostIsHeadlessBot();
  }

  @Override
  public void update(final Observable o, final Object arg) {
    updateGameData();
  }

  private void selectSavedGameFile() {
    GameFileSelector.builder()
        .fileDoesNotExistAction(
            file ->
                DialogBuilder.builder()
                    .parent(this)
                    .title(Texts.t("Save Game File Not Found"))
                    .errorMessage(Texts.t("File does not exist: {0}", file.toAbsolutePath()))
                    .showDialog())
        .build()
        .selectGameFile(JOptionPane.getFrameForComponent(this))
        .ifPresent(this::loadSaveFile);
  }

  public void loadSaveFile(final Path file) {
    TaskRunner.builder()
        .waitDialogTitle(Texts.t("Loading Save Game"))
        .exceptionHandler(
            e ->
                SwingComponents.showDialogWithLinks(
                    DialogWithLinksParams.builder()
                        .title(Texts.t("Failed To Load Save Game"))
                        .dialogType(DialogWithLinksTypes.ERROR)
                        .dialogText(
                            String.format(
                                Texts.t(
                                    "<html>Error: %s<br/><br/>"
                                        + "If this is not expected, please "
                                        + "file a <a href=%s>bug report</a><br/>"
                                        + "and attach the error message above and the "
                                        + "save game you are trying to load."),
                                e.getMessage(),
                                UrlConstants.GITHUB_ISSUES))
                        .build()))
        .build()
        .run(
            () -> {
              if (model.loadSave(file)) {
                setOriginalPropertiesMap(model.getGameData());
              }
            });
  }

  private void selectGameFile() {
    try {
      final InstalledMapsListing installedMapsListing =
          BackgroundTaskRunner.runInBackgroundAndReturn(
              Texts.t("Loading all available games..."), InstalledMapsListing::parseMapFiles);

      GameChooser.chooseGame(
          JOptionPane.getFrameForComponent(this),
          installedMapsListing,
          model.getGameName(),
          this::gameSelected);
    } catch (final InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  public void gameSelected(final Path gameFile) {
    BackgroundTaskRunner.runInBackground(
        Texts.t("Loading map..."),
        () -> {
          if (model.loadMap(gameFile)) {
            setOriginalPropertiesMap(model.getGameData());
            // only for new games, not saved games, we set the default options, and set them only
            // once (the first time it is loaded)
            gamePropertiesCache.loadCachedGamePropertiesInto(model.getGameData());
          }
        });
  }
}
