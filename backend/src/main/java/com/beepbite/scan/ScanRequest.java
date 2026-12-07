package com.beepbite.scan;

public record ScanRequest(String barcode, ScanSource source) {
}
