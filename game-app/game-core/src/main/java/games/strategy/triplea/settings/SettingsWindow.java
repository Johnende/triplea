package games.strategy.triplea.settings;

import com.google.common.base.Preconditions;
import java.awt.Dimension;
import java.awt.Frame;
import java.awt.GridBagConstraints;
import java.awt.Insets;
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import javax.annotation.Nullable;
import javax.swing.Box;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.border.Border;
import org.triplea.i18n.Texts;
import org.triplea.swing.JButtonBuilder;
import org.triplea.swing.JLabelBuilder;
import org.triplea.swing.JScrollPaneBuilder;
import org.triplea.swing.JTextAreaBuilder;
import org.triplea.swing.ScreenShareSize;
import org.triplea.swing.SwingComponents;
import org.triplea.swing.jpanel.JPanelBuilder;
import org.triplea.swing.key.binding.KeyCode;
import org.triplea.swing.key.binding.SwingKeyBinding;

/**
 * UI window with controls to update game settings and preferences. Settings are grouped by type,
 * the window consists of a TabbedPane and in it, we load one tab per non-hidden {@code
 * SettingType}. All data needed to render the settings UI is pulled from the {@code ClientSetting}
 * enum.
 *
 * @see ClientSetting
 */
@SuppressWarnings("ImmutableEnumChecker") // Enum singleton pattern
public enum SettingsWindow {
  INSTANCE;

  /**
   * Width of a setting's description, in widths of the letter m: narrow enough that the widest tab
   * (Testing, with its radio buttons and URI field) fits the window without scrolling sideways.
   */
  private static final int DESCRIPTION_COLUMNS = 30;

  private @Nullable JDialog dialog;
  private @Nullable JTabbedPane tabbedPane;
  private final Map<ClientSettingSwingUiBinding, SelectionComponent<JComponent>>
      selectionComponentsBySetting = new EnumMap<>(ClientSettingSwingUiBinding.class);

  public static void updateLookAndFeel() {
    Optional.ofNullable(INSTANCE.dialog).ifPresent(SwingUtilities::updateComponentTreeUI);
    Optional.ofNullable(INSTANCE.tabbedPane).ifPresent(SwingUtilities::updateComponentTreeUI);
  }

  /** Disposes window and nulls out references. */
  public void close() {
    if (dialog != null) {
      dialog.dispose();
      dialog = null;
    }

    selectionComponentsBySetting.clear();
  }

  /** Opens the settings Swing window. */
  public void open(final Frame owner) {
    Preconditions.checkState(SwingUtilities.isEventDispatchThread());
    if (dialog == null) {
      dialog = new JDialog(owner, Texts.t("Engine Preferences"));
      dialog.setContentPane(newContentPane());
      dialog.setMinimumSize(new Dimension(400, 50));
      dialog.pack();
      // tall enough that the longest settings tab fits without scrolling on common screens
      ScreenShareSize.apply(dialog, 0.5, 0.65);
      dialog.setVisible(true);
      SwingComponents.addWindowClosingListener(dialog, this::close);
      SwingKeyBinding.addKeyBinding(dialog, KeyCode.ESCAPE, this::close);
    } else {
      // window is already visible, bring it to the front
      dialog.toFront();
    }
  }

  private JComponent newContentPane() {
    tabbedPane = SwingComponents.newJTabbedPane(1000, 400);
    Arrays.stream(SettingType.values())
        .forEach(
            settingType ->
                tabbedPane.add(
                    Texts.t(settingType.tabTitle), buildTabPanel(getSettingsByType(settingType))));

    return new JPanelBuilder()
        .border(10)
        .borderLayout()
        .addCenter(tabbedPane)
        .addSouth(buildButtonPanel())
        .build();
  }

  private static List<ClientSettingSwingUiBinding> getSettingsByType(final SettingType type) {
    return Arrays.stream(ClientSettingSwingUiBinding.values())
        .filter(setting -> setting.getType().equals(type))
        .collect(Collectors.toList());
  }

