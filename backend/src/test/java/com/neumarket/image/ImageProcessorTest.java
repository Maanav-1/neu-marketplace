package com.neumarket.image;

import com.neumarket.exception.BadRequestException;
import com.neumarket.support.TestPhotos;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.core.io.ClassPathResource;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.CRC32;

import static com.neumarket.support.TestPhotos.encode;
import static com.neumarket.support.TestPhotos.fourColours;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ImageProcessorTest {

  private final ImageProcessor processor = new ImageProcessor();

  private BufferedImage process(byte[] file) throws IOException {
    byte[] stored = processor.toStoredJpeg(file);
    assertThat(stored).startsWith(0xFF, 0xD8, 0xFF);
    return ImageIO.read(new ByteArrayInputStream(stored));
  }

  /** The colours of the four quarters: top left, top right, bottom left, bottom right. */
  private static String colours(BufferedImage image) {
    StringBuilder colours = new StringBuilder();
    for (int y : new int[]{image.getHeight() / 4, image.getHeight() * 3 / 4}) {
      for (int x : new int[]{image.getWidth() / 4, image.getWidth() * 3 / 4}) {
        int rgb = image.getRGB(x, y);
        boolean red = (rgb >> 16 & 0xFF) > 128;
        boolean green = (rgb >> 8 & 0xFF) > 128;
        colours.append(red && green ? 'W' : red ? 'R' : green ? 'G' : 'B');
      }
    }
    return colours.toString();
  }

  private void expectRefused(byte[] file, String message) {
    assertThatThrownBy(() -> processor.toStoredJpeg(file))
        .isInstanceOf(BadRequestException.class).hasMessageContaining(message);
  }

  // ==================== ROTATION AND METADATA ====================

  @ParameterizedTest
  @CsvSource({"1,RGBW", "2,GRWB", "3,WBGR", "4,BWRG", "5,RBGW", "6,BRWG", "7,WGBR", "8,GWRB"})
  void phonePhotosAreTurnedUpright(int orientation, String expectedColours) throws Exception {
    byte[] photo = TestPhotos.withExif(encode(fourColours(80, 40), "jpeg"), orientation, "TestPhone");

    BufferedImage stored = process(photo);

    assertThat(colours(stored)).isEqualTo(expectedColours);
    assertThat(stored.getWidth()).isEqualTo(orientation >= 5 ? 40 : 80);
    assertThat(stored.getHeight()).isEqualTo(orientation >= 5 ? 80 : 40);
  }

  @Test
  void metadataIsRemoved() {
    byte[] photo = TestPhotos.withExif(TestPhotos.jpeg(), 1, "TestPhone");
    assertThat(new String(photo, StandardCharsets.ISO_8859_1)).contains("Exif", "TestPhone");

    assertThat(new String(processor.toStoredJpeg(photo), StandardCharsets.ISO_8859_1))
        .doesNotContain("Exif", "TestPhone");
  }

  @Test
  void webpIsConvertedAndTurnedUprightToo() throws Exception {
    byte[] webp = new ClassPathResource("images/sideways-with-gps.webp").getContentAsByteArray(); // Orientation 6

    BufferedImage stored = process(webp);

    assertThat(colours(stored)).isEqualTo("RGBW");
    assertThat(stored.getWidth()).isEqualTo(300);
    assertThat(stored.getHeight()).isEqualTo(200);
  }

  // ==================== SIZE ====================

  @ParameterizedTest
  @CsvSource({
      "1600, 1200, 1600, 1200",
      "3000, 1500, 1600, 800",
      "1000, 4000, 400, 1600",
      "5000, 4000, 1600, 1280", // Large enough to be read with only some of its pixels
      "40, 20, 40, 20" // Never enlarged
  })
  void theLongSideIsAtMost1600Pixels(int width, int height, int storedWidth, int storedHeight) throws Exception {
    BufferedImage stored = process(encode(fourColours(width, height), "png"));

    assertThat(stored.getWidth()).isEqualTo(storedWidth);
    assertThat(stored.getHeight()).isEqualTo(storedHeight);
    assertThat(colours(stored)).isEqualTo("RGBW");
  }

  /** Only a few bytes, but decoding it as announced would take gigabytes of memory. */
  @Test
  void aSmallFileWithHugeDimensionsIsRefusedBeforeDecoding() {
    ByteBuffer header = ByteBuffer.allocate(17).put("IHDR".getBytes(StandardCharsets.US_ASCII))
        .putInt(30_000).putInt(30_000).put(new byte[]{8, 2, 0, 0, 0});
    CRC32 checksum = new CRC32();
    checksum.update(header.array());
    byte[] png = ByteBuffer.allocate(33).put(new byte[]{(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'})
        .putInt(13).put(header.array()).putInt((int) checksum.getValue()).array();

    expectRefused(png, "too many pixels");
  }

  // ==================== CONTENT ====================

  @Test
  void transparentPartsBecomeWhite() throws Exception {
    BufferedImage image = new BufferedImage(40, 40, BufferedImage.TYPE_INT_ARGB); // All transparent

    assertThat(colours(process(encode(image, "png")))).isEqualTo("WWWW");
  }

  @Test
  void onlyRealPhotosAreAccepted() {
    byte[] jpeg = TestPhotos.jpeg();

    expectRefused("<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8), "Invalid file type");
    expectRefused(encode(fourColours(10, 10), "gif"), "Invalid file type");
    expectRefused(new byte[0], "Invalid file type");
    expectRefused("\u00FF\u00D8\u00FF<script>".getBytes(StandardCharsets.ISO_8859_1), "could not be read");
    expectRefused(Arrays.copyOf(jpeg, 100), "could not be read");
  }
}
