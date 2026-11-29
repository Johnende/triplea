package org.triplea.game.client.dice;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import lombok.experimental.UtilityClass;
import nu.pattern.OpenCV;
import org.opencv.core.CvType;
import org.opencv.core.Mat;
import org.opencv.core.MatOfPoint;
import org.opencv.core.MatOfPoint2f;
import org.opencv.core.Point;
import org.opencv.core.RotatedRect;
import org.opencv.core.Scalar;
import org.opencv.core.Size;
import org.opencv.imgproc.Imgproc;

/**
 * Finds dice in a camera image and counts their pips. Works best with light dice with dark pips on
 * a dark, even background, camera looking straight down.
 */
@UtilityClass
public class DiceDetector {
  /** A die must cover at least this share of the image ... */
  private static final double MIN_DIE_AREA_RATIO = 0.0005;

  /** ... and at most this share. */
  private static final double MAX_DIE_AREA_RATIO = 0.15;

  /** Longer side / shorter side of a die outline; above this it is not a square. */
  private static final double MAX_DIE_ASPECT_RATIO = 1.4;

  /** Contour area / bounding rectangle area; below this the outline is not a filled square. */
  private static final double MIN_DIE_FILL_RATIO = 0.7;

  /** Size in pixels a found die is warped to before counting pips. */
  private static final int DIE_SIZE = 100;

  /** Border in pixels cut off the warped die (edges and shadows). */
  private static final int DIE_MARGIN = 8;

  private static final double MIN_PIP_AREA_RATIO = 0.004;
  private static final double MAX_PIP_AREA_RATIO = 0.08;

  /** 4 * pi * area / perimeter^2, 1 for a perfect circle. */
  private static final double MIN_PIP_CIRCULARITY = 0.6;

  /** Detects the dice in the image, ordered row by row from the top left. */
  public static List<Die> detect(final Mat bgrImage) {
    final Mat gray = new Mat();
    Imgproc.cvtColor(bgrImage, gray, Imgproc.COLOR_BGR2GRAY);
    Imgproc.GaussianBlur(gray, gray, new Size(5, 5), 0);

    final Mat body = new Mat();
    Imgproc.threshold(gray, body, 0, 255, Imgproc.THRESH_BINARY | Imgproc.THRESH_OTSU);
    Imgproc.morphologyEx(body, body, Imgproc.MORPH_CLOSE, Mat.ones(7, 7, CvType.CV_8U));

    final List<MatOfPoint> contours = new ArrayList<>();
    Imgproc.findContours(
        body, contours, new Mat(), Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE);

    final double imageArea = (double) bgrImage.rows() * bgrImage.cols();
    final List<Die> dice = new ArrayList<>();
    for (final MatOfPoint contour : contours) {
      final double area = Imgproc.contourArea(contour);
      if (area < MIN_DIE_AREA_RATIO * imageArea || area > MAX_DIE_AREA_RATIO * imageArea) {
        continue;
      }
      final RotatedRect rect = Imgproc.minAreaRect(new MatOfPoint2f(contour.toArray()));
      final double width = rect.size.width;
      final double height = rect.size.height;
      if (width == 0
          || height == 0
          || Math.max(width, height) / Math.min(width, height) > MAX_DIE_ASPECT_RATIO
          || area / (width * height) < MIN_DIE_FILL_RATIO) {
        continue;
      }
      final int pips = countPips(gray, rect);
      if (pips >= 1 && pips <= 6) {
        dice.add(new Die(pips, rect));
      }
    }
    return sortRowByRow(dice);
  }

  private static List<Die> sortRowByRow(final List<Die> dice) {
    final List<Die> byY = new ArrayList<>(dice);
    byY.sort(Comparator.comparingDouble(die -> die.position().center.y));

    final List<Die> result = new ArrayList<>();
    List<Die> row = new ArrayList<>();
    for (final Die die : byY) {
      if (!row.isEmpty()
          && die.position().center.y - row.getFirst().position().center.y
              > die.position().size.height / 2) {
        row.sort(Comparator.comparingDouble(d -> d.position().center.x));
        result.addAll(row);
        row = new ArrayList<>();
      }
      row.add(die);
    }
    row.sort(Comparator.comparingDouble(d -> d.position().center.x));
    result.addAll(row);
    return result;
  }

  private static int countPips(final Mat gray, final RotatedRect rect) {
    final Point[] corners = new Point[4];
    rect.points(corners);
    final Mat transform =
        Imgproc.getPerspectiveTransform(
            new MatOfPoint2f(corners),
            new MatOfPoint2f(
                new Point(0, 0),
                new Point(DIE_SIZE, 0),
                new Point(DIE_SIZE, DIE_SIZE),
                new Point(0, DIE_SIZE)));
    final Mat warped = new Mat();
    Imgproc.warpPerspective(gray, warped, transform, new Size(DIE_SIZE, DIE_SIZE));
    final Mat die =
        warped.submat(DIE_MARGIN, DIE_SIZE - DIE_MARGIN, DIE_MARGIN, DIE_SIZE - DIE_MARGIN);

    final Mat pips = new Mat();
    Imgproc.threshold(die, pips, 0, 255, Imgproc.THRESH_BINARY_INV | Imgproc.THRESH_OTSU);
    final List<MatOfPoint> contours = new ArrayList<>();
    Imgproc.findContours(
        pips, contours, new Mat(), Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE);

    final double dieArea = (double) die.rows() * die.cols();
    int count = 0;
    for (final MatOfPoint contour : contours) {
      final double area = Imgproc.contourArea(contour);
      if (area < MIN_PIP_AREA_RATIO * dieArea || area > MAX_PIP_AREA_RATIO * dieArea) {
        continue;
      }
      final double perimeter = Imgproc.arcLength(new MatOfPoint2f(contour.toArray()), true);
      if (perimeter != 0 && 4 * Math.PI * area / (perimeter * perimeter) >= MIN_PIP_CIRCULARITY) {
        count++;
      }
    }
    return count;
  }

  /** Draws an outline and the recognized value onto every detected die. */
  public static void annotate(final Mat bgrImage, final List<Die> dice) {
    final Scalar green = new Scalar(0, 255, 0);
    final Scalar yellow = new Scalar(0, 255, 255);
    for (final Die die : dice) {
      final Point[] corners = new Point[4];
      die.position().points(corners);
      Imgproc.polylines(bgrImage, List.of(new MatOfPoint(corners)), true, green, 2);
      final Point center = die.position().center;
      Imgproc.putText(
          bgrImage,
          String.valueOf(die.value()),
          new Point(center.x - 10, center.y - die.position().size.height / 2 - 8),
          Imgproc.FONT_HERSHEY_SIMPLEX,
          1,
          yellow,
          2);
    }
  }

  /** Loads the OpenCV native library bundled in the openpnp jar. */
  public static void loadNativeLibrary() {
    OpenCV.loadLocally();
  }

  /** A recognized die: its face value and where it lies in the image. */
  public record Die(int value, RotatedRect position) {}
}
