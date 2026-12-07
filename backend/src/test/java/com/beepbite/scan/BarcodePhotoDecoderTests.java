package com.beepbite.scan;

import static com.beepbite.scan.SampleBarcodeImages.barcode;
import static com.beepbite.scan.SampleBarcodeImages.blank;
import static com.beepbite.scan.SampleBarcodeImages.jpeg;
import static com.beepbite.scan.SampleBarcodeImages.photo;
import static com.beepbite.scan.SampleBarcodeImages.png;
import static com.beepbite.scan.SampleBarcodeImages.pngHeaderOnly;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.beepbite.product.Barcode;
import com.google.zxing.BarcodeFormat;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class BarcodePhotoDecoderTests {
    private final BarcodePhotoDecoder decoder = new BarcodePhotoDecoder();

    @Test
    void decodesEan13() throws IOException {
        assertEquals("4006381333931", decode(png(barcode("4006381333931", BarcodeFormat.EAN_13, 400))));
    }

    @Test
    void decodesEan8() throws IOException {
        assertEquals("96385074", decode(png(barcode("96385074", BarcodeFormat.EAN_8, 300))));
    }

    @Test
    void decodesUpcAAsEan13WithALeadingZero() throws IOException {
        assertEquals("0036000291452", decode(png(barcode("036000291452", BarcodeFormat.UPC_A, 400))));
    }

    @Test
    void downscalesALargePhotoBeforeDecoding() throws IOException {
        byte[] largePhoto = jpeg(photo(4000, 3000, barcode("4006381333931", BarcodeFormat.EAN_13, 1500), false));

        BufferedImage read = BarcodePhotoDecoder.readDownscaled(new ByteArrayInputStream(largePhoto));
        assertTrue(Math.max(read.getWidth(), read.getHeight()) <= BarcodePhotoDecoder.MAX_DIMENSION,
                "read at " + read.getWidth() + "x" + read.getHeight());
        assertEquals("4006381333931", decode(largePhoto));
    }

    @Test
    void keepsASmallPhotoAtFullSize() throws IOException {
        BufferedImage read = BarcodePhotoDecoder.readDownscaled(new ByteArrayInputStream(png(blank(800, 600))));

        assertEquals(800, read.getWidth());
        assertEquals(600, read.getHeight());
    }

    @Test
    void decodesABarcodeTurnedAQuarterTurn() throws IOException {
        byte[] turned = png(photo(1200, 1600, barcode("4006381333931", BarcodeFormat.EAN_13, 600), true));

        assertEquals("4006381333931", decode(turned));
    }

    @Test
    void decodesAnUpsideDownBarcode() throws IOException {
        BufferedImage upright = barcode("4006381333931", BarcodeFormat.EAN_13, 400);
        BufferedImage upsideDown = new BufferedImage(upright.getWidth(), upright.getHeight(),
                BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < upright.getHeight(); y++) {
            for (int x = 0; x < upright.getWidth(); x++) {
                upsideDown.setRGB(upright.getWidth() - 1 - x, upright.getHeight() - 1 - y, upright.getRGB(x, y));
            }
        }

        assertEquals("4006381333931", decode(png(upsideDown)));
    }

    @Test
    void findsNothingInAPhotoWithoutABarcode() throws IOException {
        Optional<Barcode> result = decoder.decode(new ByteArrayInputStream(png(blank(800, 600))));

        assertTrue(result.isEmpty());
    }

    @Test
    void ignoresOtherBarcodeFormats() throws IOException {
        byte[] code128 = png(barcode("BEEPBITE-42", BarcodeFormat.CODE_128, 500));

        assertTrue(decoder.decode(new ByteArrayInputStream(code128)).isEmpty());
    }

    @Test
    void refusesDataThatIsNotAnImage() {
        byte[] text = "not an image".getBytes(StandardCharsets.US_ASCII);

        assertThrows(BarcodePhotoDecoder.UnreadableImageException.class,
                () -> decoder.decode(new ByteArrayInputStream(text)));
    }

    @Test
    void refusesImagesThatClaimHugeDimensions() {
        byte[] bomb = pngHeaderOnly(20_000, 20_000);

        BarcodePhotoDecoder.UnreadableImageException exception = assertThrows(
                BarcodePhotoDecoder.UnreadableImageException.class,
                () -> decoder.decode(new ByteArrayInputStream(bomb)));
        assertEquals("The image is larger than 50 megapixels", exception.getMessage());
    }

    @Test
    void rotatesPixelsClockwise() {
        // 3 wide, 2 high:  1 2 3      turned:  4 1
        //                  4 5 6               5 2
        //                                      6 3
        int[] rotated = BarcodePhotoDecoder.rotateQuarterTurn(new int[] {1, 2, 3, 4, 5, 6}, 3, 2);

        assertArrayEquals(new int[] {4, 1, 5, 2, 6, 3}, rotated);
    }

    private String decode(byte[] image) throws IOException {
        return decoder.decode(new ByteArrayInputStream(image)).orElseThrow().value();
    }
}
