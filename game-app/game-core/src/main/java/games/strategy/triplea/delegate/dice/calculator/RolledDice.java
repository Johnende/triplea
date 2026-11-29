package games.strategy.triplea.delegate.dice.calculator;

import static com.google.common.base.Preconditions.checkState;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.collect.Queues;
import com.google.common.primitives.Ints;
import games.strategy.engine.data.GamePlayer;
import games.strategy.engine.random.DiceRollGroups;
import games.strategy.engine.random.IRandomStats;
import games.strategy.triplea.delegate.DiceRoll;
import games.strategy.triplea.delegate.Die;
import games.strategy.triplea.delegate.power.calculator.TotalPowerAndTotalRolls;
import games.strategy.triplea.delegate.power.calculator.UnitPowerStrengthAndRolls;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import lombok.experimental.UtilityClass;

/**
 * Calculates the hits using rolled dice
 *
 * <p>Each firing unit can roll 1 or more dice and the result of the dice is compared to the
 * strength of the unit. If the die is less than the strength, then a hit occurred.
 *
 * <p>The dice are assigned strongest unit first and the request carries {@link DiceRollGroups}: one
 * group per strength (e.g. tanks at 3, then units at 2, then infantry at 1). A random source with
 * real dice rolls them group by group like on the board, so it is clear which die belongs to which
 * unit; all other random sources roll everything at once as before.
 */
@UtilityClass
public class RolledDice {

  public static DiceRoll calculate(
      final TotalPowerAndTotalRolls totalPowerAndTotalRolls,
      final GamePlayer player,
      final RandomDiceGenerator diceGenerator,
      final String annotation) {

    final int rollCount = totalPowerAndTotalRolls.calculateTotalRolls();
    if (rollCount == 0) {
      return new DiceRoll(List.of(), 0, 0, player.getName());
    }

    final int diceSides = totalPowerAndTotalRolls.getDiceSides();
    final List<UnitPowerStrengthAndRolls> activeUnits =
        totalPowerAndTotalRolls.getActiveUnits().stream()
            .sorted(Comparator.comparingInt(UnitPowerStrengthAndRolls::getStrength).reversed())
            .toList();
    final int[] random =
        DiceRollGroups.rollInGroups(
            strengthGroups(activeUnits, rollCount, diceSides),
            () ->
                diceGenerator.apply(
                    diceSides, rollCount, player, IRandomStats.DiceType.COMBAT, annotation));
    checkState(
        random.length == rollCount,
        "Random dice source returned %s dice, expected %s",
        random.length,
        rollCount);
    final List<Die> dice = getDiceHits(random, activeUnits);
    final int hitCount =
        (int) dice.stream().filter(die -> die.getType() == Die.DieType.HIT).count();

    final int totalPower = totalPowerAndTotalRolls.calculateTotalPower();
    final double expectedHits = ((double) totalPower) / diceSides;

    return new DiceRoll(dice, hitCount, expectedHits, player.getName());
  }

  /**
   * Splits the dice into one group per strength, in the order of {@code sortedUnits}. Empty if
   * there is only one group or the rolls of the units do not add up to the total (special cases):
   * then all dice are rolled at once.
   *
   * @param sortedUnits active units, strongest first
   */
  private static List<DiceRollGroups.Group> strengthGroups(
      final List<UnitPowerStrengthAndRolls> sortedUnits, final int rollCount, final int diceSides) {
    final Map<Integer, List<UnitPowerStrengthAndRolls>> byStrength =
        sortedUnits.stream()
            .filter(unit -> unit.getRolls() > 0)
            .collect(
                Collectors.groupingBy(
                    UnitPowerStrengthAndRolls::getStrength,
                    LinkedHashMap::new,
                    Collectors.toList()));
    final int groupedRolls =
        byStrength.values().stream()
            .flatMap(List::stream)
            .mapToInt(UnitPowerStrengthAndRolls::getRolls)
            .sum();
    if (byStrength.size() <= 1 || groupedRolls != rollCount) {
      return List.of();
    }

    final List<DiceRollGroups.Group> groups = new ArrayList<>();
    for (final Map.Entry<Integer, List<UnitPowerStrengthAndRolls>> group : byStrength.entrySet()) {
      groups.add(
          new DiceRollGroups.Group(
              group.getValue().stream().mapToInt(UnitPowerStrengthAndRolls::getRolls).sum(),
              "Wurf "
                  + (groups.size() + 1)
                  + " von "
                  + byStrength.size()
                  + ": "
                  + countUnitsByType(group.getValue())
                  + " – "
                  + describeHit(group.getKey(), diceSides)));
    }
    return groups;
  }

