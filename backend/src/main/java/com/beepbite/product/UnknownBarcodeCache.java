package com.beepbite.product;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Remembers barcodes that every provider reported as unknown, so repeated scans of the same
 * unknown code do not call the providers again until the entry expires.
 */
public class UnknownBarcodeCache {
    static final int MAX_ENTRIES = 1000;

    private final Map<Barcode, Instant> expiryByBarcode = new ConcurrentHashMap<>();
    private final Duration timeToLive;
    private final Clock clock;

    public UnknownBarcodeCache(Duration timeToLive, Clock clock) {
        this.timeToLive = timeToLive;
        this.clock = clock;
    }

    public boolean isKnownMiss(Barcode barcode) {
        Instant expiry = expiryByBarcode.get(barcode);
        if (expiry == null) {
            return false;
        }
        if (!clock.instant().isBefore(expiry)) {
            expiryByBarcode.remove(barcode, expiry);
            return false;
        }
        return true;
    }

    /** Drops a cached miss, for example when the user creates a product with this barcode. */
    public void forget(Barcode barcode) {
        expiryByBarcode.remove(barcode);
    }

    public void recordMiss(Barcode barcode) {
        if (timeToLive.isZero() || timeToLive.isNegative()) {
            return;
        }
        Instant now = clock.instant();
        if (expiryByBarcode.size() >= MAX_ENTRIES) {
            expiryByBarcode.values().removeIf(expiry -> !now.isBefore(expiry));
            if (expiryByBarcode.size() >= MAX_ENTRIES) {
                return;
            }
        }
        expiryByBarcode.put(barcode, now.plus(timeToLive));
    }
}
