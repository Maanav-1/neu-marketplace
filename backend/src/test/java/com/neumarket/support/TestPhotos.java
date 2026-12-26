package com.neumarket.support;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

public final class TestPhotos {

  private TestPhotos() {
  }

  /** Red and green on top, blue and white below, so that any turn or flip shows. */
  public static BufferedImage fourColours(int width, int height) {
    BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
    Graphics2D graphics = image.createGraphics();
    Color[] colours = {Color.RED, Color.GREEN, Color.BLUE, Color.WHITE};
    for (int i = 0; i < colours.length; i++) {
      graphics.setColor(colours[i]);
      graphics.fillRect(i % 2 * width / 2, i / 2 * height / 2, width / 2, height / 2);
    }
    graphics.dispose();
    return image;
  }

  public static byte[] encode(BufferedImage image, String format) {
    ByteArrayOutputStream file = new ByteArrayOutputStream();
    try {
      ImageIO.write(image, format, file);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    return file.toByteArray();
  }

  public static byte[] jpeg() {
    return encode(fourColours(40, 20), "jpeg");
  }

  /** Adds the EXIF block a phone would write, with an orientation and the camera's name. */
  public static byte[] withExif(byte[] jpeg, int orientation, String camera) {
    byte[] cameraBytes = (camera + "\0").getBytes(StandardCharsets.US_ASCII);
    ByteBuffer exif = ByteBuffer.allocate(6 + 8 + 2 + 2 * 12 + 4 + cameraBytes.length);
    exif.put("Exif\0\0".getBytes(StandardCharsets.US_ASCII));
    exif.put("MM".getBytes(StandardCharsets.US_ASCII)).putShort((short) 42).putInt(8); // TIFF header
    exif.putShort((short) 2); // Number of entries
    exif.putShort((short) 0x010F).putShort((short) 2).putInt(cameraBytes.length).putInt(38); // Camera maker, as text
    exif.putShort((short) 0x0112).putShort((short) 3).putInt(1).putShort((short) orientation).putShort((short) 0);
    exif.putInt(0).put(cameraBytes);

    ByteBuffer result = ByteBuffer.allocate(jpeg.length + 4 + exif.capacity());
    result.put(jpeg, 0, 2);
    result.putShort((short) 0xFFE1).putShort((short) (exif.capacity() + 2)).put(exif.array());
    result.put(jpeg, 2, jpeg.length - 2);
    return result.array();
  }
}
