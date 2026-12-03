package com.keyvault.core;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;

class CoreTest {

    static final class MutableClock extends Clock {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
        public Clock withZone(java.time.ZoneId z) { return this; }
        public Instant instant() { return now; }
    }

    @Test
    void createValidatesAndRejectsDuplicates() throws Exception {
        KeyStore s = new KeyStore(new MutableClock());
        s.create("db.password", "x", "", "", false, null);
        assertEquals("General", s.all().get(0).category());
        assertThrows(KeyStore.StoreException.class, () -> s.create("DB.PASSWORD", "y", "", "", false, null));
        assertThrows(KeyStore.StoreException.class, () -> s.create("  ", "y", "", "", false, null));
        assertThrows(KeyStore.StoreException.class, () -> s.create("k".repeat(129), "y", "", "", false, null));
    }

    @Test
    void updateKeepsHistoryAndCapsIt() throws Exception {
        MutableClock c = new MutableClock();
        KeyStore s = new KeyStore(c);
        Entry e = s.create("k", "v0", "A", "", false, null);
        for (int i = 1; i <= 15; i++) {
            c.now = c.now.plusSeconds(1);
            e = s.update(e.id(), "k", "v" + i, "A", "", false, null, true);
        }
        assertEquals(KeyStore.MAX_HISTORY, e.history().size());
        assertEquals("v14", e.history().get(0).value());
        Entry same = s.update(e.id(), "k", "v15", "A", "n", false, null, true);
        assertEquals(KeyStore.MAX_HISTORY, same.history().size());
        assertEquals("v14", same.history().get(0).value());
    }

    @Test
    void ttlExpiryAndPurge() throws Exception {
        MutableClock c = new MutableClock();
        KeyStore s = new KeyStore(c);
        s.create("short", "v", "", "", false, Duration.ofMinutes(5));
        s.create("long", "v", "", "", false, Duration.ofDays(3));
        assertEquals(1, s.stats().expiringSoon());
        c.now = c.now.plus(Duration.ofMinutes(6));
        assertEquals(1, s.purgeExpired());
        assertEquals(List.of("long"), s.all().stream().map(Entry::key).toList());
    }

    @Test
    void searchIgnoresValues() throws Exception {
        KeyStore s = new KeyStore(new MutableClock());
        s.create("aws.key", "secret123", "Cloud", "prod", false, null);
        assertEquals(1, s.search("CLOUD").size());
        assertEquals(1, s.search("prod").size());
        assertEquals(0, s.search("secret").size());
    }

    @Test
    void listenersFireAndMergeSkipsDuplicates() throws Exception {
        KeyStore s = new KeyStore(new MutableClock());
        int[] n = {0};
        s.addListener(() -> n[0]++);
        Entry e = s.create("a", "1", "", "", false, null);
        s.setFavorite(e.id(), true);
        s.delete(e.id());
        assertEquals(3, n[0]);
        Entry x = s.create("a", "1", "", "", false, null);
        int[] r = s.merge(List.of(x, new Entry(java.util.UUID.randomUUID(), "b", "2", "G", "", false, s.now(), s.now(), null, List.of())));
        assertArrayEquals(new int[] {1, 1}, r);
    }

    @Test
    void vaultRoundTripAndWrongPassword() throws Exception {
        KeyStore s = new KeyStore(new MutableClock());
        s.create("multi", "line1\nline2\ttab", "Ünï", "note\nx", true, Duration.ofDays(1));
        byte[] data = VaultFile.encrypt("correct horse".toCharArray(), s.all());
        List<Entry> back = VaultFile.decrypt("correct horse".toCharArray(), data);
        assertEquals("line1\nline2\ttab", back.get(0).value());
        assertEquals("Ünï", back.get(0).category());
        assertTrue(back.get(0).favorite());
        assertThrows(VaultFile.BadPasswordException.class, () -> VaultFile.decrypt("wrong".toCharArray(), data));
        data[data.length - 1] ^= 1;
        assertThrows(VaultFile.BadPasswordException.class, () -> VaultFile.decrypt("correct horse".toCharArray(), data));
        assertThrows(java.security.GeneralSecurityException.class, () -> VaultFile.decrypt("x".toCharArray(), new byte[10]));
    }

