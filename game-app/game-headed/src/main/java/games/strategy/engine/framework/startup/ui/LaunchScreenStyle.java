package games.strategy.engine.framework.startup.ui;

import games.strategy.engine.framework.lookandfeel.LookAndFeel;
import java.awt.AWTEvent;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.KeyboardFocusManager;
import java.awt.LayoutManager;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.event.ContainerAdapter;
import java.awt.event.ContainerEvent;
import java.awt.event.ContainerListener;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.font.TextAttribute;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JViewport;
import javax.swing.SwingConstants;
import javax.swing.border.AbstractBorder;
import javax.swing.text.JTextComponent;
import lombok.experimental.UtilityClass;

/**
 * Draws launch-screen buttons as clickable text that lights up when hovered or focused, the way a
 * game's main menu does, instead of as boxed Swing buttons.
 */
@UtilityClass
public class LaunchScreenStyle {
  /** The red of the TripleA logo, brightened to read well on dark and light themes. */
  static final Color HIGHLIGHT = new Color(0xE5, 0x39, 0x35);

  /** Text of main menu entries, light on the dark backdrop. */
  static final Color MENU_TEXT = new Color(0xD3, 0xD8, 0xE0);

  private static final Color MUTED_ON_DARK = new Color(0x8A, 0x93, 0xA0);
  private static final Color MUTED_ON_LIGHT = new Color(0x5F, 0x68, 0x75);
  private static final Color STRONG_ON_DARK = new Color(0xE6, 0xE9, 0xEE);
  private static final Color STRONG_ON_LIGHT = new Color(0x1F, 0x23, 0x29);
  private static final ContainerListener KEEP_ADDED_CHILDREN_TRANSPARENT =
      new ContainerAdapter() {
        @Override
        public void componentAdded(final ContainerEvent e) {
          keepTransparent(e.getChild());
        }
      };

  private static final String STYLED = "LaunchScreenStyle.styled";
  private static final String MENU_ENTRY = "LaunchScreenStyle.menuEntry";
  private static final String CARD_ENTRY = "LaunchScreenStyle.cardEntry";
  private static final String KEYBOARD_FOCUS = "LaunchScreenStyle.keyboardFocus";
  // read and written on the event dispatch thread only
  private static boolean keyboardNavigationTracked;
  private static boolean keyboardNavigation;
  private static final ContainerListener STYLE_ADDED_CHILDREN =
      new ContainerAdapter() {
        @Override
        public void componentAdded(final ContainerEvent e) {
          install(e.getChild());
        }
      };

  /**
   * Styles every plain {@link JButton} under {@code component}, including buttons added later.
   * Subclasses such as the arrow buttons inside combo boxes, spinners and scroll bars keep their
   * look.
   */
  public static void install(final Component component) {
    trackKeyboardNavigation();
    if (component.getClass() == JButton.class) {
      styleAsText((JButton) component);
    }
    if (component instanceof Container container) {
      if (!Arrays.asList(container.getContainerListeners()).contains(STYLE_ADDED_CHILDREN)) {
        container.addContainerListener(STYLE_ADDED_CHILDREN);
      }
      for (final Component child : container.getComponents()) {
        install(child);
      }
    }
  }

  /**
   * A full-width, left-aligned entry of a main menu on the dark photo backdrop: light text, and
   * while highlighted a red bar on the left and a light band fading out to the right, the way the
   * title screens of games do. The colors are fixed, the backdrop is dark in every theme.
   */
  public static JComponent menuEntry(final JButton button, final Font font) {
    return entry(button, font);
  }

  /**
   * Like {@link #menuEntry}, for a card of a setup screen: its colors follow the look and feel, as
   * the card does.
   */
  public static JComponent cardEntry(final JButton button, final Font font) {
    button.putClientProperty(CARD_ENTRY, true);
    return entry(button, font);
  }

  private static JComponent entry(final JButton button, final Font font) {
    styleAsText(button);
    button.putClientProperty(MENU_ENTRY, true);
    button.setFont(font);
    button.setHorizontalAlignment(SwingConstants.LEFT);
    button.setBorder(BorderFactory.createEmptyBorder(7, 22, 7, 28));
    updateHighlight(button);
    return new MenuEntryRow(button);
  }

