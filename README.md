# KeyVault

An in-memory key/value dashboard in JavaFX, styled after Windows 11 password managers. Data is kept in an encrypted vault file.

## Run

Requires JDK 21+ and Maven.

```
mvn javafx:run      # start
mvn test            # unit tests
```

## Features

- Encrypted file storage: all databases auto-save to `~/.keyvault/vault.kvdb` (AES-256-GCM, key from your master password via PBKDF2 210k; atomic writes, previous copy kept as `.bak`, file mode 600). First run asks you to create the master password; later runs ask for it to unlock. **A forgotten master password cannot be recovered.** Set `KEYVAULT_HOME` to use another folder.
- Lock screen (lockout delay after 3 bad attempts, auto-lock after 15 min idle)
- Multiple databases (dev, test, stage, …): pick one in the toolbar, ＋ create, ✎ rename, 🗑 delete. Each has its own items and categories; export/import applies to the selected one. Starts with `dev`.
- Dashboard: totals, favorites, expiring soon, memory use, items by category
- Create / edit / delete / favorite items with category, note and optional expiry (5 min – 30 days; expired items are purged automatically)
- Masked values with Reveal and Copy (Copy button on every table row, or select a row and press Ctrl/⌘+C); the clipboard is cleared 20 s after copying
- Password generator; last 10 values of each item are kept as history
- Search over key, category and note (values are never searched)
- Encrypted export/import (`.kvlt`: AES-256-GCM, PBKDF2-SHA256 210k iterations); import skips duplicate keys
- Light and dark themes; shortcuts: Ctrl/⌘+N new, Ctrl/⌘+F search, Ctrl/⌘+L lock

Export/import (`.kvlt`) is separate: use it to share or back up a single database with its own password.

## Test hooks

`KEYVAULT_DEMO=1` seeds sample data, skips the lock screen and does not read or write the vault file. `KEYVAULT_SHOT=/path.png` saves a snapshot and exits; combine with `KEYVAULT_VIEW=all|fav|soon|dialog`, `KEYVAULT_SELECT=1|multi` and `KEYVAULT_DARK=true`, `KEYVAULT_ICON=/path.png` (export the app icon), `KEYVAULT_DB=stage` (demo mode seeds dev, test and stage).

## Multi-select

Ctrl/⌘-click or Shift-click rows (Ctrl/⌘+A for all). The side panel then offers Copy as `key=value`, Copy values, Copy keys, Favorite, Export selected and Delete. Ctrl/⌘+C copies `key=value` lines.

## Samples

The **Samples** toolbar button adds ~23 example key/values to the active database (existing keys are skipped), handy for trying the app on a real vault. Delete them with multi-select.

## Masking

Values are shown in clear. Only password-type entries (key or category containing pass, password, pwd, secret, token, private or credential) are masked and get Reveal/Hide.

## Panels

 The ☰ button hides/shows the left navigation panel and ▨ hides/shows the right details panel. The choice is remembered. (`KEYVAULT_PANELS=none` starts with both hidden.)

## Window frame

On Windows/Linux the app draws its own title bar (drag to move, double-click to maximise, minimise/maximise/close buttons, drag edges to resize) so it works on remote desktops (VDI) where the native title bar is missing. macOS keeps the native bar; `KEYVAULT_CHROME=1` forces the custom one.
