package games.strategy.engine.random;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class DiceRollGroupsTest {
  private static final List<DiceRollGroups.Group> TANK_AND_INFANTRY =
      List.of(new DiceRollGroups.Group(1, "tank"), new DiceRollGroups.Group(2, "infantry"));

  @Test
  void groupsAreVisibleOnlyInsideTheRoll() {
    final var seen =
        DiceRollGroups.rollInGroups(TANK_AND_INFANTRY, () -> DiceRollGroups.current(3));

    assertThat(seen).contains(TANK_AND_INFANTRY);
    assertThat(DiceRollGroups.current(3)).isEmpty();
  }

  @Test
  void groupsMustAddUpToTheRequestedDice() {
    assertThat(DiceRollGroups.rollInGroups(TANK_AND_INFANTRY, () -> DiceRollGroups.current(4)))
        .isEmpty();
  }

  @Test
  void aSingleGroupIsNoGrouping() {
    assertThat(
            DiceRollGroups.rollInGroups(
                List.of(new DiceRollGroups.Group(3, "infantry")), () -> DiceRollGroups.current(3)))
        .isEmpty();
  }

  @Test
  void nestedRollsRestoreTheOuterGroups() {
    final var outerAfterInner =
        DiceRollGroups.rollInGroups(
            TANK_AND_INFANTRY,
            () -> {
              DiceRollGroups.rollInGroups(List.of(), () -> null);
              return DiceRollGroups.current(3);
            });

    assertThat(outerAfterInner).contains(TANK_AND_INFANTRY);
  }
}
