package games.strategy.engine.framework.startup.ui;

import com.google.common.annotations.VisibleForTesting;
import games.strategy.engine.ClientFileSystemHelper;
import games.strategy.triplea.Constants;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import javax.annotation.Nullable;
import javax.imageio.ImageIO;
import lombok.extern.slf4j.Slf4j;

/**
 * The backdrop of the launch menus: a piece of one of the player's installed maps, softened,
 * desaturated and darkened, so the menu reads like the title screen of a game. A new map and region
 * is picked at every program start. It is rendered once in the background; without installed maps
 * there is no image and the menu shows a plain dark backdrop.
 */
@Slf4j
final class MenuBackground {
  /** Dark blue-grey the image is tinted towards and the fallback backdrop is painted in. */
  static final Color BASE = new Color(0x0E, 0x12, 0x18);

  private static final int TILE_SIZE = 256;
  private static final int MIN_TILES_X = 6;
  private static final int MIN_TILES_Y = 4;
  private static final int MIN_REGION_TILES_X = 9;
  private static final int MAX_REGION_TILES_X = 16;
  private static final float SATURATION_FACTOR = 0.7f;
  private static final float TARGET_BRIGHTNESS = 0.30f;
  private static final float MAX_BRIGHTNESS_FACTOR = 0.8f;
  private static final int MAX_WIDTH = 2560;
  private static final Pattern TILE_NAME = Pattern.compile("(\\d+)_(\\d+)\\.png");

  @Nullable private static CompletableFuture<Optional<BufferedImage>> image;

  private MenuBackground() {}

  /** The rendered backdrop, started on first use and shared by all menus. */
  static synchronized CompletableFuture<Optional<BufferedImage>> image() {
    if (image == null) {
      image =
          CompletableFuture.supplyAsync(
              () -> render(ClientFileSystemHelper.getUserMapsFolder(), screenWidth()),
              task -> {
                final Thread thread = new Thread(task, "Menu background");
                thread.setDaemon(true);
                thread.setPriority(Thread.MIN_PRIORITY);
                thread.start();
              });
    }
    return image;
  }

  /**
   * A backdrop {@code width} pixels wide (at most 2560) in 16:9 from a random map of {@code
   * mapsFolder}, or empty if there is no map with enough tiles.
   */
  @VisibleForTesting
  static Optional<BufferedImage> render(final Path mapsFolder, final int width) {
    try {
      final List<TileGrid> maps = findMaps(mapsFolder);
      if (maps.isEmpty()) {
        return Optional.empty();
      }
      final TileGrid map = maps.get(ThreadLocalRandom.current().nextInt(maps.size()));
      return Optional.of(soften(map.compose(), Math.min(MAX_WIDTH, width)));
    } catch (final IOException | RuntimeException e) {
      log.info("No menu background: {}", e.toString());
      return Optional.empty();
    }
  }

  private static List<TileGrid> findMaps(final Path mapsFolder) throws IOException {
    if (!Files.isDirectory(mapsFolder)) {
      return List.of();
    }
    try (Stream<Path> paths = Files.find(mapsFolder, 5, MenuBackground::isTileFolder)) {
      return paths
          .map(TileGrid::read)
          .flatMap(Optional::stream)
          .filter(grid -> grid.tilesX >= MIN_TILES_X && grid.tilesY >= MIN_TILES_Y)
          .toList();
    }
  }

  private static boolean isTileFolder(final Path path, final BasicFileAttributes attributes) {
    return attributes.isDirectory() && "baseTiles".equals(path.getFileName().toString());
  }

