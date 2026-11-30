package games.strategy.engine.framework.startup.ui;

import com.google.common.annotations.VisibleForTesting;
import games.strategy.engine.ClientFileSystemHelper;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import javax.annotation.Nullable;
import javax.imageio.ImageIO;
import lombok.extern.slf4j.Slf4j;

/**
 * The backdrop of the launch menus: a photo, slightly softened, desaturated and darkened, so the
 * menu reads like the title screen of a game. The player's own picture {@code hintergrund.jpg} or
 * {@code hintergrund.png} in the TripleA user folder wins over the built-in one, a U.S. Navy photo
 * of Omaha Beach, June 1944 (public domain, NARA 80-G-45714, via Wikimedia Commons). It is prepared
 * once in the background; without a picture the menu shows a plain dark backdrop.
 */
@Slf4j
public final class MenuBackground {
  /** Dark blue-grey the image is tinted towards and the fallback backdrop is painted in. */
  public static final Color BASE = new Color(0x0E, 0x12, 0x18);

  static final String BUILT_IN = "/johnende/menue-hintergrund.jpg";
  static final List<String> USER_FILES = List.of("hintergrund.jpg", "hintergrund.png");

  private static final float SATURATION_FACTOR = 0.7f;
  private static final float TARGET_BRIGHTNESS = 0.30f;
  private static final float MAX_BRIGHTNESS_FACTOR = 0.85f;
  private static final int MAX_WIDTH = 2560;

  @Nullable private static CompletableFuture<Optional<BufferedImage>> image;

  private MenuBackground() {}

  /** The prepared backdrop, started on first use and shared by all menus. */
  public static synchronized CompletableFuture<Optional<BufferedImage>> image() {
    if (image == null) {
      image =
          CompletableFuture.supplyAsync(
              () -> render(userFolder(), screenWidth()),
              task -> {
                final Thread thread = new Thread(task, "Menu background");
                thread.setDaemon(true);
                thread.setPriority(Thread.MIN_PRIORITY);
                thread.start();
              });
    }
    return image;
  }

  @Nullable
  private static Path userFolder() {
    try {
      return ClientFileSystemHelper.getUserRootFolder();
    } catch (final RuntimeException e) {
      return null;
    }
  }

  /**
   * The backdrop {@code width} pixels wide (at most 2560): the player's picture from {@code
   * userFolder} if there is one, else the built-in photo; empty if neither can be read.
   */
  @VisibleForTesting
  static Optional<BufferedImage> render(@Nullable final Path userFolder, final int width) {
    try {
      return load(userFolder).map(picture -> soften(picture, Math.min(MAX_WIDTH, width)));
    } catch (final IOException | RuntimeException e) {
      log.info("No menu background: {}", e.toString());
      return Optional.empty();
    }
  }

  private static Optional<BufferedImage> load(@Nullable final Path userFolder) throws IOException {
    if (userFolder != null) {
      for (final String name : USER_FILES) {
        final Path file = userFolder.resolve(name);
        if (Files.isRegularFile(file)) {
          final BufferedImage picture = ImageIO.read(file.toFile());
          if (picture != null) {
            return Optional.of(picture);
          }
        }
      }
    }
    try (InputStream builtIn = MenuBackground.class.getResourceAsStream(BUILT_IN)) {
      return builtIn == null ? Optional.empty() : Optional.ofNullable(ImageIO.read(builtIn));
    }
  }

  /**
   * Softens, desaturates and darkens the picture and tints it towards {@link #BASE}. Pictures
   * differ a lot in brightness, so the darkening brings every one to about the same mean
   * brightness.
   */
  private static BufferedImage soften(final BufferedImage picture, final int width) {
    final int height = width * 9 / 16;
    // a light, even blur: draw it a bit smaller, then large again
    final BufferedImage result =
        cover(cover(picture, width * 2 / 3, height * 2 / 3), width, height);
    final int[] pixels = ((DataBufferInt) result.getRaster().getDataBuffer()).getData();
    long brightnessSum = 0;
    for (final int rgb : pixels) {
      brightnessSum += Math.max((rgb >> 16) & 0xFF, Math.max((rgb >> 8) & 0xFF, rgb & 0xFF));
    }
    final float meanBrightness = Math.max(0.01f, brightnessSum / (255f * pixels.length));
    final float darken = Math.min(MAX_BRIGHTNESS_FACTOR, TARGET_BRIGHTNESS / meanBrightness);
    final float[] hsb = new float[3];
    for (int i = 0; i < pixels.length; i++) {
      final int rgb = pixels[i];
      Color.RGBtoHSB((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF, hsb);
      pixels[i] = Color.HSBtoRGB(hsb[0], hsb[1] * SATURATION_FACTOR, hsb[2] * darken);
    }
    final Graphics2D g = result.createGraphics();
    g.setComposite(AlphaComposite.SrcOver.derive(0.18f));
    g.setColor(BASE);
    g.fillRect(0, 0, result.getWidth(), result.getHeight());
    g.dispose();
    return result;
  }

  private static int screenWidth() {
    try {
      return GraphicsEnvironment.getLocalGraphicsEnvironment()
          .getDefaultScreenDevice()
          .getDisplayMode()
          .getWidth();
    } catch (final RuntimeException headless) {
      return 1920;
    }
  }

  /** Scales {@code source} to fill {@code width} x {@code height}, cropping what sticks out. */
  public static BufferedImage cover(final BufferedImage source, final int width, final int height) {
    final BufferedImage result = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
    final Graphics2D g = result.createGraphics();
    g.setRenderingHint(
        RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    final double scale =
        Math.max((double) width / source.getWidth(), (double) height / source.getHeight());
    final int drawnWidth = (int) Math.ceil(source.getWidth() * scale);
    final int drawnHeight = (int) Math.ceil(source.getHeight() * scale);
    g.drawImage(
        source,
        (width - drawnWidth) / 2,
        (height - drawnHeight) / 2,
        drawnWidth,
        drawnHeight,
        null);
    g.dispose();
    return result;
  }
}
