package games.strategy.engine.framework.startup.ui;

import games.strategy.engine.framework.I18nEngineFramework;
import games.strategy.engine.framework.startup.launcher.ILauncher;
import games.strategy.triplea.EngineImageLoader;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Image;
import java.awt.Insets;
import java.awt.LinearGradientPaint;
import java.awt.MultipleGradientPaint;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.font.TextAttribute;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import javax.annotation.Nullable;
import javax.swing.Action;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import org.triplea.config.product.ProductVersionReader;

/**
 * A screen of navigation entries that leads to other screens, laid out like the title screen of a
 * game: a backdrop made from one of the installed maps, the logo and a left-aligned column of
 * entries of equal width, large {@code primary} ones, then smaller {@code secondary} ones and last
 * the back and quit entries. It never starts a game, so the main panel shows neither the game
 * selector nor its own button bar alongside it.
 */
public abstract class MenuPanel extends SetupPanel {
  private static final long serialVersionUID = -2349834562085738722L;

  // sizes relative to the height of the window, so the menu looks the same on every screen
  private static final float PRIMARY_TEXT_HEIGHT = 0.032f;
  private static final float SECONDARY_TEXT_HEIGHT = 0.0175f;
  private static final float LOGO_HEIGHT = 0.2f;
  private static final float ENTRY_WIDTH = 0.3f;
  private static final float SECTION_GAP = 0.022f;
  private static final float PRIMARY_LETTER_SPACING = 0.06f;
  private static final int LAST_ROW = 1000;

  private static final int FADE_IN_MILLIS = 700;
  private static final Color VERSION_TEXT = new Color(0x7D, 0x86, 0x93);
  private static final Color SHADE = MenuBackground.BASE;

  private final JPanel column = new JPanel(new GridBagLayout());
  private final GridBagLayout layout = new GridBagLayout();
  private final JLabel logo = new JLabel();
  private final Image logoImage = EngineImageLoader.loadImage("launch_screens", "triplea-logo.png");
  private final Box.Filler entryWidth =
      new Box.Filler(new Dimension(), new Dimension(), new Dimension());
  private final List<JButton> primaryButtons;
  private final List<JButton> secondaryButtons = new ArrayList<>();
  private final List<JButton> navigationButtons = new ArrayList<>();
  private final List<JComponent> navigationEntries = new ArrayList<>();
  @Nullable private JComponent firstSecondaryEntry;
  private final int navigationRow;
  private int sizedForHeight = -1;
  private int leftInset = -1;

  @Nullable private BufferedImage backdrop;
  @Nullable private BufferedImage scaledBackdrop;
  private float backdropOpacity;

