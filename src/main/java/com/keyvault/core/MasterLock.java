package com.keyvault.core;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** In-memory master password used to lock the UI. Only a salted PBKDF2 hash is kept. */
public final class MasterLock {

    public static final int MIN_LENGTH = 8;
    private static final int ITERATIONS = 120_000;
    private final SecureRandom random = new SecureRandom();
    private byte[] salt;
    private byte[] hash;

    public synchronized boolean isSet() { return hash != null; }

    public synchronized void set(char[] password) {
        if (password.length < MIN_LENGTH) throw new IllegalArgumentException("Use at least " + MIN_LENGTH + " characters");
        salt = new byte[16];
        random.nextBytes(salt);
        hash = derive(password, salt);
    }

    public synchronized boolean verify(char[] password) {
        return hash != null && MessageDigest.isEqual(hash, derive(password, salt));
    }

    private static byte[] derive(char[] password, byte[] salt) {
        PBEKeySpec spec = new PBEKeySpec(password, salt, ITERATIONS, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        } finally {
            spec.clearPassword();
        }
    }

    public static void wipe(char[] c) { if (c != null) Arrays.fill(c, '\0'); }
}
