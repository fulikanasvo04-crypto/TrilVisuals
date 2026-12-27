package dev.tril.ui;

import dev.tril.config.Config;
import dev.tril.modules.Module;
import dev.tril.modules.Modules;
import dev.tril.modules.Setting;
import dev.tril.render.Canvas;
import dev.tril.render.Spring;
import org.lwjgl.glfw.GLFW;

final class ClickGui {
    private static final float W = 156, ROW = 24;
    private static final Spring appear = new Spring(0);
    private static final boolean[] collapsed = new boolean[3];
    private static final String[] ICONS = {"eye", "tool", "layout"};
    private static final TextField search = new TextField(24, null);
    private static Setting dragged, binding;
    private static final float[] scroll = new float[3], scrollLimit = new float[3], columnX = new float[3];

    static void close() {
        appear.value = appear.target = 0;
        dragged = binding = null;
    }

    static void scroll(float amount) {
        for (int i = 0; i < 3; i++)
            if (Input.x >= columnX[i] && Input.x < columnX[i] + W)
                scroll[i] = Math.clamp(scroll[i] - amount * 24, 0, scrollLimit[i]);
    }

    static boolean key(int key) {
        if (binding == null) return false;
        binding.value = key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_DELETE ? 0 : key;
        binding = null;
        return true;
    }

    static void draw(Canvas c, float dt) {
        appear.target = 1;
        // keys arrive through key(); extra mouse buttons (middle, side) are polled here
        if (binding != null) {
            long window = net.minecraft.client.Minecraft.getInstance().getWindow().handle();
            for (int button = GLFW.GLFW_MOUSE_BUTTON_MIDDLE; button <= GLFW.GLFW_MOUSE_BUTTON_LAST; button++)
                if (binding != null && GLFW.glfwGetMouseButton(window, button) == GLFW.GLFW_PRESS) {
                    binding.value = button;
                    binding = null;
                }
        }
        float a = appear.update(dt, 14);
        c.alpha(a);
        c.rect(0, 0, c.width, c.height, 0, 0x55000000);
        float x = (c.width - 3 * (W + 12) + 12) / 2;
        float top = 48 + (1 - a) * 24;
        Module hovered = null;
        if (!Input.left) dragged = null;
        String query = search.text.toString().toLowerCase();

        for (int i = 0; i < Modules.CATEGORIES.size(); i++, x += W + 12) {
            String category = Modules.CATEGORIES.get(i);
            var shown = Modules.ALL.stream().filter(m -> m.category.equals(category) && m.name.toLowerCase().contains(query)).toList();
            float content = 0;
            if (!collapsed[i]) for (Module m : shown) content += ROW + m.open.value * settingsHeight(m);
            float view = Math.min(content, c.height - 48 - 38 - 100);
            scrollLimit[i] = Math.max(0, content - view);
            scroll[i] = Math.min(scroll[i], scrollLimit[i]);
            columnX[i] = x;
            c.panel(x, top, W, 44 + view);
            c.icon(ICONS[i], x + 12, top + 12, 14, Config.accent());
            c.text(category, x + 34, top + 19, 13, true, Canvas.TEXT);
            long active = Modules.ALL.stream().filter(m -> m.category.equals(category) && m.enabled).count();
            c.text(Long.toString(active), x + W - 36, top + 19, 11, true, Config.accent());
            float cx = x + W - 16, cy = top + 19;
            if (collapsed[i]) c.line(1.5f, Canvas.MUTED, cx - 2, cy - 4, cx + 2, cy, cx - 2, cy + 4);
            else c.line(1.5f, Canvas.MUTED, cx - 4, cy - 2, cx, cy + 2, cx + 4, cy - 2);
            if (Input.leftClick && Input.over(x, top, W, 36)) collapsed[i] = !collapsed[i];
            if (collapsed[i]) continue;

            float clipTop = top + 38, y = clipTop - scroll[i];
            c.clip(x, clipTop, W, view);
            for (Module m : shown) {
                boolean inside = Input.y >= clipTop && Input.y < clipTop + view;
                boolean over = inside && Input.over(x + 6, y, W - 12, ROW - 2);
                if (over) {
                    hovered = m;
                    if (Input.leftClick) {
                        m.enabled = !m.enabled;
                        Hud.notify(m.name + (m.enabled ? Text.t(" включён", " enabled") : Text.t(" выключен", " disabled")));
                    }
                    if (Input.rightClick && !m.settings.isEmpty()) m.expanded = !m.expanded;
                }
                m.glow.target = m.enabled ? 1 : 0;
                m.open.target = m.expanded ? 1 : 0;
                float g = m.glow.update(dt, 18), open = m.open.update(dt, 16);
                if (over) c.rect(x + 6, y, W - 12, ROW - 2, 7, 0x18FFFFFF);
                c.alpha(a * g);
                c.gradient(x + 6, y, W - 12, ROW - 2, 7, Config.from(), Config.to());
                c.alpha(a);
                c.text(m.name, x + 15, y + 11.5f, 11.5f, false, m.enabled ? Config.onAccent() : Canvas.MUTED);
                y += ROW;
                if (open > 0.01f) {
                    float full = settingsHeight(m), shownHeight = open * full;
                    float from = Math.max(y, clipTop), to = Math.min(y + shownHeight, clipTop + view);
                    if (to > from) {
                        c.clip(x, from, W, to - from);
                        c.alpha(a * open);
                        float sy = y;
                        for (Setting s : m.settings) {
                            if (!s.visible.getAsBoolean()) continue;
                            boolean live = m.expanded && Input.y >= from && Input.y < to;
                            setting(c, s, x + 14, sy, W - 28, live);
                            sy += height(s);
                        }
                        c.alpha(a);
                        c.clip(x, clipTop, W, view);
                    }
                    y += shownHeight;
                }
            }
            c.unclip();
            if (scrollLimit[i] > 0) {
                float bar = view * view / content;
                c.rect(x + W - 4, clipTop + (view - bar) * scroll[i] / scrollLimit[i], 2, bar, 1, Config.to());
            }
        }
        bottom(c, hovered);
        c.alpha(1);
    }

