package games.strategy.engine.random;

import com.google.common.annotations.VisibleForTesting;
import games.strategy.triplea.settings.ClientSetting;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Frame;
import java.awt.GridLayout;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import javax.annotation.Nullable;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.Timer;
import javax.swing.UIManager;
import javax.swing.WindowConstants;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import org.triplea.i18n.Texts;
import org.triplea.java.Interruptibles;
import org.triplea.swing.SwingAction;
import org.triplea.swing.WindowBounds;

/**
 * Random source for local games played with real dice: every roll opens a dialog that shows the
 * camera image, recognizes the thrown dice and lets the player confirm (or correct) the values.
 */
public class CameraDiceRandomSource implements IRandomSource {
  private static final int CAMERA_CHOICES = 5;
  private static final String CAMERA_STARTING = "Starting camera ...";

  private final DiceCamera camera;
  private final IRandomSource fallback = new PlainRandomSource();

  public CameraDiceRandomSource(final DiceCamera camera) {
    this.camera = camera;
  }

  /**
   * Opens the dice dialog. If the engine split the dice into groups ({@link DiceRollGroups}), one
   * dialog per group is shown, strongest group first, like rolling on the board.
   */
  @Override
  public int[] getRandom(final int max, final int count, final String annotation) {
    final List<DiceRollGroups.Group> groups = DiceRollGroups.current(count).orElse(List.of());
    final List<int[]> rolls = new ArrayList<>();
    if (groups.isEmpty()) {
      rolls.add(rollInDialog(new Roll(max, count, annotation, null, 1, 1)));
    }
    for (int i = 0; i < groups.size(); i++) {
      final DiceRollGroups.Group group = groups.get(i);
      rolls.add(
          rollInDialog(new Roll(max, group.count(), annotation, group, i + 1, groups.size())));
    }
    return toZeroBased(rolls.stream().flatMapToInt(IntStream::of).toArray());
  }

  /** What one dialog asks for: {@code count} dice, optionally for one strength group. */
  record Roll(
      int max,
      int count,
      String annotation,
      @Nullable DiceRollGroups.Group group,
      int step,
      int steps) {}

  private int[] rollInDialog(final Roll roll) {
    final Supplier<int[]> action =
        () -> new CameraDiceDialog(PbemDiceRoller.getFocusedFrame(), roll).roll();
    return Interruptibles.awaitResult(() -> SwingAction.invokeAndWaitResult(action))
        .result
        .orElseThrow(() -> new RuntimeException("Dice roll interrupted before completing"));
  }

  /** The pips that hit, e.g. "trifft 1–2". */
  @VisibleForTesting
  static String hitText(final int strength, final int max) {
    if (strength <= 0) {
      return Texts.t("hits never");
    }
    if (strength >= max) {
      return Texts.t("hits always");
    }
    return strength == 1 ? Texts.t("hits 1") : Texts.t("hits 1–{0}", strength);
  }

  @Override
  public int getRandom(final int max, final String annotation) {
    return getRandom(max, 1, annotation)[0];
  }

  /** Dice show 1..max, the engine expects 0..max-1. */
  @VisibleForTesting
  static int[] toZeroBased(final int[] faceValues) {
    return IntStream.of(faceValues).map(value -> value - 1).toArray();
  }

  /**
   * Parses face values typed or collected in the dialog, separated by comma, semicolon or
   * whitespace.
   *
   * @return the values, or empty if any value is not a number between 1 and max
   */
  @VisibleForTesting
  static Optional<List<Integer>> parseFaceValues(final String text, final int max) {
    final List<Integer> values = new ArrayList<>();
    for (final String token : text.trim().split("[,;\\s]+")) {
      if (token.isEmpty()) {
        continue;
      }
      try {
        final int value = Integer.parseInt(token);
        if (value < 1 || value > max) {
          return Optional.empty();
        }
        values.add(value);
      } catch (final NumberFormatException e) {
        return Optional.empty();
      }
    }
    return Optional.of(values);
  }

  private final class CameraDiceDialog extends JDialog {
    private static final long serialVersionUID = 1L;

    private final int max;
    private final int count;
    private final JLabel imageLabel = new JLabel(Texts.t(CAMERA_STARTING), SwingConstants.CENTER);
    private final JLabel detectedLabel = new JLabel(" ");
    private final JLabel progressLabel = new JLabel(" ");
    private final JTextField valuesField = new JTextField(30);
    private final JButton takeButton = new JButton(Texts.t("Take detected"));
    private final JButton okButton = new JButton(Texts.t("OK"));
    private final Timer pollTimer = new Timer(100, e -> poll());
    private List<Integer> detected = List.of();
    private int[] result;

    /** True once the player typed or took over values; then detection no longer overwrites them. */
    private boolean manualValues;

    private boolean settingValues;

