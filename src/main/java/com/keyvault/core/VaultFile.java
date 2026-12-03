package com.keyvault.core;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Password-encrypted export/import. Format: "KVLT" | version(1) | salt(16) | iv(12) | AES-256-GCM ciphertext.
 * The key is derived with PBKDF2-HMAC-SHA256; the header is authenticated as AAD.
 */
public final class VaultFile {

    public static final class BadPasswordException extends Exception {
        public BadPasswordException() { super("Wrong password, or the file is damaged"); }
    }

    private static final byte[] MAGIC = {'K', 'V', 'L', 'T'};
    private static final int VERSION = 1;
    private static final int SALT = 16, IV = 12, HEADER = 4 + 1 + SALT + IV;
    private static final int ITERATIONS = 210_000;
    private static final int MAX_BYTES = 64 * 1024 * 1024;
    private static final SecureRandom RANDOM = new SecureRandom();

    private VaultFile() {}

    public static byte[] encrypt(char[] password, List<Entry> entries) throws GeneralSecurityException {
        byte[] salt = new byte[SALT], iv = new byte[IV];
        RANDOM.nextBytes(salt);
        RANDOM.nextBytes(iv);
        byte[] header = ByteBuffer.allocate(HEADER).put(MAGIC).put((byte) VERSION).put(salt).put(iv).array();
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, key(password, salt), new GCMParameterSpec(128, iv));
        c.updateAAD(header);
        byte[] ct = c.doFinal(serialize(entries).getBytes(StandardCharsets.UTF_8));
        return ByteBuffer.allocate(HEADER + ct.length).put(header).put(ct).array();
    }

    public static List<Entry> decrypt(char[] password, byte[] data) throws GeneralSecurityException, BadPasswordException {
        if (data.length < HEADER + 16 || data.length > MAX_BYTES || !Arrays.equals(Arrays.copyOf(data, 4), MAGIC)
                || data[4] != VERSION) {
            throw new GeneralSecurityException("Not a KeyVault export file");
        }
        byte[] salt = Arrays.copyOfRange(data, 5, 5 + SALT);
        byte[] iv = Arrays.copyOfRange(data, 5 + SALT, HEADER);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, key(password, salt), new GCMParameterSpec(128, iv));
        c.updateAAD(data, 0, HEADER);
        try {
            byte[] plain = c.doFinal(data, HEADER, data.length - HEADER);
            return parse(new String(plain, StandardCharsets.UTF_8));
        } catch (AEADBadTagException e) {
            throw new BadPasswordException();
        }
    }

    static SecretKey key(char[] password, byte[] salt) throws GeneralSecurityException {
        PBEKeySpec spec = new PBEKeySpec(password, salt, ITERATIONS, 256);
        try {
            return new SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded(), "AES");
        } finally {
            spec.clearPassword();
        }
    }

    /** Parsed contents of a persisted vault: databases in order plus the active one. */
    record Dump(Map<String, List<Entry>> dbs, String active) {}

    // One entry per line; every field is Base64 so tabs and newlines in values are harmless.
    static String serialize(List<Entry> entries) { return lines(entries, false); }

    static String serializeAll(Map<String, List<Entry>> dbs, String active) {
        StringBuilder sb = new StringBuilder();
        sb.append("A\t").append(b64(active)).append('\n');
        for (Map.Entry<String, List<Entry>> d : dbs.entrySet()) {
            sb.append("D\t").append(b64(d.getKey())).append('\n');
            sb.append(lines(d.getValue(), true));
        }
        return sb.toString();
    }

    private static String b64(String s) { return Base64.getEncoder().encodeToString(s.getBytes(StandardCharsets.UTF_8)); }

    private static String lines(List<Entry> entries, boolean history) {
        StringBuilder sb = new StringBuilder();
        for (Entry e : entries) {
            List<String> f = new ArrayList<>(List.of(e.id().toString(), e.key(), e.value(), e.category(), e.note(),
                    e.favorite() ? "1" : "0", Long.toString(e.createdAt().toEpochMilli()),
                    Long.toString(e.updatedAt().toEpochMilli()),
                    e.expiresAt() == null ? "" : Long.toString(e.expiresAt().toEpochMilli())));
            if (history) {
                StringBuilder h = new StringBuilder();
                for (Entry.Version v : e.history()) {
                    if (h.length() > 0) h.append(',');
                    h.append(v.at().toEpochMilli()).append(':').append(b64(v.value()));
                }
                f.add(h.toString());
            }
            for (int i = 0; i < f.size(); i++) {
                if (i > 0) sb.append('\t');
                sb.append(b64(f.get(i)));
            }
            sb.append('\n');
        }
        return sb.toString();
    }

    static List<Entry> parse(String text) throws GeneralSecurityException {
        List<Entry> out = new ArrayList<>();
        for (List<Entry> l : parseAll(text).dbs().values()) out.addAll(l);
        return out;
    }

    static Dump parseAll(String text) throws GeneralSecurityException {
        Map<String, List<Entry>> dbs = new LinkedHashMap<>();
        String active = null;
        List<Entry> cur = null;
        for (String line : text.split("\n")) {
            if (line.isEmpty()) continue;
            String[] p = line.split("\t", -1);
            try {
                if (p.length == 2 && p[0].equals("A")) { active = unb64(p[1]); continue; }
                if (p.length == 2 && p[0].equals("D")) {
                    cur = dbs.computeIfAbsent(unb64(p[1]), k -> new ArrayList<>());
                    continue;
                }
                if (p.length != 9 && p.length != 10) throw new GeneralSecurityException("Corrupt export file");
                if (cur == null) cur = dbs.computeIfAbsent("default", k -> new ArrayList<>());
                String[] f = new String[p.length];
                for (int i = 0; i < p.length; i++) f[i] = unb64(p[i]);
                List<Entry.Version> hist = new ArrayList<>();
                if (f.length == 10 && !f[9].isEmpty()) {
                    for (String h : f[9].split(",")) {
                        int c = h.indexOf(':');
                        hist.add(new Entry.Version(Instant.ofEpochMilli(Long.parseLong(h.substring(0, c))), unb64(h.substring(c + 1))));
                    }
                }
                cur.add(new Entry(UUID.fromString(f[0]), f[1], f[2], f[3].isBlank() ? KeyStore.DEFAULT_CATEGORY : f[3], f[4],
                        "1".equals(f[5]), Instant.ofEpochMilli(Long.parseLong(f[6])), Instant.ofEpochMilli(Long.parseLong(f[7])),
                        f[8].isEmpty() ? null : Instant.ofEpochMilli(Long.parseLong(f[8])), hist));
            } catch (IllegalArgumentException | IndexOutOfBoundsException | java.time.DateTimeException e) {
                throw new GeneralSecurityException("Corrupt export file");
            }
        }
        return new Dump(dbs, active);
    }

    private static String unb64(String s) { return new String(Base64.getDecoder().decode(s), StandardCharsets.UTF_8); }
}