  /** The main action of a screen, eg Play: a filled red button with white text. */
  public static void styleAsPrimaryButton(final JButton button, final float fontIncrease) {
    button.putClientProperty(STYLED, true);
    button.setFont(
        button.getFont().deriveFont(Font.BOLD, button.getFont().getSize2D() + fontIncrease));
    button.setBackground(HIGHLIGHT);
    button.setForeground(Color.WHITE);
    button.setFocusPainted(false);
    button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    // FlatLaf: rounded, no border, lighter while hovered; other looks and feels ignore it
    button.putClientProperty(
        "FlatLaf.style",
        "arc: 10; borderWidth: 0; focusWidth: 0; innerFocusWidth: 0; margin: 9,34,9,34;"
            + " background: #E53935; foreground: #FFFFFF; hoverBackground: #EF5350;"
            + " pressedBackground: #C62828; disabledBackground: #3A3F47;"
            + " disabledText: #8A93A0");
  }

  /**
   * Whether the setup screens are drawn dark: they follow the look and feel, so the cards, the
   * dimming of the backdrop and the text colors match the rest of the program. The menus are always
   * dark, their backdrop is a dark photo.
   */
  public static boolean isDark() {
    return LookAndFeel.isCurrentLookAndFeelDark();
  }

  /** Secondary text on a setup screen: headings of sections and columns, versions. */
  public static Color mutedText() {
    return isDark() ? MUTED_ON_DARK : MUTED_ON_LIGHT;
  }

  /** Prominent text on a setup screen, eg the names of the players. */
  public static Color strongText() {
    return isDark() ? STRONG_ON_DARK : STRONG_ON_LIGHT;
  }

  /** A small rounded label-like button, eg the alliance of a player, tinted with {@code color}. */
  public static void styleAsChip(final JButton button, final Color color) {
    button.putClientProperty(STYLED, true);
    button.setFocusPainted(false);
    button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    final Color surface = isDark() ? MenuBackground.BASE : Color.WHITE;
    final Color background = blend(color, surface, 0.35f);
    final Color text =
        isDark() ? blend(color, Color.WHITE, 0.25f) : blend(color, Color.BLACK, 0.55f);
    button.setBackground(background);
    button.setForeground(text);
    button.putClientProperty(
        "FlatLaf.style",
        "arc: 999; borderWidth: 0; focusWidth: 0; innerFocusWidth: 0; margin: 3,12,3,12;"
            + " background: "
            + hex(background)
            + "; hoverBackground: "
            + hex(blend(color, surface, 0.5f))
            + "; foreground: "
            + hex(text));
  }

  /** A small, letter-spaced, muted heading above a section of a screen. */
  public static JLabel sectionTitle(final String text) {
    final JLabel title = new JLabel(text.toUpperCase(Locale.ROOT));
    title.setForeground(mutedText());
    final Font font = title.getFont();
    title.setFont(
        font.deriveFont(Font.BOLD, font.getSize2D() - 1)
            .deriveFont(Map.of(TextAttribute.TRACKING, 0.12f)));
    return title;
  }

  /**
   * Lets the backdrop show through {@code component}, also through what is added to it later (some
   * screens rebuild their content, eg when a player joins): panels, scroll panes and viewports of
   * panels stop painting their background. Tables, lists, text fields and combo boxes keep theirs.
   */
  public static void keepTransparent(final Component component) {
    if (component instanceof JTable
        || component instanceof JList
        || component instanceof JTextComponent
        || component instanceof JComboBox
        || component instanceof JSplitPane) {
      return;
    }
    if (component instanceof JPanel panel && !(panel instanceof Card)) {
      panel.setOpaque(false);
    } else if (component instanceof JScrollPane scrollPane) {
      scrollPane.setOpaque(false);
      scrollPane.setBorder(BorderFactory.createEmptyBorder());
    } else if (component instanceof JViewport viewport && viewport.getView() instanceof JPanel) {
      viewport.setOpaque(false);
    }
    if (component instanceof Container container) {
      if (!Arrays.asList(container.getContainerListeners())
          .contains(KEEP_ADDED_CHILDREN_TRANSPARENT)) {
        container.addContainerListener(KEEP_ADDED_CHILDREN_TRANSPARENT);
      }
      for (final Component child : container.getComponents()) {
        keepTransparent(child);
      }
    }
  }

