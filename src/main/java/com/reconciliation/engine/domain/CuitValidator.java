package com.reconciliation.engine.domain;

import java.util.regex.Pattern;

public final class CuitValidator {

    private static final Pattern ELEVEN_DIGITS = Pattern.compile("^\\d{11}$");
    private static final int[] WEIGHTS = {5, 4, 3, 2, 7, 6, 5, 4, 3, 2};

    private CuitValidator() {
    }

    public static String normalize(String rawCuit) {
        if (rawCuit == null) {
            return "";
        }
        return rawCuit.replaceAll("[\\s-]", "");
    }

    public static boolean isValid(String rawCuit) {
        String normalized = normalize(rawCuit);
        if (!ELEVEN_DIGITS.matcher(normalized).matches()) {
            return false;
        }
        int sum = 0;
        for (int i = 0; i < 10; i++) {
            int digit = normalized.charAt(i) - '0';
            sum += digit * WEIGHTS[i];
        }
        int expectedCheckDigit = 11 - (sum % 11);
        if (expectedCheckDigit == 11) {
            expectedCheckDigit = 0;
        } else if (expectedCheckDigit == 10) {
            expectedCheckDigit = 9;
        }
        int actualCheckDigit = normalized.charAt(10) - '0';
        return actualCheckDigit == expectedCheckDigit;
    }
}
