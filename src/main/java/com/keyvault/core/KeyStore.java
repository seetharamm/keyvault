package com.keyvault.core;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

/** Thread-safe in-memory key/value store with categories, TTL expiry and value history. */
public final class KeyStore {

    public static final int MAX_KEY = 128;
    public static final int MAX_VALUE = 65_536;
    public static final int MAX_NOTE = 2_000;
    public static final int MAX_HISTORY = 10;
    public static final int MAX_ITEMS = 100_000;
    public static final String DEFAULT_CATEGORY = "General";
    public static final Duration SOON = Duration.ofHours(24);

    /** Raised for invalid input; the message is safe to show to the user. */
    public static final class StoreException extends Exception {
        public StoreException(String message) { super(message); }
    }

    public record Stats(int total, int favorites, int expiringSoon, int categories, long bytes) {}

    private final Map<UUID, Entry> entries = new LinkedHashMap<>();
    private final List<Runnable> listeners = new CopyOnWriteArrayList<>();
    private final Clock clock;

    public KeyStore(Clock clock) { this.clock = clock; }

    public Instant now() { return clock.instant(); }

    public void addListener(Runnable r) { listeners.add(r); }

    private void changed() { for (Runnable r : listeners) r.run(); }

    public synchronized Entry create(String key, String value, String category, String note, boolean favorite, Duration ttl)
            throws StoreException {
        if (entries.size() >= MAX_ITEMS) throw new StoreException("The store is full (" + MAX_ITEMS + " items)");
        String k = validKey(key, null);
        Instant now = now();
        Entry e = new Entry(UUID.randomUUID(), k, validValue(value), validCategory(category), validNote(note), favorite,
                now, now, expiry(now, ttl), List.of());
        entries.put(e.id(), e);
        changedOutsideLock();
        return e;
    }

    /** Updates an entry; when the value changes, the old one is pushed to the history. */
    public synchronized Entry update(UUID id, String key, String value, String category, String note, boolean favorite,
                                     Duration ttl, boolean keepExpiry) throws StoreException {
        Entry old = entries.get(id);
        if (old == null) throw new StoreException("That item no longer exists");
        String k = validKey(key, id);
        String v = validValue(value);
        Instant now = now();
        List<Entry.Version> hist = new ArrayList<>(old.history());
        if (!old.value().equals(v)) {
            hist.add(0, new Entry.Version(old.updatedAt(), old.value()));
            while (hist.size() > MAX_HISTORY) hist.remove(hist.size() - 1);
        }
        Instant exp = keepExpiry ? old.expiresAt() : expiry(now, ttl);
        Entry e = new Entry(id, k, v, validCategory(category), validNote(note), favorite, old.createdAt(), now, exp, hist);
        entries.put(id, e);
        changedOutsideLock();
        return e;
    }

    public synchronized void setFavorite(UUID id, boolean fav) {
        Entry o = entries.get(id);
        if (o == null || o.favorite() == fav) return;
        entries.put(id, new Entry(id, o.key(), o.value(), o.category(), o.note(), fav, o.createdAt(), o.updatedAt(),
                o.expiresAt(), o.history()));
        changedOutsideLock();
    }

    public synchronized boolean delete(UUID id) {
        boolean removed = entries.remove(id) != null;
        if (removed) changedOutsideLock();
        return removed;
    }

    public synchronized void clear() {
        if (entries.isEmpty()) return;
        entries.clear();
        changedOutsideLock();
    }

    public synchronized Optional<Entry> get(UUID id) { return Optional.ofNullable(entries.get(id)); }

    /** All entries sorted by key (case-insensitive). */
    public synchronized List<Entry> all() {
        List<Entry> out = new ArrayList<>(entries.values());
        out.sort(Comparator.comparing((Entry e) -> e.key().toLowerCase(Locale.ROOT)));
        return out;
    }

    /** Case-insensitive match over key, category and note. Values are never searched. */
    public synchronized List<Entry> search(String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) return all();
        List<Entry> out = new ArrayList<>();
        for (Entry e : all()) {
            if (e.key().toLowerCase(Locale.ROOT).contains(q) || e.category().toLowerCase(Locale.ROOT).contains(q)
                    || e.note().toLowerCase(Locale.ROOT).contains(q)) out.add(e);
        }
        return out;
    }

    /** Removes expired entries and returns how many were removed. */
    public synchronized int purgeExpired() {
        Instant now = now();
        int n = entries.size();
        entries.values().removeIf(e -> e.expired(now));
        int removed = n - entries.size();
        if (removed > 0) changedOutsideLock();
        return removed;
    }

    public synchronized Map<String, Long> categories() {
        Map<String, Long> out = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (Entry e : entries.values()) out.merge(e.category(), 1L, Long::sum);
        return out;
    }

    public synchronized Stats stats() {
        Instant now = now();
        int fav = 0, soon = 0;
        long bytes = 0;
        for (Entry e : entries.values()) {
            if (e.favorite()) fav++;
            if (e.expiresWithin(now, SOON)) soon++;
            bytes += e.approxBytes();
        }
        return new Stats(entries.size(), fav, soon, categories().size(), bytes);
    }

    /** Adds imported entries, skipping keys that already exist. Returns {added, skipped}. */
    public synchronized int[] merge(List<Entry> incoming) {
        int added = 0, skipped = 0;
        for (Entry in : incoming) {
            boolean dup = keyTaken(in.key(), null);
            if (dup || entries.size() >= MAX_ITEMS || in.expired(now())) { skipped++; continue; }
            UUID id = entries.containsKey(in.id()) ? UUID.randomUUID() : in.id();
            entries.put(id, new Entry(id, in.key(), in.value(), in.category(), in.note(), in.favorite(), in.createdAt(),
                    in.updatedAt(), in.expiresAt(), in.history()));
            added++;
        }
        if (added > 0) changedOutsideLock();
        return new int[] {added, skipped};
    }

    private boolean keyTaken(String key, UUID except) {
        for (Entry e : entries.values()) {
            if (!e.id().equals(except) && e.key().equalsIgnoreCase(key)) return true;
        }
        return false;
    }

    private String validKey(String key, UUID except) throws StoreException {
        String k = key == null ? "" : key.trim();
        if (k.isEmpty()) throw new StoreException("Key is required");
        if (k.length() > MAX_KEY) throw new StoreException("Key must be at most " + MAX_KEY + " characters");
        if (keyTaken(k, except)) throw new StoreException("A key named \"" + k + "\" already exists");
        return k;
    }

    private static String validValue(String value) throws StoreException {
        String v = value == null ? "" : value;
        if (v.length() > MAX_VALUE) throw new StoreException("Value must be at most " + MAX_VALUE + " characters");
        return v;
    }

    private static String validCategory(String c) throws StoreException {
        String s = c == null ? "" : c.trim();
        if (s.isEmpty()) return DEFAULT_CATEGORY;
        if (s.length() > 40) throw new StoreException("Category must be at most 40 characters");
        return s;
    }

    private static String validNote(String n) throws StoreException {
        String s = n == null ? "" : n;
        if (s.length() > MAX_NOTE) throw new StoreException("Note must be at most " + MAX_NOTE + " characters");
        return s;
    }

    private static Instant expiry(Instant now, Duration ttl) throws StoreException {
        if (ttl == null) return null;
        if (ttl.isZero() || ttl.isNegative()) throw new StoreException("Expiry must be in the future");
        return now.plus(ttl);
    }

    // Listeners run on the caller's thread while the monitor is held (re-entrant), so reads from them are consistent.
    private void changedOutsideLock() { changed(); }
}
