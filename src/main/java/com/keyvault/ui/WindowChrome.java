package com.keyvault.ui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Cursor;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.stage.Screen;
import javafx.stage.Stage;

/**
 * Own title bar (drag, minimise, maximise, close) and edge resizing, for undecorated windows. Used where the native
 * title bar is missing or off-screen, e.g. some remote desktops (VDI).
 */
final class WindowChrome {

    private static final double EDGE = 6;

    private final Stage stage;
    private boolean maximised;
    private Rectangle2D restore;
    private double dx, dy;
    private Cursor resizeCursor = Cursor.DEFAULT;

    private WindowChrome(Stage stage) { this.stage = stage; }

    static boolean wanted() {
        String os = System.getProperty("os.name", "").toLowerCase();
        return System.getenv("KEYVAULT_CHROME") != null || !os.contains("mac");
    }

    /** Call before the stage is shown. Returns the title bar to put at the top of the scene. */
    static HBox install(Stage stage, Scene scene) {
        WindowChrome w = new WindowChrome(stage);
        stage.initStyle(javafx.stage.StageStyle.UNDECORATED);
        w.enableResize(scene);
        w.fitToScreen();
        scene.getAccelerators().put(new javafx.scene.input.KeyCodeCombination(javafx.scene.input.KeyCode.F11), w::toggleMax);
        scene.getAccelerators().put(new javafx.scene.input.KeyCodeCombination(javafx.scene.input.KeyCode.ENTER,
                javafx.scene.input.KeyCombination.ALT_DOWN), w::toggleMax);
        return w.titleBar();
    }

    /** Keep the window (and its title bar) inside the visible area; start maximised on small screens such as VDI. */
    private void fitToScreen() {
        Rectangle2D v = Screen.getPrimary().getVisualBounds();
        stage.setMinWidth(Math.min(900, v.getWidth()));
        stage.setMinHeight(Math.min(560, v.getHeight()));
        stage.setOnShown(e -> {
            if (v.getWidth() < 1280 || v.getHeight() < 800) {
                if (!maximised) toggleMax();
            } else {
                stage.setX(Math.max(v.getMinX(), Math.min(stage.getX(), v.getMaxX() - stage.getWidth())));
                stage.setY(Math.max(v.getMinY(), Math.min(stage.getY(), v.getMaxY() - stage.getHeight())));
            }
        });
    }

    private HBox titleBar() {
        ImageView icon = new ImageView(AppIcon.render(32));
        icon.setFitWidth(18);
        icon.setFitHeight(18);
        Label title = new Label("KeyVault");
        title.getStyleClass().add("chrome-title");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Button min = button("—", "Minimise");
        min.setOnAction(e -> stage.setIconified(true));
        Button max = button("☐", "Maximise / restore");
        max.setOnAction(e -> toggleMax());
        Button close = button("✕", "Close");
        close.getStyleClass().add("chrome-close");
        close.setOnAction(e -> stage.close());

        HBox bar = new HBox(8, icon, title, spacer, min, max, close);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(0, 0, 0, 10));
        bar.getStyleClass().add("chrome-bar");
        bar.setOnMousePressed(e -> { dx = e.getScreenX() - stage.getX(); dy = e.getScreenY() - stage.getY(); });
        bar.setOnMouseDragged(e -> {
            if (e.getButton() != MouseButton.PRIMARY) return;
            if (maximised) {
                double ratio = e.getScreenX() / stage.getWidth();
                toggleMax();
                dx = stage.getWidth() * ratio;
                dy = 14;
            }
            stage.setX(e.getScreenX() - dx);
            stage.setY(e.getScreenY() - dy);
        });
        bar.setOnMouseClicked(e -> { if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) toggleMax(); });
        return bar;
    }

    private static Button button(String text, String tip) {
        Button b = new Button(text);
        b.getStyleClass().add("chrome-btn");
        b.setFocusTraversable(false);
        b.setTooltip(new javafx.scene.control.Tooltip(tip));
        b.setMinWidth(Region.USE_PREF_SIZE);
        return b;
    }

    private void toggleMax() {
        if (maximised) {
            stage.setX(restore.getMinX());
            stage.setY(restore.getMinY());
            stage.setWidth(restore.getWidth());
            stage.setHeight(restore.getHeight());
            maximised = false;
        } else {
            restore = new Rectangle2D(stage.getX(), stage.getY(), stage.getWidth(), stage.getHeight());
            Rectangle2D v = Screen.getScreensForRectangle(stage.getX(), stage.getY(), stage.getWidth(), stage.getHeight())
                    .stream().findFirst().orElse(Screen.getPrimary()).getVisualBounds();
            stage.setX(v.getMinX());
            stage.setY(v.getMinY());
            stage.setWidth(v.getWidth());
            stage.setHeight(v.getHeight());
            maximised = true;
        }
    }

    private void enableResize(Scene scene) {
        scene.addEventFilter(MouseEvent.MOUSE_MOVED, e -> {
            resizeCursor = maximised ? Cursor.DEFAULT : cursorAt(e.getSceneX(), e.getSceneY(), scene);
            scene.setCursor(resizeCursor);
        });
        scene.addEventFilter(MouseEvent.MOUSE_PRESSED, e -> {
            if (resizeCursor != Cursor.DEFAULT) e.consume();
        });
        scene.addEventFilter(MouseEvent.MOUSE_DRAGGED, e -> {
            if (resizeCursor == Cursor.DEFAULT || maximised) return;
            double x = e.getScreenX(), y = e.getScreenY();
            String c = resizeCursor.toString();
            if (c.contains("E_RESIZE") || c.startsWith("SE") || c.startsWith("NE")) stage.setWidth(Math.max(stage.getMinWidth(), x - stage.getX()));
            if (c.contains("S_RESIZE") || c.startsWith("SE") || c.startsWith("SW")) stage.setHeight(Math.max(stage.getMinHeight(), y - stage.getY()));
            if (c.contains("W_RESIZE") || c.startsWith("SW") || c.startsWith("NW")) {
                double right = stage.getX() + stage.getWidth();
                double w = Math.max(stage.getMinWidth(), right - x);
                stage.setX(right - w);
                stage.setWidth(w);
            }
            if (c.contains("N_RESIZE") || c.startsWith("NE") || c.startsWith("NW")) {
                double bottom = stage.getY() + stage.getHeight();
                double h = Math.max(stage.getMinHeight(), bottom - y);
                stage.setY(bottom - h);
                stage.setHeight(h);
            }
            e.consume();
        });
    }

    private static Cursor cursorAt(double x, double y, Scene s) {
        boolean w = x < EDGE, e = x > s.getWidth() - EDGE, n = y < EDGE, so = y > s.getHeight() - EDGE;
        if (n && w) return Cursor.NW_RESIZE;
        if (n && e) return Cursor.NE_RESIZE;
        if (so && w) return Cursor.SW_RESIZE;
        if (so && e) return Cursor.SE_RESIZE;
        if (w) return Cursor.W_RESIZE;
        if (e) return Cursor.E_RESIZE;
        if (n) return Cursor.N_RESIZE;
        if (so) return Cursor.S_RESIZE;
        return Cursor.DEFAULT;
    }
}
