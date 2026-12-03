package com.keyvault.core;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** One key/value item. Immutable; the store replaces it on every change. */
public record Entry(
        UUID id,
        String key,
        String value,
        String category,
        String note,
        boolean favorite,
        Instant createdAt,
        Instant updatedAt,
        Instant expiresAt,
        List<Version> history) {

    /** A previous value of the entry. */
    public record Version(Instant at, String value) {}

    public Entry {
        history = List.copyOf(history);
    }

    public boolean expired(Instant now) {
        return expiresAt != null && !expiresAt.isAfter(now);
    }

    public boolean expiresWithin(Instant now, Duration window) {
        return expiresAt != null && expiresAt.isAfter(now) && expiresAt.isBefore(now.plus(window));
    }

    /** Rough size in bytes of the stored text, used by the dashboard. */
    public long approxBytes() {
        long n = 2L * (key.length() + value.length() + category.length() + note.length());
        for (Version v : history) n += 2L * v.value().length();
        return n;
    }
}
