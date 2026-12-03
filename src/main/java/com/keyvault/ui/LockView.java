package com.keyvault.ui;

import com.keyvault.core.MasterLock;
import java.util.function.Function;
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

    /**
     * @param create   true to ask for a new password (with confirmation)
     * @param location where the vault is saved, or null when nothing is persisted
     * @param submit   checks or applies the password; returns an error message, or null on success
     */
    LockView(boolean create, String location, Function<char[], String> submit, Runnable onUnlocked) {
        Label logo = new Label("🔑");
        logo.getStyleClass().add("lock-logo");
        Label title = new Label(create ? "Welcome to KeyVault" : "KeyVault is locked");
        title.getStyleClass().add("lock-title");
        String where = location == null ? "It is kept in memory only."
                : "Your data is encrypted with it and saved to " + location + ".";
        Label sub = new Label(create ? "Create a master password. " + where + " It cannot be recovered if forgotten."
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
                } else {
                    long now = System.currentTimeMillis();
                    if (now < lockedUntil) {
                        err.setText("Too many attempts. Try again in " + ((lockedUntil - now + 999) / 1000) + " s");
                        return;
                    }
                }
                String e = submit.apply(p);
                if (e == null) { failures = 0; onUnlocked.run(); return; }
                if (!create) {
                    failures++;
                    if (failures >= 3) lockedUntil = System.currentTimeMillis() + Math.min(30_000L, 2_000L * (1L << Math.min(failures - 3, 4)));
                }
                err.setText(e);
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
