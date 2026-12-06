package com.beepbite.product;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class BarcodeTests {
    @Test
    void acceptsValidEan13AndEan8() {
        assertEquals("4006381333931", Barcode.parse("4006381333931").value());
        assertEquals("96385074", Barcode.parse("96385074").value());
    }

    @Test
    void normalizesUpcAToEan13() {
        assertEquals("0036000291452", Barcode.parse("036000291452").value());
    }

    @Test
    void trimsSurroundingWhitespace() {
        assertEquals("0036000291452", Barcode.parse(" 036000291452 ").value());
    }

    @ParameterizedTest
    @ValueSource(strings = {"4006381333932", "96385075", "036000291453"})
    void rejectsInvalidCheckDigits(String value) {
        assertThrows(IllegalArgumentException.class, () -> Barcode.parse(value));
    }

    @ParameterizedTest
    @ValueSource(strings = {"123", "123456789", "400638133393A", "٤٠٠٦٣٨١٣٣٣٩٣١"})
    void rejectsUnsupportedLengthsAndNonAsciiDigits(String value) {
        assertThrows(IllegalArgumentException.class, () -> Barcode.parse(value));
    }
}