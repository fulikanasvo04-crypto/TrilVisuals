package dev.tril.ui;

import dev.tril.config.Config;
import dev.tril.game.Actions;
import dev.tril.render.Canvas;
import dev.tril.render.Spring;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;

final class MainMenu {
    static boolean alts;
    private static final Spring[] hover = {new Spring(0), new Spring(0), new Spring(0), new Spring(0), new Spring(0)};

    static void background(Canvas c) {
        float w = c.width, h = c.height, time = (System.currentTimeMillis() % 1_000_000) / 1000f;
        // the whole scene is tinted from the two theme colours
        int from = Config.from() & 0xFFFFFF, to = Config.to() & 0xFFFFFF, between = mix(from, to, 0.5f);
        int[] sky = {shade(to, 0.10f), shade(to, 0.24f), shade(between, 0.52f), shade(mix(between, from, 0.6f), 0.82f), mix(from, 0xFFFFFF, 0.08f)};
        float horizon = h * 0.74f;
        // sky: thin horizontal bands give a true vertical gradient
        for (int i = 0; i < 90; i++) {
            float t = i / 90f * (sky.length - 1);
            int k = (int) t;
            c.rect(0, horizon * i / 90f, w, horizon / 90f + 1, 0, 0xFF000000 | mix(sky[k], sky[k + 1], t - k));
        }
        c.rect(0, horizon, w, h - horizon, 0, 0xFF000000 | shade(from, 0.16f));
        for (int i = 0; i < 90; i++) { // stars
            float x = (float) (i * 0.6180339887 % 1) * w, y = (float) (i * 0.7548776662 * 3.1 % 1) * h * 0.42f;
            float a = 0.35f + 0.65f * Math.abs((float) Math.sin(time * 0.7f + i));
            c.rect(x, y, 1.3f, 1.3f, 0.6f, (int) (a * 200) << 24 | 0xFFFFFF);
        }
        float sx = w * 0.68f, sy = h * 0.60f;
        c.glow(sx, sy, h * 0.5f, 0x90000000 | from);
        c.gradient(sx - h * 0.17f, sy - h * 0.17f, h * 0.34f, h * 0.34f, h * 0.17f,
                0xFF000000 | mix(from, 0xFFFFFF, 0.6f), 0xFF000000 | from);
        for (int i = 0; i < 7; i++) { // drifting clouds
            float x = (i * 211 + time * (6 + i % 3 * 4)) % (w + 260) - 130, y = h * (0.22f + (i * 0.071f) % 0.34f);
            c.rect(x, y, 90 + i * 12, 7, 3.5f, 0x30000000 | mix(from, 0xFFFFFF, 0.35f));
            c.rect(x + 20, y - 5, 60 + i * 5, 7, 3.5f, 0x24000000 | mix(from, 0xFFFFFF, 0.35f));
        }
        mountains(c, h * 0.70f, h * 0.17f, 0.013f, 1.7f, 0xFF000000 | shade(mix(from, to, 0.55f), 0.46f));
        mountains(c, h * 0.80f, h * 0.15f, 0.019f, 4.2f, 0xFF000000 | shade(mix(from, to, 0.7f), 0.27f));
        mountains(c, h * 0.91f, h * 0.11f, 0.027f, 2.9f, 0xFF000000 | shade(to, 0.11f));
        for (int i = 0; i < 40; i++) { // embers
            float y = h - (time * (9 + i % 7) + i * 47) % h;
            float x = (i * 97.3f + (float) Math.sin(time + i) * 14) % w;
            c.glow(x, y, 2.5f + i % 3, 0x80000000 | mix(from, 0xFFFFFF, 0.3f));
        }
    }

    private static int mix(int a, int b, float t) {
        int r = 0;
        for (int shift = 0; shift <= 16; shift += 8) r |= (int) ((a >> shift & 255) * (1 - t) + (b >> shift & 255) * t) << shift;
        return r;
    }

    private static int shade(int color, float k) {
        return mix(0, color, k);
    }

    private static float ridge(float x, float base, float amp, float freq, float seed) {
        float wave = (peak(x * freq * 0.32f + seed) * 0.7f + peak(x * freq * 0.91f + seed * 3) * 0.3f);
        return base - amp * wave;
    }

    /** Triangle wave: sharp mountain peaks. */
    private static float peak(float v) { return Math.abs(2 * (v - (float) Math.floor(v)) - 1); }

