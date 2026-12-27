package dev.tril.ui;

import dev.tril.config.Config;
import dev.tril.render.Canvas;

/** Theme circles of the main menu. */
final class ThemePicker {
    private static final float STEP = 19;
    static final float WIDTH = 10 + STEP * 7, HEIGHT = 60;
    private static final int COLUMNS = 7;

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
}
