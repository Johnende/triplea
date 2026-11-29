package org.triplea.game.client.dice;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.opencv.core.CvType;
import org.opencv.core.Mat;
import org.opencv.core.MatOfPoint;
import org.opencv.core.Point;
import org.opencv.core.RotatedRect;
import org.opencv.core.Scalar;
import org.opencv.core.Size;
import org.opencv.imgproc.Imgproc;

/** Draws light dice with dark pips on a dark table and checks what the detector reads. */
class DiceDetectorTest {
  private static final int DIE = 80;

  /** Pip positions per face value, in die widths from the center. */
  private static final double[][][] PIPS = {
    {},
    {{0, 0}},
    {{-0.25, -0.25}, {0.25, 0.25}},
    {{-0.25, -0.25}, {0, 0}, {0.25, 0.25}},
    {{-0.25, -0.25}, {0.25, -0.25}, {-0.25, 0.25}, {0.25, 0.25}},
    {{-0.25, -0.25}, {0.25, -0.25}, {0, 0}, {-0.25, 0.25}, {0.25, 0.25}},
    {{-0.25, -0.25}, {0.25, -0.25}, {-0.25, 0}, {0.25, 0}, {-0.25, 0.25}, {0.25, 0.25}},
  };

  @BeforeAll
  static void loadOpenCv() {
    DiceDetector.loadNativeLibrary();
  }

  @Test
  void separateDiceAreReadRowByRow() {
    final Mat table = table();
    drawDie(table, 100, 120, 0, 1);
    drawDie(table, 300, 120, 15, 2);
    drawDie(table, 500, 120, 0, 3);
    drawDie(table, 100, 330, 30, 4);
    drawDie(table, 300, 330, 0, 5);
    drawDie(table, 500, 330, 45, 6);

    assertThat(values(table)).containsExactly(1, 2, 3, 4, 5, 6);
  }

  @Test
  void diceTouchingAlongPartOfAnEdgeAreSplit() {
    final Mat table = table();
    drawDie(table, 250, 200, 0, 5);
    drawDie(table, 250 + DIE, 200 + DIE / 2, 0, 3);

    assertThat(values(table)).containsExactlyInAnyOrder(5, 3);
  }

  @Test
  void rotatedDiceTouchingAtACornerAreSplit() {
    final Mat table = table();
    drawDie(table, 250, 200, 30, 4);
    // the corner of the second die rests on the side of the first one
    drawDie(table, 250 + 0.95 * DIE, 200 + 0.55 * DIE, 30, 2);
    drawDie(table, 500, 350, 0, 6);

    assertThat(values(table)).containsExactlyInAnyOrder(4, 2, 6);
  }

  @Test
  void aBlockOfFourDiceIsSplit() {
    final Mat table = table();
    drawDie(table, 250, 200, 0, 1);
    drawDie(table, 250 + DIE, 200, 0, 2);
    drawDie(table, 250, 200 + DIE, 0, 3);
    drawDie(table, 250 + DIE, 200 + DIE, 0, 6);
    drawDie(table, 520, 380, 10, 5);

    assertThat(values(table)).containsExactlyInAnyOrder(1, 2, 3, 6, 5);
  }

  private static List<Integer> values(final Mat table) {
    return DiceDetector.detect(table).stream().map(DiceDetector.Die::value).toList();
  }

  private static Mat table() {
    return new Mat(480, 640, CvType.CV_8UC3, new Scalar(45, 50, 55));
  }

  private static void drawDie(
      final Mat image, final double x, final double y, final double angle, final int value) {
    final Point[] corners = new Point[4];
    new RotatedRect(new Point(x, y), new Size(DIE - 2, DIE - 2), angle).points(corners);
    Imgproc.fillConvexPoly(image, new MatOfPoint(corners), new Scalar(225, 230, 232));
    // rounded edges look darker on camera, so touching dice show a seam
    Imgproc.polylines(image, List.of(new MatOfPoint(corners)), true, new Scalar(110, 112, 115), 3);
    final double radians = Math.toRadians(angle);
    for (final double[] pip : PIPS[value]) {
      final double dx = pip[0] * DIE;
      final double dy = pip[1] * DIE;
      final Point center =
          new Point(
              x + dx * Math.cos(radians) - dy * Math.sin(radians),
              y + dx * Math.sin(radians) + dy * Math.cos(radians));
      Imgproc.circle(image, center, (int) (0.08 * DIE), new Scalar(25, 25, 25), -1);
    }
  }
}
