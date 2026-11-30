package games.strategy.engine.framework.startup.ui;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MenuBackgroundTest {
  @TempDir Path userFolder;

  @Test
  void theBuiltInPhotoIsUsedWithoutAPictureOfThePlayer() {
    final BufferedImage backdrop = MenuBackground.render(userFolder, 640).orElseThrow();

    assertThat(backdrop.getWidth()).isEqualTo(640);
    assertThat(backdrop.getHeight()).isEqualTo(360);
    assertThat(MenuBackground.class.getResource(MenuBackground.BUILT_IN)).isNotNull();
  }

  @Test
  void aPictureOfThePlayerIsUsedAndDarkened() throws IOException {
    writePicture("hintergrund.png", new Color(0xF0, 0xF0, 0xE0));

    final BufferedImage backdrop = MenuBackground.render(userFolder, 640).orElseThrow();

    assertThat(backdrop.getHeight()).isEqualTo(360);
    assertThat(meanBrightness(backdrop)).isLessThan(0.4f);
    // a plain light picture stays plain: the built-in photo would show structure
    assertThat(backdrop.getRGB(10, 10)).isEqualTo(backdrop.getRGB(600, 300));
  }

  private void writePicture(final String name, final Color color) throws IOException {
    final BufferedImage picture = new BufferedImage(800, 450, BufferedImage.TYPE_INT_RGB);
    final Graphics2D g = picture.createGraphics();
    g.setColor(color);
    g.fillRect(0, 0, 800, 450);
    g.dispose();
    ImageIO.write(picture, "png", userFolder.resolve(name).toFile());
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
