package com.neumarket.image;

import com.drew.imaging.jpeg.JpegMetadataReader;
import com.drew.imaging.jpeg.JpegSegmentType;
import com.drew.imaging.riff.RiffHandler;
import com.drew.imaging.riff.RiffReader;
import com.drew.lang.ByteArrayReader;
import com.drew.lang.StreamReader;
import com.drew.metadata.Metadata;
import com.drew.metadata.exif.ExifIFD0Directory;
import com.drew.metadata.exif.ExifReader;
import lombok.extern.slf4j.Slf4j;

import java.awt.geom.AffineTransform;
import java.io.ByteArrayInputStream;
import java.util.List;

/**
 * How a photo has to be turned to be upright. Phones store the picture the way the sensor saw it
 * and note the rotation in the EXIF data. The values 1 to 8 are defined by the EXIF standard.
 */
@Slf4j
final class ExifOrientation {

  private static final int UPRIGHT = 1;

  private ExifOrientation() {
  }

  /** Only the EXIF part of the file is read. Without a usable value the photo is taken to be upright. */
  static int read(byte[] file, ImageFormat format) {
    Metadata metadata = new Metadata();
    try {
      if (format == ImageFormat.JPEG) {
        metadata = JpegMetadataReader.readMetadata(new ByteArrayInputStream(file), List.of(new ExifReader()));
      } else if (format == ImageFormat.WEBP) {
        new RiffReader().processRiff(new StreamReader(new ByteArrayInputStream(file)), new WebpExifHandler(metadata));
      }
      for (ExifIFD0Directory directory : metadata.getDirectoriesOfType(ExifIFD0Directory.class)) {
        Integer orientation = directory.getInteger(ExifIFD0Directory.TAG_ORIENTATION);
        if (orientation != null && orientation >= 1 && orientation <= 8) {
          return orientation;
        }
      }
    } catch (Exception e) {
      log.debug("Ignoring unreadable EXIF data", e);
    }
    return UPRIGHT;
  }

  static boolean swapsWidthAndHeight(int orientation) {
    return orientation >= 5;
  }

  /** Turns an image of the given size upright. The result starts at (0, 0) again. */
  static AffineTransform transform(int orientation, int width, int height) {
    return switch (orientation) {
      case 2 -> new AffineTransform(-1, 0, 0, 1, width, 0); // Mirrored
      case 3 -> new AffineTransform(-1, 0, 0, -1, width, height); // Upside down
      case 4 -> new AffineTransform(1, 0, 0, -1, 0, height);
      case 5 -> new AffineTransform(0, 1, 1, 0, 0, 0);
      case 6 -> new AffineTransform(0, 1, -1, 0, height, 0); // Turn clockwise
      case 7 -> new AffineTransform(0, -1, -1, 0, height, width);
      case 8 -> new AffineTransform(0, -1, 1, 0, 0, width); // Turn anticlockwise
      default -> new AffineTransform();
    };
  }

  private record WebpExifHandler(Metadata metadata) implements RiffHandler {

    @Override
    public boolean shouldAcceptRiffIdentifier(String identifier) {
      return identifier.equals("WEBP");
    }

    @Override
    public boolean shouldAcceptChunk(String fourCC) {
      return fourCC.equals("EXIF");
    }

    @Override
    public boolean shouldAcceptList(String fourCC) {
      return false;
    }

    @Override
    public void processChunk(String fourCC, byte[] payload) {
      ExifReader exif = new ExifReader();
      if (ExifReader.startsWithJpegExifPreamble(payload)) {
        exif.readJpegSegments(List.of(payload), metadata, JpegSegmentType.APP1);
      } else {
        exif.extract(new ByteArrayReader(payload), metadata);
      }
    }

    @Override
    public void addError(String message) {
      log.debug("Ignoring unreadable WebP metadata: {}", message);
    }
  }
}
