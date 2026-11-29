package games.strategy.engine.random;

import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Optional;
import javax.annotation.Nullable;

/**
 * A camera that looks at real dice on the table and reports the pips it recognizes. Used by {@link
 * CameraDiceRandomSource} so players can roll physical dice instead of letting the computer roll.
 */
public interface DiceCamera {
  /** Starts (or switches to) the camera with the given zero-based index and begins detecting. */
  void start(int cameraIndex);

  /** Stops detecting; the camera may stay open so the next roll starts quickly. */
  void pause();

  /** The most recent detection result, empty until the first frame has been analyzed. */
  Optional<Snapshot> latest();

  /**
   * One analyzed camera frame.
   *
   * @param dice recognized face values, ordered row by row from the top left
   * @param stable true if the same dice were recognized over several frames (dice lie still)
   * @param frame the camera image with the recognized dice marked, if available
   * @param error a message to show instead of an image, if the camera is not usable
   */
  record Snapshot(
      List<Integer> dice, boolean stable, @Nullable BufferedImage frame, @Nullable String error) {
    public static Snapshot error(final String message) {
      return new Snapshot(List.of(), false, null, message);
    }
  }
}