    CameraDiceDialog(@Nullable final Frame owner, final Roll roll) {
      super(owner, Texts.t("Real dice"), true);
      this.max = roll.max();
      this.count = roll.count();
      setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);

      final JComboBox<String> cameraChooser =
          new JComboBox<>(
              IntStream.rangeClosed(1, CAMERA_CHOICES)
                  .mapToObj(i -> Texts.t("Camera {0}", i))
                  .toArray(String[]::new));
      cameraChooser.setSelectedIndex(selectedCameraIndex());
      cameraChooser.addActionListener(
          e -> {
            ClientSetting.cameraDiceIndex.setValueAndFlush(cameraChooser.getSelectedIndex());
            imageLabel.setIcon(null);
            imageLabel.setText(Texts.t(CAMERA_STARTING));
            camera.start(cameraChooser.getSelectedIndex());
          });

      final JPanel header = header(roll, cameraChooser);

      imageLabel.setPreferredSize(new Dimension(640, 480));

      final JPanel values = new JPanel(new FlowLayout(FlowLayout.LEFT));
      values.add(new JLabel(Texts.t("Values:")));
      values.add(valuesField);
      values.add(progressLabel);

      final JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
      final JButton randomButton = new JButton(Texts.t("Rest by computer"));
      buttons.add(takeButton);
      buttons.add(randomButton);
      buttons.add(okButton);

