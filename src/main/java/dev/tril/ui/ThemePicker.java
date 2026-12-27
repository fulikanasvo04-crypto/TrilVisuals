package dev.tril.ui;

import dev.tril.config.Config;
import dev.tril.render.Canvas;

/** Theme circles shared by the main menu and the ClickGUI, plus hue sliders for the custom theme. */
final class ThemePicker {
    private static final float STEP = 19;
    static final float WIDTH = 10 + STEP * 7, HEIGHT = 60, SLIDERS_HEIGHT = 62;
    private static final int COLUMNS = 7;
    /** Hue being dragged: 0 none, 1 or 2. */
    private static int dragged;

    /** A header with the hovered (or selected) theme name and a grid of circles. */
    static void draw(Canvas c, float x, float y) {
        c.panel(x, y, WIDTH, HEIGHT);
        String name = Config.THEME_NAMES[Config.data.theme];
        for (int i = 0; i < Config.THEME_NAMES.length; i++) {
            float cx = x + 8 + i % COLUMNS * STEP, cy = y + 21 + i / COLUMNS * STEP;
            boolean over = Input.over(cx - 3.5f, cy - 3.5f, STEP, STEP);
            if (i == Config.data.theme) c.rect(cx - 2.5f, cy - 2.5f, 17, 17, 8.5f, 0xFFFFFFFF);
            else if (over) c.rect(cx - 2.5f, cy - 2.5f, 17, 17, 8.5f, 0x55FFFFFF);
            int[] colors = Config.colors(i);
            c.gradient(cx, cy, 12, 12, 6, colors[0], colors[1]);
            if (i == Config.CUSTOM) c.centered("+", cx + 6, cy + 6, 11, true, 0xFFFFFFFF);
            if (over) name = Config.THEME_NAMES[i];
            if (over && Input.leftClick) {
                Config.data.theme = i;
                Config.save();
            }
        }
        c.centered(name, x + WIDTH / 2, y + 10, 10, true, Canvas.TEXT);
    }

    static void sliders(Canvas c, float x, float y) {
        c.panel(x, y, WIDTH, SLIDERS_HEIGHT);
        if (!Input.left && dragged != 0) {
            dragged = 0;
            Config.save();
        }
        Config.data.hue1 = slider(c, 1, Text.t("Цвет 1", "Color 1"), x + 9, y + 6, Config.data.hue1);
        Config.data.hue2 = slider(c, 2, Text.t("Цвет 2", "Color 2"), x + 9, y + 34, Config.data.hue2);
    }

    private static float slider(Canvas c, int id, String label, float x, float y, float value) {
        float w = WIDTH - 18;
        if (Input.leftClick && Input.over(x, y + 8, w, 16)) dragged = id;
        if (dragged == id) value = Math.clamp((Input.x - x) / w, 0, 1);
        c.text(label, x, y + 5, 9, false, Canvas.TEXT);
        c.rect(x + w - 9, y + 1, 9, 9, 4.5f, Config.hue(value));
        for (int i = 0; i < 6; i++)
            c.gradient(x + w * i / 6, y + 13, w / 6 + 0.5f, 6, 0, Config.hue(i / 6f), Config.hue((i + 1) / 6f));
        c.rect(x + value * w - 2, y + 11, 4, 10, 2, 0xFFFFFFFF);
        return value;
    }
}
