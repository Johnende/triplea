package games.strategy.triplea.ui;

import games.strategy.ui.Util;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.DefaultListSelectionModel;
import javax.swing.Icon;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import lombok.extern.slf4j.Slf4j;
import org.triplea.i18n.Texts;
import org.triplea.java.Interruptibles;
import org.triplea.java.ThreadRunner;

/**
 * A panel for showing the battle steps in a display. Contains code for walking from the current
 * step, to a given step there is a delay while we walk so that the user can see the steps
 * progression. Users of this class should deactivate it after they are done.
 */
@Slf4j
class BattleStepsPanel extends JPanel {
  private static final long serialVersionUID = 911638924664810435L;
  // if this is the target step, we want to walk to the last step
  private static final String LAST_STEP = "NULL MARKER FOR LAST STEP";
  private final DefaultListModel<String> listModel = new DefaultListModel<>();
  private final JList<String> list = new JList<>(listModel);
  private final MyListSelectionModel listSelectionModel = new MyListSelectionModel();
  // the step we want to reach
  private String targetStep = null;
  // all changes to state should be done while locked on this object.
  // when we reach the target step, or when we want to walk the step cakk notifyAll on this object
  private final Object mutex = new Object();
  private final List<CountDownLatch> waiters = new ArrayList<>();
  private boolean hasWalkThread = false;

  BattleStepsPanel() {
    setLayout(new BorderLayout());
    setOpaque(false);
    add(list, BorderLayout.CENTER);
    // lies on its card
    list.setOpaque(false);
    list.setFocusable(false);
    list.setFont(BattleStyle.stepFont(list.getFont()));
    list.setSelectionModel(listSelectionModel);
    list.setCellRenderer(new StepNameRenderer());
  }

  /**
   * Shows the steps as a timeline: done ones muted with a check, the current one bold with a filled
   * dot, the coming ones with an empty dot. The step names are translated for the display only, the
   * names themselves stay English (they are compared).
   */
  private static final class StepNameRenderer extends DefaultListCellRenderer {
    private static final long serialVersionUID = 1L;
    private static final int ICON_TEXT_GAP = 10;
    private static final int CELL_LEFT = 6;
    private static final int CELL_RIGHT = 10;

    /**
     * The width every step fits into, measured in bold as the current step is: the list measures
     * its cells once, while the current step is another one than later.
     */
    static int cellWidth(final JList<?> list, final List<String> steps) {
      final FontMetrics bold = list.getFontMetrics(list.getFont().deriveFont(Font.BOLD));
      final int widest =
          steps.stream().mapToInt(step -> bold.stringWidth(Texts.message(step))).max().orElse(0);
      return CELL_LEFT + StepMark.SIZE + ICON_TEXT_GAP + widest + CELL_RIGHT + 4;
    }

    @Override
    public Component getListCellRendererComponent(
        final JList<?> list,
        final Object value,
        final int index,
        final boolean isSelected,
        final boolean cellHasFocus) {
      // step names are built by the game logic, eg "Germans notify casualties"
      final Object shown = value instanceof String step ? Texts.message(step) : value;
      // not the selection colors of the look and feel: the accent dot must stand out on the row
      super.getListCellRendererComponent(list, shown, index, false, false);
      final int current = list.getSelectedIndex();
      final StepState state =
          index < current
              ? StepState.DONE
              : index == current ? StepState.CURRENT : StepState.COMING;
      setIcon(new StepMark(state));
      setIconTextGap(ICON_TEXT_GAP);
      setBorder(BorderFactory.createEmptyBorder(5, CELL_LEFT, 5, CELL_RIGHT));
      setFont(list.getFont().deriveFont(state == StepState.CURRENT ? Font.BOLD : Font.PLAIN));
      setOpaque(state == StepState.CURRENT);
      setBackground(BattleStyle.currentStep());
      if (state == StepState.DONE) {
        setForeground(BattleStyle.muted());
      }
      return this;
    }
  }

  private enum StepState {
    DONE,
    CURRENT,
    COMING
  }

  /** The mark of a step on the timeline. */
  private record StepMark(StepState state) implements Icon {
    private static final int SIZE = 12;

