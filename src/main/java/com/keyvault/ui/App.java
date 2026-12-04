package com.keyvault.ui;

import com.keyvault.core.Entry;
import com.keyvault.core.KeyStore;
import com.keyvault.core.MasterLock;
import com.keyvault.core.Vault;
import com.keyvault.core.VaultFile;
import com.keyvault.core.Workspace;
import java.io.File;
import java.nio.file.Files;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import javafx.animation.KeyFrame;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;

public final class App extends Application implements MainView.Host {

    private static final int IDLE_LOCK_SECONDS = 900;
    private static final int CLIPBOARD_CLEAR_SECONDS = 20;

    private final Workspace ws = new Workspace(Clock.systemUTC(), "dev");
    private final MasterLock lock = new MasterLock();
    private final StackPane root = new StackPane();
    private final StackPane content = new StackPane();
    private final Label toast = new Label();
    private final boolean persistent = System.getenv("KEYVAULT_DEMO") == null;
    private final java.nio.file.Path vaultPath = java.nio.file.Path.of(
            System.getenv().getOrDefault("KEYVAULT_HOME", System.getProperty("user.home") + "/.keyvault"), "vault.kvdb");
    private Vault vault;
    private PauseTransition saveTimer;
    private Stage stage;
    private MainView main;
    private boolean dark;
    private boolean locked = true;
    private long lastActive = System.currentTimeMillis();
    private PauseTransition toastTimer;

    @Override
    public void start(Stage primary) {
        stage = primary;
        dark = Boolean.parseBoolean(System.getenv().getOrDefault("KEYVAULT_DARK", "false"));
        root.getStyleClass().add("root");
        applyTheme();
        toast.getStyleClass().add("toast");
        toast.setVisible(false);
        toast.setMouseTransparent(true);
        StackPane.setAlignment(toast, Pos.BOTTOM_CENTER);
        StackPane.setMargin(toast, new Insets(0, 0, 28, 0));
        javafx.scene.layout.VBox frame = new javafx.scene.layout.VBox(content);
        javafx.scene.layout.VBox.setVgrow(content, javafx.scene.layout.Priority.ALWAYS);
        root.getChildren().addAll(frame, toast);

        Scene scene = new Scene(root, 1180, 740);
        if (WindowChrome.wanted()) frame.getChildren().add(0, WindowChrome.install(stage, scene));
        scene.getStylesheets().add(App.class.getResource("/keyvault.css").toExternalForm());
        scene.addEventFilter(MouseEvent.ANY, e -> lastActive = System.currentTimeMillis());
        scene.addEventFilter(javafx.scene.input.KeyEvent.ANY, e -> lastActive = System.currentTimeMillis());
        scene.getAccelerators().put(new KeyCodeCombination(KeyCode.N, KeyCombination.SHORTCUT_DOWN), () -> { if (!locked) newItem(); });
        scene.getAccelerators().put(new KeyCodeCombination(KeyCode.F, KeyCombination.SHORTCUT_DOWN), () -> { if (!locked) main.focusSearch(); });
        scene.getAccelerators().put(new KeyCodeCombination(KeyCode.L, KeyCombination.SHORTCUT_DOWN), () -> { if (!locked) lockNow(); });
        stage.setTitle("KeyVault");
        stage.getIcons().addAll(AppIcon.images());
        setDockIcon();
        String iconDir = System.getenv("KEYVAULT_ICON_DIR");
        if (iconDir != null) {
            try { AppIcon.exportAll(new File(iconDir)); } catch (Exception ex) { ex.printStackTrace(); }
        }
        String iconOut = System.getenv("KEYVAULT_ICON");
        if (iconOut != null) {
            try {
                javax.imageio.ImageIO.write(AppIcon.awt(512), "png", new File(iconOut));
            } catch (Exception ex) {
                ex.printStackTrace();
            }
        }
        if (!WindowChrome.wanted()) {
            stage.setMinWidth(900);
            stage.setMinHeight(560);
        }
        stage.setScene(scene);

        ws.addStoreListener(() -> Platform.runLater(() -> { scheduleSave(); if (main != null && !locked) main.refresh(); }));
        ws.addListener(() -> Platform.runLater(() -> { scheduleSave(); if (!locked) showMain(); }));
        Timeline tick = new Timeline(new KeyFrame(Duration.seconds(1), e -> {
            ws.purgeExpired();
            if (!locked && System.currentTimeMillis() - lastActive > IDLE_LOCK_SECONDS * 1000L) lockNow();
        }));
        tick.setCycleCount(Timeline.INDEFINITE);
        tick.play();

        if (System.getenv("KEYVAULT_DEMO") != null) {
            DemoData.seed(ws);
            if (System.getenv("KEYVAULT_DB") != null) ws.switchTo(System.getenv("KEYVAULT_DB"));
            lock.set("demo-password".toCharArray());
            showMain();
        } else {
            showLock();
        }
        installShutdownHandling();
        stage.show();
        String shot = System.getenv("KEYVAULT_SHOT");
        if (shot != null) scheduleShot(shot);
    }

