package org.triplea.game.client.dice;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.opencv.core.Core;
import org.opencv.core.CvType;
import org.opencv.core.Mat;
import org.opencv.core.MatOfDouble;
import org.opencv.core.Point;
import org.opencv.core.Scalar;
import org.opencv.imgproc.Imgproc;

class OpenCvDiceCameraTest {
  @BeforeAll
  static void loadOpenCv() {
    DiceDetector.loadNativeLibrary();
  }

  private static Mat filled(final Scalar bgr) {
    return new Mat(720, 1280, CvType.CV_8UC3, bgr);
  }

  @Test
  void theGreenOfAVirtualCameraWithoutPictureIsBlank() {
    assertThat(OpenCvDiceCamera.isBlank(filled(new Scalar(0, 135, 0)))).isTrue();
  }

  @Test
  void aBlackFrameIsBlank() {
    assertThat(OpenCvDiceCamera.isBlank(filled(new Scalar(0, 0, 0)))).isTrue();
  }

  @Test
  void aTableWithADieIsAPicture() {
    final Mat table = filled(new Scalar(40, 30, 25));
    Imgproc.rectangle(
        table, new Point(600, 300), new Point(680, 380), new Scalar(230, 230, 230), -1);

    assertThat(OpenCvDiceCamera.isBlank(table)).isFalse();
  }

  @Test
  void aDarkTableWithSensorNoiseIsAPicture() {
    final Mat table = filled(new Scalar(0, 0, 0));
    Core.randn(table, 6, 4);

    assertThat(OpenCvDiceCamera.isBlank(table)).isFalse();
  }

  @Test
  void aPlainGreenSurfaceUnderTheCameraIsStillAPictureWhenItVaries() {
    final Mat felt = filled(new Scalar(30, 110, 40));
    final Mat noise = new Mat(felt.size(), felt.type());
    Core.randn(noise, 0, 6);
    Core.add(felt, noise, felt);
    final MatOfDouble deviation = new MatOfDouble();
    Core.meanStdDev(felt, new MatOfDouble(), deviation);

    assertThat(deviation.toArray()[1]).isGreaterThan(2);
    assertThat(OpenCvDiceCamera.isBlank(felt)).isFalse();
  }
}
