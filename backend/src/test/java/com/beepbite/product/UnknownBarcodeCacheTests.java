package com.beepbite.product;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class UnknownBarcodeCacheTests {
    private static final Barcode BARCODE = Barcode.parse("4006381333931");

    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-07T12:00:00Z"));

    @Test
    void remembersAMissUntilItExpires() {
        UnknownBarcodeCache cache = new UnknownBarcodeCache(Duration.ofHours(1), clock);

        cache.recordMiss(BARCODE);
        clock.advance(Duration.ofMinutes(59));
        assertTrue(cache.isKnownMiss(BARCODE));

        clock.advance(Duration.ofMinutes(1));
        assertFalse(cache.isKnownMiss(BARCODE));
    }

    @Test
    void doesNotReportBarcodesThatWereNeverRecorded() {
        UnknownBarcodeCache cache = new UnknownBarcodeCache(Duration.ofHours(1), clock);

        assertFalse(cache.isKnownMiss(BARCODE));
    }

    @Test
    void zeroTimeToLiveDisablesTheCache() {
        UnknownBarcodeCache cache = new UnknownBarcodeCache(Duration.ZERO, clock);

        cache.recordMiss(BARCODE);

        assertFalse(cache.isKnownMiss(BARCODE));
    }

    @Test
    void dropsExpiredEntriesToMakeRoomWhenFull() {
        UnknownBarcodeCache cache = new UnknownBarcodeCache(Duration.ofHours(1), clock);
        for (int index = 0; index < UnknownBarcodeCache.MAX_ENTRIES; index++) {
            cache.recordMiss(ean13(index));
        }

        cache.recordMiss(BARCODE);
        assertFalse(cache.isKnownMiss(BARCODE), "a full cache of live entries skips new misses");

        clock.advance(Duration.ofHours(2));
        cache.recordMiss(BARCODE);
        assertTrue(cache.isKnownMiss(BARCODE));
    }

    private static Barcode ean13(int number) {
        String body = String.format("200%09d", number);
        int sum = 0;
        for (int index = 0; index < body.length(); index++) {
            sum += (body.charAt(index) - '0') * (index % 2 == 0 ? 1 : 3);
        }
        return Barcode.parse(body + (10 - sum % 10) % 10);
    }

    private static final class MutableClock extends Clock {
        private Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }
    }
}