  private static Color blend(final Color from, final Color to, final float amountOfFrom) {
    final float rest = 1 - amountOfFrom;
    return new Color(
        Math.round(from.getRed() * amountOfFrom + to.getRed() * rest),
        Math.round(from.getGreen() * amountOfFrom + to.getGreen() * rest),
        Math.round(from.getBlue() * amountOfFrom + to.getBlue() * rest));
  }

  private static String hex(final Color color) {
    return String.format("#%06X", color.getRGB() & 0xFFFFFF);
  }

  /**
   * A slightly see-through panel with rounded corners that holds a part of a screen above the
   * backdrop, dark or light like the look and feel.
   */
  public static class Card extends JPanel {
    private static final long serialVersionUID = 1683749916327742021L;
    private static final Color FILL_DARK = new Color(0x10, 0x14, 0x1B, 205);
    private static final Color EDGE_DARK = new Color(255, 255, 255, 18);
    private static final Color FILL_LIGHT = new Color(0xFA, 0xFB, 0xFC, 228);
    private static final Color EDGE_LIGHT = new Color(0, 0, 0, 28);
    private static final int ARC = 18;

    private final int padding;
    private boolean decorated = true;

    public Card(final LayoutManager layout, final int padding) {
      super(layout);
      this.padding = padding;
      setOpaque(false);
      setBorder(BorderFactory.createEmptyBorder(padding, padding, padding, padding));
    }

    public boolean isDecorated() {
      return decorated;
    }

    /** Without decoration the card is a plain, see-through container without padding. */
    public void setDecorated(final boolean decorated) {
      this.decorated = decorated;
      final int inset = decorated ? padding : 0;
      setBorder(BorderFactory.createEmptyBorder(inset, inset, inset, inset));
      repaint();
    }

