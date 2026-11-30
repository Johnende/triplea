package games.strategy.engine.framework.startup.ui;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MenuBackgroundTest {
  @TempDir Path maps;

  @Test
  void withoutMapsThereIsNoBackdrop() {
    assertThat(MenuBackground.render(maps, 640)).isEmpty();
  }

  @Test
  void mapsWithTooFewTilesAreLeftOut() throws IOException {
    writeMap("tiny", 4, 3, Color.WHITE);

    assertThat(MenuBackground.render(maps, 640)).isEmpty();
  }

  @Test
  void aBrightMapIsDarkenedToA16To9Backdrop() throws IOException {
    writeMap("bright", 8, 5, new Color(0xF0, 0xF0, 0xE0));

    final BufferedImage backdrop = MenuBackground.render(maps, 640).orElseThrow();

    assertThat(backdrop.getWidth()).isEqualTo(640);
    assertThat(backdrop.getHeight()).isEqualTo(360);
    assertThat(meanBrightness(backdrop)).isLessThan(0.4f);
  }

  private void writeMap(final String name, final int tilesX, final int tilesY, final Color color)
      throws IOException {
    final Path baseTiles = maps.resolve(name).resolve("map").resolve("baseTiles");
    Files.createDirectories(baseTiles);
    final BufferedImage tile = new BufferedImage(256, 256, BufferedImage.TYPE_INT_RGB);
    final Graphics2D g = tile.createGraphics();
    g.setColor(color);
    g.fillRect(0, 0, 256, 256);
    g.dispose();
    for (int x = 0; x < tilesX; x++) {
      for (int y = 0; y < tilesY; y++) {
        ImageIO.write(tile, "png", baseTiles.resolve(x + "_" + y + ".png").toFile());
      }
    }
  }

  private static float meanBrightness(final BufferedImage image) {
    long sum = 0;
    for (int x = 0; x < image.getWidth(); x++) {
      for (int y = 0; y < image.getHeight(); y++) {
        final int rgb = image.getRGB(x, y);
        sum += Math.max((rgb >> 16) & 0xFF, Math.max((rgb >> 8) & 0xFF, rgb & 0xFF));
      }
    }
    return sum / (255f * image.getWidth() * image.getHeight());
  }
}