  protected MenuPanel(final List<JButton> primary, final List<JButton> secondary) {
    setLayout(layout);
    setOpaque(true);
    setBackground(SHADE);
    column.setOpaque(false);
    primaryButtons = List.copyOf(primary);
    secondaryButtons.addAll(secondary);

    int row = 0;
    logo.setHorizontalAlignment(JLabel.LEFT);
    logo.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 0));
    column.add(logo, entry(row++, 0));
    for (final JButton button : primary) {
      button.setText(button.getText().toUpperCase(Locale.ROOT));
      column.add(LaunchScreenStyle.menuEntry(button, button.getFont()), entry(row++, 0));
    }
    for (final JButton button : secondary) {
      final JComponent entry = LaunchScreenStyle.menuEntry(button, button.getFont());
      if (firstSecondaryEntry == null) {
        firstSecondaryEntry = entry;
      }
      column.add(entry, entry(row++, 0));
    }
    navigationRow = row;
    column.add(entryWidth, entry(LAST_ROW, 0));

    add(column, columnConstraints(0));
    final JLabel version = new JLabel("TripleA " + ProductVersionReader.getCurrentVersion());
    version.setForeground(VERSION_TEXT);
    final GridBagConstraints versionConstraints = fill(GridBagConstraints.SOUTHEAST);
    versionConstraints.insets = new Insets(0, 0, 16, 24);
    add(version, versionConstraints);

    addComponentListener(
        new ComponentAdapter() {
          @Override
          public void componentResized(final ComponentEvent e) {
            scaledBackdrop = null;
            updateLeftInset();
            updateSizes();
          }
        });
    showBackdropWhenReady();
  }

  /**
   * Shows the back entry (if there is somewhere to go back to) and the quit entry at the end of the
   * menu; the main panel hides its own button bar while a menu is shown.
   */
  public void setNavigation(@Nullable final Runnable back, final Runnable quit) {
    navigationEntries.forEach(column::remove);
    navigationEntries.clear();
    navigationButtons.clear();
    if (back != null) {
      navigationButtons.add(navigationButton("startup.MainPanel.btn.Back.Lbl", null, back));
    }
    navigationButtons.add(
        navigationButton(
            "startup.MainPanel.btn.Quit.Lbl", "startup.MainPanel.btn.Quit.Tltp", quit));
    int row = navigationRow;
    for (final JButton button : navigationButtons) {
      final JComponent entry = LaunchScreenStyle.menuEntry(button, button.getFont());
      column.add(entry, entry(row++, 0));
      navigationEntries.add(entry);
    }
    sizedForHeight = -1;
    updateSizes();
    column.revalidate();
    column.repaint();
  }

  private static JButton navigationButton(
      final String labelKey, @Nullable final String toolTipKey, final Runnable action) {
    final JButton button = new JButton(I18nEngineFramework.get().getText(labelKey));
    if (toolTipKey != null) {
      button.setToolTipText(I18nEngineFramework.get().getText(toolTipKey));
    }
    button.addActionListener(e -> action.run());
    return button;
  }

  /** Scales text, logo, gaps and the width of the entries to the height of the window. */
  private void updateSizes() {
    final int height = getHeight();
    if (height <= 0 || height == sizedForHeight) {
      return;
    }
    sizedForHeight = height;
    final float primarySize = clamp(height * PRIMARY_TEXT_HEIGHT, 20, 52);
    final float secondarySize = clamp(height * SECONDARY_TEXT_HEIGHT, 14, 28);
    for (final JButton button : primaryButtons) {
      button.setFont(
          button
              .getFont()
              .deriveFont(primarySize)
              .deriveFont(Map.of(TextAttribute.TRACKING, PRIMARY_LETTER_SPACING)));
    }
    for (final JButton button : secondaryButtons) {
      button.setFont(button.getFont().deriveFont(secondarySize));
    }
    for (final JButton button : navigationButtons) {
      button.setFont(button.getFont().deriveFont(secondarySize));
    }
    final int logoHeight = Math.round(clamp(height * LOGO_HEIGHT, 110, 320));
    logo.setIcon(new ImageIcon(logoImage.getScaledInstance(-1, logoHeight, Image.SCALE_SMOOTH)));
    final int width = Math.round(clamp(height * ENTRY_WIDTH, 300, 520));
    final Dimension size = new Dimension(width, 0);
    entryWidth.changeShape(size, size, size);
    final int gap = Math.round(height * SECTION_GAP);
    final GridBagLayout columnLayout = (GridBagLayout) column.getLayout();
    columnLayout.setConstraints(logo, entry(0, gap));
    if (firstSecondaryEntry != null) {
      columnLayout.setConstraints(firstSecondaryEntry, entry(primaryButtons.size() + 1, gap));
    }
    if (!navigationEntries.isEmpty()) {
      columnLayout.setConstraints(navigationEntries.getFirst(), entry(navigationRow, gap));
    }
    column.revalidate();
  }

  private static float clamp(final float value, final float min, final float max) {
    return Math.max(min, Math.min(max, value));
  }

  /** A row of the menu column, with {@code space} pixels of room to the row before it. */
  private static GridBagConstraints entry(final int row, final int space) {
    final GridBagConstraints constraints = new GridBagConstraints();
    constraints.gridx = 0;
    constraints.gridy = row;
    constraints.anchor = GridBagConstraints.WEST;
    constraints.fill = GridBagConstraints.HORIZONTAL;
    // the logo keeps the gap below itself, every other row above itself
    constraints.insets = row == 0 ? new Insets(0, 0, space, 0) : new Insets(space, 0, 0, 0);
    return constraints;
  }

  private static GridBagConstraints fill(final int anchor) {
    final GridBagConstraints constraints = new GridBagConstraints();
    constraints.gridx = 0;
    constraints.gridy = 0;
    constraints.weightx = 1;
    constraints.weighty = 1;
    constraints.anchor = anchor;
    return constraints;
  }

  private static GridBagConstraints columnConstraints(final int left) {
    final GridBagConstraints constraints = fill(GridBagConstraints.WEST);
    constraints.insets = new Insets(0, left, 0, 0);
    return constraints;
  }

  /** Keeps the menu a little away from the left edge, more on wide screens. */
  private void updateLeftInset() {
    final int inset = Math.max(40, Math.round(getWidth() * 0.07f));
    if (inset != leftInset) {
      leftInset = inset;
      layout.setConstraints(column, columnConstraints(inset));
      revalidate();
    }
  }

  private void showBackdropWhenReady() {
    final boolean alreadyRendered = MenuBackground.image().isDone();
    MenuBackground.image()
        .thenAccept(
            image ->
                SwingUtilities.invokeLater(
                    () -> image.ifPresent(i -> showBackdrop(i, alreadyRendered))));
  }

  private void showBackdrop(final BufferedImage image, final boolean immediately) {
    backdrop = image;
    scaledBackdrop = null;
    if (immediately) {
      backdropOpacity = 1;
      repaint();
      return;
    }
    final long start = System.nanoTime();
    final Timer fade = new Timer(16, null);
    fade.addActionListener(
        e -> {
          backdropOpacity = Math.min(1f, (System.nanoTime() - start) / 1_000_000f / FADE_IN_MILLIS);
          if (backdropOpacity >= 1) {
            fade.stop();
          }
          repaint();
        });
    fade.start();
  }

  @Override
  protected void paintComponent(final Graphics g) {
    final Graphics2D g2 = (Graphics2D) g.create();
    final int width = getWidth();
    final int height = getHeight();
    g2.setColor(SHADE);
    g2.fillRect(0, 0, width, height);
    if (backdrop != null && width > 0 && height > 0) {
      if (scaledBackdrop == null
          || scaledBackdrop.getWidth() != width
          || scaledBackdrop.getHeight() != height) {
        scaledBackdrop = MenuBackground.cover(backdrop, width, height);
      }
      g2.setComposite(AlphaComposite.SrcOver.derive(backdropOpacity));
      g2.drawImage(scaledBackdrop, 0, 0, null);
      g2.setComposite(AlphaComposite.SrcOver);
    }
    paintShade(g2, width, height);
    g2.dispose();
  }

  /** Darkens the side the menu is on, fading out to the right, and the corners. */
  private void paintShade(final Graphics2D g2, final int width, final int height) {
    g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    final float menuEdge = Math.max(1, column.getX() + column.getWidth());
    final float end = Math.max(menuEdge + 1, menuEdge + width * 0.45f);
    g2.setPaint(
        new LinearGradientPaint(
            0,
            0,
            end,
            0,
            new float[] {0, menuEdge / end, 1},
            new Color[] {withAlpha(SHADE, 235), withAlpha(SHADE, 180), withAlpha(SHADE, 40)},
            MultipleGradientPaint.CycleMethod.NO_CYCLE));
    g2.fillRect(0, 0, width, height);
    g2.setPaint(
        new RadialGradientPaint(
            new Point2D.Float(width * 0.62f, height * 0.5f),
            Math.max(width, height) * 0.75f,
            new float[] {0.45f, 1},
            new Color[] {new Color(0, 0, 0, 0), new Color(0, 0, 0, 170)}));
    g2.fillRect(0, 0, width, height);
  }

  private static Color withAlpha(final Color color, final int alpha) {
    return new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha);
  }

  @Override
  public boolean canGameStart() {
    return false;
  }

  @Override
  public List<Action> getUserActions() {
    return List.of();
  }

  @Override
  public void cancel() {
    // nothing to do
  }

  @Override
  public Optional<ILauncher> getLauncher() {
    throw new UnsupportedOperationException();
  }

  @Override
  public void postStartGame() {
    // nothing to do
  }
}