      final JPanel bottom = new JPanel(new GridLayout(0, 1));
      bottom.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));
      bottom.add(detectedLabel);
      bottom.add(values);
      bottom.add(buttons);

      getContentPane().setLayout(new BorderLayout());
      getContentPane().add(header, BorderLayout.NORTH);
      getContentPane().add(imageLabel, BorderLayout.CENTER);
      getContentPane().add(bottom, BorderLayout.SOUTH);

      takeButton.addActionListener(e -> takeDetected());
      randomButton.addActionListener(e -> fillRemainingRandomly());
      okButton.addActionListener(e -> finish());
      valuesField.addActionListener(e -> finish());
      valuesField
          .getDocument()
          .addDocumentListener(
              new DocumentListener() {
                @Override
                public void insertUpdate(final DocumentEvent e) {
                  valuesEdited();
                }

                @Override
                public void removeUpdate(final DocumentEvent e) {
                  valuesEdited();
                }

                @Override
                public void changedUpdate(final DocumentEvent e) {
                  valuesEdited();
                }
              });
      updateState();
      pack();
      setLocationRelativeTo(owner);
      WindowBounds.remember(this, "cameraDice");
    }

    /**
     * Big and at a glance: which value hits (e.g. "2" = all units at 2), how many dice and which
     * units. The engine's sentence stays small underneath for context.
     */
    private JPanel header(final Roll roll, final JComboBox<String> cameraChooser) {
      final JPanel header = new JPanel(new BorderLayout(16, 0));
      header.setBorder(BorderFactory.createEmptyBorder(10, 14, 8, 10));

      if (roll.group() != null) {
        final JPanel badge = new JPanel(new BorderLayout());
        badge.setOpaque(false);
        final JLabel strength =
            new JLabel(
                roll.group().strength() > 0 ? String.valueOf(roll.group().strength()) : "–",
                SwingConstants.CENTER);
        strength.setFont(strength.getFont().deriveFont(Font.BOLD, 52f));
        strength.setForeground(accentColor());
        badge.add(strength, BorderLayout.CENTER);
        final JLabel hits =
            new JLabel(hitText(roll.group().strength(), max), SwingConstants.CENTER);
        hits.setForeground(UIManager.getColor("Label.disabledForeground"));
        badge.add(hits, BorderLayout.SOUTH);
        header.add(badge, BorderLayout.WEST);
      }

      final JPanel center = new JPanel();
      center.setLayout(new BoxLayout(center, BoxLayout.Y_AXIS));
      center.setOpaque(false);
      final JLabel dice = new JLabel(Texts.t("{0} dice", count));
      dice.setFont(dice.getFont().deriveFont(Font.BOLD, 30f));
      center.add(dice);
      final JLabel units =
          new JLabel(roll.group() != null ? roll.group().units() : roll.annotation());
      units.setFont(units.getFont().deriveFont(roll.group() != null ? 20f : 14f));
      center.add(units);
      header.add(center, BorderLayout.CENTER);

      final JPanel right = new JPanel();
      right.setLayout(new BoxLayout(right, BoxLayout.Y_AXIS));
      right.setOpaque(false);
      cameraChooser.setAlignmentX(Component.RIGHT_ALIGNMENT);
      right.add(cameraChooser);
      if (roll.steps() > 1) {
        final JLabel step = new JLabel(roll.step() + " / " + roll.steps());
        step.setFont(step.getFont().deriveFont(Font.BOLD, 18f));
        step.setToolTipText(Texts.t("Roll {0} of {1}", roll.step(), roll.steps()));
        step.setAlignmentX(Component.RIGHT_ALIGNMENT);
        right.add(Box.createVerticalStrut(8));
        right.add(step);
      }
      header.add(right, BorderLayout.EAST);

      if (roll.group() != null) {
        final JLabel context = new JLabel(roll.annotation());
        context.setFont(context.getFont().deriveFont(11f));
        context.setForeground(UIManager.getColor("Label.disabledForeground"));
        context.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));
        header.add(context, BorderLayout.SOUTH);
      }
      return header;
    }

    private Color accentColor() {
      final Color accent = UIManager.getColor("Component.accentColor");
      return accent != null ? accent : new Color(0xE9A23B);
    }

    int[] roll() {
      camera.start(selectedCameraIndex());
      pollTimer.start();
      setVisible(true);
      return result;
    }

    private int selectedCameraIndex() {
      return Math.min(ClientSetting.cameraDiceIndex.getValueOrThrow(), CAMERA_CHOICES - 1);
    }

    private List<Integer> enteredValues() {
      return parseFaceValues(valuesField.getText(), max).orElse(List.of());
    }

    private boolean isValidInput() {
      return parseFaceValues(valuesField.getText(), max)
          .map(values -> values.size() == count)
          .orElse(false);
    }

    private void updateState() {
      final Optional<List<Integer>> parsed = parseFaceValues(valuesField.getText(), max);
      progressLabel.setText(
          parsed.map(values -> values.size() + " / " + count).orElse(Texts.t("only 1–{0}", max)));
      okButton.setEnabled(isValidInput());
      takeButton.setEnabled(
          !detected.isEmpty() && parsed.isPresent() && parsed.get().size() < count);
      getRootPane().setDefaultButton(isValidInput() ? okButton : takeButton);
    }

    private void takeDetected() {
      final List<Integer> values = new ArrayList<>(enteredValues());
      final int remaining = count - values.size();
      values.addAll(detected.subList(0, Math.min(remaining, detected.size())));
      setValues(values);
    }

    private void fillRemainingRandomly() {
      final List<Integer> values = new ArrayList<>(enteredValues());
      while (values.size() < count) {
        values.add(fallback.getRandom(max, "fallback") + 1);
      }
      setValues(values);
    }

    private void valuesEdited() {
      if (!settingValues) {
        manualValues = true;
      }
      updateState();
    }

    /**
     * Puts the stable detected dice into the values field, as long as the player did not edit it,
     * so a correct detection only needs OK (or Enter).
     */
    private void autoFillDetected() {
      if (manualValues || detected.isEmpty()) {
        return;
      }
      final List<Integer> values = detected.subList(0, Math.min(count, detected.size()));
      if (!values.equals(enteredValues())) {
        settingValues = true;
        try {
          setValues(values);
        } finally {
          settingValues = false;
        }
        if (isValidInput()) {
          okButton.requestFocusInWindow();
        }
      }
    }

    private void setValues(final List<Integer> values) {
      valuesField.setText(values.stream().map(String::valueOf).collect(Collectors.joining(", ")));
    }

    private void finish() {
      if (!isValidInput()) {
        return;
      }
      result = enteredValues().stream().mapToInt(Integer::intValue).toArray();
      pollTimer.stop();
      camera.pause();
      setVisible(false);
      dispose();
    }

    private void poll() {
      camera.latest().ifPresent(this::show);
    }

    private void show(final DiceCamera.Snapshot snapshot) {
      if (snapshot.error() != null) {
        detected = List.of();
        imageLabel.setIcon(null);
        imageLabel.setText(snapshot.error());
        detectedLabel.setText(Texts.t("Values can also be typed in."));
        updateState();
        return;
      }
      detected = snapshot.stable() ? List.copyOf(snapshot.dice()) : List.of();
      autoFillDetected();
      detectedLabel.setText(
          Texts.t("Detected: {0}", snapshot.dice().isEmpty() ? "-" : snapshot.dice())
              + (snapshot.stable() ? "" : " " + Texts.t("(dice not lying still yet)")));
      if (snapshot.frame() != null) {
        showImage(snapshot.frame());
      }
      updateState();
    }

    private void showImage(final BufferedImage image) {
      final Dimension size = imageLabel.getSize();
      final double scale =
          Math.min(size.getWidth() / image.getWidth(), size.getHeight() / image.getHeight());
      if (scale > 0) {
        imageLabel.setIcon(
            new ImageIcon(
                image.getScaledInstance(
                    (int) (image.getWidth() * scale),
                    (int) (image.getHeight() * scale),
                    Image.SCALE_FAST)));
        imageLabel.setText(null);
      }
    }
  }
}
