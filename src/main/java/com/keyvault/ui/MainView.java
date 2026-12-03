package com.keyvault.ui;

import com.keyvault.core.Entry;
import com.keyvault.core.KeyStore;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Tooltip;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/** Toolbar, navigation sidebar, dashboard and item list with detail pane. */
final class MainView extends BorderPane {

    /** Services the view needs from the application shell. */
    interface Host {
        void copy(String text, String what);
        void toast(String msg);
        void newItem();
        void editItem(Entry e);
        void lockNow();
        void toggleTheme();
        void exportVault();
        void loadSamples();
        void exportEntries(List<Entry> entries);
        void importVault();
        boolean dark();
        String storageInfo();
        List<String> databases();
        String activeDb();
        void switchDb(String name);
        void newDb();
        void renameDb();
        void deleteDb();
    }

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm").withZone(ZoneId.systemDefault());

    private static final DateTimeFormatter SHORT = DateTimeFormatter.ofPattern("d MMM, HH:mm").withZone(ZoneId.systemDefault());

    private final KeyStore store;
    private final Host host;
    private final TextField search = new TextField();
    private final VBox sidebar = new VBox(2);
    private final ToggleGroup nav = new ToggleGroup();
    private final VBox centre = new VBox();
    private final TableView<Entry> table = new TableView<>();
    private final VBox detail = new VBox(10);
    private String view = "dashboard";
    private boolean revealed;
    private static final java.util.prefs.Preferences PREFS = java.util.prefs.Preferences.userNodeForPackage(MainView.class);
    private final javafx.beans.property.BooleanProperty leftOpen =
            new javafx.beans.property.SimpleBooleanProperty(System.getenv("KEYVAULT_PANELS") == null && PREFS.getBoolean("leftOpen", true));
    private final javafx.beans.property.BooleanProperty rightOpen =
            new javafx.beans.property.SimpleBooleanProperty(System.getenv("KEYVAULT_PANELS") == null && PREFS.getBoolean("rightOpen", true));

    MainView(KeyStore store, Host host) {
        this.store = store;
        this.host = host;
        getStyleClass().add("main");
        setTop(buildToolbar());
        sidebar.getStyleClass().add("sidebar");
        sidebar.setPrefWidth(220);
        setLeft(leftOpen.get() ? sidebar : null);
        leftOpen.addListener((o, a, v) -> { setLeft(v ? sidebar : null); PREFS.putBoolean("leftOpen", v); });
        rightOpen.addListener((o, a, v) -> PREFS.putBoolean("rightOpen", v));
        centre.getStyleClass().add("centre");
        setCenter(centre);
        buildTable();
        search.textProperty().addListener((o, a, v) -> {
            if (!v.isBlank() && view.equals("dashboard")) view = "all";
            refresh();
        });
        refresh();
    }

    void focusSearch() { search.requestFocus(); search.selectAll(); }

    void showView(String v) { view = v; refresh(); }

