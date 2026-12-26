package com.neumarket.image;

import com.twelvemonkeys.imageio.plugins.webp.WebPImageReaderSpi;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import java.io.IOException;
import java.util.Arrays;
import java.util.Optional;

/**
 * The photo formats people may upload. Told apart by the first bytes of the file, because the
 * name and type a browser sends can say anything.
 */
enum ImageFormat {

  JPEG {
    @Override
    boolean matches(byte[] file) {
      return hasBytesAt(file, 0, 0xFF, 0xD8, 0xFF);
    }

    @Override
    ImageReader newReader() {
      return ImageIO.getImageReadersByFormatName("jpeg").next();
    }
  },

  PNG {
    @Override
    boolean matches(byte[] file) {
      return hasBytesAt(file, 0, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A);
    }

    @Override
    ImageReader newReader() {
      return ImageIO.getImageReadersByFormatName("png").next();
    }
  },

  WEBP {
    @Override
    boolean matches(byte[] file) {
      return hasBytesAt(file, 0, 'R', 'I', 'F', 'F') && hasBytesAt(file, 8, 'W', 'E', 'B', 'P');
    }

    @Override
    ImageReader newReader() throws IOException {
      return new WebPImageReaderSpi().createReaderInstance(null); // Not part of the JDK
    }
  };

  abstract boolean matches(byte[] file);

  abstract ImageReader newReader() throws IOException;

  static Optional<ImageFormat> of(byte[] file) {
    return Arrays.stream(values()).filter(format -> format.matches(file)).findFirst();
  }

  private static boolean hasBytesAt(byte[] file, int offset, int... expected) {
    if (file.length < offset + expected.length) {
      return false;
    }
    for (int i = 0; i < expected.length; i++) {
      if ((file[offset + i] & 0xFF) != expected[i]) {
        return false;
      }
    }
    return true;
  }
}
