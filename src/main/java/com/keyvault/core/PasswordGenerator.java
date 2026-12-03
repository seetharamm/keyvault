package com.keyvault.core;

import java.security.SecureRandom;

/** Random value generator and a simple entropy-based strength estimate. */
public final class PasswordGenerator {

    public static final String UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ";
    public static final String LOWER = "abcdefghijkmnopqrstuvwxyz";
    public static final String DIGITS = "23456789";
    public static final String SYMBOLS = "!@#$%^&*()-_=+[]{};:,.?";
    private static final SecureRandom RANDOM = new SecureRandom();

    private PasswordGenerator() {}

    /** Generates a value with at least one character from each selected class. */
    public static String generate(int length, boolean upper, boolean lower, boolean digits, boolean symbols) {
        StringBuilder pool = new StringBuilder();
        if (upper) pool.append(UPPER);
        if (lower) pool.append(LOWER);
        if (digits) pool.append(DIGITS);
        if (symbols) pool.append(SYMBOLS);
        if (pool.length() == 0) throw new IllegalArgumentException("Select at least one character type");
        String[] required = {upper ? UPPER : null, lower ? LOWER : null, digits ? DIGITS : null, symbols ? SYMBOLS : null};
        int n = Math.max(length, 4);
        char[] out = new char[n];
        int i = 0;
        for (String r : required) if (r != null && i < n) out[i++] = r.charAt(RANDOM.nextInt(r.length()));
        while (i < n) out[i++] = pool.charAt(RANDOM.nextInt(pool.length()));
        for (int j = n - 1; j > 0; j--) {
            int k = RANDOM.nextInt(j + 1);
            char t = out[j]; out[j] = out[k]; out[k] = t;
        }
        return new String(out);
    }

    public static double estimateBits(String s) {
        if (s == null || s.isEmpty()) return 0;
        boolean lo = false, up = false, di = false, sy = false;
        for (char c : s.toCharArray()) {
            if (Character.isLowerCase(c)) lo = true;
            else if (Character.isUpperCase(c)) up = true;
            else if (Character.isDigit(c)) di = true;
            else sy = true;
        }
        int pool = (lo ? 26 : 0) + (up ? 26 : 0) + (di ? 10 : 0) + (sy ? 32 : 0);
        long distinct = s.chars().distinct().count();
        double effectiveLen = Math.min(s.length(), distinct * 2.0);
        return effectiveLen * Math.log(Math.max(pool, 2)) / Math.log(2);
    }

    /** 0 = empty, 1 = weak, 2 = fair, 3 = good, 4 = strong. */
    public static int strength(String s) {
        if (s == null || s.isEmpty()) return 0;
        double b = estimateBits(s);
        return b < 40 ? 1 : b < 60 ? 2 : b < 80 ? 3 : 4;
    }

    public static String label(int strength) {
        return switch (strength) { case 1 -> "Weak"; case 2 -> "Fair"; case 3 -> "Good"; case 4 -> "Strong"; default -> ""; };
    }
}