    private Node buildToolbar() {
        Button toggleLeft = new Button("☰");
        toggleLeft.getStyleClass().add("subtle");
        toggleLeft.setTooltip(new Tooltip("Show/hide navigation panel"));
        toggleLeft.setOnAction(a -> leftOpen.set(!leftOpen.get()));
        Button toggleRight = new Button("▨");
        toggleRight.getStyleClass().add("subtle");
        toggleRight.setTooltip(new Tooltip("Show/hide details panel"));
        toggleRight.setOnAction(a -> rightOpen.set(!rightOpen.get()));
        Label brand = new Label("🔑  KeyVault");
        brand.getStyleClass().add("brand");
        search.setPromptText("Search keys, categories, notes   (Ctrl+F)");
        search.getStyleClass().add("search");
        search.setPrefWidth(260);
        search.setMinWidth(120);
        Button add = new Button("＋  New item");
        add.getStyleClass().add("accent");
        add.setOnAction(a -> host.newItem());
        Button theme = new Button(host.dark() ? "☀" : "🌙");
        theme.getStyleClass().add("subtle");
        theme.setOnAction(a -> host.toggleTheme());
        Button exp = new Button("Export");
        exp.getStyleClass().add("subtle");
        exp.setOnAction(a -> host.exportVault());
        Button imp = new Button("Import");
        imp.getStyleClass().add("subtle");
        imp.setOnAction(a -> host.importVault());
        Button samples = new Button("Samples");
        samples.getStyleClass().add("subtle");
        samples.setTooltip(new Tooltip("Add sample key/values to this database"));
        samples.setOnAction(a -> host.loadSamples());
        Button lock = new Button("🔒  Lock");
        lock.getStyleClass().add("subtle");
        lock.setOnAction(a -> host.lockNow());
        ComboBox<String> db = new ComboBox<>(FXCollections.observableArrayList(host.databases()));
        db.setValue(host.activeDb());
        db.getStyleClass().add("db-picker");
        db.setOnAction(a -> { if (db.getValue() != null) host.switchDb(db.getValue()); });
        Button dbNew = new Button("＋");
        dbNew.getStyleClass().add("subtle");
        dbNew.setTooltip(new Tooltip("New database"));
        dbNew.setOnAction(a -> host.newDb());
        Button dbRen = new Button("✎");
        dbRen.getStyleClass().add("subtle");
        dbRen.setTooltip(new Tooltip("Rename database"));
        dbRen.setOnAction(a -> host.renameDb());
        Button dbDel = new Button("🗑");
        dbDel.getStyleClass().add("subtle");
        dbDel.setTooltip(new Tooltip("Delete database"));
        dbDel.setOnAction(a -> host.deleteDb());
        HBox dbBox = new HBox(2, db, dbNew, dbRen, dbDel);
        dbBox.setAlignment(Pos.CENTER_LEFT);
        Region sp1 = new Region(), sp2 = new Region();
        HBox.setHgrow(sp1, Priority.ALWAYS);
        HBox.setHgrow(sp2, Priority.ALWAYS);
        HBox bar = new HBox(8, toggleLeft, brand, dbBox, sp1, search, sp2, add, samples, exp, imp, theme, toggleRight, lock);
        for (Node n : List.of(brand, dbBox, add, samples, exp, imp, theme, lock)) {
            if (n instanceof Region r) r.setMinWidth(Region.USE_PREF_SIZE);
            else if (n instanceof Label l) l.setMinWidth(Region.USE_PREF_SIZE);
        }
        for (Button b : List.of(toggleLeft, toggleRight, add, samples, exp, imp, theme, lock, dbNew, dbRen, dbDel)) b.setMinWidth(Region.USE_PREF_SIZE);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.getStyleClass().add("toolbar");
        return bar;
    }

    // ---- refresh ------------------------------------------------------------------------------------------------

    void refresh() {
        buildSidebar();
        centre.getChildren().clear();
        if (view.equals("dashboard") && search.getText().isBlank()) {
            centre.getChildren().add(buildDashboard());
        } else {
            centre.getChildren().add(buildItems());
        }
    }

    private List<Entry> filtered() {
        Instant now = store.now();
        return store.search(search.getText()).stream().filter(e -> switch (view) {
            case "fav" -> e.favorite();
            case "soon" -> e.expiresWithin(now, KeyStore.SOON);
            default -> view.startsWith("cat:") ? e.category().equalsIgnoreCase(view.substring(4)) : true;
        }).toList();
    }

    private void buildSidebar() {
        sidebar.getChildren().clear();
        KeyStore.Stats st = store.stats();
        sidebar.getChildren().addAll(navItem("🏠", "Dashboard", "dashboard", -1), navItem("🗂", "All items", "all", st.total()),
                navItem("★", "Favorites", "fav", st.favorites()), navItem("⏳", "Expiring soon", "soon", st.expiringSoon()));
        Label h = new Label("CATEGORIES");
        h.getStyleClass().add("nav-head");
        sidebar.getChildren().add(h);
        for (Map.Entry<String, Long> c : store.categories().entrySet()) {
            sidebar.getChildren().add(navItem("📁", c.getKey(), "cat:" + c.getKey(), c.getValue().intValue()));
        }
        Region fill = new Region();
        VBox.setVgrow(fill, Priority.ALWAYS);
        String info = host.storageInfo();
        Label save = muted(info == null ? "💾  Memory only — not saved" : "💾  Encrypted & auto-saved\n" + info);
        save.setStyle("-fx-font-size: 11px; -fx-padding: 0 6 0 6;");
        sidebar.getChildren().addAll(fill, save);
    }

