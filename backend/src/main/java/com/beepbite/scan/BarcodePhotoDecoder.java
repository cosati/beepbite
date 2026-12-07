package com.beepbite.scan;

import com.beepbite.product.Barcode;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.NotFoundException;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.Result;
import com.google.zxing.common.HybridBinarizer;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import org.springframework.stereotype.Component;

/**
 * Finds an EAN-13, EAN-8 or UPC-A barcode in a photo. The image is downscaled while it is read
 * (ImageIO subsampling), so a large phone photo is never held in memory at full size.
 */
@Component
public class BarcodePhotoDecoder {
    /** Longest side, in pixels, of the image that is decoded. */
    static final int MAX_DIMENSION = 1600;
    /** Larger images are refused, which protects the Pi from images that claim huge dimensions. */
    static final long MAX_SOURCE_PIXELS = 50_000_000L;

    private static final Map<DecodeHintType, Object> HINTS = hints();

    /**
     * Returns the barcode in the photo, or empty if none is found.
     *
     * @throws UnreadableImageException if the data is not an image ImageIO can read
     */
    public Optional<Barcode> decode(InputStream photo) throws IOException {
        BufferedImage image = readDownscaled(photo);
        int width = image.getWidth();
        int height = image.getHeight();
        int[] pixels = image.getRGB(0, 0, width, height, null, 0, width);
        Optional<Barcode> barcode = decodePixels(pixels, width, height);
        if (barcode.isEmpty()) {
            barcode = decodePixels(rotateQuarterTurn(pixels, width, height), height, width);
        }
        return barcode;
    }

    static BufferedImage readDownscaled(InputStream photo) throws IOException {
        try (ImageInputStream input = ImageIO.createImageInputStream(photo)) {
            if (input == null) {
                throw new UnreadableImageException();
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new UnreadableImageException();
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if ((long) width * height > MAX_SOURCE_PIXELS) {
                    throw new UnreadableImageException(
                            "The image is larger than " + MAX_SOURCE_PIXELS / 1_000_000 + " megapixels");
                }
                int longestSide = Math.max(width, height);
                int step = Math.max(1, (longestSide + MAX_DIMENSION - 1) / MAX_DIMENSION);
                ImageReadParam param = reader.getDefaultReadParam();
                param.setSourceSubsampling(step, step, 0, 0);
                return reader.read(0, param);
            } catch (UnreadableImageException exception) {
                throw exception;
            } catch (IOException | RuntimeException exception) {
                throw new UnreadableImageException(exception);
            } finally {
                reader.dispose();
            }
        }
    }

    private static Optional<Barcode> decodePixels(int[] pixels, int width, int height) {
        BinaryBitmap bitmap = new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(width, height, pixels)));
        try {
            Result result = new MultiFormatReader().decode(bitmap, HINTS);
            return Optional.of(Barcode.parse(result.getText()));
        } catch (NotFoundException | IllegalArgumentException exception) {
            return Optional.empty();
        }
    }

    /** Turns row-major pixels clockwise. The result is {@code height} wide and {@code width} high. */
    static int[] rotateQuarterTurn(int[] pixels, int width, int height) {
        int[] rotated = new int[pixels.length];
        for (int y = 0; y < height; y++) {
            int row = y * width;
            for (int x = 0; x < width; x++) {
                rotated[x * height + (height - 1 - y)] = pixels[row + x];
            }
        }
        return rotated;
    }

    private static Map<DecodeHintType, Object> hints() {
        Map<DecodeHintType, Object> hints = new EnumMap<>(DecodeHintType.class);
        hints.put(DecodeHintType.POSSIBLE_FORMATS,
                List.of(BarcodeFormat.EAN_13, BarcodeFormat.EAN_8, BarcodeFormat.UPC_A));
        hints.put(DecodeHintType.TRY_HARDER, Boolean.TRUE);
        return Map.copyOf(hints);
    }

    /** The upload is not an image that can be read. */
    public static class UnreadableImageException extends IOException {
        UnreadableImageException() {
            super("The upload is not a readable image");
        }

        UnreadableImageException(String message) {
            super(message);
        }

        UnreadableImageException(Throwable cause) {
            super("The upload is not a readable image", cause);
        }
    }
}
