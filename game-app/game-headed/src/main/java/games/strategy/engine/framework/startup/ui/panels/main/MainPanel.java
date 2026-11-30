package games.strategy.engine.framework.startup.ui.panels.main;

import games.strategy.engine.chat.ChatPanel;
import games.strategy.engine.framework.I18nEngineFramework;
import games.strategy.engine.framework.startup.ui.LaunchScreenStyle;
import games.strategy.engine.framework.startup.ui.MenuBackground;
import games.strategy.engine.framework.startup.ui.MenuPanel;
import games.strategy.engine.framework.startup.ui.SetupPanel;
import games.strategy.engine.framework.startup.ui.panels.main.game.selector.GameSelectorPanel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import javax.swing.Action;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import org.triplea.game.chat.ChatModel;
import org.triplea.swing.JButtonBuilder;
import org.triplea.swing.SwingAction;
import org.triplea.swing.jpanel.JPanelBuilder;

/**
 * When the game launches, the MainFrame is loaded which will contain the MainPanel. The contents of
 * the MainPanel are swapped out until a new game has been started (TODO: check if the lobby uses
 * MainPanel at all).
 */
public class MainPanel extends JPanel {
  private static final long serialVersionUID = -5548760379892913464L;
  private static final Dimension initialSize = new Dimension(900, 780);
  private static final float NAVIGATION_FONT_INCREASE = 4;
  private static final int CARD_PADDING = 22;
  private static final int CARD_GAP = 18;
  private static final int MIN_SETUP_CARD_WIDTH = 600;
  private static final int MIN_SELECTOR_HEIGHT = 140;
  private static final int MIN_SELECTOR_WIDTH = 300;
  private static final EmptyBorder SCREEN_MARGIN = new EmptyBorder(24, 28, 0, 28);
  private static final Color BACKDROP_DIMMING_DARK = new Color(0x0E, 0x12, 0x18, 175);
  private static final Color BACKDROP_DIMMING_LIGHT = new Color(0xF2, 0xF4, 0xF7, 200);

  @Nullable private BufferedImage backdrop;
  @Nullable private BufferedImage scaledBackdrop;

  private final JButton playButton =
      new JButtonBuilder()
          .title(I18nEngineFramework.get().getText("startup.MainPanel.btn.Play.Lbl"))
          .toolTip(I18nEngineFramework.get().getText("startup.MainPanel.btn.Play.Tltp"))
          .build();
  private final JButton backButton =
      new JButtonBuilder()
          .title(I18nEngineFramework.get().getText("startup.MainPanel.btn.Back.Lbl"))
          .build();
  private final Supplier<Optional<Runnable>> backAction;
  private final Runnable quitAction;
  private final JPanel buttonsPanel;

  private final JPanel gameSetupPanelHolder = new JPanelBuilder().borderLayout().build();
  private final LaunchScreenStyle.Card selectorCard =
      new LaunchScreenStyle.Card(new BorderLayout(), CARD_PADDING);
  private final FittingView selectorView;
  private final JScrollPane gameSetupPanelScroll;
  private final LaunchScreenStyle.Card setupCard =
      new LaunchScreenStyle.Card(new BorderLayout(), CARD_PADDING);
  private final JPanel mainPanel;
  private final JSplitPane chatSplit;
  private final JPanel chatPanelHolder = new JPanelBuilder().height(62).borderLayout().build();
  private SetupPanel gameSetupPanel;
  private final GameSelectorPanel gameSelectorPanel;

