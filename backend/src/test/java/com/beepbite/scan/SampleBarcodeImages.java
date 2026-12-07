package com.beepbite.scan;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.MultiFormatWriter;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;
import javax.imageio.ImageIO;

/** Sample barcode images for tests, drawn with ZXing's own encoder. */
final class SampleBarcodeImages {
    private SampleBarcodeImages() {
    }

    /** A clean barcode on a white background, about {@code width} pixels wide. */
    static BufferedImage barcode(String digits, BarcodeFormat format, int width) {
        BitMatrix matrix = encode(digits, format, width, width / 3);
        BufferedImage image = new BufferedImage(matrix.getWidth(), matrix.getHeight(), BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < matrix.getHeight(); y++) {
            for (int x = 0; x < matrix.getWidth(); x++) {
                image.setRGB(x, y, matrix.get(x, y) ? 0x000000 : 0xFFFFFF);
            }
        }
        return image;
    }

    /**
     * A photo-sized image (grey background, slightly dark) with the barcode somewhere in it,
     * optionally turned by a quarter turn.
     */
    static BufferedImage photo(int width, int height, BufferedImage barcode, boolean quarterTurn) {
        BufferedImage photo = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = photo.createGraphics();
        graphics.setColor(new Color(0x9A, 0x96, 0x90));
        graphics.fillRect(0, 0, width, height);
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        int left = width / 5;
        int top = height / 4;
        if (quarterTurn) {
            AffineTransform transform = new AffineTransform();
            transform.translate(left + barcode.getHeight(), top);
            transform.rotate(Math.PI / 2);
            graphics.drawImage(barcode, transform, null);
        } else {
            graphics.drawImage(barcode, left, top, null);
        }
        graphics.dispose();
        return photo;
    }

    static BufferedImage blank(int width, int height) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(Color.WHITE);
        graphics.fillRect(0, 0, width, height);
        graphics.dispose();
        return image;
    }

    static byte[] png(BufferedImage image) {
        return write(image, "png");
    }

    static byte[] jpeg(BufferedImage image) {
        return write(image, "jpg");
    }

    /**
     * The start of a PNG file that claims the given dimensions but holds no pixel data, like an
     * image built to exhaust memory.
     */
    static byte[] pngHeaderOnly(int width, int height) {
        byte[] signature = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
        ByteBuffer header = ByteBuffer.allocate(13)
                .putInt(width).putInt(height)
                .put((byte) 8).put((byte) 2).put((byte) 0).put((byte) 0).put((byte) 0);
        byte[] type = "IHDR".getBytes(StandardCharsets.US_ASCII);
        CRC32 crc = new CRC32();
        crc.update(type);
        crc.update(header.array());
        return ByteBuffer.allocate(signature.length + 4 + 4 + 13 + 4)
                .put(signature)
                .putInt(13)
                .put(type)
                .put(header.array())
                .putInt((int) crc.getValue())
                .array();
    }

    private static BitMatrix encode(String digits, BarcodeFormat format, int width, int height) {
        try {
            return new MultiFormatWriter().encode(digits, format, width, height);
        } catch (WriterException exception) {
            throw new IllegalArgumentException(exception);
        }
    }

    private static byte[] write(BufferedImage image, String format) {
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            ImageIO.write(image, format, output);
            return output.toByteArray();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
