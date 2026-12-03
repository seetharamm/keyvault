# KeyVault

An in-memory key/value dashboard in JavaFX, styled after Windows 11 password managers. Nothing is written to disk unless you export.

## Run

Requires JDK 21+ and Maven.

```
mvn javafx:run      # start
mvn test            # unit tests
```

## Features

- Master password to lock the session (in memory only; PBKDF2 hash, lockout delay after 3 bad attempts, auto-lock after 5 min idle)
- Multiple databases (dev, test, stage, …): pick one in the toolbar, ＋ create, ✎ rename, 🗑 delete. Each has its own items and categories; export/import applies to the selected one. Starts with `dev`.
- Dashboard: totals, favorites, expiring soon, memory use, items by category
- Create / edit / delete / favorite items with category, note and optional expiry (5 min – 30 days; expired items are purged automatically)
- Masked values with Reveal and Copy; the clipboard is cleared 20 s after copying
- Password generator and strength meter; last 10 values of each item are kept as history
- Search over key, category and note (values are never searched)
- Encrypted export/import (`.kvlt`: AES-256-GCM, PBKDF2-SHA256 210k iterations); import skips duplicate keys
- Light and dark themes; shortcuts: Ctrl/⌘+N new, Ctrl/⌘+F search, Ctrl/⌘+L lock

All data is lost when the app closes — export first if you want to keep it.

## Test hooks

`KEYVAULT_DEMO=1` seeds sample data and skips the lock screen. `KEYVAULT_SHOT=/path.png` saves a snapshot and exits; combine with `KEYVAULT_VIEW=all|fav|soon|dialog`, `KEYVAULT_SELECT=1` and `KEYVAULT_DARK=true`, `KEYVAULT_ICON=/path.png` (export the app icon), `KEYVAULT_DB=stage` (demo mode seeds dev, test and stage).
