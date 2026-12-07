package com.beepbite.scan;

public enum ScanResult {
    /** The product was already in the local database. */
    KNOWN,
    /** A provider found the product, and it is now saved locally. */
    NEW,
    /** No provider knows the barcode. */
    NOT_FOUND,
    /** Every provider that was asked failed, so the barcode could not be looked up. */
    ERROR,
    /** No valid EAN-13, EAN-8 or UPC-A barcode was found in an uploaded photo. */
    NO_BARCODE
}
