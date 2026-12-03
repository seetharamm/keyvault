package com.keyvault.core;

import java.security.SecureRandom;

/** Random value generator. */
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
}