  /**
   * MainPanel is the full contents of the 'mainFrame'. This panel represents the welcome screen and
   * subsequent screens.
   */
  MainPanel(
      final Runnable quitAction,
      final GameSelectorPanel gameSelectorPanel,
      final Consumer<MainPanel> launchAction,
      @Nullable final ChatModel chatModel,
      final Supplier<Optional<Runnable>> backAction) {
    this.gameSelectorPanel = gameSelectorPanel;
    this.backAction = backAction;
    this.quitAction = quitAction;
    playButton.addActionListener(e -> launchAction.accept(this));
    backButton.addActionListener(e -> backAction.get().ifPresent(Runnable::run));

    // shrinks its map preview when a small window leaves the card less height than it wants, and
    // scrolls when even that is not enough
    selectorView = new FittingView(gameSelectorPanel);
    final JScrollPane selectorScroll = growingScrollPane(selectorView);
    selectorScroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
    selectorCard.add(selectorScroll);
    // the game panel indents its rows itself, so its entries can reach to the edge of the card
    selectorCard.setBorder(
        BorderFactory.createEmptyBorder(CARD_PADDING, 0, CARD_PADDING, CARD_PADDING));
    gameSetupPanelHolder.setOpaque(false);
    gameSetupPanelScroll = growingScrollPane(gameSetupPanelHolder);
    setupCard.add(gameSetupPanelScroll);
    chatSplit = new JSplitPane();
    chatSplit.setOrientation(JSplitPane.VERTICAL_SPLIT);
    chatSplit.setResizeWeight(0.8);
    chatSplit.setOneTouchExpandable(false);
    chatSplit.setDividerSize(5);
    chatSplit.setOpaque(false);

    mainPanel = new JPanel(new CardsLayout());
    mainPanel.setOpaque(false);
    mainPanel.add(selectorCard);
    mainPanel.add(setupCard);
    setLayout(new BorderLayout());

    if (chatModel instanceof ChatPanel) {
      addChat((ChatPanel) chatModel);
    } else {
      add(mainPanel, BorderLayout.CENTER);
    }

    final JButton quitButton =
        new JButtonBuilder()
            .title(I18nEngineFramework.get().getText("startup.MainPanel.btn.Quit.Lbl"))
            .toolTip(I18nEngineFramework.get().getText("startup.MainPanel.btn.Quit.Tltp"))
            .actionListener(quitAction)
            .build();
    for (final JButton button : List.of(playButton, backButton, quitButton)) {
      button.setText(button.getText().toUpperCase(Locale.ROOT));
    }
    LaunchScreenStyle.styleAsMenuItem(backButton, NAVIGATION_FONT_INCREASE);
    LaunchScreenStyle.styleAsMenuItem(quitButton, NAVIGATION_FONT_INCREASE);
    LaunchScreenStyle.styleAsPrimaryButton(playButton, NAVIGATION_FONT_INCREASE);
    // back on the left, the main action on the right, the way games lay out their action bar
    final JPanel rightButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 18, 0));
    rightButtons.setOpaque(false);
    rightButtons.add(quitButton);
    rightButtons.add(playButton);
    buttonsPanel = new JPanel(new BorderLayout());
    buttonsPanel.setOpaque(false);
    buttonsPanel.setBorder(new EmptyBorder(16, 28, 20, 28));
    buttonsPanel.add(backButton, BorderLayout.WEST);
    buttonsPanel.add(rightButtons, BorderLayout.EAST);
    add(buttonsPanel, BorderLayout.SOUTH);
    MenuBackground.image()
        .thenAccept(
            image ->
                SwingUtilities.invokeLater(
                    () -> {
                      backdrop = image.orElse(null);
                      scaledBackdrop = null;
                      repaint();
                    }));
    setPreferredSize(initialSize);
    updatePlayButtonState();
    LaunchScreenStyle.install(this);
  }

  /**
   * Lays the two cards out side by side, each as large as its content wants (the setup card at
   * least {@link #MIN_SETUP_CARD_WIDTH} wide) but never larger than there is room, and centers them
   * as a group, a little above the middle, so the backdrop frames them. Where room is short, the
   * game card gives way first, down to {@link #MIN_SELECTOR_WIDTH}; below that the setup card goes
   * below the game card. A menu has no cards and fills the area.
   */
  private final class CardsLayout implements LayoutManager {
    @Override
    public void addLayoutComponent(final String name, final Component component) {
      // the two cards are fields
    }

    @Override
    public void removeLayoutComponent(final Component component) {
      // the two cards are fields
    }

    @Override
    public Dimension preferredLayoutSize(final Container parent) {
      final Dimension selector = selectorCard.getPreferredSize();
      final Dimension setup = setupWanted();
      final Insets insets = parent.getInsets();
      return new Dimension(
          insets.left + selector.width + CARD_GAP + setup.width + insets.right,
          insets.top + Math.max(selector.height, setup.height) + insets.bottom);
    }

    @Override
    public Dimension minimumLayoutSize(final Container parent) {
      return new Dimension(0, 0);
    }

    @Override
    public void layoutContainer(final Container parent) {
      final Insets insets = parent.getInsets();
      final int width = parent.getWidth() - insets.left - insets.right;
      final int height = parent.getHeight() - insets.top - insets.bottom;
      if (!setupCard.isDecorated()) {
        setupCard.setBounds(insets.left, insets.top, width, height);
        return;
      }
      final Dimension setup = setupWanted();
      if (!selectorCard.isVisible()) {
        place(
            setupCard,
            insets,
            width,
            height,
            setupWidth(setup, Math.min(setup.height, height)),
            setup.height);
        return;
      }
      final Dimension selector = selectorCard.getPreferredSize();
      // side by side, if the game card keeps a useful width; it gives way first, its map preview
      // scales down
      final int sideBySideSetupHeight = Math.min(setup.height, height);
      final int sideBySideSetupWidth = setupWidth(setup, sideBySideSetupHeight);
      final int selectorWidth = Math.min(selector.width, width - CARD_GAP - sideBySideSetupWidth);
      if (selectorWidth >= MIN_SELECTOR_WIDTH) {
        final int groupWidth = selectorWidth + CARD_GAP + sideBySideSetupWidth;
        final int groupHeight = Math.min(height, Math.max(selector.height, setup.height));
        final int x = insets.left + (width - groupWidth) / 2;
        final int y = insets.top + (height - groupHeight) / 3;
        placeSelector(x, y, selectorWidth, Math.min(selector.height, height));
        setupCard.setBounds(
            x + selectorWidth + CARD_GAP, y, sideBySideSetupWidth, sideBySideSetupHeight);
      } else {
        // narrow window: one card below the other; the setup card gets the height it wants as
        // long as the game card keeps a little, the game card scrolls if it gets less than it wants
        final int room = Math.max(0, height - CARD_GAP);
        final int setupHeight =
            Math.min(
                setup.height,
                Math.max(room - selector.height, Math.max(room / 2, room - MIN_SELECTOR_HEIGHT)));
        final int selectorHeight = Math.min(selector.height, room - setupHeight);
        final int columnWidth =
            Math.min(width, Math.max(selector.width, setupWidth(setup, setupHeight)));
        final int x = insets.left + (width - columnWidth) / 2;
        placeSelector(x, insets.top, Math.min(width, selector.width), selectorHeight);
        setupCard.setBounds(
            x, insets.top + selectorHeight + CARD_GAP, columnWidth, Math.max(0, setupHeight));
      }
    }

    /** The setup card scrolls when lower than it wants to be; then it needs room for the bar. */
    private int setupWidth(final Dimension wanted, final int height) {
      return height < wanted.height
          ? wanted.width + gameSetupPanelScroll.getVerticalScrollBar().getPreferredSize().width
          : wanted.width;
    }

    private void placeSelector(final int x, final int y, final int width, final int height) {
      final Insets padding = selectorCard.getInsets();
      selectorView.setAvailableHeight(Math.max(0, height - padding.top - padding.bottom));
      selectorCard.setBounds(x, y, width, height);
    }

    private Dimension setupWanted() {
      final Dimension setup = setupCard.getPreferredSize();
      return new Dimension(Math.max(setup.width, MIN_SETUP_CARD_WIDTH), setup.height);
    }

    private void place(
        final Component card,
        final Insets insets,
        final int width,
        final int height,
        final int wantedWidth,
        final int wantedHeight) {
      final int cardWidth = Math.min(width, wantedWidth);
      final int cardHeight = Math.min(height, wantedHeight);
      card.setBounds(
          insets.left + (width - cardWidth) / 2,
          insets.top + (height - cardHeight) / 3,
          cardWidth,
          cardHeight);
    }
  }

  /**
   * Holds a component in a scroll pane and gives it the height the scroll pane has, as long as that
   * is between its minimum and its preferred height: there it lays itself out lower, eg with a
   * smaller picture. Only below its minimum height it scrolls. The height comes from the layout of
   * the cards, which knows it before the scroll pane is laid out.
   */
  private static final class FittingView extends JPanel implements Scrollable {
    private static final long serialVersionUID = 1L;

    private int availableHeight = Integer.MAX_VALUE;

    FittingView(final Component content) {
      super(new BorderLayout());
      setOpaque(false);
      add(content);
    }

    void setAvailableHeight(final int height) {
      availableHeight = height;
    }

    @Override
    public Dimension getPreferredSize() {
      final Dimension wanted = super.getPreferredSize();
      return new Dimension(
          wanted.width,
          Math.max(getMinimumSize().height, Math.min(wanted.height, availableHeight)));
    }

    /** What the scroll pane and its card want to be: the full height of the content. */
    @Override
    public Dimension getPreferredScrollableViewportSize() {
      return super.getPreferredSize();
    }

    @Override
    public int getScrollableUnitIncrement(
        final Rectangle visibleRect, final int orientation, final int direction) {
      return 16;
    }

    @Override
    public int getScrollableBlockIncrement(
        final Rectangle visibleRect, final int orientation, final int direction) {
      return orientation == SwingConstants.VERTICAL ? visibleRect.height : visibleRect.width;
    }

    @Override
    public boolean getScrollableTracksViewportWidth() {
      return true;
    }

    @Override
    public boolean getScrollableTracksViewportHeight() {
      return false;
    }
  }

  /** The menu backdrop, dimmed a lot so the cards and their text stand out. */
  @Override
  protected void paintComponent(final Graphics g) {
    final Graphics2D g2 = (Graphics2D) g.create();
    final int width = getWidth();
    final int height = getHeight();
    g2.setColor(MenuBackground.BASE);
    g2.fillRect(0, 0, width, height);
    if (backdrop != null && width > 0 && height > 0) {
      if (scaledBackdrop == null
          || scaledBackdrop.getWidth() != width
          || scaledBackdrop.getHeight() != height) {
        scaledBackdrop = MenuBackground.cover(backdrop, width, height);
      }
      g2.drawImage(scaledBackdrop, 0, 0, null);
      g2.setColor(LaunchScreenStyle.isDark() ? BACKDROP_DIMMING_DARK : BACKDROP_DIMMING_LIGHT);
      g2.fillRect(0, 0, width, height);
    }
    g2.dispose();
  }

  /**
   * A see-through scroll pane that is no validate root: when its content grows (eg a game with more
   * players is loaded), the card around it has to grow too.
   */
  private static JScrollPane growingScrollPane(final Component view) {
    final JScrollPane scrollPane =
        new JScrollPane(view) {
          private static final long serialVersionUID = 1L;

          @Override
          public boolean isValidateRoot() {
            return false;
          }
        };
    scrollPane.setBorder(BorderFactory.createEmptyBorder());
    scrollPane.setOpaque(false);
    scrollPane.getViewport().setOpaque(false);
    scrollPane.getVerticalScrollBar().setUnitIncrement(16);
    return scrollPane;
  }

  public void loadSaveFile(final Path file) {
    gameSelectorPanel.loadSaveFile(file);
  }

  private void addChat(final Component chatComponent) {
    remove(mainPanel);
    remove(chatSplit);
    chatPanelHolder.removeAll();

    chatPanelHolder.add(chatComponent, BorderLayout.CENTER);
    chatSplit.setTopComponent(mainPanel);
    chatSplit.setBottomComponent(chatPanelHolder);
    add(chatSplit, BorderLayout.CENTER);
  }

  /** This method will 'change' screens, swapping out one setup panel for another. */
  public void setSetupPanel(final SetupPanel panel) {
    if (gameSetupPanel != null) {
      gameSetupPanel.setPanelChangedListener(null);
    }
    gameSetupPanel = panel;
    // Note: The listener on the panel itself only updates widgets and doesn't
    // rebuild the UI components (this method), as that would cause focus to be lost.
    panel.setPanelChangedListener(setupPanel -> updatePlayButtonState());
    updatePlayButtonState();

    final boolean isMenu = panel instanceof MenuPanel;
    selectorCard.setVisible(!isMenu);
    // a menu fills the whole window, every other screen sits on a card above the backdrop
    setupCard.setDecorated(!isMenu);
    mainPanel.setBorder(isMenu ? new EmptyBorder(0, 0, 0, 0) : SCREEN_MARGIN);
    playButton.setVisible(!isMenu);
    backButton.setVisible(backAction.get().isPresent());
    // a menu fills the window and shows back and quit as entries of its own
    buttonsPanel.setVisible(!isMenu);
    if (panel instanceof MenuPanel menu) {
      menu.setNavigation(backAction.get().orElse(null), quitAction);
    }

    gameSetupPanelHolder.removeAll();
    gameSetupPanelHolder.add(panel, BorderLayout.CENTER);
    if (!isMenu) {
      LaunchScreenStyle.keepTransparent(panel);
    }
    final List<Action> actions = gameSetupPanel.getUserActions();
    if (!actions.isEmpty()) {
      final JPanel actionsPanel = new JPanel();
      actionsPanel.setBorder(new EmptyBorder(10, 0, 10, 10));
      actionsPanel.setLayout(new FlowLayout(FlowLayout.RIGHT));
      createUserActionMenu(actionsPanel, actions);
      actionsPanel.setOpaque(false);
      gameSetupPanelHolder.add(actionsPanel, BorderLayout.SOUTH);
    }

    Optional.ofNullable(panel.getChatModel())
        .filter(ChatPanel.class::isInstance)
        .map(ChatPanel.class::cast)
        .ifPresentOrElse(
            this::addChat,
            () -> {
              remove(chatSplit);
              add(mainPanel);
            });

    revalidate();
  }

  private static void createUserActionMenu(final JPanel actionsPanel, final List<Action> actions) {
    // if we need this for something other than network, add a way to set it
    final JButton button =
        new JButton(I18nEngineFramework.get().getText("startup.MainPanel.btn.Network.Lbl"));
    button.addActionListener(
        e -> {
          final JPopupMenu menu = new JPopupMenu();
          for (final Action a : actions) {
            menu.add(a);
          }
          menu.show(button, 0, button.getHeight());
        });
    actionsPanel.add(button);
  }

  public void updatePlayButtonState() {
    SwingAction.invokeNowOrLater(
        () -> playButton.setEnabled(gameSetupPanel != null && gameSetupPanel.canGameStart()));
  }
}
