package com.beepbite.product;

public record Barcode(String value) {
    public Barcode {
        value = canonicalize(value);
    }

    public static Barcode parse(String value) {
        return new Barcode(value);
    }

    private static String canonicalize(String input) {
        if (input == null) {
            throw new IllegalArgumentException("Barcode is required");
        }

        String digits = input.strip();
        if (digits.isEmpty() || !containsOnlyAsciiDigits(digits)) {
            throw new IllegalArgumentException("Barcode must contain only ASCII digits");
        }

        String canonical = digits.length() == 12 ? "0" + digits : digits;
        if (canonical.length() != 8 && canonical.length() != 13) {
            throw new IllegalArgumentException("Barcode must be EAN-8, EAN-13, or UPC-A");
        }
        if (!hasValidCheckDigit(canonical)) {
            throw new IllegalArgumentException("Barcode has an invalid check digit");
        }

        return canonical;
    }

    private static boolean containsOnlyAsciiDigits(String value) {
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            if (character < '0' || character > '9') {
                return false;
            }
        }
        return true;
    }

    private static boolean hasValidCheckDigit(String digits) {
        int sum = 0;
        int weight = 3;
        for (int index = digits.length() - 2; index >= 0; index--) {
            sum += (digits.charAt(index) - '0') * weight;
            weight = weight == 3 ? 1 : 3;
        }

        int expectedCheckDigit = (10 - sum % 10) % 10;
        return expectedCheckDigit == digits.charAt(digits.length() - 1) - '0';
    }
}