    private ToggleButton navItem(String icon, String text, String id, int count) {
        Label l = new Label(icon + "  " + text);
        Label n = new Label(count < 0 ? "" : Integer.toString(count));
        n.getStyleClass().add("badge");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        HBox row = new HBox(l, sp, n);
        row.setAlignment(Pos.CENTER_LEFT);
        ToggleButton b = new ToggleButton();
        b.setGraphic(row);
        b.setToggleGroup(nav);
        b.getStyleClass().add("nav-item");
        b.setMaxWidth(Double.MAX_VALUE);
        b.setSelected(id.equalsIgnoreCase(view));
        b.setOnAction(a -> {
            view = id;
            search.clear();
            refresh();
        });
        return b;
    }

    // ---- dashboard ----------------------------------------------------------------------------------------------

    private Node buildDashboard() {
        KeyStore.Stats s = store.stats();
        Label title = new Label("Dashboard  ·  " + host.activeDb());
        title.getStyleClass().add("page-title");
        FlowPane cards = new FlowPane(14, 14, stat("Total items", Integer.toString(s.total()), "in memory"),
                stat("Favorites", Integer.toString(s.favorites()), "starred"),
                stat("Expiring soon", Integer.toString(s.expiringSoon()), "within 24 hours"),
                stat("Categories", Integer.toString(s.categories()), "groups"),
                stat("Memory", s.bytes() < 1024 ? s.bytes() + " B" : String.format("%.1f KB", s.bytes() / 1024.0), "approx. used"));

        VBox cats = new VBox(10);
        cats.getStyleClass().add("card");
        cats.setPadding(new Insets(16));
        cats.setPrefWidth(380);
        Label ch = new Label("By category");
        ch.getStyleClass().add("card-title");
        cats.getChildren().add(ch);
        long max = store.categories().values().stream().mapToLong(Long::longValue).max().orElse(1);
        for (Map.Entry<String, Long> c : store.categories().entrySet()) {
            ProgressBar pb = new ProgressBar(c.getValue() / (double) max);
            pb.setMaxWidth(Double.MAX_VALUE);
            Label name = new Label(c.getKey());
            name.setMinWidth(90);
            Label cnt = new Label(c.getValue().toString());
            cnt.getStyleClass().add("muted");
            HBox row = new HBox(10, name, pb, cnt);
            row.setAlignment(Pos.CENTER_LEFT);
            HBox.setHgrow(pb, Priority.ALWAYS);
            row.setOnMouseClicked(e -> { view = "cat:" + c.getKey(); refresh(); });
            row.setStyle("-fx-cursor: hand;");
            cats.getChildren().add(row);
        }
        if (store.categories().isEmpty()) cats.getChildren().add(muted("Nothing here yet — add your first item."));

        VBox recent = new VBox(8);
        recent.getStyleClass().add("card");
        recent.setPadding(new Insets(16));
        recent.setPrefWidth(380);
        Label rh = new Label("Recently updated");
        rh.getStyleClass().add("card-title");
        recent.getChildren().add(rh);
        store.all().stream().sorted((a, b) -> b.updatedAt().compareTo(a.updatedAt())).limit(6).forEach(e -> {
            Label k = new Label(e.key());
            Label when = new Label(FMT.format(e.updatedAt()));
            when.getStyleClass().add("muted");
            Region sp = new Region();
            HBox.setHgrow(sp, Priority.ALWAYS);
            HBox row = new HBox(8, new Label(e.favorite() ? "★" : "•"), k, sp, when);
            row.setOnMouseClicked(ev -> { view = "all"; refresh(); table.getSelectionModel().select(e); });
            row.setStyle("-fx-cursor: hand;");
            recent.getChildren().add(row);
        });
        if (store.all().isEmpty()) recent.getChildren().add(muted("No items yet."));

        FlowPane lower = new FlowPane(14, 14, cats, recent);
        VBox page = new VBox(18, title, cards, lower);
        page.setPadding(new Insets(24));
        ScrollPane sp = new ScrollPane(page);
        sp.setFitToWidth(true);
        sp.getStyleClass().add("flat-scroll");
        VBox.setVgrow(sp, Priority.ALWAYS);
        return sp;
    }