    /** Built from convex columns, so no stencil buffer is needed. */
    private static void mountains(Canvas c, float base, float amp, float freq, float seed, int color) {
        for (float x = 0; x < c.width; x += 6) {
            float a = ridge(x, base, amp, freq, seed), b = ridge(x + 6, base, amp, freq, seed);
            c.poly(color, color, x, a, x + 6.8f, b, x + 6.8f, c.height, x, c.height);
        }
    }

    static void draw(Canvas c, Minecraft mc, float dt) {
        if (alts) AltManager.draw(c, mc, dt);
        else buttons(c, mc, dt);
        language(c);
        c.centered("TrilVisuals 1.1.0 • Minecraft 26.2 • Fabric", c.width / 2, c.height - 16, 10, false, 0xA0FFFFFF);
    }

    private static void buttons(Canvas c, Minecraft mc, float dt) {
        float x = Math.max(36, c.width * 0.08f), y = c.height / 2 - 130;
        c.poly(Config.from(), Config.to(), x, y + 56, x + 26, y, x + 26, y + 56);
        c.poly(Config.to(), Config.from(), x + 30, y, x + 56, y + 56, x + 30, y + 56);
        c.spaced("TRIL", x + 70, y + 20, 40, 1, 0xFFFFFFFF);
        c.spaced("VISUALS", x + 71, y + 48, 13, 7, Config.accent());

        y += 88;
        if (button(c, x, y, 250, 42, 0, true, dt)) Actions.later(() -> mc.gui.setScreen(new JoinMultiplayerScreen(mc.gui.screen())));
        c.icon("globe", x + 14, y + 13, 16, Config.onAccent());
        c.text(Text.t("Мультиплеер", "Multiplayer"), x + 42, y + 21, 14, true, Config.onAccent());
        c.icon("arrow", x + 224, y + 15, 12, Config.onAccent());
        y += 50;
        if (button(c, x, y, 250, 42, 1, false, dt)) alts = true;
        c.icon("swap", x + 14, y + 13, 16, Config.accent());
        c.text("Alt Manager", x + 42, y + 15, 13, true, Canvas.TEXT);
        c.text(mc.getUser().getName(), x + 42, y + 30, 9.5f, false, Canvas.MUTED);
        c.icon("arrow", x + 224, y + 15, 12, Canvas.MUTED);
        y += 50;
        String[] icons = {"user", "sliders", "power"};
        String[] labels = {Text.t("Одиночная", "Single"), Text.t("Настройки", "Options"), Text.t("Выход", "Quit")};
        for (int i = 0; i < 3; i++) {
            float bx = x + i * 86;
            if (button(c, bx, y, 78, 62, 2 + i, false, dt)) {
                if (i == 0) Actions.later(() -> mc.gui.setScreen(new SelectWorldScreen(mc.gui.screen())));
                if (i == 1) Actions.later(() -> mc.gui.setScreen(new OptionsScreen(mc.gui.screen(), mc.options, false)));
                if (i == 2) Actions.later(mc::stop);
            }
            c.icon(icons[i], bx + 30, y + 13, 18, Config.accent());
            c.centered(labels[i], bx + 39, y + 46, 10, false, Canvas.TEXT);
        }
    }

    private static boolean button(Canvas c, float x, float y, float w, float h, int index, boolean primary, float dt) {
        boolean over = Input.over(x, y, w, h);
        hover[index].target = over ? 1 : 0;
        float t = hover[index].update(dt, 18);
        float ly = y - t * 2;
        if (primary) c.gradient(x, ly, w, h, 10, Config.from(), Config.to());
        else c.panel(x, ly, w, h);
        c.rect(x, ly, w, h, 10, (int) (t * 30) << 24 | 0xFFFFFF);
        return over && Input.leftClick;
    }

    private static void language(Canvas c) {
        float x = c.width - 80, y = 14;
        c.panel(x, y, 66, 28);
        c.gradient(x + 4 + (Config.data.english ? 30 : 0), y + 4, 28, 20, 6, Config.from(), Config.to());
        c.centered("RU", x + 18, y + 14, 10, true, Canvas.TEXT);
        c.centered("EN", x + 48, y + 14, 10, true, Canvas.TEXT);
        if (Input.leftClick && Input.over(x, y, 66, 28)) {
            Config.data.english = Input.x > x + 33;
            Config.save();
        }
        c.text("OpenGL", x - 52, y + 14, 10, false, 0xC0FFFFFF);
        ThemePicker.draw(c, x - 60 - ThemePicker.WIDTH, y);
    }
}