  /**
   * Blurs, desaturates and darkens the map piece and tints it towards {@link #BASE}. Maps differ a
   * lot in brightness, so the darkening brings every map to about the same mean brightness.
   */
  private static BufferedImage soften(final BufferedImage region, final int width) {
    final int height = width * 9 / 16;
    // a cheap, even blur: draw it small, then large again
    final BufferedImage result = cover(cover(region, width / 3, height / 3), width, height);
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
  static BufferedImage cover(final BufferedImage source, final int width, final int height) {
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

  /** The base tiles of one map: {@code baseTiles/x_y.png}, next to reliefTiles and smallMap. */
  private record TileGrid(Path baseTiles, int tilesX, int tilesY) {
    static Optional<TileGrid> read(final Path baseTiles) {
      int maxX = -1;
      int maxY = -1;
      try (Stream<Path> files = Files.list(baseTiles)) {
        for (final Path file : (Iterable<Path>) files::iterator) {
          final Matcher name = TILE_NAME.matcher(file.getFileName().toString());
          if (name.matches()) {
            maxX = Math.max(maxX, Integer.parseInt(name.group(1)));
            maxY = Math.max(maxY, Integer.parseInt(name.group(2)));
          }
        }
      } catch (final IOException e) {
        return Optional.empty();
      }
      return maxX < 0 ? Optional.empty() : Optional.of(new TileGrid(baseTiles, maxX + 1, maxY + 1));
    }

    /** A random 16:9 piece of about 60 % of the map width, tiles over the small map. */
    BufferedImage compose() throws IOException {
      final int regionX = Math.min(tilesX, clamp((int) Math.round(tilesX * 0.6)));
      final int regionY = Math.min(tilesY, (int) Math.ceil(regionX * 9.0 / 16));
      final ThreadLocalRandom random = ThreadLocalRandom.current();
      final int x0 = random.nextInt(tilesX - regionX + 1);
      final int y0 = random.nextInt(tilesY - regionY + 1);
      final BufferedImage region =
          new BufferedImage(regionX * TILE_SIZE, regionY * TILE_SIZE, BufferedImage.TYPE_INT_RGB);
      final Graphics2D g = region.createGraphics();
      g.setColor(BASE);
      g.fillRect(0, 0, region.getWidth(), region.getHeight());
      drawSmallMapUnderlay(g, x0, y0, regionX, regionY);
      final Path reliefTiles = baseTiles.resolveSibling("reliefTiles");
      for (int x = 0; x < regionX; x++) {
        for (int y = 0; y < regionY; y++) {
          final String name = (x0 + x) + "_" + (y0 + y) + ".png";
          drawTile(g, baseTiles.resolve(name), x, y);
          drawTile(g, reliefTiles.resolve(name), x, y);
        }
      }
      g.dispose();
      return region;
    }

    private static int clamp(final int tiles) {
      return Math.max(MIN_REGION_TILES_X, Math.min(MAX_REGION_TILES_X, tiles));
    }

    /**
     * Fills gaps where a map has no tile (eg plain sea) with the matching part of its small map.
     */
    private void drawSmallMapUnderlay(
        final Graphics2D g, final int x0, final int y0, final int regionX, final int regionY)
        throws IOException {
      for (final String extension : Constants.SMALL_MAP_EXTENSIONS) {
        final Path file = baseTiles.resolveSibling(Constants.SMALL_MAP_FILENAME + "." + extension);
        if (Files.isRegularFile(file)) {
          final BufferedImage small = ImageIO.read(file.toFile());
          if (small == null) {
            return;
          }
          final double fx = (double) small.getWidth() / (tilesX * TILE_SIZE);
          final double fy = (double) small.getHeight() / (tilesY * TILE_SIZE);
          final int sx = (int) (x0 * TILE_SIZE * fx);
          final int sy = (int) (y0 * TILE_SIZE * fy);
          g.setRenderingHint(
              RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
          g.drawImage(
              small,
              0,
              0,
              regionX * TILE_SIZE,
              regionY * TILE_SIZE,
              sx,
              sy,
              sx + (int) (regionX * TILE_SIZE * fx),
              sy + (int) (regionY * TILE_SIZE * fy),
              null);
          return;
        }
      }
    }

    private static void drawTile(final Graphics2D g, final Path file, final int x, final int y)
        throws IOException {
      if (Files.isRegularFile(file)) {
        final BufferedImage tile = ImageIO.read(file.toFile());
        if (tile != null) {
          g.drawImage(tile, x * TILE_SIZE, y * TILE_SIZE, null);
        }
      }
    }
  }
}
