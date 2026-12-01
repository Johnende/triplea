package org.triplea.swing;

import com.google.common.annotations.VisibleForTesting;
import java.awt.Dimension;
import java.awt.Frame;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.prefs.Preferences;
import javax.swing.Timer;
import lombok.experimental.UtilityClass;

/**
 * Remembers where a window was and how large, also across runs: the next window with the same name
 * opens there again. A window never opens smaller than its content needs, and bounds that no longer
 * fit a screen (monitor unplugged, other resolution) are moved onto it, or dropped when no screen
 * shows them at all.
 *
 * <p>Usage, after the window is packed and placed as usual: {@code WindowBounds.remember(dialog,
 * "production")}. A window that is shown again and again calls {@link #remember} once and {@link
 * #restore} before each showing.
 */
@UtilityClass
public class WindowBounds {
  private static final String NODE = "windowBounds";

  /** Saves after the window has stopped moving for this long, not on every step of a drag. */
  private static final int SAVE_DELAY_MILLIS = 400;

  /**
   * Places and sizes {@code window} as it was last time (if known) and from now on saves its bounds
   * under {@code name} whenever it is moved, resized or closed.
   */
  public static void remember(final Window window, final String name) {
    restore(window, name);
    final Timer saveLater = new Timer(SAVE_DELAY_MILLIS, e -> save(window, name));
    saveLater.setRepeats(false);
    window.addComponentListener(
        new ComponentAdapter() {
          @Override
          public void componentMoved(final ComponentEvent e) {
            if (window.isShowing()) {
              saveLater.restart();
            }
          }

          @Override
          public void componentResized(final ComponentEvent e) {
            componentMoved(e);
          }

          @Override
          public void componentHidden(final ComponentEvent e) {
            saveLater.stop();
            save(window, name);
          }
        });
    window.addWindowListener(
        new WindowAdapter() {
          @Override
          public void windowClosing(final WindowEvent e) {
            saveLater.stop();
            save(window, name);
          }
        });
  }

  /**
   * Places and sizes {@code window} as it was saved under {@code name}. If nothing is saved yet,
   * the window stays where it is, but shrunk and moved onto the screen: on a small screen (a 720p
   * laptop) a window packed to its content can otherwise reach below the task bar.
   */
  public static void restore(final Window window, final String name) {
    if (GraphicsEnvironment.isHeadless()) {
      return;
    }
    Optional.ofNullable(preferences().get(name, null))
        .flatMap(WindowBounds::parse)
        .or(() -> Optional.of(window.getBounds()))
        .flatMap(saved -> fit(saved, window.getSize(), usableScreens()))
        // unchanged bounds are not set again, which could undo a maximized state
        .filter(bounds -> !bounds.equals(window.getBounds()))
        .ifPresent(window::setBounds);
  }

  private static void save(final Window window, final String name) {
    if (window.getWidth() <= 0 || window.getHeight() <= 0 || isMaximized(window)) {
      return;
    }
    preferences().put(name, format(window.getBounds()));
  }

  private static boolean isMaximized(final Window window) {
    return window instanceof Frame frame
        && (frame.getExtendedState() & Frame.MAXIMIZED_BOTH) == Frame.MAXIMIZED_BOTH;
  }

  private static Preferences preferences() {
    return Preferences.userNodeForPackage(WindowBounds.class).node(NODE);
  }

  /** The screens without task bars and docks. */
  private static List<Rectangle> usableScreens() {
    final List<Rectangle> screens = new ArrayList<>();
    final Toolkit toolkit = Toolkit.getDefaultToolkit();
    for (final GraphicsDevice device :
        GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) {
      final GraphicsConfiguration configuration = device.getDefaultConfiguration();
      final Rectangle bounds = configuration.getBounds();
      final Insets insets = toolkit.getScreenInsets(configuration);
      screens.add(
          new Rectangle(
              bounds.x + insets.left,
              bounds.y + insets.top,
              bounds.width - insets.left - insets.right,
              bounds.height - insets.top - insets.bottom));
    }
    return screens;
  }

  /**
   * Where to put a window saved with {@code saved} bounds: never smaller than {@code current} (what
   * its content needs now), on the screen that shows most of it and shrunk and moved to lie wholly
   * on that screen. Empty if no screen shows any of it.
   */
  @VisibleForTesting
  static Optional<Rectangle> fit(
      final Rectangle saved, final Dimension current, final Collection<Rectangle> screens) {
    final Rectangle wanted =
        new Rectangle(
            saved.x,
            saved.y,
            Math.max(saved.width, current.width),
            Math.max(saved.height, current.height));
    Rectangle best = null;
    long bestArea = 0;
    for (final Rectangle screen : screens) {
      final Rectangle overlap = screen.intersection(wanted);
      final long area = overlap.isEmpty() ? 0 : (long) overlap.width * overlap.height;
      if (area > bestArea) {
        best = screen;
        bestArea = area;
      }
    }
    if (best == null) {
      return Optional.empty();
    }
    final int width = Math.min(wanted.width, best.width);
    final int height = Math.min(wanted.height, best.height);
    final int x = Math.clamp(wanted.x, best.x, best.x + best.width - width);
    final int y = Math.clamp(wanted.y, best.y, best.y + best.height - height);
    return Optional.of(new Rectangle(x, y, width, height));
  }

  @VisibleForTesting
  static String format(final Rectangle bounds) {
    return bounds.x + "," + bounds.y + "," + bounds.width + "," + bounds.height;
  }

  @VisibleForTesting
  static Optional<Rectangle> parse(final String text) {
    final String[] parts = text.split(",");
    if (parts.length != 4) {
      return Optional.empty();
    }
    try {
      final Rectangle bounds =
          new Rectangle(
              Integer.parseInt(parts[0].strip()),
              Integer.parseInt(parts[1].strip()),
              Integer.parseInt(parts[2].strip()),
              Integer.parseInt(parts[3].strip()));
      return bounds.width > 0 && bounds.height > 0 ? Optional.of(bounds) : Optional.empty();
    } catch (final NumberFormatException e) {
      return Optional.empty();
    }
  }
}
