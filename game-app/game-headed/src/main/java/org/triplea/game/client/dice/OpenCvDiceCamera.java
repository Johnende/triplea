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
import org.opencv.core.Mat;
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

  @Nullable
  private static VideoCapture open(final int index) {
    // DirectShow first: it lists virtual cameras (DroidCam, OBS) that Media Foundation may not
    final int[] apis =
        SystemProperties.isWindows()
            ? new int[] {Videoio.CAP_DSHOW, Videoio.CAP_MSMF, Videoio.CAP_ANY}
            : new int[] {Videoio.CAP_ANY};
    for (final int api : apis) {
      final VideoCapture capture = new VideoCapture(index, api);
      if (capture.isOpened()) {
        capture.set(Videoio.CAP_PROP_FRAME_WIDTH, FRAME_WIDTH);
        capture.set(Videoio.CAP_PROP_FRAME_HEIGHT, FRAME_HEIGHT);
        return capture;
      }
      capture.release();
    }
    return null;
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