    @Test
    void generatorHonorsClasses() {
        for (int i = 0; i < 50; i++) {
            String p = PasswordGenerator.generate(12, true, true, true, true);
            assertEquals(12, p.length());
            assertTrue(p.chars().anyMatch(Character::isUpperCase));
            assertTrue(p.chars().anyMatch(Character::isDigit));
            assertTrue(p.chars().anyMatch(ch -> PasswordGenerator.SYMBOLS.indexOf(ch) >= 0));
        }
        assertThrows(IllegalArgumentException.class, () -> PasswordGenerator.generate(8, false, false, false, false));
        assertEquals(1, PasswordGenerator.strength("abc"));
        assertEquals(4, PasswordGenerator.strength(PasswordGenerator.generate(24, true, true, true, true)));
    }

    @Test
    void masterLock() {
        MasterLock m = new MasterLock();
        assertFalse(m.isSet());
        assertThrows(IllegalArgumentException.class, () -> m.set("short".toCharArray()));
        m.set("longenough1".toCharArray());
        assertTrue(m.verify("longenough1".toCharArray()));
        assertFalse(m.verify("nope-nope-1".toCharArray()));
    }

    @Test
    void workspaceIsolatesDatabases() throws Exception {
        Workspace w = new Workspace(new MutableClock(), "dev");
        w.active().create("k", "dev-val", "", "", false, null);
        w.create("test").create("k", "test-val", "", "", false, null);
        assertEquals(List.of("dev", "test"), w.names());
        assertEquals("dev-val", w.get("dev").all().get(0).value());
        assertEquals("test-val", w.get("test").all().get(0).value());
        assertThrows(KeyStore.StoreException.class, () -> w.create("DEV"));
        assertThrows(KeyStore.StoreException.class, () -> w.create(" "));
        int[] fired = {0};
        w.addStoreListener(() -> fired[0]++);
        w.get("test").create("k2", "v", "", "", false, null);
        assertEquals(1, fired[0]);
        w.switchTo("test");
        w.rename("test", "stage");
        assertEquals("stage", w.activeName());
        assertEquals(List.of("dev", "stage"), w.names());
        w.delete("stage");
        assertEquals("dev", w.activeName());
        assertThrows(KeyStore.StoreException.class, () -> w.delete("dev"));
    }

    @Test
    void vaultPersistsAllDatabasesWithHistory(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        MutableClock c = new MutableClock();
        Workspace w = new Workspace(c, "dev");
        Entry e = w.active().create("k", "v1", "A", "note\nline", true, Duration.ofDays(2));
        c.now = c.now.plusSeconds(5);
        w.active().update(e.id(), "k", "v2", "A", "note\nline", true, null, true);
        w.create("stage").create("s", "sv", "", "", false, null);
        w.switchTo("stage");

        java.nio.file.Path f = dir.resolve("sub/vault.kvdb");
        Vault v = Vault.create(f, "master-pass-1".toCharArray());
        v.save(w.snapshot(), w.activeName());
        v.save(w.snapshot(), w.activeName());
        assertTrue(java.nio.file.Files.exists(dir.resolve("sub/vault.kvdb.bak")));
        assertFalse(new String(java.nio.file.Files.readAllBytes(f), java.nio.charset.StandardCharsets.ISO_8859_1).contains("v2"));

        Vault.Opened o = Vault.open(f, "master-pass-1".toCharArray());
        Workspace w2 = new Workspace(c, "x");
        w2.load(o.dbs(), o.active());
        assertEquals(List.of("dev", "stage"), w2.names());
        assertEquals("stage", w2.activeName());
        Entry back = w2.get("dev").all().get(0);
        assertEquals("v2", back.value());
        assertEquals("note\nline", back.note());
        assertEquals("v1", back.history().get(0).value());
        assertEquals(e.id(), back.id());
        assertNotNull(back.expiresAt());

        assertThrows(VaultFile.BadPasswordException.class, () -> Vault.open(f, "wrong-pass-123".toCharArray()));
        byte[] raw = java.nio.file.Files.readAllBytes(f);
        raw[raw.length - 3] ^= 1;
        java.nio.file.Files.write(f, raw);
        assertThrows(VaultFile.BadPasswordException.class, () -> Vault.open(f, "master-pass-1".toCharArray()));
        java.nio.file.Files.write(f, new byte[40]);
        assertThrows(java.security.GeneralSecurityException.class, () -> Vault.open(f, "master-pass-1".toCharArray()));
    }
}
