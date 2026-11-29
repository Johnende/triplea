package games.strategy.triplea.delegate.power.calculator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import games.strategy.engine.data.GamePlayer;
import games.strategy.engine.data.Unit;
import games.strategy.engine.data.UnitType;
import games.strategy.engine.random.DiceRollGroups;
import games.strategy.triplea.delegate.DiceRoll;
import games.strategy.triplea.delegate.Die;
import games.strategy.triplea.delegate.dice.calculator.RandomDiceGenerator;
import games.strategy.triplea.delegate.dice.calculator.RolledDice;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests that {@link RolledDice} assigns the dice strongest unit first and hands the strength groups
 * to the random source, while still asking for all dice in one request. Lives in this package
 * because the {@link UnitPowerStrengthAndRolls} builder is package-private.
 */
class RolledDiceStrengthGroupsTest {
  private static final String ANNOTATION = "Russians roll dice";

  private final GamePlayer player = mock(GamePlayer.class);
  private final List<Integer> requestedCounts = new ArrayList<>();
  private final List<Optional<List<DiceRollGroups.Group>>> groupsSeen = new ArrayList<>();

  @BeforeEach
  void setUp() {
    when(player.getName()).thenReturn("Russians");
  }

  @Test
  void tankComesBeforeInfantryAndATwoHitsOnlyForTheTank() {
    // zero-based: 1 == a real 2
    final DiceRoll roll =
        RolledDice.calculate(
            total(2, unit("infantry", 1), unit("armour", 3)),
            player,
            answering(new int[] {1, 1}),
            ANNOTATION);

    assertThat(requestedCounts).containsExactly(2);
    assertThat(groupsSeen.getFirst())
        .contains(
            List.of(
                new DiceRollGroups.Group(1, 3, "1× armour"),
                new DiceRollGroups.Group(1, 1, "1× infantry")));
    assertThat(roll.getRolls())
        .extracting(Die::getRolledAt, Die::getType)
        .containsExactly(tuple(3, Die.DieType.HIT), tuple(1, Die.DieType.MISS));
    assertThat(roll.getHits()).isEqualTo(1);
  }

  @Test
  void groupsAreOrderedStrongestFirstAndCountUnitsPerType() {
    RolledDice.calculate(
        total(
            5,
            unit("infantry", 1),
            unit("bomber", 4),
            unit("armour", 2),
            unit("infantry", 1),
            unit("artillery", 2)),
        player,
        answering(new int[] {0, 0, 0, 0, 0}),
        ANNOTATION);

    assertThat(groupsSeen.getFirst().orElseThrow())
        .containsExactly(
            new DiceRollGroups.Group(1, 4, "1× bomber"),
            new DiceRollGroups.Group(2, 2, "1× armour · 1× artillery"),
            new DiceRollGroups.Group(2, 1, "2× infantry"));
  }

  @Test
  void oneStrengthIsOneGroup() {
    RolledDice.calculate(
        total(3, unit("infantry", 1), unit("infantry", 1), unit("infantry", 1)),
        player,
        answering(new int[] {0, 3, 5}),
        ANNOTATION);

    assertThat(requestedCounts).containsExactly(3);
    assertThat(groupsSeen.getFirst())
        .contains(List.of(new DiceRollGroups.Group(3, 1, "3× infantry")));
  }

  @Test
  void rollsThatDoNotAddUpMeanNoGroups() {
    try {
      RolledDice.calculate(
          total(2, unit("infantry", 1), unit("armour", 3), unit("fighter", 3)),
          player,
          answering(new int[] {0, 0}),
          ANNOTATION);
    } catch (final RuntimeException expected) {
      // 3 units but only 2 dice cannot be assigned; here only the request matters
    }

    assertThat(groupsSeen.getFirst()).isEmpty();
  }

  @Test
  void groupsAreOnlyVisibleDuringTheRequest() {
    RolledDice.calculate(
        total(2, unit("infantry", 1), unit("armour", 3)),
        player,
        answering(new int[] {0, 0}),
        ANNOTATION);

    assertThat(DiceRollGroups.current(2)).isEmpty();
  }

  private RandomDiceGenerator answering(final int[] dice) {
    return (sides, count, p, type, annotation) -> {
      assertThat(annotation).isEqualTo(ANNOTATION);
      requestedCounts.add(count);
      groupsSeen.add(DiceRollGroups.current(count));
      return dice;
    };
  }

  private static UnitPowerStrengthAndRolls unit(final String typeName, final int strength) {
    final UnitType unitType = mock(UnitType.class);
    when(unitType.getName()).thenReturn(typeName);
    final Unit unit = mock(Unit.class);
    when(unit.getType()).thenReturn(unitType);
    return UnitPowerStrengthAndRolls.builder()
        .unit(unit)
        .strengthAndRolls(
            UnitPowerStrengthAndRolls.StrengthAndRolls.of(
                StrengthValue.of(6, strength), RollValue.of(1)))
        .power(strength)
        .diceSides(6)
        .chooseBestRoll(false)
        .powerCalculator(new PowerCalculator(null, null, u -> false, u -> 6))
        .build();
  }

  private static TotalPowerAndTotalRolls total(
      final int totalRolls, final UnitPowerStrengthAndRolls... units) {
    final TotalPowerAndTotalRolls total = mock(TotalPowerAndTotalRolls.class);
    when(total.calculateTotalRolls()).thenReturn(totalRolls);
    when(total.getDiceSides()).thenReturn(6);
    when(total.getActiveUnits()).thenReturn(List.of(units));
    return total;
  }
}