  /** E.g. "2× infantry, 1× artillery". */
  private static String countUnitsByType(final Collection<UnitPowerStrengthAndRolls> units) {
    return units.stream()
        .collect(
            Collectors.groupingBy(
                unit -> unit.getUnit().getType().getName(),
                LinkedHashMap::new,
                Collectors.counting()))
        .entrySet()
        .stream()
        .map(entry -> entry.getValue() + "× " + entry.getKey())
        .collect(Collectors.joining(", "));
  }

  @VisibleForTesting
  static String describeHit(final int strength, final int diceSides) {
    if (strength <= 0) {
      return "trifft nie";
    }
    if (strength >= diceSides) {
      return "trifft immer";
    }
    return strength == 1 ? "trifft bei 1" : "trifft bei 1-" + strength;
  }

  /**
   * @param dice Rolled dice numbers for each roll that the activeUnits can make
   * @param activeUnits Units that are firing
   * @return A list of Dice
   */
  @VisibleForTesting
  public static List<Die> getDiceHits(
      final int[] dice, final List<UnitPowerStrengthAndRolls> activeUnits) {
    final Deque<Integer> diceQueue = Queues.newArrayDeque(Ints.asList(dice));
    return activeUnits.stream()
        .flatMap(
            unitPowerStrengthAndRolls -> {
              if (unitPowerStrengthAndRolls.getChooseBestRoll()) {
                return getDiceForChooseBestRoll(diceQueue, unitPowerStrengthAndRolls);
              } else {
                return getDiceForAllRolls(diceQueue, unitPowerStrengthAndRolls);
              }
            })
        .collect(Collectors.toList());
  }

  private static Stream<Die> getDiceForChooseBestRoll(
      final Deque<Integer> diceQueue, final UnitPowerStrengthAndRolls unitPowerStrengthAndRolls) {
    final List<Integer> diceRolls = new ArrayList<>();
    int bestRoll = unitPowerStrengthAndRolls.getDiceSides();
    int bestRollIndex = 0;
    for (int i = 0; i < unitPowerStrengthAndRolls.getRolls(); i++) {
      final int die = diceQueue.remove();
      diceRolls.add(die);
      if (die < bestRoll) {
        bestRoll = die;
        bestRollIndex = i;
      }
    }

    final int diceHitIndex = bestRollIndex;

    final int strength = unitPowerStrengthAndRolls.getStrength();
    return IntStream.range(0, unitPowerStrengthAndRolls.getRolls())
        .mapToObj(
            rollNumber ->
                new Die(
                    diceRolls.get(rollNumber),
                    strength,
                    rollNumber == diceHitIndex
                        ? diceRolls.get(rollNumber) < strength ? Die.DieType.HIT : Die.DieType.MISS
                        : Die.DieType.IGNORED));
  }

  private static Stream<Die> getDiceForAllRolls(
      final Deque<Integer> diceQueue, final UnitPowerStrengthAndRolls unitPowerStrengthAndRolls) {
    final int strength = unitPowerStrengthAndRolls.getStrength();
    return IntStream.range(0, unitPowerStrengthAndRolls.getRolls())
        .mapToObj(
            rollNumber -> {
              final int diceValue = diceQueue.removeFirst();
              return new Die(
                  diceValue, strength, diceValue < strength ? Die.DieType.HIT : Die.DieType.MISS);
            });
  }
}