    @Override
    protected void paintComponent(final Graphics g) {
      if (!decorated) {
        return;
      }
      final Graphics2D g2 = (Graphics2D) g.create();
      g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      final boolean dark = isDark();
      g2.setColor(dark ? FILL_DARK : FILL_LIGHT);
      g2.fillRoundRect(0, 0, getWidth(), getHeight(), ARC, ARC);
      g2.setColor(dark ? EDGE_DARK : EDGE_LIGHT);
      g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, ARC, ARC);
      g2.dispose();
    }
  }

  /** Styles a menu entry: enlarged clickable text with markers either side while highlighted. */
  public static void styleAsMenuItem(final JButton button, final float fontIncrease) {
    styleAsText(button);
    button.setFont(button.getFont().deriveFont(button.getFont().getSize2D() + fontIncrease));
    button.setBorder(new HighlightMarkerBorder());
  }

  private static void styleAsText(final JButton button) {
    if (Boolean.TRUE.equals(button.getClientProperty(STYLED))) {
      return;
    }
    button.putClientProperty(STYLED, true);
    button.setContentAreaFilled(false);
    button.setOpaque(false);
    button.setFocusPainted(false);
    button.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
    button.setRolloverEnabled(true);
    button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    button.addChangeListener(e -> updateHighlight(button));
    button.addFocusListener(
        new FocusAdapter() {
          @Override
          public void focusGained(final FocusEvent e) {
            button.putClientProperty(KEYBOARD_FOCUS, keyboardNavigation);
            updateHighlight(button);
          }

          @Override
          public void focusLost(final FocusEvent e) {
            button.putClientProperty(KEYBOARD_FOCUS, false);
            updateHighlight(button);
          }
        });
  }

  /**
   * Tracks whether the user is navigating with Tab. Focus then gets the hover look so they can see
   * the selected entry. Focus Swing moves on its own, eg to the first button of a new screen after
   * a click, does not, or a button would light up for no visible reason.
   */
  private static void trackKeyboardNavigation() {
    if (keyboardNavigationTracked) {
      return;
    }
    keyboardNavigationTracked = true;
    Toolkit.getDefaultToolkit()
        .addAWTEventListener(
            event -> {
              if (event instanceof KeyEvent key
                  && key.getID() == KeyEvent.KEY_PRESSED
                  && key.getKeyCode() == KeyEvent.VK_TAB) {
                keyboardNavigation = true;
              } else if (event.getID() == MouseEvent.MOUSE_PRESSED) {
                keyboardNavigation = false;
                // a click that leaves focus where it is must still drop the focus highlight
                if (KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner()
                        instanceof AbstractButton focused
                    && Boolean.TRUE.equals(focused.getClientProperty(KEYBOARD_FOCUS))) {
                  focused.putClientProperty(KEYBOARD_FOCUS, false);
                  updateHighlight(focused);
                }
              }
            },
            AWTEvent.KEY_EVENT_MASK | AWTEvent.MOUSE_EVENT_MASK);
  }

  private static void updateHighlight(final AbstractButton button) {
    if (Boolean.TRUE.equals(button.getClientProperty(MENU_ENTRY))) {
      if (isOnLightCard(button)) {
        button.setForeground(isHighlighted(button) ? Color.BLACK : STRONG_ON_LIGHT);
      } else {
        button.setForeground(isHighlighted(button) ? Color.WHITE : MENU_TEXT);
      }
      return;
    }
    // null falls back to the look and feel's text color
    button.setForeground(isHighlighted(button) ? HIGHLIGHT : null);
  }

  private static boolean isOnLightCard(final AbstractButton button) {
    return Boolean.TRUE.equals(button.getClientProperty(CARD_ENTRY)) && !isDark();
  }

  private static boolean isHighlighted(final AbstractButton button) {
    return button.isEnabled()
        && (button.getModel().isRollover()
            || Boolean.TRUE.equals(button.getClientProperty(KEYBOARD_FOCUS)));
  }

  /** Holds a menu entry and paints its highlight behind the text. */
  private static final class MenuEntryRow extends JPanel {
    private static final long serialVersionUID = -6630563117454390811L;
    private static final int BAR_WIDTH = 4;
    private static final Color BAND = new Color(255, 255, 255, 40);
    private static final Color BAND_END = new Color(255, 255, 255, 0);
    private static final Color BAND_ON_LIGHT = new Color(0, 0, 0, 22);
    private static final Color BAND_END_ON_LIGHT = new Color(0, 0, 0, 0);

    private final AbstractButton button;

    MenuEntryRow(final AbstractButton button) {
      super(new BorderLayout());
      this.button = button;
      setOpaque(false);
      add(button);
      button.addChangeListener(e -> repaint());
      button.addPropertyChangeListener("foreground", e -> repaint());
    }

    @Override
    protected void paintComponent(final Graphics g) {
      if (!isHighlighted(button)) {
        return;
      }
      final Graphics2D g2 = (Graphics2D) g.create();
      final boolean light = isOnLightCard(button);
      g2.setPaint(
          new GradientPaint(
              0,
              0,
              light ? BAND_ON_LIGHT : BAND,
              getWidth(),
              0,
              light ? BAND_END_ON_LIGHT : BAND_END));
      g2.fillRect(0, 0, getWidth(), getHeight());
      g2.setColor(HIGHLIGHT);
      g2.fillRect(0, 0, BAR_WIDTH, getHeight());
      g2.dispose();
    }
  }

  /** Leaves room either side of the text and draws a small arrow in it while highlighted. */
  private static final class HighlightMarkerBorder extends AbstractBorder {
    private static final long serialVersionUID = 4321098765432109876L;
    private static final int MARKER_SPACE = 28;

    @Override
    public Insets getBorderInsets(final Component c, final Insets insets) {
      insets.set(4, MARKER_SPACE, 4, MARKER_SPACE);
      return insets;
    }

    @Override
    public void paintBorder(
        final Component c,
        final Graphics g,
        final int x,
        final int y,
        final int width,
        final int height) {
      if (!isHighlighted((AbstractButton) c)) {
        return;
      }
      final int size = Math.max(4, c.getFont().getSize() / 3);
      final int midY = y + height / 2;
      final int leftTip = x + MARKER_SPACE - 8;
      final int rightTip = x + width - MARKER_SPACE + 8;
      g.setColor(HIGHLIGHT);
      g.fillPolygon(
          new int[] {leftTip - size, leftTip, leftTip - size},
          new int[] {midY - size, midY, midY + size},
          3);
      g.fillPolygon(
          new int[] {rightTip + size, rightTip, rightTip + size},
          new int[] {midY - size, midY, midY + size},
          3);
    }
  }
}
