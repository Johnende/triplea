package games.strategy.engine.random;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class CameraDiceRandomSourceTest {

  @Test
  void toZeroBasedSubtractsOne() {
    assertThat(CameraDiceRandomSource.toZeroBased(new int[] {1, 6, 3})).containsExactly(0, 5, 2);
  }

  @Test
  void parseFaceValuesAcceptsCommaSemicolonAndWhitespace() {
    assertThat(CameraDiceRandomSource.parseFaceValues(" 1, 2;3  4 ", 6))
        .contains(List.of(1, 2, 3, 4));
  }

  @Test
  void parseFaceValuesOfEmptyTextIsEmptyList() {
    assertThat(CameraDiceRandomSource.parseFaceValues("  ", 6)).contains(List.of());
  }

  @Test
  void parseFaceValuesRejectsValuesOutsideTheDie() {
    assertThat(CameraDiceRandomSource.parseFaceValues("0", 6)).isEmpty();
    assertThat(CameraDiceRandomSource.parseFaceValues("7", 6)).isEmpty();
    assertThat(CameraDiceRandomSource.parseFaceValues("12", 12)).contains(List.of(12));
  }

  @Test
  void withGroupShowsTheGroupAsSecondBoldLineAndEscapesHtml() {
    assertThat(CameraDiceRandomSource.withGroup("A <x> & B", "Wurf 1 von 2: 1× armour"))
        .isEqualTo("<html>A &lt;x&gt; &amp; B<br><b>Wurf 1 von 2: 1× armour</b></html>");
  }

  @Test
  void parseFaceValuesRejectsNonNumbers() {
    assertThat(CameraDiceRandomSource.parseFaceValues("1, x", 6)).isEmpty();
  }
}
