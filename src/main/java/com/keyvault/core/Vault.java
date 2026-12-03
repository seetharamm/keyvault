package com.keyvault.core;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Encrypted on-disk vault holding every database. Format: "KVDB" | version(1) | salt(16) | iv(12) | AES-256-GCM
 * ciphertext. The key is derived once from the master password (PBKDF2) and kept in memory; every save uses a fresh
 * IV, writes a temp file and atomically replaces the vault, keeping the previous copy as ".bak".
 */
public final class Vault {

    /** Result of opening an existing vault. */
    public record Opened(Vault vault, Map<String, List<Entry>> dbs, String active) {}

    private static final byte[] MAGIC = {'K', 'V', 'D', 'B'};
    private static final int VERSION = 1, SALT = 16, IV = 12, HEADER = 4 + 1 + SALT + IV;
    private static final int MAX_BYTES = 256 * 1024 * 1024;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final Path path;
    private final byte[] salt;
    private final SecretKey key;

    private Vault(Path path, byte[] salt, SecretKey key) {
        this.path = path;
        this.salt = salt;
        this.key = key;
    }

    public static boolean exists(Path path) { return Files.isRegularFile(path); }

    /** Starts a new vault; nothing is written until the first save. */
    public static Vault create(Path path, char[] password) throws GeneralSecurityException {
        byte[] salt = new byte[SALT];
        RANDOM.nextBytes(salt);
        return new Vault(path, salt, VaultFile.key(password, salt));
    }

    public static Opened open(Path path, char[] password)
            throws IOException, GeneralSecurityException, VaultFile.BadPasswordException {
        if (Files.size(path) > MAX_BYTES) throw new GeneralSecurityException("Vault file is too large");
        byte[] data = Files.readAllBytes(path);
        if (data.length < HEADER + 16 || !Arrays.equals(Arrays.copyOf(data, 4), MAGIC) || data[4] != VERSION) {
            throw new GeneralSecurityException("Not a KeyVault vault file");
        }
        byte[] salt = Arrays.copyOfRange(data, 5, 5 + SALT);
        byte[] iv = Arrays.copyOfRange(data, 5 + SALT, HEADER);
        SecretKey key = VaultFile.key(password, salt);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, iv));
        c.updateAAD(data, 0, HEADER);
        try {
            String text = new String(c.doFinal(data, HEADER, data.length - HEADER), StandardCharsets.UTF_8);
            VaultFile.Dump d = VaultFile.parseAll(text);
            return new Opened(new Vault(path, salt, key), d.dbs(), d.active());
        } catch (AEADBadTagException e) {
            throw new VaultFile.BadPasswordException();
        }
    }

    public synchronized void save(Map<String, List<Entry>> dbs, String active) throws IOException, GeneralSecurityException {
        byte[] iv = new byte[IV];
        RANDOM.nextBytes(iv);
        byte[] header = ByteBuffer.allocate(HEADER).put(MAGIC).put((byte) VERSION).put(salt).put(iv).array();
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, iv));
        c.updateAAD(header);
        byte[] ct = c.doFinal(VaultFile.serializeAll(dbs, active).getBytes(StandardCharsets.UTF_8));

        Path dir = path.toAbsolutePath().getParent();
        Files.createDirectories(dir);
        Path tmp = dir.resolve(path.getFileName() + ".tmp");
        Files.write(tmp, ByteBuffer.allocate(HEADER + ct.length).put(header).put(ct).array());
        try {
            Files.setPosixFilePermissions(tmp, PosixFilePermissions.fromString("rw-------"));
        } catch (UnsupportedOperationException ignored) {
            // Non-POSIX file system (Windows): the user profile ACLs apply.
        }
        if (Files.exists(path)) Files.copy(path, dir.resolve(path.getFileName() + ".bak"), StandardCopyOption.REPLACE_EXISTING);
        try {
            Files.move(tmp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (java.nio.file.AtomicMoveNotSupportedException e) {
            Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
