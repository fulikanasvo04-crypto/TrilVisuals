package dev.tril.ui;

import com.mojang.blaze3d.opengl.GlTexture;
import dev.tril.config.Config;
import dev.tril.game.Actions;
import dev.tril.render.Canvas;
import dev.tril.render.Spring;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.Identifier;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

final class MainMenu {
    static boolean alts;
    private static final Spring[] hover = {
            new Spring(0), new Spring(0), new Spring(0), new Spring(0), new Spring(0), new Spring(0)
    };
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final DateTimeFormatter DATE_RU = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.forLanguageTag("ru-RU"));
    private static final DateTimeFormatter DATE_EN = DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy", Locale.ENGLISH);
    private static int cachedSkinTex = -1, cachedSkinImg = 0;

    static void background(Canvas c) {
        float w = c.width, h = c.height;
        double time = (System.currentTimeMillis() % 10_000_000L) / 1000.0;
        int from = Config.from() & 0xFFFFFF, to = Config.to() & 0xFFFFFF;

        // Deep cosmic dark base
        c.rect(0, 0, w, h, 0, 0xFF06070C);
        // Subtle radial nebulae tinted with current theme colors
        c.glow(w * 0.22f, h * 0.24f, Math.max(w, h) * 0.45f, 0x26000000 | from);
        c.glow(w * 0.80f, h * 0.72f, Math.max(w, h) * 0.48f, 0x24000000 | to);
        c.glow(w * 0.50f, h * 0.16f, Math.max(w, h) * 0.30f, 0x18000000 | mix(from, to, 0.5f));

        // Smooth glowing orbital arcs
        float cx = w * 0.5f, cy = h * 0.48f;
        float baseR = Math.min(w, h) * 0.44f;
        float t = (float) time;
        c.orbit(cx, cy, baseR * 1.38f, baseR * 0.50f, -0.22f, 0.2f + t * 0.04f, 4.4f + t * 0.04f, 6.0f, 0x12000000 | from);
        c.orbit(cx, cy, baseR * 1.38f, baseR * 0.50f, -0.22f, 0.2f + t * 0.04f, 4.4f + t * 0.04f, 1.3f, 0x55000000 | from);

        c.orbit(cx, cy, baseR * 1.08f, baseR * 0.40f, 0.32f, 1.6f - t * 0.05f, 5.7f - t * 0.05f, 5.0f, 0x14000000 | to);
        c.orbit(cx, cy, baseR * 1.08f, baseR * 0.40f, 0.32f, 1.6f - t * 0.05f, 5.7f - t * 0.05f, 1.2f, 0x52000000 | to);

        c.orbit(cx, cy, baseR * 0.78f, baseR * 0.28f, -0.10f, 0.0f, (float) (Math.PI * 2), 1.0f, 0x20FFFFFF);

        // Orbiting luminous nodes on arcs
        for (int i = 0; i < 3; i++) {
            float ang = t * (0.28f + i * 0.09f) + i * 2.1f;
            float rx = baseR * (i == 0 ? 1.38f : i == 1 ? 1.08f : 0.78f);
            float ry = baseR * (i == 0 ? 0.50f : i == 1 ? 0.40f : 0.28f);
            float rot = i == 0 ? -0.22f : i == 1 ? 0.32f : -0.10f;
            float lx = (float) Math.cos(ang) * rx, ly = (float) Math.sin(ang) * ry;
            float px = cx + lx * (float) Math.cos(rot) - ly * (float) Math.sin(rot);
            float py = cy + lx * (float) Math.sin(rot) + ly * (float) Math.cos(rot);
            int col = i % 2 == 0 ? from : to;
            c.glow(px, py, 14f, 0x45000000 | col);
            c.rect(px - 2f, py - 2f, 4f, 4f, 2f, 0xEEFFFFFF);
        }

        // Twinkling starfield across the cosmic canvas
        for (int i = 0; i < 120; i++) {
            float sx = (float) ((i * 0.618033988749895) % 1.0) * w;
            float sy = (float) ((i * 0.7548776662466927 * 1.73) % 1.0) * h;
            float twinkle = 0.25f + 0.75f * (float) (0.5 + 0.5 * Math.sin(time * (0.8 + (i % 5) * 0.4) + i * 2.3));
            float sz = i % 9 == 0 ? 2.1f : 1.1f + (i % 3) * 0.35f;
            int col = i % 7 == 0 ? from : i % 11 == 0 ? to : 0xFFFFFF;
            if (i % 9 == 0) c.glow(sx, sy, 6f, ((int) (twinkle * 90) << 24) | col);
            c.rect(sx - sz * 0.5f, sy - sz * 0.5f, sz, sz, sz * 0.5f, ((int) (twinkle * 215) << 24) | col);
        }
    }

    private static int mix(int a, int b, float t) {
        int r = 0;
        for (int shift = 0; shift <= 16; shift += 8)
            r |= (int) ((a >> shift & 255) * (1 - t) + (b >> shift & 255) * t) << shift;
        return r;
    }

    static void draw(Canvas c, Minecraft mc, float dt) {
        if (alts) {
            AltManager.draw(c, mc, dt);
        } else {
            centerLayout(c, mc, dt);
            profileCard(c, mc, dt);
        }
        topRightControls(c);
        c.centered("TrilVisuals • Minecraft 26.2 • Fabric", c.width / 2, c.height - 14, 9.5f, false, 0x70FFFFFF);
    }

    private static void centerLayout(Canvas c, Minecraft mc, float dt) {
        float cx = c.width / 2f;
        float topY = Math.max(44, c.height * 0.14f);

        // Centered glowing TrilVisuals logo with crystal mark
        String title = "TrilVisuals";
        float titleSize = 30f;
        float titleW = c.textWidth(title, titleSize, true);
        float iconSize = 26f;
        float totalW = iconSize + 10f + titleW;
        float startX = cx - totalW / 2f;

        c.crystal(startX + iconSize / 2f, topY + 2f, iconSize, Config.from(), Config.to());
        c.glowText(title, startX + iconSize + 10f, topY + 2f, titleSize, true, 0xFFFFFFFF, (0x88 << 24) | (Config.to() & 0xFFFFFF), 12f);

        // Large digital clock + localized date right below the logo
        String clockText = LocalTime.now().format(CLOCK);
        String dateText = LocalDate.now().format(Config.data.english ? DATE_EN : DATE_RU);
        if (!dateText.isEmpty()) dateText = Character.toUpperCase(dateText.charAt(0)) + dateText.substring(1);

        float clockY = topY + 46f;
        float cw = c.textWidth(clockText, 38f, true);
        c.glowText(clockText, cx - cw / 2f, clockY, 38f, true, 0xFFF5F6FA, (0x45 << 24) | (Config.from() & 0xFFFFFF), 8f);
        c.centered(dateText, cx, clockY + 26f, 11.5f, false, 0xB8D0D8E8);

        // Neat vertical column of compact dark glass buttons
        float bw = 236f, bh = 36f, gap = 8f;
        float bx = cx - bw / 2f;
        float by = Math.max(clockY + 52f, c.height * 0.44f);

        String[] labels = {
                Text.t("Одиночная игра", "Singleplayer"),
                Text.t("Мультиплеер", "Multiplayer"),
                Text.t("Настройки TrilVisuals", "TrilVisuals Settings"),
                Text.t("Настройки", "Options"),
                Text.t("Выход", "Quit")
        };
        String[] icons = {"user", "globe", "sliders", "tool", "power"};

        for (int i = 0; i < labels.length; i++) {
            float y = by + i * (bh + gap);
            boolean accentBtn = i == 2;
            if (glassButton(c, bx, y, bw, bh, i, accentBtn, dt)) {
                int idx = i;
                Actions.later(() -> {
                    switch (idx) {
                        case 0 -> mc.gui.setScreen(new SelectWorldScreen(mc.gui.screen()));
                        case 1 -> mc.gui.setScreen(new JoinMultiplayerScreen(mc.gui.screen()));
                        case 2 -> mc.gui.setScreen(new ClickScreen(mc.gui.screen()));
                        case 3 -> mc.gui.setScreen(new OptionsScreen(mc.gui.screen(), mc.options, false));
                        case 4 -> mc.stop();
                    }
                });
            }
            c.icon(icons[i], bx + 14, y + (bh - 14) / 2f, 14, accentBtn ? Config.onAccent() : Config.accent());
            c.text(labels[i], bx + 38, y + bh / 2f + 0.5f, 12f, true, accentBtn ? Config.onAccent() : Canvas.TEXT);
            c.icon("arrow", bx + bw - 22, y + (bh - 10) / 2f, 10, accentBtn ? Config.onAccent() : 0x66FFFFFF);
        }
    }

    private static boolean glassButton(Canvas c, float x, float y, float w, float h, int index, boolean primary, float dt) {
        boolean over = Input.over(x, y, w, h);
        hover[index].target = over ? 1 : 0;
        float t = hover[index].update(dt, 18);
        float ly = y - t * 1.5f;
        if (primary) {
            c.gradient(x, ly, w, h, 9, Config.from(), Config.to());
            c.rect(x, ly, w, h, 9, ((int) (t * 36) << 24) | 0xFFFFFF);
        } else {
            c.glassPanel(x, ly, w, h, 9, over ? 0xDD171A24 : 0xB80E1017,
                    over ? Config.from() : 0x30FFFFFF, over ? Config.to() : 0x18FFFFFF);
        }
        return over && Input.leftClick;
    }

    /** Bottom-left compact profile card with skin head, nickname, and Alt Manager switch button. */
    private static void profileCard(Canvas c, Minecraft mc, float dt) {
        String name = mc.getUser().getName();
        float cw = Math.max(198f, 102f + c.textWidth(name, 11.5f, true));
        float ch = 46f;
        float x = 16f, y = c.height - ch - 16f;
        boolean over = Input.over(x, y, cw, ch);
        hover[5].target = over ? 1 : 0;
        float t = hover[5].update(dt, 18);

        c.glassPanel(x, y, cw, ch, 10, over ? 0xDA161923 : 0xBC0E1017,
                over ? Config.from() : 0x38FFFFFF, over ? Config.to() : 0x22FFFFFF);

        int head = skinHead(c, mc);
        c.gradient(x + 8, y + 8, 30, 30, 6, Config.from(), Config.to());
        if (head != 0) c.face(head, x + 9.5f, y + 9.5f, 27);
        else {
            c.rect(x + 9.5f, y + 9.5f, 27, 27, 5, 0xFF151822);
            c.centered(name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(Locale.ROOT), x + 23, y + 23.5f, 13, true, 0xFFFFFFFF);
        }

        c.text(name, x + 46, y + 17.5f, 11.5f, true, Canvas.TEXT);
        c.text(Text.t("Сменить ник / аккаунт", "Switch account"), x + 46, y + 31.5f, 9f, false, t > 0.1f ? Config.accent() : Canvas.MUTED);
        c.icon("swap", x + cw - 22, y + 16, 13, t > 0.1f ? Config.accent() : Canvas.MUTED);

        if (over && Input.leftClick) alts = true;
    }

    private static int skinHead(Canvas c, Minecraft mc) {
        try {
            Identifier id = DefaultPlayerSkin.get(mc.getUser().getProfileId()).body().texturePath();
            var tex = mc.getTextureManager().getTexture(id);
            if (tex != null && tex.getTexture() instanceof GlTexture gl) {
                int glId = gl.glId();
                c.nearest(glId);
                if (cachedSkinTex != glId) {
                    cachedSkinTex = glId;
                    cachedSkinImg = c.wrapTexture(glId, 64, 64);
                }
                return cachedSkinImg;
            }
        } catch (Throwable ignored) {}
        return 0;
    }

    /** Top-right theme circles and RU | EN toggle. */
    private static void topRightControls(Canvas c) {
        float x = c.width - 80, y = 14;
        c.glassPanel(x, y, 66, 28, 9, 0xC40F1119, 0x35FFFFFF, 0x20FFFFFF);
        c.gradient(x + 4 + (Config.data.english ? 30 : 0), y + 4, 28, 20, 6, Config.from(), Config.to());
        c.centered("RU", x + 18, y + 14.5f, 10, true, Config.data.english ? Canvas.MUTED : Config.onAccent());
        c.centered("EN", x + 48, y + 14.5f, 10, true, Config.data.english ? Config.onAccent() : Canvas.MUTED);
        if (Input.leftClick && Input.over(x, y, 66, 28)) {
            Config.data.english = Input.x > x + 33;
            Config.save();
        }
        ThemePicker.draw(c, x - 12 - ThemePicker.WIDTH, y);
    }
}
