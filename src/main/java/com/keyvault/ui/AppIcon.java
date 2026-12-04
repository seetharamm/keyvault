package com.keyvault.ui;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import javafx.embed.swing.SwingFXUtils;
import javafx.scene.SnapshotParameters;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.Image;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;

/** Draws the app icon in code at any size. Must be called on the JavaFX thread. */
final class AppIcon {

    private static final int[] SIZES = {16, 24, 32, 48, 64, 128, 256, 512};

    private AppIcon() {}

    /** Prefers the bundled PNGs (reliable on software-rendered/remote desktops); draws them only if missing. */
    static List<Image> images() {
        List<Image> out = new ArrayList<>();
        for (int s : SIZES) {
            Image img = null;
            try (java.io.InputStream in = AppIcon.class.getResourceAsStream("/icons/icon-" + s + ".png")) {
                if (in != null) img = new Image(in);
            } catch (java.io.IOException ignored) { /* fall back to drawing */ }
            out.add(img == null || img.isError() ? render(s) : img);
        }
        return out;
    }

    static void exportAll(java.io.File dir) throws java.io.IOException {
        dir.mkdirs();
        for (int s : SIZES) javax.imageio.ImageIO.write(awt(s), "png", new java.io.File(dir, "icon-" + s + ".png"));
    }

    static BufferedImage awt(int size) {
        return SwingFXUtils.fromFXImage(render(size), null);
    }

    static Image render(int size) {
        Canvas c = new Canvas(size, size);
        GraphicsContext g = c.getGraphicsContext2D();
        g.scale(size / 256.0, size / 256.0);

        g.setFill(new LinearGradient(0, 0, 1, 1, true, CycleMethod.NO_CYCLE, new Stop(0, Color.web("#35a7ff")),
                new Stop(1, Color.web("#0a4f9e"))));
        g.fillRoundRect(12, 12, 232, 232, 64, 64);
        g.setFill(new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE, new Stop(0, Color.rgb(255, 255, 255, 0.28)),
                new Stop(1, Color.rgb(255, 255, 255, 0))));
        g.fillRoundRect(12, 12, 232, 116, 64, 64);

        g.save();
        g.setEffect(new DropShadow(10, 0, 5, Color.rgb(0, 20, 60, 0.45)));
        g.translate(128, 128);
        g.rotate(-45);
        g.translate(-128, -128);
        g.setFill(Color.WHITE);
        g.fillOval(42, 86, 84, 84);
        g.fillRoundRect(112, 117, 96, 22, 11, 11);
        g.fillRoundRect(166, 130, 16, 34, 6, 6);
        g.fillRoundRect(188, 130, 16, 26, 6, 6);
        g.restore();

        g.save();
        g.translate(128, 128);
        g.rotate(-45);
        g.translate(-128, -128);
        g.setFill(Color.web("#1670c8"));
        g.fillOval(68, 112, 32, 32);
        g.restore();

        SnapshotParameters p = new SnapshotParameters();
        p.setFill(Color.TRANSPARENT);
        return c.snapshot(p, new WritableImage(size, size));
    }
}