    @Override
    public void paintIcon(final Component c, final Graphics g, final int x, final int y) {
      final Graphics2D g2 = (Graphics2D) g.create();
      g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g2.translate(x, y);
      g2.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
      switch (state) {
        case DONE -> {
          g2.setColor(BattleStyle.muted());
          g2.drawPolyline(new int[] {2, 5, 10}, new int[] {6, 9, 3}, 3);
        }
        case CURRENT -> {
          g2.setColor(accent());
          g2.fillOval(1, 1, SIZE - 2, SIZE - 2);
        }
        case COMING -> {
          g2.setColor(BattleStyle.muted());
          g2.drawOval(2, 2, SIZE - 4, SIZE - 4);
        }
      }
      g2.dispose();
    }

    private static Color accent() {
      final Color accent = UIManager.getColor("Component.accentColor");
      return accent != null ? accent : BattleStyle.hit();
    }

    @Override
    public int getIconWidth() {
      return SIZE;
    }

    @Override
    public int getIconHeight() {
      return SIZE;
    }
  }

  void wakeAll() {
    synchronized (mutex) {
      for (final CountDownLatch l : waiters) {
        l.countDown();
      }
      waiters.clear();
    }
  }

  /** Set the steps given, setting the selected step to the first step. */
  void listBattle(final List<String> steps) {
    Util.ensureOnEventDispatchThread();
    synchronized (mutex) {
      listModel.removeAllElements();
      list.setFixedCellWidth(StepNameRenderer.cellWidth(list, steps));
      steps.forEach(listModel::addElement);
      listSelectionModel.hiddenSetSelectionInterval(0);
      if (!steps.contains(targetStep)) {
        targetStep = null;
      }
    }
    validate();
  }

  private void clearTargetStep() {
    synchronized (mutex) {
      targetStep = null;
    }
    wakeAll();
  }

  private boolean doneWalkingSteps() {
    synchronized (mutex) {
      // not looking for anything
      if (targetStep == null) {
        return true;
      }
      // we cant find it, something is wrong
      if (!targetStep.equals(LAST_STEP) && listModel.lastIndexOf(targetStep) == -1) {
        log.error("Step not found: " + targetStep + " in: " + listModel);
        clearTargetStep();
        return true;
      }
      // at end, we are done
      if (targetStep.equals(LAST_STEP) && list.getSelectedIndex() == listModel.getSize() - 1) {
        return true;
      }
      // we found it, we are done
      if (targetStep.equals(list.getSelectedValue())) {
        return true;
      }
    }
    return false;
  }

  /** Walks through and pause at each list item until we find our target. */
  private void walkStep() {
    Util.ensureOnEventDispatchThread();
    if (doneWalkingSteps()) {
      wakeAll();
      return;
    }
    int index = list.getSelectedIndex() + 1;
    if (index >= list.getModel().getSize()) {
      index = 0;
    }
    listSelectionModel.hiddenSetSelectionInterval(index);
    waitThenWalk();
  }

  private void waitThenWalk() {
    ThreadRunner.runInNewThread(
        () -> {
          synchronized (mutex) {
            if (hasWalkThread) {
              return;
            }
            hasWalkThread = true;
          }
          try {
            if (Interruptibles.sleep(330)) {
              SwingUtilities.invokeLater(this::walkStep);
            }
          } finally {
            synchronized (mutex) {
              hasWalkThread = false;
            }
          }
        });
  }

  /**
   * This method blocks until the last step is reached, unless this method is called from the swing
   * event thread.
   */
  void walkToLastStep() {
    synchronized (mutex) {
      targetStep = LAST_STEP;
    }
    goToTarget();
  }

  /**
   * Set the target step for this panel. This method returns immediately, and must be called from
   * the swing event thread.
   */
  public void setStep(final String step) {
    synchronized (mutex) {
      if (listModel.indexOf(step) != -1) {
        targetStep = step;
      } else {
        log.warn("Could not find step name: " + step);
      }
    }
    goToTarget();
  }

  private void goToTarget() {
    Util.ensureOnEventDispatchThread();
    waitThenWalk();
  }

  /**
   * Doesn't allow the user to change the selection, must be done through
   * hiddenSetSelectionInterval.
   */
  private static final class MyListSelectionModel extends DefaultListSelectionModel {
    private static final long serialVersionUID = -4359950441657840015L;

    @Override
    public void setSelectionInterval(final int index0, final int index1) {}

    void hiddenSetSelectionInterval(final int index) {
      super.setSelectionInterval(index, index);
    }
  }
}