    private static void setDockIcon() {
        try {
            if (java.awt.Taskbar.isTaskbarSupported()
                    && java.awt.Taskbar.getTaskbar().isSupported(java.awt.Taskbar.Feature.ICON_IMAGE)) {
                java.awt.Taskbar.getTaskbar().setIconImage(AppIcon.awt(512));
            }
        } catch (Exception | Error ignored) {
            // The window icon is already set; the Dock icon is optional.
        }
    }

    /** Returns an error message, or null when the password was accepted. */
    private String checkPassword(char[] p, boolean create) {
        if (lock.isSet()) return lock.verify(p) ? null : "Incorrect password";
        if (create) {
            lock.set(p);
            if (!persistent) return null;
            try {
                vault = Vault.create(vaultPath, p);
                vault.save(ws.snapshot(), ws.activeName());
                return null;
            } catch (Exception ex) {
                vault = null;
                return "Could not create the vault file: " + ex.getMessage();
            }
        }
        try {
            Vault.Opened o = Vault.open(vaultPath, p);
            ws.load(o.dbs(), o.active());
            vault = o.vault();
            lock.set(p);
            return null;
        } catch (VaultFile.BadPasswordException ex) {
            return "Incorrect password";
        } catch (Exception ex) {
            return "Cannot open the vault: " + ex.getMessage();
        }
    }

    private void scheduleSave() {
        if (vault == null) return;
        if (saveTimer != null) saveTimer.stop();
        saveTimer = new PauseTransition(Duration.millis(400));
        saveTimer.setOnFinished(e -> saveNow());
        saveTimer.play();
    }

    private void saveNow() {
        Vault v = vault;
        if (v == null) return;
        try {
            v.save(ws.snapshot(), ws.activeName());
        } catch (Exception ex) {
            toast("Auto-save failed: " + ex.getMessage());
        }
    }