    private static float height(Setting s) {
        return switch (s.type) {
            case TOGGLE -> 20;
            case SLIDER -> 27;
            case MODE, KEY -> 34;
        };
    }

    private static float settingsHeight(Module m) {
        float total = 0;
        for (Setting s : m.settings) if (s.visible.getAsBoolean()) total += height(s);
        return total + (total > 0 ? 4 : 0);
    }

    private static void setting(Canvas c, Setting s, float x, float y, float w, boolean live) {
        String label = Text.t(s.ru, s.en);
        switch (s.type) {
            case SLIDER -> {
                if (live && Input.leftClick && Input.over(x, y + 10, w, 16)) dragged = s;
                if (dragged == s) s.set(s.min + Math.clamp((Input.x - x) / w, 0, 1) * (s.max - s.min));
                String value = s.step < 1 ? String.format("%.2f", s.value) : Integer.toString(Math.round(s.value));
                c.text(label + ": " + value, x, y + 7, 10, false, Canvas.TEXT);
                c.rect(x, y + 17, w, 4, 2, Canvas.OUTLINE);
                c.gradient(x, y + 17, Math.max(4, w * (s.value - s.min) / (s.max - s.min)), 4, 2, Config.from(), Config.to());
            }
            case TOGGLE -> {
                if (live && Input.leftClick && Input.over(x, y, w, 18)) s.value = s.on() ? 0 : 1;
                c.text(label, x, y + 10, 9.5f, false, Canvas.TEXT);
                c.rect(x + w - 12, y + 4, 12, 12, 3, Canvas.OUTLINE);
                if (s.on()) {
                    c.gradient(x + w - 12, y + 4, 12, 12, 3, Config.from(), Config.to());
                    c.icon("check", x + w - 10.5f, y + 5.5f, 9, 0xFFFFFFFF);
                }
            }
            case MODE, KEY -> {
                c.text(label, x, y + 7, 10, false, Canvas.MUTED);
                c.rect(x, y + 14, w, 17, 5, Canvas.OUTLINE);
                boolean hit = live && Input.leftClick && Input.over(x, y + 14, w, 17);
                String value;
                if (s.type == Setting.Type.MODE) {
                    if (hit) s.value = (s.index() + 1) % s.ruModes.length;
                    value = Text.t(s.ruModes[s.index()], s.enModes[s.index()]);
                } else {
                    if (hit) binding = s;
                    value = binding == s ? Text.t("Нажмите клавишу…", "Press a key…") : keyName(s.index());
                }
                c.centered(value, x + w / 2, y + 23, 10, true, Canvas.TEXT);
            }
        }
    }

    private static String keyName(int key) {
        if (key == 0) return Text.t("Не назначена", "None");
        if (key <= GLFW.GLFW_MOUSE_BUTTON_LAST) return Text.t("Мышь ", "Mouse ") + (key + 1);
        String name = GLFW.glfwGetKeyName(key, 0);
        return name != null ? name.toUpperCase() : "KEY " + key;
    }

    private static void bottom(Canvas c, Module hovered) {
        boolean en = Config.data.english;
        if (hovered != null) {
            String text = Text.t(hovered.ru, hovered.en);
            float w = c.textWidth(text, 11, false) + 28;
            c.panel((c.width - w) / 2, c.height - 82, w, 28);
            c.centered(text, c.width / 2, c.height - 68, 11, false, Canvas.TEXT);
        }
        float w = 180 + 62, x = (c.width - w) / 2, y = c.height - 46;
        c.panel(x, y, w, 34);
        search.draw(c, x + 4, y + 4, 164, "      " + Text.t("Поиск", "Search"));
        if (search.text.isEmpty()) c.icon("search", x + 13, y + 11, 11, Canvas.MUTED);
        // theme picker in the bottom right corner
        float px = c.width - ThemePicker.WIDTH - 8, py = c.height - ThemePicker.HEIGHT - 8;
        if (Config.data.theme == Config.CUSTOM) ThemePicker.sliders(c, px, py - ThemePicker.SLIDERS_HEIGHT - 6);
        ThemePicker.draw(c, px, py);
        float lx = x + 180;
        c.gradient(lx + (en ? 28 : 0), y + 7, 26, 20, 6, Config.from(), Config.to());
        c.centered("RU", lx + 13, y + 17, 10, true, Canvas.TEXT);
        c.centered("EN", lx + 41, y + 17, 10, true, Canvas.TEXT);
        if (Input.leftClick && Input.over(lx, y + 7, 54, 20)) Config.data.english = Input.x > lx + 27;
    }
}
