package com.keyvault.core;

import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/** A set of named, independent in-memory databases (dev, test, stage, ...). */
public final class Workspace {

    public static final int MAX_DBS = 50;
    public static final int MAX_NAME = 30;

    private final Clock clock;
    private final Map<String, KeyStore> dbs = new LinkedHashMap<>();
    private final List<Runnable> storeListeners = new CopyOnWriteArrayList<>();
    private final List<Runnable> listeners = new CopyOnWriteArrayList<>();
    private String active;

    public Workspace(Clock clock, String firstName) {
        this.clock = clock;
        try {
            create(firstName);
        } catch (KeyStore.StoreException e) {
            throw new IllegalArgumentException(e);
        }
    }

    /** Fires when databases are added, renamed, removed or switched. */
    public void addListener(Runnable r) { listeners.add(r); }

    /** Fires when the contents of any database change. */
    public void addStoreListener(Runnable r) {
        storeListeners.add(r);
    }

    private void fire() { for (Runnable r : listeners) r.run(); }

    public synchronized List<String> names() { return new ArrayList<>(dbs.keySet()); }

    public synchronized String activeName() { return active; }

    public synchronized KeyStore active() { return dbs.get(active); }

    public synchronized KeyStore get(String name) { return dbs.get(name); }

    public synchronized int size() { return dbs.size(); }

    public synchronized KeyStore create(String name) throws KeyStore.StoreException {
        String n = valid(name, null);
        if (dbs.size() >= MAX_DBS) throw new KeyStore.StoreException("At most " + MAX_DBS + " databases");
        KeyStore s = newStore();
        dbs.put(n, s);
        if (active == null) active = n;
        fire();
        return s;
    }

    private KeyStore newStore() {
        KeyStore s = new KeyStore(clock);
        s.addListener(() -> { for (Runnable r : storeListeners) r.run(); });
        return s;
    }

    /** Copy of every database's entries, in order. */
    public synchronized Map<String, List<Entry>> snapshot() {
        Map<String, List<Entry>> out = new LinkedHashMap<>();
        for (Map.Entry<String, KeyStore> e : dbs.entrySet()) out.put(e.getKey(), e.getValue().all());
        return out;
    }

    /** Replaces everything with the given databases (used when opening a saved vault). */
    public synchronized void load(Map<String, List<Entry>> data, String activeName) {
        dbs.clear();
        for (Map.Entry<String, List<Entry>> d : data.entrySet()) {
            KeyStore s = newStore();
            s.merge(d.getValue());
            dbs.put(d.getKey(), s);
        }
        if (dbs.isEmpty()) dbs.put("dev", newStore());
        active = dbs.containsKey(activeName) ? activeName : dbs.keySet().iterator().next();
        fire();
    }

    public synchronized void switchTo(String name) {
        if (dbs.containsKey(name) && !name.equals(active)) {
            active = name;
            fire();
        }
    }

    public synchronized void rename(String from, String to) throws KeyStore.StoreException {
        KeyStore s = dbs.get(from);
        if (s == null) throw new KeyStore.StoreException("That database no longer exists");
        String n = valid(to, from);
        Map<String, KeyStore> copy = new LinkedHashMap<>();
        for (Map.Entry<String, KeyStore> e : dbs.entrySet()) copy.put(e.getKey().equals(from) ? n : e.getKey(), e.getValue());
        dbs.clear();
        dbs.putAll(copy);
        if (active.equals(from)) active = n;
        fire();
    }

    /** Deletes a database and all of its items. The last remaining database cannot be deleted. */
    public synchronized void delete(String name) throws KeyStore.StoreException {
        if (!dbs.containsKey(name)) return;
        if (dbs.size() == 1) throw new KeyStore.StoreException("You need at least one database");
        dbs.remove(name).clear();
        if (active.equals(name)) active = dbs.keySet().iterator().next();
        fire();
    }

    public synchronized void purgeExpired() {
        for (KeyStore s : dbs.values()) s.purgeExpired();
    }

    public synchronized void clearAll() {
        for (KeyStore s : dbs.values()) s.clear();
    }

    private String valid(String name, String except) throws KeyStore.StoreException {
        String n = name == null ? "" : name.trim();
        if (n.isEmpty()) throw new KeyStore.StoreException("Name is required");
        if (n.length() > MAX_NAME) throw new KeyStore.StoreException("Name must be at most " + MAX_NAME + " characters");
        for (String k : dbs.keySet()) {
            if (!k.equals(except) && k.toLowerCase(Locale.ROOT).equals(n.toLowerCase(Locale.ROOT))) {
                throw new KeyStore.StoreException("A database named \"" + k + "\" already exists");
            }
        }
        return n;
    }
}