    /**
     * Ctrl+C / kill in the launching console: save the vault and close the window. When started through Maven the
     * app runs in a child JVM that would otherwise outlive the stopped parent, so exit when that parent goes away.
     */
    private void installShutdownHandling() {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            Vault v = vault;
            if (v == null) return;
            try { v.save(ws.snapshot(), ws.activeName()); } catch (Exception ignored) { /* best effort */ }
        }, "keyvault-shutdown"));
        ProcessHandle.current().parent().ifPresent(parent -> {
            String cmd = parent.info().command().orElse("").toLowerCase();
            boolean desktopLauncher = cmd.contains("explorer") || cmd.contains("launchd") || cmd.contains("systemd")
                    || cmd.endsWith("/init") || cmd.contains("finder");
            if (desktopLauncher) return;
            Thread t = new Thread(() -> {
                while (parent.isAlive()) {
                    try { Thread.sleep(1000); } catch (InterruptedException e) { return; }
                }
                Platform.runLater(() -> { stop(); Platform.exit(); });
                try { Thread.sleep(3000); } catch (InterruptedException ignored) { /* exiting */ }
                System.exit(0);
            }, "keyvault-parent-watch");
            t.setDaemon(true);
            t.start();
        });
    }

    @Override
    public void stop() {
        saveNow();
        vault = null;
        ws.clearAll();
    }

    @Override public String storageInfo() { return persistent ? vaultPath.toString() : null; }

    private KeyStore store() { return ws.active(); }

    private void applyTheme() {
        root.getStyleClass().remove("dark");
        if (dark) root.getStyleClass().add("dark");
    }

    private void showLock() {
        locked = true;
        main = null;
        boolean create = !lock.isSet() && !(persistent && Vault.exists(vaultPath));
        content.getChildren().setAll(new LockView(create, persistent ? vaultPath.toString() : null,
                p -> checkPassword(p, create), () -> showMain()));
    }

    private void showMain() {
        locked = false;
        lastActive = System.currentTimeMillis();
        main = new MainView(ws.active(), this);
        String v = System.getenv("KEYVAULT_VIEW");
        if (v != null && !v.equals("dashboard")) main.showView(v.equals("dialog") ? "all" : v);
        content.getChildren().setAll(main);
    }

    // ---- Host ---------------------------------------------------------------------------------------------------

    @Override public boolean dark() { return dark; }

    @Override
    public void toggleTheme() {
        dark = !dark;
        applyTheme();
        showMain();
    }

    @Override
    public void lockNow() {
        if (locked) return;
        for (Window w : List.copyOf(Window.getWindows())) if (w != stage) ((Stage) w).close();
        showLock();
    }

    @Override
    public void copy(String text, String what) {
        Clipboard cb = Clipboard.getSystemClipboard();
        boolean ok = false;
        try {
            ClipboardContent c = new ClipboardContent();
            c.putString(text);
            ok = cb.setContent(c) && text.equals(cb.getString());
        } catch (RuntimeException ex) {
            ok = false;
        }
        if (!ok) ok = copyViaAwt(text);
        if (!ok) { showCopyFallback(text, what); return; }
        toast(what + " copied — clipboard clears in " + CLIPBOARD_CLEAR_SECONDS + " s");
        PauseTransition clear = new PauseTransition(Duration.seconds(CLIPBOARD_CLEAR_SECONDS));
        clear.setOnFinished(e -> {
            try {
                if (cb.hasString() && text.equals(cb.getString())) cb.clear();
            } catch (RuntimeException ignored) { /* clipboard busy */ }
        });
        clear.play();
    }

    /** Remote desktops (VDI/RDP/Citrix) sometimes reject the JavaFX clipboard but accept the AWT one. */
    private static boolean copyViaAwt(String text) {
        try {
            java.awt.datatransfer.StringSelection sel = new java.awt.datatransfer.StringSelection(text);
            java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().setContents(sel, sel);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private void showCopyFallback(String text, String what) {
        Stage d = new Stage();
        d.initOwner(stage);
        d.initModality(javafx.stage.Modality.WINDOW_MODAL);
        d.setTitle("Copy " + what);
        javafx.scene.control.Label msg = new javafx.scene.control.Label(
                "The system clipboard is not available here (common in remote desktops). Select the text below and copy it manually.");
        msg.setWrapText(true);
        javafx.scene.control.TextArea area = new javafx.scene.control.TextArea(text);
        area.setEditable(false);
        area.setWrapText(true);
        area.setPrefRowCount(Math.min(8, Math.max(2, text.split("\\R", -1).length)));
        javafx.scene.control.Button close = new javafx.scene.control.Button("Close");
        close.setOnAction(e -> d.close());
        javafx.scene.layout.VBox box = new javafx.scene.layout.VBox(10, msg, area, close);
        box.setPadding(new javafx.geometry.Insets(16));
        box.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);
        box.getStyleClass().addAll("root", "dialog");
        if (dark) box.getStyleClass().add("dark");
        Scene sc = new Scene(box, 460, 220);
        sc.getStylesheets().add(App.class.getResource("/keyvault.css").toExternalForm());
        d.setScene(sc);
        d.setOnShown(e -> { area.requestFocus(); area.selectAll(); });
        d.showAndWait();
    }

    @Override
    public void toast(String msg) {
        toast.setText(msg);
        toast.setVisible(true);
        if (toastTimer != null) toastTimer.stop();
        toastTimer = new PauseTransition(Duration.seconds(3));
        toastTimer.setOnFinished(e -> toast.setVisible(false));
        toastTimer.play();
    }

    @Override
    public void newItem() {
        EntryDialog.show(stage, dark, null, store().categories().keySet(), r -> {
            try {
                Entry e = store().create(r.key(), r.value(), r.category(), r.note(), r.favorite(), r.ttl());
                toast("Added " + e.key());
                return null;
            } catch (KeyStore.StoreException ex) {
                return ex.getMessage();
            }
        });
    }

    @Override
    public void editItem(Entry existing) {
        EntryDialog.show(stage, dark, existing, store().categories().keySet(), r -> {
            try {
                store().update(existing.id(), r.key(), r.value(), r.category(), r.note(), r.favorite(), r.ttl(), r.keepExpiry());
                toast("Saved " + r.key().trim());
                return null;
            } catch (KeyStore.StoreException ex) {
                return ex.getMessage();
            }
        });
    }

    @Override public List<String> databases() { return ws.names(); }

    @Override public String activeDb() { return ws.activeName(); }

    @Override public void switchDb(String name) { ws.switchTo(name); }

    @Override
    public void newDb() {
        askName("New database", "Name (e.g. test, stage, prod)", "", n -> ws.create(n));
    }

    @Override
    public void renameDb() {
        String old = ws.activeName();
        askName("Rename database", "New name", old, n -> ws.rename(old, n));
    }

    @Override
    public void deleteDb() {
        String name = ws.activeName();
        int n = store().all().size();
        javafx.scene.control.Alert a = new javafx.scene.control.Alert(javafx.scene.control.Alert.AlertType.CONFIRMATION,
                "Delete database \"" + name + "\" and its " + n + " item(s)? This cannot be undone.", ButtonType.CANCEL, ButtonType.OK);
        a.setHeaderText(null);
        a.initOwner(stage);
        a.getDialogPane().getStylesheets().add(App.class.getResource("/keyvault.css").toExternalForm());
        a.getDialogPane().getStyleClass().addAll("root", "dialog");
        if (dark) a.getDialogPane().getStyleClass().add("dark");
        a.showAndWait().filter(b -> b == ButtonType.OK).ifPresent(b -> {
            try {
                ws.delete(name);
                toast("Deleted database " + name);
            } catch (KeyStore.StoreException ex) {
                toast(ex.getMessage());
            }
        });
    }

    private interface NameAction { void run(String name) throws KeyStore.StoreException; }

    private void askName(String title, String prompt, String initial, NameAction action) {
        Dialog<ButtonType> d = new Dialog<>();
        d.initOwner(stage);
        d.setTitle(title);
        d.setHeaderText(null);
        javafx.scene.control.TextField f = new javafx.scene.control.TextField(initial);
        f.setPromptText(prompt);
        Label err = new Label();
        err.getStyleClass().add("error");
        VBox box = new VBox(10, new Label(prompt), f, err);
        box.setPrefWidth(320);
        d.getDialogPane().setContent(box);
        d.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL, ButtonType.OK);
        d.getDialogPane().getStylesheets().add(App.class.getResource("/keyvault.css").toExternalForm());
        d.getDialogPane().getStyleClass().addAll("root", "dialog");
        if (dark) d.getDialogPane().getStyleClass().add("dark");
        d.getDialogPane().lookupButton(ButtonType.OK).addEventFilter(javafx.event.ActionEvent.ACTION, ev -> {
            try {
                action.run(f.getText());
            } catch (KeyStore.StoreException ex) {
                err.setText(ex.getMessage());
                ev.consume();
            }
        });
        Platform.runLater(f::requestFocus);
        d.showAndWait();
    }

    @Override
    public void loadSamples() {
        int n = DemoData.seed(store());
        toast(n == 0 ? "Sample items already exist in this database" : "Added " + n + " sample items");
    }

    @Override
    public void exportVault() { exportEntries(store().all()); }

    @Override
    public void exportEntries(java.util.List<com.keyvault.core.Entry> entries) {
        if (entries.isEmpty()) { toast("Nothing to export"); return; }
        char[] pw = askPassword("Export vault", "Choose a password to encrypt the export file.", true);
        if (pw == null) return;
        FileChooser fc = new FileChooser();
        fc.setTitle("Export vault");
        fc.setInitialFileName("keyvault-" + ws.activeName() + ".kvlt");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("KeyVault export (*.kvlt)", "*.kvlt"));
        File f = fc.showSaveDialog(stage);
        if (f == null) { MasterLock.wipe(pw); return; }
        try {
            Files.write(f.toPath(), VaultFile.encrypt(pw, entries));
            toast("Exported " + entries.size() + " items");
        } catch (Exception ex) {
            toast("Export failed: " + ex.getMessage());
        } finally {
            MasterLock.wipe(pw);
        }
    }

    @Override
    public void importVault() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Import vault");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("KeyVault export (*.kvlt)", "*.kvlt"));
        File f = fc.showOpenDialog(stage);
        if (f == null) return;
        char[] pw = askPassword("Import vault", "Enter the password used for this export.", false);
        if (pw == null) return;
        try {
            if (f.length() > 64L * 1024 * 1024) { toast("File is too large"); return; }
            int[] r = store().merge(VaultFile.decrypt(pw, Files.readAllBytes(f.toPath())));
            toast("Imported " + r[0] + " items" + (r[1] > 0 ? ", skipped " + r[1] + " duplicates/expired" : ""));
        } catch (VaultFile.BadPasswordException ex) {
            toast(ex.getMessage());
        } catch (Exception ex) {
            toast("Import failed: " + ex.getMessage());
        } finally {
            MasterLock.wipe(pw);
        }
    }

    private char[] askPassword(String title, String text, boolean confirm) {
        Dialog<ButtonType> d = new Dialog<>();
        d.initOwner(stage);
        d.setTitle(title);
        d.setHeaderText(null);
        PasswordField a = new PasswordField(), b = new PasswordField();
        a.setPromptText("Password");
        b.setPromptText("Confirm password");
        Label msg = new Label(text), err = new Label();
        msg.setWrapText(true);
        err.getStyleClass().add("error");
        VBox box = new VBox(10, msg, a);
        if (confirm) box.getChildren().add(b);
        box.getChildren().add(err);
        box.setPrefWidth(340);
        d.getDialogPane().setContent(box);
        d.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL, ButtonType.OK);
        d.getDialogPane().getStylesheets().add(App.class.getResource("/keyvault.css").toExternalForm());
        d.getDialogPane().getStyleClass().addAll("root", "dialog");
        if (dark) d.getDialogPane().getStyleClass().add("dark");
        d.getDialogPane().lookupButton(ButtonType.OK).addEventFilter(javafx.event.ActionEvent.ACTION, ev -> {
            if (a.getText().length() < 8) { err.setText("Use at least 8 characters"); ev.consume(); }
            else if (confirm && !a.getText().equals(b.getText())) { err.setText("Passwords do not match"); ev.consume(); }
        });
        Optional<ButtonType> r = d.showAndWait();
        return r.filter(t -> t == ButtonType.OK).map(t -> a.getText().toCharArray()).orElse(null);
    }

    // ---- test hook: save a PNG of the front window and exit ---------------------------------------------------------

    private void scheduleShot(String path) {
        if ("dialog".equals(System.getenv("KEYVAULT_VIEW"))) {
            Platform.runLater(() -> store().get(store().all().get(0).id()).ifPresent(this::editItem));
        }
        PauseTransition p = new PauseTransition(Duration.seconds(2));
        p.setOnFinished(e -> {
            try {
                List<Window> ws = Window.getWindows().stream().filter(Window::isShowing).toList();
                Window w = ws.get(ws.size() - 1);
                var img = w.getScene().snapshot(null);
                javax.imageio.ImageIO.write(SwingFXUtils.fromFXImage(img, null), "png", new File(path));
            } catch (Exception ex) {
                ex.printStackTrace();
            }
            Platform.exit();
        });
        p.play();
    }
}
