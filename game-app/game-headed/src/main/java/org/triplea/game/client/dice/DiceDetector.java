package org.triplea.game.client.dice;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import lombok.experimental.UtilityClass;
import nu.pattern.OpenCV;
import org.opencv.core.Core;
import org.opencv.core.CvType;
import org.opencv.core.Mat;
import org.opencv.core.MatOfPoint;
import org.opencv.core.MatOfPoint2f;
import org.opencv.core.Point;
import org.opencv.core.Rect;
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

  /** A "die" more than this times the size of the typical die is several dice lying together. */
  private static final double MAX_SINGLE_DIE_AREA_FACTOR = 1.6;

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

    // light areas; the thin dark seams between dice lying against each other are still visible here
    final Mat light = new Mat();
    Imgproc.threshold(gray, light, 0, 255, Imgproc.THRESH_BINARY | Imgproc.THRESH_OTSU);
    // closed: whole dice bodies (pips filled), but touching dice melt into one blob
    final Mat body = new Mat();
    Imgproc.morphologyEx(light, body, Imgproc.MORPH_CLOSE, Mat.ones(7, 7, CvType.CV_8U));

    final List<MatOfPoint> contours = new ArrayList<>();
    Imgproc.findContours(
        body, contours, new Mat(), Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE);

    final double imageArea = (double) bgrImage.rows() * bgrImage.cols();
    final List<Die> dice = new ArrayList<>();
    final List<MatOfPoint> unclear = new ArrayList<>();
    for (final MatOfPoint contour : contours) {
      final double area = Imgproc.contourArea(contour);
      if (area < MIN_DIE_AREA_RATIO * imageArea || area > MAX_DIE_AREA_RATIO * imageArea) {
        continue;
      }
      final RotatedRect rect = Imgproc.minAreaRect(new MatOfPoint2f(contour.toArray()));
      final int pips =
          isSquare(rect) && area / rect.size.area() >= MIN_DIE_FILL_RATIO
              ? countPips(gray, rect)
              : 0;
      if (pips >= 1 && pips <= 6) {
        dice.add(new Die(pips, rect));
      } else {
        // probably several dice lying against each other
        unclear.add(contour);
      }
    }

    // a block of dice can look like one big die: anything much larger than the others is split
    final double typicalArea =
        dice.stream()
            .mapToDouble(die -> die.position().size.area())
            .sorted()
            .skip(dice.size() / 2)
            .findFirst()
            .orElse(0);
    if (typicalArea > 0) {
      for (final Die die : List.copyOf(dice)) {
        if (die.position().size.area() > MAX_SINGLE_DIE_AREA_FACTOR * typicalArea) {
          dice.remove(die);
          unclear.add(contourOf(die.position()));
        }
      }
    }

    for (final MatOfPoint contour : unclear) {
      dice.addAll(splitTouchingDice(gray, light, contour, imageArea));
    }
    return sortRowByRow(dice);
  }

  private static boolean isSquare(final RotatedRect rect) {
    final double width = rect.size.width;
    final double height = rect.size.height;
    return width > 0
        && height > 0
        && Math.max(width, height) / Math.min(width, height) <= MAX_DIE_ASPECT_RATIO;
  }

  private static MatOfPoint contourOf(final RotatedRect rect) {
    final Point[] corners = new Point[4];
    rect.points(corners);
    return new MatOfPoint(corners);
  }

  /**
   * Splits a blob of dice that touch each other, first using the dark seams between them, else by
   * the outline alone (see {@link #splitByShape}).
   */
  private static List<Die> splitTouchingDice(
      final Mat gray, final Mat light, final MatOfPoint contour, final double imageArea) {
    final Rect box = Imgproc.boundingRect(contour);
    // one pixel of background around the blob, so contours and distances see its edges
    final Mat mask = Mat.zeros(box.height + 2, box.width + 2, CvType.CV_8U);
    Imgproc.drawContours(
        mask,
        List.of(contour),
        0,
        new Scalar(255),
        Imgproc.FILLED,
        Imgproc.LINE_8,
        new Mat(),
        Integer.MAX_VALUE,
        new Point(1 - box.x, 1 - box.y));
    // the blob without the closing: the dark seams between the dice cut notches into it
    final Mat withSeams = Mat.zeros(mask.size(), CvType.CV_8U);
    light.submat(box).copyTo(withSeams.submat(new Rect(1, 1, box.width, box.height)));
    Core.bitwise_and(withSeams, mask, withSeams);
    fillHoles(withSeams); // the pips, which would disturb the distances
    final List<Die> bySeams = splitByShape(gray, withSeams, box, imageArea);
    return bySeams.size() >= 2 ? bySeams : splitByShape(gray, mask, box, imageArea);
  }

  /** Fills everything dark that is not connected to the (padded, dark) border. */
  private static void fillHoles(final Mat mask) {
    final Mat outside = mask.clone();
    Imgproc.floodFill(
        outside,
        Mat.zeros(mask.rows() + 2, mask.cols() + 2, CvType.CV_8U),
        new Point(0, 0),
        new Scalar(255));
    final Mat holes = new Mat();
    Core.bitwise_not(outside, holes);
    Core.bitwise_or(mask, holes, mask);
  }

  /**
   * Inside a die the distance to the background is largest at its center; cutting the distance map
   * at a growing level separates the dice at the narrow places where they touch (corners, partly
   * overlapping edges). Each piece is a smaller square around a die's center, grown back by the cut
   * level it is the die again.
   */
  private static List<Die> splitByShape(
      final Mat gray, final Mat mask, final Rect box, final double imageArea) {
    final Mat distance = new Mat();
    Imgproc.distanceTransform(mask, distance, Imgproc.DIST_L2, 5);
    final double maxDistance = Core.minMaxLoc(distance).maxVal;

    for (double level = 0.4; level <= 0.85; level += 0.05) {
      final double cut = level * maxDistance;
      final Mat cores = new Mat();
      Imgproc.threshold(distance, cores, cut, 255, Imgproc.THRESH_BINARY);
      cores.convertTo(cores, CvType.CV_8U);
      final List<MatOfPoint> pieces = new ArrayList<>();
      Imgproc.findContours(
          cores, pieces, new Mat(), Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE);
      if (pieces.size() < 2) {
        continue;
      }
      final List<Die> dice = new ArrayList<>();
      for (final MatOfPoint piece : pieces) {
        final RotatedRect core = Imgproc.minAreaRect(new MatOfPoint2f(piece.toArray()));
        final RotatedRect rect =
            new RotatedRect(
                new Point(core.center.x + box.x - 1, core.center.y + box.y - 1),
                new Size(core.size.width + 2 * cut, core.size.height + 2 * cut),
                core.angle);
        if (!isSquare(rect) || rect.size.area() < MIN_DIE_AREA_RATIO * imageArea) {
          continue;
        }
        final int pips = countPips(gray, rect);
        if (pips >= 1 && pips <= 6) {
          dice.add(new Die(pips, rect));
        }
      }
      if (dice.size() >= 2) {
        return dice;
      }
    }
    return List.of();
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
