package org.triplea.swing;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Dimension;
import java.awt.Rectangle;
import java.util.List;
import org.junit.jupiter.api.Test;

final class WindowBoundsTest {
  private static final Rectangle LEFT_SCREEN = new Rectangle(0, 0, 1920, 1040);
  private static final Rectangle RIGHT_SCREEN = new Rectangle(1920, 0, 2560, 1400);
  private static final Dimension SMALL = new Dimension(100, 100);

  @Test
  void boundsOnTheScreenAreKept() {
    final Rectangle saved = new Rectangle(300, 200, 800, 600);

    assertThat(WindowBounds.fit(saved, SMALL, List.of(LEFT_SCREEN))).contains(saved);
  }

  @Test
  void windowIsNeverSmallerThanItsContentNeeds() {
    final Rectangle saved = new Rectangle(300, 200, 400, 300);

    assertThat(WindowBounds.fit(saved, new Dimension(700, 500), List.of(LEFT_SCREEN)))
        .contains(new Rectangle(300, 200, 700, 500));
  }

  @Test
  void windowPartlyOffTheScreenIsMovedOntoIt() {
    final Rectangle saved = new Rectangle(1500, 800, 800, 600);

    assertThat(WindowBounds.fit(saved, SMALL, List.of(LEFT_SCREEN)))
        .contains(new Rectangle(1120, 440, 800, 600));
  }

  @Test
  void windowLargerThanTheScreenIsShrunkToIt() {
    final Rectangle saved = new Rectangle(-50, -50, 3000, 2000);

    assertThat(WindowBounds.fit(saved, SMALL, List.of(LEFT_SCREEN))).contains(LEFT_SCREEN);
  }

  @Test
  void windowGoesToTheScreenThatShowsMostOfIt() {
    final Rectangle saved = new Rectangle(1800, 100, 800, 600);

    assertThat(WindowBounds.fit(saved, SMALL, List.of(LEFT_SCREEN, RIGHT_SCREEN)))
        .contains(new Rectangle(1920, 100, 800, 600));
  }

  @Test
  void boundsOnAScreenThatIsGoneAreDropped() {
    final Rectangle onRightScreen = new Rectangle(2500, 300, 800, 600);

    assertThat(WindowBounds.fit(onRightScreen, SMALL, List.of(LEFT_SCREEN))).isEmpty();
  }

  @Test
  void savedTextIsReadBack() {
    final Rectangle bounds = new Rectangle(-1200, 35, 640, 480);

    assertThat(WindowBounds.parse(WindowBounds.format(bounds))).contains(bounds);
  }

  @Test
  void brokenTextIsIgnored() {
    assertThat(WindowBounds.parse("")).isEmpty();
    assertThat(WindowBounds.parse("1,2,3")).isEmpty();
    assertThat(WindowBounds.parse("a,b,c,d")).isEmpty();
    assertThat(WindowBounds.parse("10,10,0,300")).isEmpty();
  }
}