  private JComponent buildTabPanel(final Iterable<ClientSettingSwingUiBinding> settings) {
    final JPanel panel = new JPanelBuilder().border(10).gridBagLayout().build();

    // Hack to ensure scroll panes have a border when using a Substance L&F. The default Substance
    // scroll pane border is
    // invisible, which makes it difficult to visualize the different setting descriptions. Using
    // the text field border
    // provides a satisfactory display. Most non-Substance L&Fs use a {@code null} default text
    // field border, and so the
    // default scroll pane border in those cases is not changed.
    @Nullable final Border descriptionScrollPaneBorder = UIManager.getBorder("TextField.border");

    int row = 0;
    for (final ClientSettingSwingUiBinding setting : settings) {
      final SelectionComponent<JComponent> selectionComponent =
          selectionComponentsBySetting.computeIfAbsent(
              setting, ClientSettingSwingUiBinding::newSelectionComponent);
      final int topInset = (row == 0) ? 0 : 10;
      panel.add(
          JLabelBuilder.builder().text(Texts.t(setting.getTitle())).build(),
          new GridBagConstraints(
              0,
              row,
              1,
              1,
              0.0,
              0.0,
              GridBagConstraints.WEST,
              GridBagConstraints.NONE,
              new Insets(topInset, 0, 0, 0),
              0,
              0));
      panel.add(
          selectionComponent.getUiComponent(),
          new GridBagConstraints(
              1,
              row,
              1,
              1,
              0.0,
              0.0,
              GridBagConstraints.WEST,
              GridBagConstraints.NONE,
              new Insets(topInset, 10, 0, 0),
              0,
              0));
      panel.add(
          new JScrollPaneBuilder(newDescription(Texts.t(setting.getDescription())))
              .border(descriptionScrollPaneBorder)
              .build(),
          new GridBagConstraints(
              2,
              row,
              1,
              1,
              1.0,
              0.0,
              GridBagConstraints.NORTHWEST,
              GridBagConstraints.NONE,
              new Insets(topInset, 10, 0, 0),
              0,
              0));
      ++row;
    }

    // Use some glue having weighty != 0 and all other components having weighty == 0 to ensure all
    // setting components are pushed to the top of the panel rather than being centered
    panel.add(
        Box.createGlue(),
        new GridBagConstraints(
            0,
            row,
            3,
            1,
            1.0,
            1.0,
            GridBagConstraints.CENTER,
            GridBagConstraints.BOTH,
            new Insets(0, 0, 0, 0),
            0,
            0));

    return SwingComponents.newJScrollPane(panel);
  }

  /**
   * The description of a setting, wrapped at a fixed width and exactly as high as the wrapped text,
   * so it is never cut off (translations are often longer than the English text).
   */
  private static JTextArea newDescription(final String text) {
    final JTextArea textArea = JTextAreaBuilder.builder().text(text).readOnly().build();
    // without rows and columns the scroll pane takes the preferred size set below
    textArea.setRows(0);
    textArea.setColumns(0);
    final int width =
        textArea.getFontMetrics(textArea.getFont()).charWidth('m') * DESCRIPTION_COLUMNS;
    // with a size set, the preferred height is the one of the text wrapped at that width
    textArea.setSize(width, Short.MAX_VALUE);
    textArea.setPreferredSize(new Dimension(width, textArea.getPreferredSize().height));
    return textArea;
  }

  private JComponent buildButtonPanel() {
    return new JPanelBuilder()
        .border(20, 0, 0, 0)
        .horizontalAlignmentCenter()
        .boxLayoutHorizontal()
        .addHorizontalGlue()
        .add(new JButtonBuilder().title(Texts.t("Save")).actionListener(this::saveSettings).build())
        .addHorizontalStrut(5)
        .add(new JButtonBuilder().title(Texts.t("Close")).actionListener(this::close).build())
        .addHorizontalStrut(5)
        .add(
            new JButtonBuilder()
                .title(Texts.t("Reset to Saved"))
                .actionListener(this::resetSettings)
                .build())
        .addHorizontalStrut(5)
        .add(
            new JButtonBuilder()
                .title(Texts.t("Reset to Default"))
                .actionListener(this::resetSettingsToDefault)
                .build())
        .addHorizontalGlue()
        .build();
  }

  private void saveSettings() {
    final SaveFunction.SaveResult saveResult =
        SaveFunction.saveSettings(getSelectedSelectionComponents(), ClientSetting::flush);
    JOptionPane.showMessageDialog(
        dialog, saveResult.message, Texts.t("Results"), saveResult.dialogType);
  }

  private void resetSettings() {
    getSelectedSelectionComponents().forEach(SelectionComponent::reset);
  }

  private void resetSettingsToDefault() {
    getSelectedSelectionComponents().forEach(SelectionComponent::resetToDefault);
  }

  private Collection<SelectionComponent<JComponent>> getSelectedSelectionComponents() {
    assert tabbedPane != null;

    final int selectedTabIndex = tabbedPane.getSelectedIndex();
    assert selectedTabIndex != -1 : "you called this method before adding any tabs";
    return getSettingsByType(SettingType.values()[selectedTabIndex]).stream()
        .map(selectionComponentsBySetting::get)
        .collect(Collectors.toList());
  }
}
