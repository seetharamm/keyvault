package com.keyvault.ui;

import com.keyvault.core.MasterLock;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/** Full-window lock screen: creates the master password on first run, then unlocks. */
final class LockView extends StackPane {

    private int failures;
    private long lockedUntil;

    LockView(MasterLock lock, Runnable onUnlocked) {
        boolean create = !lock.isSet();
        Label logo = new Label("🔑");
        logo.getStyleClass().add("lock-logo");
        Label title = new Label(create ? "Welcome to KeyVault" : "KeyVault is locked");
        title.getStyleClass().add("lock-title");
        Label sub = new Label(create ? "Create a master password to protect this session. It is kept in memory only."
                : "Enter your master password to continue.");
        sub.getStyleClass().add("muted");
        sub.setWrapText(true);
        sub.setMaxWidth(320);
        sub.setAlignment(Pos.CENTER);
        sub.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);

        PasswordField pw = new PasswordField();
        pw.setPromptText("Master password");
        PasswordField confirm = new PasswordField();
        confirm.setPromptText("Confirm master password");
        Label err = new Label();
        err.getStyleClass().add("error");
        err.setWrapText(true);
        err.setMaxWidth(320);
        Button go = new Button(create ? "Create vault" : "Unlock");
        go.getStyleClass().add("accent");
        go.setDefaultButton(true);
        go.setMaxWidth(Double.MAX_VALUE);

        go.setOnAction(a -> {
            char[] p = pw.getText().toCharArray();
            try {
                if (create) {
                    if (p.length < MasterLock.MIN_LENGTH) { err.setText("Use at least " + MasterLock.MIN_LENGTH + " characters"); return; }
                    if (!pw.getText().equals(confirm.getText())) { err.setText("Passwords do not match"); return; }
                    lock.set(p);
                    onUnlocked.run();
                    return;
                }
                long now = System.currentTimeMillis();
                if (now < lockedUntil) {
                    err.setText("Too many attempts. Try again in " + ((lockedUntil - now + 999) / 1000) + " s");
                    return;
                }
                if (lock.verify(p)) { failures = 0; onUnlocked.run(); return; }
                failures++;
                if (failures >= 3) lockedUntil = now + Math.min(30_000L, 2_000L * (1L << Math.min(failures - 3, 4)));
                err.setText("Incorrect password");
                pw.clear();
            } finally {
                MasterLock.wipe(p);
            }
        });

        VBox box = new VBox(12, logo, title, sub, pw);
        if (create) box.getChildren().add(confirm);
        box.getChildren().addAll(err, go);
        box.setAlignment(Pos.CENTER);
        box.setMaxWidth(340);
        box.setMaxHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        box.setPadding(new Insets(36));
        box.getStyleClass().add("card");
        getChildren().add(box);
        getStyleClass().add("lock-bg");
        javafx.application.Platform.runLater(pw::requestFocus);
    }
}
