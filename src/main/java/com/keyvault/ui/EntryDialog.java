package com.keyvault.ui;

import com.keyvault.core.KeyStore;
import com.keyvault.core.PasswordGenerator;
import java.time.Duration;
import java.util.function.Function;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;

/** Modal add/edit dialog. The save callback returns an error message, or null on success. */
final class EntryDialog {

    record Result(String key, String value, String category, String note, boolean favorite, Duration ttl, boolean keepExpiry) {}

    private static final String[] EXP = {"Never", "5 minutes", "1 hour", "1 day", "7 days", "30 days"};
    private static final Duration[] EXP_D = {null, Duration.ofMinutes(5), Duration.ofHours(1), Duration.ofDays(1),
            Duration.ofDays(7), Duration.ofDays(30)};

    private EntryDialog() {}

    static void show(Stage owner, boolean dark, com.keyvault.core.Entry existing, java.util.Collection<String> categories,
                     Function<Result, String> onSave) {
        boolean edit = existing != null;
        Stage st = new Stage();
        st.initOwner(owner);
        st.initModality(Modality.APPLICATION_MODAL);
        st.getIcons().addAll(owner.getIcons());
        st.setTitle(edit ? "Edit item" : "New item");

        Label title = new Label(edit ? "Edit item" : "Add a new item");
        title.getStyleClass().add("dlg-title");
        Label error = new Label();
        error.getStyleClass().add("error");
        error.setWrapText(true);
        error.setManaged(false);
        error.setVisible(false);

        TextField key = new TextField(edit ? existing.key() : "");
        key.setPromptText("e.g. db.password");
        PasswordField hidden = new PasswordField();
        TextField shown = new TextField();
        hidden.setText(edit ? existing.value() : "");
        shown.textProperty().bindBidirectional(hidden.textProperty());
        shown.setVisible(false);
        shown.setManaged(false);
        Button eye = new Button("Show");
        eye.getStyleClass().add("subtle");
        eye.setOnAction(a -> {
            boolean s = !shown.isVisible();
            shown.setVisible(s); shown.setManaged(s);
            hidden.setVisible(!s); hidden.setManaged(!s);
            eye.setText(s ? "Hide" : "Show");
        });
        Button gen = new Button("Generate");
        gen.getStyleClass().add("subtle");
        gen.setOnAction(a -> hidden.setText(PasswordGenerator.generate(20, true, true, true, true)));
        HBox valueRow = new HBox(6, hidden, shown, eye, gen);
        HBox.setHgrow(hidden, Priority.ALWAYS);
        HBox.setHgrow(shown, Priority.ALWAYS);

        ProgressBar bar = new ProgressBar(0);
        bar.setMaxWidth(Double.MAX_VALUE);
        Label strength = new Label();
        strength.getStyleClass().add("muted");
        hidden.textProperty().addListener((o, a, v) -> {
            int s = PasswordGenerator.strength(v);
            bar.setProgress(s / 4.0);
            bar.getStyleClass().removeAll("s1", "s2", "s3", "s4");
            if (s > 0) bar.getStyleClass().add("s" + s);
            strength.setText(s == 0 ? "" : "Strength: " + PasswordGenerator.label(s));
        });
        hidden.setText(hidden.getText() + " ");
        hidden.setText(hidden.getText().substring(0, hidden.getText().length() - 1));

        ComboBox<String> cat = new ComboBox<>();
        cat.setEditable(true);
        cat.getItems().addAll(categories);
        if (!cat.getItems().contains(KeyStore.DEFAULT_CATEGORY)) cat.getItems().add(0, KeyStore.DEFAULT_CATEGORY);
        cat.setValue(edit ? existing.category() : KeyStore.DEFAULT_CATEGORY);
        cat.setMaxWidth(Double.MAX_VALUE);

        ComboBox<String> exp = new ComboBox<>();
        if (edit) exp.getItems().add("Keep current");
        exp.getItems().addAll(EXP);
        exp.setValue(edit ? "Keep current" : "Never");
        exp.setMaxWidth(Double.MAX_VALUE);
        HBox pair = new HBox(12, labeled("Category", cat), labeled("Expires in", exp));
        HBox.setHgrow(pair.getChildren().get(0), Priority.ALWAYS);
        HBox.setHgrow(pair.getChildren().get(1), Priority.ALWAYS);

        TextArea note = new TextArea(edit ? existing.note() : "");
        note.setPrefRowCount(3);
        note.setWrapText(true);
        CheckBox fav = new CheckBox("Mark as favorite");
        fav.setSelected(edit && existing.favorite());

        Button save = new Button(edit ? "Save" : "Add");
        save.getStyleClass().add("accent");
        save.setDefaultButton(true);
        Button cancel = new Button("Cancel");
        cancel.setCancelButton(true);
        cancel.setOnAction(a -> st.close());
        save.setOnAction(a -> {
            String sel = exp.getValue();
            boolean keep = "Keep current".equals(sel);
            Duration ttl = null;
            for (int i = 0; i < EXP.length; i++) if (EXP[i].equals(sel)) ttl = EXP_D[i];
            String c = cat.getEditor().getText();
            String err = onSave.apply(new Result(key.getText(), hidden.getText(), c, note.getText(), fav.isSelected(), ttl, keep));
            if (err == null) { st.close(); return; }
            error.setText(err);
            error.setManaged(true);
            error.setVisible(true);
        });
        HBox buttons = new HBox(8, cancel, save);
        buttons.setAlignment(Pos.CENTER_RIGHT);

        VBox form = new VBox(12, title, error, labeled("Key", key), labeled("Value", new VBox(6, valueRow, bar, strength)),
                pair, labeled("Note", note), fav, buttons);
        form.setPadding(new Insets(22));
        form.getStyleClass().add("dialog");
        StackPane root = new StackPane(form);
        root.getStyleClass().addAll("root", "dialog-root");
        if (dark) root.getStyleClass().add("dark");
        Scene sc = new Scene(root, 520, 600);
        sc.getStylesheets().add(EntryDialog.class.getResource("/keyvault.css").toExternalForm());
        st.setScene(sc);
        if (System.getenv("KEYVAULT_SHOT") != null) st.show(); else st.showAndWait();
        key.requestFocus();
    }

    private static VBox labeled(String text, javafx.scene.Node n) {
        Label l = new Label(text);
        l.getStyleClass().add("field-label");
        return new VBox(4, l, n);
    }
}