    private VBox stat(String name, String value, String sub) {
        Label v = new Label(value);
        v.getStyleClass().add("stat-value");
        Label n = new Label(name);
        n.getStyleClass().add("stat-name");
        VBox b = new VBox(2, n, v, muted(sub));
        b.getStyleClass().add("card");
        b.setPadding(new Insets(14, 18, 14, 18));
        b.setPrefWidth(172);
        return b;
    }

    private static Label muted(String t) {
        Label l = new Label(t);
        l.getStyleClass().add("muted");
        l.setWrapText(true);
        return l;
    }

    // ---- items ---------------------------------------------------------------------------------------------------

    private void buildTable() {
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        Button emptySamples = new Button("Add sample key/values");
        emptySamples.getStyleClass().add("accent");
        emptySamples.setOnAction(a -> host.loadSamples());
        VBox empty = new VBox(10, muted("No items here yet."), emptySamples);
        empty.setAlignment(Pos.CENTER);
        table.setPlaceholder(empty);
        TableColumn<Entry, String> star = new TableColumn<>("");
        star.setMaxWidth(40); star.setMinWidth(40);
        star.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().favorite() ? "★" : "☆"));
        star.setCellFactory(c -> new javafx.scene.control.TableCell<>() {
            @Override protected void updateItem(String s, boolean empty) {
                super.updateItem(s, empty);
                setText(empty ? null : s);
                getStyleClass().remove("star-on");
                if (!empty && "★".equals(s)) getStyleClass().add("star-on");
                setOnMouseClicked(e -> {
                    if (!empty && getTableRow().getItem() != null) {
                        Entry en = getTableRow().getItem();
                        store.setFavorite(en.id(), !en.favorite());
                    }
                });
            }
        });
        TableColumn<Entry, String> key = col("Key", e -> e.key(), 150);
        TableColumn<Entry, String> val = col("Value", e -> sensitive(e) ? "••••••••••" : e.value(), 120);
        TableColumn<Entry, String> cat = col("Category", Entry::category, 105);
        TableColumn<Entry, String> upd = col("Updated", e -> SHORT.format(e.updatedAt()), 130);
        TableColumn<Entry, String> exp = col("Expires", e -> e.expiresAt() == null ? "Never" : SHORT.format(e.expiresAt()), 120);
        key.setCellFactory(c -> styled(e -> "cell-key"));
        val.setCellFactory(c -> styled(e -> "cell-val"));
        cat.setCellFactory(c -> styled(e -> "cat-" + Math.floorMod(e.category().toLowerCase().hashCode(), 6)));
        upd.setCellFactory(c -> styled(e -> "cell-muted"));
        exp.setCellFactory(c -> styled(e -> e.expiresAt() == null ? "exp-never"
                : e.expiresAt().isBefore(store.now().plus(KeyStore.SOON)) ? "exp-soon" : "exp-later"));
        TableColumn<Entry, String> copy = new TableColumn<>("");
        copy.setMinWidth(78);
        copy.setMaxWidth(78);
        copy.setSortable(false);
        copy.setCellValueFactory(c -> new SimpleStringProperty(""));
        copy.setCellFactory(c -> new javafx.scene.control.TableCell<>() {
            private final Button b = new Button("Copy");
            {
                b.getStyleClass().addAll("subtle", "row-copy");
                b.setOnAction(a -> {
                    Entry en = getTableRow() == null ? null : getTableRow().getItem();
                    if (en != null) host.copy(en.value(), "Value of " + en.key());
                });
            }
            @Override protected void updateItem(String s, boolean empty) {
                super.updateItem(s, empty);
                setGraphic(empty || getTableRow() == null || getTableRow().getItem() == null ? null : b);
            }
        });
        table.getColumns().add(star);
        table.getColumns().addAll(List.of(key, val, copy, cat, upd, exp));
        table.setOnKeyPressed(ev -> {
            if (ev.getCode() == javafx.scene.input.KeyCode.C && ev.isShortcutDown()) {
                List<Entry> m = selectedEntries();
                if (m.size() > 1) copyPairs(m);
                else sel(e -> host.copy(e.value(), "Value of " + e.key()));
                ev.consume();
            }
        });
        table.getSelectionModel().getSelectedItems().addListener((javafx.collections.ListChangeListener<Entry>) ch -> {
            List<Entry> m = selectedEntries();
            if (m.size() > 1) { revealed = false; lastSingle = null; showMulti(m); return; }
            Entry e = m.isEmpty() ? null : m.get(0);
            UUID id = e == null ? null : e.id();
            if (!java.util.Objects.equals(id, lastSingle)) revealed = false;
            lastSingle = id;
            showDetail(e);
        });
        MenuItem copyV = new MenuItem("Copy value"), copyK = new MenuItem("Copy key"), edit = new MenuItem("Edit…"),
                del = new MenuItem("Delete");
        MenuItem copyKV = new MenuItem("Copy selected as key=value");
        copyV.setOnAction(a -> { List<Entry> m = selectedEntries();
            if (m.size() > 1) host.copy(m.stream().map(Entry::value).collect(java.util.stream.Collectors.joining("\n")), m.size() + " values");
            else sel(e -> host.copy(e.value(), "Value")); });
        copyK.setOnAction(a -> { List<Entry> m = selectedEntries();
            if (m.size() > 1) host.copy(m.stream().map(Entry::key).collect(java.util.stream.Collectors.joining("\n")), m.size() + " keys");
            else sel(e -> host.copy(e.key(), "Key")); });
        copyKV.setOnAction(a -> copyPairs(selectedEntries()));
        edit.setOnAction(a -> sel(host::editItem));
        del.setOnAction(a -> confirmDeleteAll(selectedEntries()));
        ContextMenu cm = new ContextMenu(copyV, copyK, copyKV, edit, del);
        cm.setOnShowing(ev -> edit.setDisable(selectedEntries().size() != 1));
        table.setContextMenu(cm);
        table.setRowFactory(t -> {
            javafx.scene.control.TableRow<Entry> r = new javafx.scene.control.TableRow<>();
            r.setOnMouseClicked(ev -> { if (ev.getClickCount() == 2 && !r.isEmpty()) host.editItem(r.getItem()); });
            return r;
        });
        detail.getStyleClass().add("detail");
        detail.setPadding(new Insets(18));
        detail.setPrefWidth(290);
        detail.setMinWidth(290);
        detail.visibleProperty().bind(rightOpen);
        detail.managedProperty().bind(rightOpen);
    }

    private TableColumn<Entry, String> col(String name, java.util.function.Function<Entry, String> f, double w) {
        TableColumn<Entry, String> c = new TableColumn<>(name);
        c.setPrefWidth(w);
        c.setCellValueFactory(x -> new SimpleStringProperty(f.apply(x.getValue())));
        return c;
    }

    private static final String[] STYLES = {"cell-key", "cell-val", "cell-muted", "exp-never", "exp-soon", "exp-later",
            "cat-0", "cat-1", "cat-2", "cat-3", "cat-4", "cat-5"};

    private javafx.scene.control.TableCell<Entry, String> styled(java.util.function.Function<Entry, String> cls) {
        return new javafx.scene.control.TableCell<>() {
            @Override protected void updateItem(String t, boolean empty) {
                super.updateItem(t, empty);
                getStyleClass().removeAll(STYLES);
                Entry e = empty || getTableRow() == null ? null : getTableRow().getItem();
                setText(e == null ? null : t);
                if (e != null) getStyleClass().add(cls.apply(e));
            }
        };
    }

    private static final java.util.regex.Pattern SECRET =
            java.util.regex.Pattern.compile("pass(word|wd)?|pwd|secret|token|private|credential", java.util.regex.Pattern.CASE_INSENSITIVE);

    /** Password-type entries stay masked; everything else is shown in clear. */
    static boolean sensitive(Entry e) { return SECRET.matcher(e.key()).find() || SECRET.matcher(e.category()).find(); }

    private UUID lastSingle;

    private List<Entry> selectedEntries() { return new java.util.ArrayList<>(table.getSelectionModel().getSelectedItems()); }

    private void copyPairs(List<Entry> m) {
        host.copy(m.stream().map(e -> e.key() + "=" + e.value()).collect(java.util.stream.Collectors.joining("\n")),
                m.size() + " key=value pairs");
    }

    private void showMulti(List<Entry> m) {
        detail.getChildren().clear();
        Label t = new Label(m.size() + " items selected");
        t.getStyleClass().add("detail-title");
        Button pairs = new Button("Copy as key=value");
        pairs.getStyleClass().add("accent");
        pairs.setOnAction(a -> copyPairs(m));
        Button vals = new Button("Copy values");
        vals.setOnAction(a -> host.copy(m.stream().map(Entry::value).collect(java.util.stream.Collectors.joining("\n")), m.size() + " values"));
        Button keys = new Button("Copy keys");
        keys.setOnAction(a -> host.copy(m.stream().map(Entry::key).collect(java.util.stream.Collectors.joining("\n")), m.size() + " keys"));
        boolean allFav = m.stream().allMatch(Entry::favorite);
        Button fav = new Button(allFav ? "★ Unfavorite" : "☆ Favorite");
        fav.setOnAction(a -> m.forEach(e -> store.setFavorite(e.id(), !allFav)));
        Button exp = new Button("Export selected…");
        exp.setOnAction(a -> host.exportEntries(m));
        Button del = new Button("Delete " + m.size() + " items");
        del.getStyleClass().add("danger");
        del.setOnAction(a -> confirmDeleteAll(m));
        VBox keysList = new VBox(4);
        m.stream().limit(12).forEach(e -> keysList.getChildren().add(muted(e.key())));
        if (m.size() > 12) keysList.getChildren().add(muted("… and " + (m.size() - 12) + " more"));
        detail.getChildren().addAll(t, field("Selected"), keysList, field("Actions"),
                new HBox(8, pairs, vals), new HBox(8, keys, fav), exp, del);
    }

    private void confirmDeleteAll(List<Entry> m) {
        if (m.isEmpty()) return;
        if (m.size() == 1) { confirmDelete(m.get(0)); return; }
        Alert a = new Alert(Alert.AlertType.CONFIRMATION, "Delete " + m.size() + " selected items? This cannot be undone.", ButtonType.CANCEL, ButtonType.OK);
        a.setHeaderText(null);
        a.setTitle("Delete items");
        a.getDialogPane().getStylesheets().add(MainView.class.getResource("/keyvault.css").toExternalForm());
        a.getDialogPane().getStyleClass().addAll("root", "dialog");
        if (host.dark()) a.getDialogPane().getStyleClass().add("dark");
        a.showAndWait().filter(b -> b == ButtonType.OK).ifPresent(b -> {
            m.forEach(e -> store.delete(e.id()));
            host.toast("Deleted " + m.size() + " items");
        });
    }

    private void sel(java.util.function.Consumer<Entry> c) {
        Entry e = table.getSelectionModel().getSelectedItem();
        if (e != null) c.accept(e);
    }

    private Node buildItems() {
        List<Entry> rows = filtered();
        java.util.Set<UUID> keep = new java.util.HashSet<>();
        table.getSelectionModel().getSelectedItems().forEach(e -> keep.add(e.id()));
        table.setItems(FXCollections.observableArrayList(rows));
        table.getSelectionModel().clearSelection();
        List<Entry> again = rows.stream().filter(e -> keep.contains(e.id())).toList();
        again.forEach(e -> table.getSelectionModel().select(e));
        if (again.isEmpty()) showDetail(null);
        if (again.isEmpty() && System.getenv("KEYVAULT_SELECT") != null && !rows.isEmpty()) {
            revealed = true;
            table.getSelectionModel().select(0);
            if ("multi".equals(System.getenv("KEYVAULT_SELECT"))) table.getSelectionModel().selectRange(0, Math.min(4, rows.size()));
        }

        String t = switch (view) {
            case "fav" -> "Favorites";
            case "soon" -> "Expiring soon";
            default -> view.startsWith("cat:") ? view.substring(4) : "All items";
        };
        Label title = new Label((search.getText().isBlank() ? t : "Search results") + "  ·  " + host.activeDb());
        title.getStyleClass().add("page-title");
        Label count = muted(rows.size() + (rows.size() == 1 ? " item" : " items"));
        HBox head = new HBox(12, title, count);
        head.setAlignment(Pos.BASELINE_LEFT);
        head.setPadding(new Insets(20, 24, 10, 24));
        VBox left = new VBox(table);
        left.setPadding(new Insets(0, 0, 16, 24));
        VBox.setVgrow(table, Priority.ALWAYS);
        HBox body = new HBox(14, left, detail);
        HBox.setHgrow(left, Priority.ALWAYS);
        body.setPadding(new Insets(0, 24, 0, 0));
        VBox box = new VBox(head, body);
        VBox.setVgrow(body, Priority.ALWAYS);
        VBox.setVgrow(box, Priority.ALWAYS);
        return box;
    }

    private void showDetail(Entry e) {
        detail.getChildren().clear();
        if (e == null) {
            detail.getChildren().add(muted("Select an item to see its details."));
            return;
        }
        Label k = new Label(e.key());
        k.getStyleClass().add("detail-title");
        k.setWrapText(true);
        boolean secret = sensitive(e);
        Label value = new Label(!secret || revealed ? e.value() : "••••••••••••");
        value.getStyleClass().add("value-box");
        value.setWrapText(true);
        value.setMaxWidth(Double.MAX_VALUE);
        Button reveal = new Button(revealed ? "Hide" : "Reveal");
        reveal.setOnAction(a -> { revealed = !revealed; showDetail(e); });
        Button copy = new Button("Copy");
        copy.getStyleClass().add("accent");
        copy.setOnAction(a -> host.copy(e.value(), "Value"));
        HBox vb = secret ? new HBox(8, reveal, copy) : new HBox(8, copy);

        detail.getChildren().addAll(k, field("Value"), value, vb,
                field("Category"), new Label(e.category()));
        if (!e.note().isBlank()) detail.getChildren().addAll(field("Note"), muted(e.note()));
        detail.getChildren().addAll(field("Created"), new Label(FMT.format(e.createdAt())), field("Updated"),
                new Label(FMT.format(e.updatedAt())), field("Expires"), new Label(expiryText(e)));
        if (!e.history().isEmpty()) {
            detail.getChildren().add(field("History (" + e.history().size() + ")"));
            for (Entry.Version v : e.history().stream().limit(3).toList()) {
                Button restore = new Button("Copy");
                restore.getStyleClass().add("subtle");
                restore.setOnAction(a -> host.copy(v.value(), "Previous value"));
                Region sp = new Region();
                HBox.setHgrow(sp, Priority.ALWAYS);
                HBox row = new HBox(8, muted(FMT.format(v.at())), sp, restore);
                row.setAlignment(Pos.CENTER_LEFT);
                detail.getChildren().add(row);
            }
        }
        Button fav = new Button(e.favorite() ? "★ Unfavorite" : "☆ Favorite");
        fav.setOnAction(a -> store.setFavorite(e.id(), !e.favorite()));
        Button edit = new Button("Edit");
        edit.setOnAction(a -> host.editItem(e));
        Button del = new Button("Delete");
        del.getStyleClass().add("danger");
        del.setOnAction(a -> confirmDelete(e));
        HBox actions = new HBox(8, fav, edit, del);
        Region fill = new Region();
        VBox.setVgrow(fill, Priority.ALWAYS);
        detail.getChildren().addAll(fill, actions);
    }

    private String expiryText(Entry e) {
        if (e.expiresAt() == null) return "Never";
        Duration d = Duration.between(store.now(), e.expiresAt());
        String rel = d.toDays() > 0 ? d.toDays() + " d" : d.toHours() > 0 ? d.toHours() + " h" : Math.max(d.toMinutes(), 0) + " min";
        return FMT.format(e.expiresAt()) + "  (in " + rel + ")";
    }

    private static Label field(String t) {
        Label l = new Label(t.toUpperCase());
        l.getStyleClass().add("field-label");
        return l;
    }

    private void confirmDelete(Entry e) {
        Alert a = new Alert(Alert.AlertType.CONFIRMATION, "Delete \"" + e.key() + "\"? This cannot be undone.", ButtonType.CANCEL,
                ButtonType.OK);
        a.setHeaderText(null);
        a.setTitle("Delete item");
        a.getDialogPane().getStylesheets().add(MainView.class.getResource("/keyvault.css").toExternalForm());
        a.getDialogPane().getStyleClass().addAll("root", "dialog");
        if (host.dark()) a.getDialogPane().getStyleClass().add("dark");
        a.showAndWait().filter(b -> b == ButtonType.OK).ifPresent(b -> {
            store.delete(e.id());
            host.toast("Deleted " + e.key());
        });
    }
}
