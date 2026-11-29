package games.strategy.engine.random;

import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import lombok.experimental.UtilityClass;

/**
 * Tells a random source how the dice of the current request split into groups that are rolled one
 * after another, like on the board (e.g. first the tanks, then the infantry).
 *
 * <p>The engine still asks for all dice in one request, so network and play-by-email games and
 * random sources that do not care keep working exactly as before. Only a random source where a
 * person rolls real dice ({@link CameraDiceRandomSource}) asks for the groups one by one.
 */
@UtilityClass
public class DiceRollGroups {
  private static final ThreadLocal<List<Group>> CURRENT = new ThreadLocal<>();

  /**
   * One group of dice.
   *
   * @param count number of dice in this group
   * @param description what the group is for, e.g. "Wurf 1 von 2: 1× armour – trifft bei 1-3"
   */
  public record Group(int count, String description) {}

  /**
   * Runs {@code roll} (which requests the dice from the random source) with the given groups
   * available to the random source on this thread.
   */
  public static <T> T rollInGroups(final List<Group> groups, final Supplier<T> roll) {
    @Nullable final List<Group> previous = CURRENT.get();
    CURRENT.set(List.copyOf(groups));
    try {
      return roll.get();
    } finally {
      if (previous == null) {
        CURRENT.remove();
      } else {
        CURRENT.set(previous);
      }
    }
  }

  /**
   * The groups of the dice request that is running on this thread, if there are at least two and
   * they add up to {@code diceCount}.
   */
  public static Optional<List<Group>> current(final int diceCount) {
    final List<Group> groups = CURRENT.get();
    if (groups == null
        || groups.size() < 2
        || groups.stream().mapToInt(Group::count).sum() != diceCount) {
      return Optional.empty();
    }
    return Optional.of(groups);
  }
}
