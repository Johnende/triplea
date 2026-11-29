package games.strategy.engine.framework.ui;

import games.strategy.triplea.settings.ClientSetting;
import java.awt.Frame;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import javax.swing.AbstractAction;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.KeyStroke;
import lombok.experimental.UtilityClass;

/**
 * Borderless full screen for the TripleA windows: the window covers the whole monitor it is on,
 * without title bar and taskbar. F11 switches it on and off; the choice is remembered in {@link
 * ClientSetting#fullScreen}. Unlike exclusive full screen mode, dialogs keep working normally.
 */
@UtilityClass
public class FullScreen {
  private static final String ACTION_KEY = "toggleFullScreen";
  private static final String NORMAL_BOUNDS = "FullScreen.normalBounds";
  private static final String NORMAL_STATE = "FullScreen.normalState";

  /**
   * Binds F11 and, if full screen is switched on, makes the (not yet visible) frame full screen.
   */
  public static void install(final JFrame frame) {
    frame
        .getRootPane()
        .getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
        .put(KeyStroke.getKeyStroke(KeyEvent.VK_F11, 0), ACTION_KEY);
    frame
        .getRootPane()
        .getActionMap()
        .put(
            ACTION_KEY,
            new AbstractAction() {
              private static final long serialVersionUID = 1L;

              @Override
              public void actionPerformed(final java.awt.event.ActionEvent e) {
                toggle(frame);
              }
            });
    // The title bar can only be removed while the frame is not displayable (before pack() or
    // setVisible()). Disposing here instead would make TripleA quit: no window would be open.
    if (ClientSetting.fullScreen.getValueOrThrow() && !frame.isDisplayable()) {
      frame.getRootPane().putClientProperty(NORMAL_STATE, Frame.MAXIMIZED_BOTH);
      frame.setUndecorated(true);
      // callers may still pack or resize the frame, so cover the screen once it is shown
      frame.addWindowListener(
          new WindowAdapter() {
            @Override
            public void windowOpened(final WindowEvent e) {
              frame.removeWindowListener(this);
              if (isFullScreen(frame)) {
                frame.setExtendedState(Frame.NORMAL);
                frame.setBounds(screenBounds(frame));
              }
            }
          });
    }
  }

  /** Switches the frame between full screen and a normal window and remembers the choice. */
  public static void toggle(final JFrame frame) {
    final boolean toFullScreen = !isFullScreen(frame);
    final boolean visible = frame.isVisible();
    // the title bar can only be removed or added while the window is not displayable
    frame.dispose();
    if (toFullScreen) {
      enter(frame);
    } else {
      leave(frame);
    }
    frame.setVisible(visible);
    ClientSetting.fullScreen.setValueAndFlush(toFullScreen);
  }

  public static boolean isFullScreen(final JFrame frame) {
    return frame.isUndecorated();
  }

  /**
   * Only called by {@link #toggle} while the frame is visible: the WINDOW_CLOSED event of its
   * dispose() is handled after the frame is visible again, so nobody takes it for a closed game.
   */
  private static void enter(final JFrame frame) {
    frame.getRootPane().putClientProperty(NORMAL_BOUNDS, frame.getBounds());
    frame.getRootPane().putClientProperty(NORMAL_STATE, frame.getExtendedState());
    frame.setUndecorated(true);
    frame.setExtendedState(Frame.NORMAL);
    frame.setBounds(screenBounds(frame));
  }

  private static void leave(final JFrame frame) {
    frame.setUndecorated(false);
    final Object bounds = frame.getRootPane().getClientProperty(NORMAL_BOUNDS);
    final Rectangle screen = screenBounds(frame);
    if (bounds instanceof Rectangle normal && !normal.equals(screen)) {
      frame.setBounds(normal);
    } else {
      frame.setBounds(
          screen.x + screen.width / 8,
          screen.y + screen.height / 8,
          screen.width * 3 / 4,
          screen.height * 3 / 4);
    }
    final Object state = frame.getRootPane().getClientProperty(NORMAL_STATE);
    frame.setExtendedState(state instanceof Integer s ? s : Frame.NORMAL);
  }

  private static Rectangle screenBounds(final JFrame frame) {
    final GraphicsConfiguration config =
        frame.getGraphicsConfiguration() != null
            ? frame.getGraphicsConfiguration()
            : GraphicsEnvironment.getLocalGraphicsEnvironment()
                .getDefaultScreenDevice()
                .getDefaultConfiguration();
    return config.getBounds();
  }
}
