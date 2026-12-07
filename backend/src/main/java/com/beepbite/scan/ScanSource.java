package com.beepbite.scan;

/** Where a scanned barcode came from. Every input path posts to the same scan endpoint. */
public enum ScanSource {
    MANUAL,
    PHOTO,
    USB,
    CAMERA
}
