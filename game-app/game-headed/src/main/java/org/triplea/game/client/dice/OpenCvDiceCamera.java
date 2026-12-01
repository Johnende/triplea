package org.triplea.game.client.dice;

import games.strategy.engine.framework.system.SystemProperties;
import games.strategy.engine.random.DiceCamera;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import javax.annotation.Nullable;
import lombok.extern.slf4j.Slf4j;
import org.opencv.core.Core;
import org.opencv.core.Mat;
import org.opencv.core.MatOfDouble;
import org.opencv.videoio.VideoCapture;
import org.opencv.videoio.Videoio;
import org.triplea.i18n.Texts;
import org.triplea.java.Interruptibles;

/**
 * {@link DiceCamera} backed by OpenCV: a background thread reads frames from the selected webcam
 * (or a phone connected as webcam) and runs {@link DiceDetector} on them.
 */
@Slf4j
public final class OpenCvDiceCamera implements DiceCamera {
  /** Number of consecutive frames with the same dice before the result counts as stable. */
  private static final int STABLE_FRAMES = 5;

  private static final int FRAME_WIDTH = 1280;
  private static final int FRAME_HEIGHT = 720;

  /** Frames read after opening a camera way before it counts as delivering only a blank picture. */
  private static final int WARM_UP_FRAMES = 15;

  /** How a camera is opened: the capture API and whether to ask for {@link #FRAME_WIDTH}. */
  private record Way(int api, boolean hd) {}

  private final Object lock = new Object();
  private final Deque<List<Integer>> history = new ArrayDeque<>();
  private volatile boolean detecting;
  private volatile int requestedIndex;
  @Nullable private volatile Snapshot latest;
  @Nullable private Thread worker;

  @Override
  public void start(final int cameraIndex) {
    synchronized (lock) {
      if (cameraIndex != requestedIndex) {
        latest = null;
      }
      requestedIndex = cameraIndex;
      detecting = true;
      if (worker == null) {
        worker = new Thread(this::run, "Dice camera");
        worker.setDaemon(true);
        worker.start();
      }
    }
  }

  @Override
  public void pause() {
    detecting = false;
  }

  @Override
  public Optional<Snapshot> latest() {
    return Optional.ofNullable(latest);
  }

  @SuppressWarnings("InfiniteLoopStatement")
  private void run() {
    try {
      DiceDetector.loadNativeLibrary();
    } catch (final RuntimeException | LinkageError e) {
      log.error("Could not load OpenCV", e);
      latest = Snapshot.error(Texts.t("Image recognition (OpenCV) could not be loaded."));
      return;
    }

    VideoCapture capture = null;
    int openIndex = -1;
    final Mat frame = new Mat();
    while (true) {
      while (detecting) {
        if (capture == null || openIndex != requestedIndex) {
          if (capture != null) {
            capture.release();
          }
          openIndex = requestedIndex;
          capture = open(openIndex);
          history.clear();
          if (capture == null) {
            latest =
                Snapshot.error(
                    Texts.t(
                        "Camera {0} not found. Choose another camera at the top right.",
                        openIndex + 1));
            Interruptibles.sleep(1000);
            continue;
          }
        }
        if (capture.read(frame) && !frame.empty()) {
          latest = analyze(frame);
        } else {
          capture.release();
          capture = null;
          latest = Snapshot.error(Texts.t("Camera {0} delivers no picture.", openIndex + 1));
          Interruptibles.sleep(1000);
        }
      }
      Interruptibles.sleep(200);
    }
  }

  /**
   * Opens the camera the first way that delivers a real picture. Some virtual cameras (DroidCam's
   * newer client, for one) deliver only a uniform green or black frame through one capture API or
   * at a requested size, but a real picture another way. If no way shows a picture, the first way
   * that opens is kept, so the window shows what the camera delivers.
   */
  @Nullable
  private static VideoCapture open(final int index) {
    Way fallback = null;
    for (final Way way : ways()) {
      final VideoCapture capture = open(index, way);
      if (capture == null) {
        continue;
      }
      if (deliversPicture(capture)) {
        log.info("Camera {} opened with {}", index + 1, way);
        return capture;
      }
      // released before the next way: many webcams cannot be opened twice at the same time
      capture.release();
      if (fallback == null) {
        fallback = way;
      }
    }
    if (fallback == null) {
      return null;
    }
    log.warn("Camera {} delivers only a blank picture in every way tried", index + 1);
    return open(index, fallback);
  }

  @Nullable
  private static VideoCapture open(final int index, final Way way) {
    final VideoCapture capture = new VideoCapture(index, way.api());
    if (!capture.isOpened()) {
      capture.release();
      return null;
    }
    if (way.hd()) {
      capture.set(Videoio.CAP_PROP_FRAME_WIDTH, FRAME_WIDTH);
      capture.set(Videoio.CAP_PROP_FRAME_HEIGHT, FRAME_HEIGHT);
    }
    return capture;
  }

  private static List<Way> ways() {
    // DirectShow first: it lists virtual cameras (DroidCam, OBS) that Media Foundation may not
    return SystemProperties.isWindows()
        ? List.of(
            new Way(Videoio.CAP_DSHOW, true),
            new Way(Videoio.CAP_DSHOW, false),
            new Way(Videoio.CAP_MSMF, true),
            new Way(Videoio.CAP_MSMF, false),
            new Way(Videoio.CAP_ANY, false))
        : List.of(new Way(Videoio.CAP_ANY, true));
  }

  private static boolean deliversPicture(final VideoCapture capture) {
    final Mat frame = new Mat();
    try {
      for (int i = 0; i < WARM_UP_FRAMES; i++) {
        if (capture.read(frame) && !frame.empty() && !isBlank(frame)) {
          return true;
        }
      }
      return false;
    } finally {
      frame.release();
    }
  }

  /**
   * Whether a frame is the uniform green or black a virtual camera delivers when its picture does
   * not get through: (almost) no variation, and green dominating or everything dark.
   */
  static boolean isBlank(final Mat bgr) {
    final MatOfDouble mean = new MatOfDouble();
    final MatOfDouble deviation = new MatOfDouble();
    try {
      Core.meanStdDev(bgr, mean, deviation);
      final double[] m = mean.toArray();
      final double[] d = deviation.toArray();
      final boolean uniform = d[0] < 2 && d[1] < 2 && d[2] < 2;
      final boolean green = m[1] > 40 && m[1] > 2 * Math.max(m[0], m[2]);
      final boolean dark = m[0] < 3 && m[1] < 3 && m[2] < 3;
      return uniform && (green || dark);
    } finally {
      mean.release();
      deviation.release();
    }
  }

  private Snapshot analyze(final Mat frame) {
    final List<DiceDetector.Die> dice = DiceDetector.detect(frame);
    final List<Integer> values = dice.stream().map(DiceDetector.Die::value).toList();
    history.addLast(values.stream().sorted().toList());
    while (history.size() > STABLE_FRAMES) {
      history.removeFirst();
    }
    final boolean stable =
        history.size() == STABLE_FRAMES && history.stream().distinct().count() == 1;
    DiceDetector.annotate(frame, dice);
    return new Snapshot(values, stable, toImage(frame), null);
  }

  private static BufferedImage toImage(final Mat bgr) {
    final BufferedImage image =
        new BufferedImage(bgr.cols(), bgr.rows(), BufferedImage.TYPE_3BYTE_BGR);
    bgr.get(0, 0, ((DataBufferByte) image.getRaster().getDataBuffer()).getData());
    return image;
  }
}
