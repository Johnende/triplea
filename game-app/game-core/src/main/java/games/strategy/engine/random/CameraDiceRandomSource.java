package games.strategy.engine.random;

import com.google.common.annotations.VisibleForTesting;
import games.strategy.triplea.settings.ClientSetting;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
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
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.Timer;
import javax.swing.WindowConstants;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import org.triplea.java.Interruptibles;
import org.triplea.swing.SwingAction;

/**
 * Random source for local games played with real dice: every roll opens a dialog that shows the
 * camera image, recognizes the thrown dice and lets the player confirm (or correct) the values.
 */
public class CameraDiceRandomSource implements IRandomSource {
  private static final int CAMERA_CHOICES = 5;
  private static final String CAMERA_STARTING = "Kamera wird gestartet ...";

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
    final List<int[]> rolls =
        DiceRollGroups.current(count)
            .map(
                groups ->
                    groups.stream()
                        .map(
                            group ->
                                rollInDialog(
                                    max, group.count(), withGroup(annotation, group.description())))
                        .toList())
            .orElseGet(() -> List.of(rollInDialog(max, count, annotation)));
    return toZeroBased(rolls.stream().flatMapToInt(IntStream::of).toArray());
  }

  private int[] rollInDialog(final int max, final int count, final String annotation) {
    final Supplier<int[]> action =
        () -> new CameraDiceDialog(PbemDiceRoller.getFocusedFrame(), max, count, annotation).roll();
    return Interruptibles.awaitResult(() -> SwingAction.invokeAndWaitResult(action))
        .result
        .orElseThrow(() -> new RuntimeException("Dice roll interrupted before completing"));
  }

  /** Two lines in the dialog header: the engine's annotation and, in bold, the current group. */
  @VisibleForTesting
  static String withGroup(final String annotation, final String groupDescription) {
    return "<html>"
        + escapeHtml(annotation)
        + "<br><b>"
        + escapeHtml(groupDescription)
        + "</b></html>";
  }

  private static String escapeHtml(final String text) {
    return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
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
    private final JLabel imageLabel = new JLabel(CAMERA_STARTING, SwingConstants.CENTER);
    private final JLabel detectedLabel = new JLabel(" ");
    private final JLabel progressLabel = new JLabel(" ");
    private final JTextField valuesField = new JTextField(30);
    private final JButton takeButton = new JButton("Erkannte übernehmen");
    private final JButton okButton = new JButton("OK");
    private final Timer pollTimer = new Timer(100, e -> poll());
    private List<Integer> detected = List.of();
    private int[] result;

    /** True once the player typed or took over values; then detection no longer overwrites them. */
    private boolean manualValues;

    private boolean settingValues;

    CameraDiceDialog(
        @Nullable final Frame owner, final int max, final int count, final String annotation) {
      super(owner, "Echte Würfel", true);
      this.max = max;
      this.count = count;
      setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);

      final JComboBox<String> cameraChooser =
          new JComboBox<>(
              IntStream.rangeClosed(1, CAMERA_CHOICES)
                  .mapToObj(i -> "Kamera " + i)
                  .toArray(String[]::new));
      cameraChooser.setSelectedIndex(selectedCameraIndex());
      cameraChooser.addActionListener(
          e -> {
            ClientSetting.cameraDiceIndex.setValueAndFlush(cameraChooser.getSelectedIndex());
            imageLabel.setIcon(null);
            imageLabel.setText(CAMERA_STARTING);
            camera.start(cameraChooser.getSelectedIndex());
          });

      final JPanel header = new JPanel(new BorderLayout());
      header.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
      final JPanel texts = new JPanel(new GridLayout(0, 1));
      texts.add(new JLabel(annotation));
      texts.add(new JLabel("Bitte " + count + " Würfel (" + max + " Seiten) werfen."));
      texts.add(progressLabel);
      header.add(texts, BorderLayout.CENTER);
      final JPanel cameraPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
      cameraPanel.add(cameraChooser);
      header.add(cameraPanel, BorderLayout.EAST);

      imageLabel.setPreferredSize(new Dimension(640, 480));

      final JPanel values = new JPanel(new FlowLayout(FlowLayout.LEFT));
      values.add(new JLabel("Werte:"));
      values.add(valuesField);

      final JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
      final JButton randomButton = new JButton("Rest per Computer");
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
          parsed
              .map(values -> "Erfasst: " + values.size() + " / " + count)
              .orElse("Ungültige Eingabe (erlaubt: 1-" + max + ")"));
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
        detectedLabel.setText("Werte können auch eingetippt werden.");
        updateState();
        return;
      }
      detected = snapshot.stable() ? List.copyOf(snapshot.dice()) : List.of();
      autoFillDetected();
      detectedLabel.setText(
          "Erkannt: "
              + (snapshot.dice().isEmpty() ? "-" : snapshot.dice())
              + (snapshot.stable() ? "" : " (Würfel liegen noch nicht still)"));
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
