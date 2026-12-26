package com.neumarket.image;

import com.neumarket.exception.BadRequestException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.concurrent.Semaphore;

/**
 * Turns an uploaded photo into the JPEG that is stored: upright, at most 1600 pixels on its long
 * side, on a white background, and without metadata such as the GPS position it was taken at.
 *
 * Decoding and drawing the picture again also means that nothing else hidden in the uploaded file
 * is ever published.
 */
@Component
@Slf4j
public class ImageProcessor {

  static final int MAX_LONG_SIDE = 1600;

  // Enough for a 48 megapixel phone. Checked before decoding: a small file can unpack to a huge picture.
  static final int MAX_PIXELS = 50_000_000;

  // Larger photos are read with only every second (or third...) pixel, which saves most of the memory
  private static final int MAX_DECODED_PIXELS = 16_000_000;

  private static final float JPEG_QUALITY = 0.85f;

  // Each photo needs up to about 100 MB for a moment, so only a few are processed at a time
  private final Semaphore slots = new Semaphore(2);

  /**
   * @throws BadRequestException if the file is not a photo we accept, whatever it claims to be
   */
  public byte[] toStoredJpeg(byte[] file) {
    ImageFormat format = ImageFormat.of(file)
        .orElseThrow(() -> new BadRequestException("Invalid file type. Allowed: JPEG, PNG, WebP"));

    slots.acquireUninterruptibly();
    try {
      BufferedImage photo = shrink(decode(file, format));
      return encode(turnUpright(photo, ExifOrientation.read(file, format)));
    } catch (BadRequestException e) {
      throw e;
    } catch (IOException | RuntimeException e) { // The decoders throw all kinds of exceptions on broken files
      log.debug("Could not process an uploaded photo", e);
      throw new BadRequestException("This photo could not be read. Please try another one.");
    } finally {
      slots.release();
    }
  }

  private BufferedImage decode(byte[] file, ImageFormat format) throws IOException {
    ImageReader reader = format.newReader();
    try (ImageInputStream input = new MemoryCacheImageInputStream(new ByteArrayInputStream(file))) {
      reader.setInput(input, true, true);
      long pixels = (long) reader.getWidth(0) * reader.getHeight(0);
      if (pixels > MAX_PIXELS) {
        throw new BadRequestException("This photo has too many pixels. Photos can have up to 50 megapixels.");
      }

      int step = (int) Math.ceil(Math.sqrt((double) pixels / MAX_DECODED_PIXELS));
      ImageReadParam everyNthPixel = reader.getDefaultReadParam();
      everyNthPixel.setSourceSubsampling(step, step, 0, 0);
      return reader.read(0, everyNthPixel);
    } finally {
      reader.dispose();
    }
  }

  private BufferedImage shrink(BufferedImage image) {
    // Going straight to less than half the size would skip pixels and leave jagged edges
    while (longSide(image) > 2 * MAX_LONG_SIDE) {
      image = redraw(image, 0.5);
    }
    return redraw(image, Math.min(1, (double) MAX_LONG_SIDE / longSide(image)));
  }

  private BufferedImage redraw(BufferedImage image, double scale) {
    int width = Math.max(1, (int) Math.round(image.getWidth() * scale));
    int height = Math.max(1, (int) Math.round(image.getHeight() * scale));
    BufferedImage canvas = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
    Graphics2D graphics = canvas.createGraphics();
    try {
      graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      graphics.drawImage(image, 0, 0, width, height, Color.WHITE, null); // White shows through transparent parts
    } finally {
      graphics.dispose();
    }
    return canvas;
  }

  private BufferedImage turnUpright(BufferedImage image, int orientation) {
    int width = image.getWidth();
    int height = image.getHeight();
    BufferedImage canvas = ExifOrientation.swapsWidthAndHeight(orientation)
        ? new BufferedImage(height, width, BufferedImage.TYPE_INT_RGB)
        : new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
    Graphics2D graphics = canvas.createGraphics();
    try {
      graphics.drawImage(image, ExifOrientation.transform(orientation, width, height), null);
    } finally {
      graphics.dispose();
    }
    return canvas;
  }

  private byte[] encode(BufferedImage image) throws IOException {
    ByteArrayOutputStream jpeg = new ByteArrayOutputStream();
    ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
    try (ImageOutputStream output = new MemoryCacheImageOutputStream(jpeg)) {
      ImageWriteParam settings = writer.getDefaultWriteParam();
      settings.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
      settings.setCompressionQuality(JPEG_QUALITY);
      writer.setOutput(output);
      writer.write(null, new IIOImage(image, null, null), settings);
    } finally {
      writer.dispose();
    }
    return jpeg.toByteArray();
  }

  private static int longSide(BufferedImage image) {
    return Math.max(image.getWidth(), image.getHeight());
  }
}
