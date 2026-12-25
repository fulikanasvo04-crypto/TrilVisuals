package dev.tril.ui;

import dev.tril.config.Config;
import dev.tril.modules.Module;
import dev.tril.modules.Modules;
import dev.tril.render.Canvas;
import dev.tril.render.Spring;

final class ClickGui {
    private static final float W = 156, ROW = 24;
    private static final Spring appear = new Spring(0);
    private static final boolean[] collapsed = new boolean[3];
    private static final String[] ICONS = {"eye", "tool", "layout"};
    private static final TextField search = new TextField(24, null);
    private static Module dragged;

    static void close() {
        appear.value = appear.target = 0;
        dragged = null;
    }

    static void draw(Canvas c, float dt) {
        appear.target = 1;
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
            float height = 38;
            if (!collapsed[i]) for (Module m : shown) height += ROW + m.open.value * 30;
            c.panel(x, top, W, height + 6);
            c.icon(ICONS[i], x + 12, top + 12, 14, Config.to());
            c.text(category, x + 34, top + 19, 13, true, Canvas.TEXT);
            long active = Modules.ALL.stream().filter(m -> m.category.equals(category) && m.enabled).count();
            c.text(Long.toString(active), x + W - 36, top + 19, 11, true, Config.to());
            float cx = x + W - 16, cy = top + 19;
            if (collapsed[i]) c.line(1.5f, Canvas.MUTED, cx - 2, cy - 4, cx + 2, cy, cx - 2, cy + 4);
            else c.line(1.5f, Canvas.MUTED, cx - 4, cy - 2, cx, cy + 2, cx + 4, cy - 2);
            if (Input.leftClick && Input.over(x, top, W, 36)) collapsed[i] = !collapsed[i];
            if (collapsed[i]) continue;

            float y = top + 38;
            for (Module m : shown) {
                boolean over = Input.over(x + 6, y, W - 12, ROW - 2);
                if (over) {
                    hovered = m;
                    if (Input.leftClick) {
                        m.enabled = !m.enabled;
                        Hud.notify(m.name + (m.enabled ? Text.t(" включён", " enabled") : Text.t(" выключен", " disabled")));
                    }
                    if (Input.rightClick && m.settingRu != null) m.expanded = !m.expanded;
                }
                m.glow.target = m.enabled ? 1 : 0;
                m.open.target = m.expanded ? 1 : 0;
                float g = m.glow.update(dt, 18), open = m.open.update(dt, 16);
                if (over) c.rect(x + 6, y, W - 12, ROW - 2, 7, 0x18FFFFFF);
                c.alpha(a * g);
                c.gradient(x + 6, y, W - 12, ROW - 2, 7, Config.from(), Config.to());
                c.alpha(a);
                c.text(m.name, x + 15, y + 11.5f, 11.5f, false, m.enabled ? 0xFFFFFFFF : Canvas.MUTED);
                y += ROW;
                if (m.settingRu != null && open > 0.01f) {
                    c.alpha(a * open);
                    float sx = x + 14, sw = W - 28;
                    if (Input.leftClick && m.expanded && Input.over(sx, y + 10, sw, 16)) dragged = m;
                    if (dragged == m) m.value = Math.round(m.min + Math.clamp((Input.x - sx) / sw, 0, 1) * (m.max - m.min));
                    float t = Math.clamp((m.value - m.min) / (m.max - m.min), 0, 1);
                    c.text(Text.t(m.settingRu, m.settingEn) + ": " + (int) m.value, sx, y + 7, 10, false, Canvas.TEXT);
                    c.rect(sx, y + 17, sw, 4, 2, Canvas.OUTLINE);
                    c.gradient(sx, y + 17, Math.max(4, sw * t), 4, 2, Config.from(), Config.to());
                    c.alpha(a);
                }
                y += open * 30;
            }
        }
        bottom(c, hovered);
        c.alpha(1);
    }

    private static void bottom(Canvas c, Module hovered) {
        boolean en = Config.data.english;
        if (hovered != null) {
            String text = Text.t(hovered.ru, hovered.en);
            float w = c.textWidth(text, 11, false) + 28;
            c.panel((c.width - w) / 2, c.height - 82, w, 28);
            c.centered(text, c.width / 2, c.height - 68, 11, false, Canvas.TEXT);
        }
        float w = 180 + Config.THEMES.length * 22 + 78, x = (c.width - w) / 2, y = c.height - 46;
        c.panel(x, y, w, 34);
        search.draw(c, x + 4, y + 4, 164, "      " + Text.t("Поиск", "Search"));
        if (search.text.isEmpty()) c.icon("search", x + 13, y + 11, 11, Canvas.MUTED);
        float tx = x + 180;
        for (int i = 0; i < Config.THEMES.length; i++) {
            float cx = tx + i * 22;
            if (i == Config.data.theme) c.rect(cx - 3, y + 8, 18, 18, 9, 0xFFFFFFFF);
            c.gradient(cx, y + 11, 12, 12, 6, Config.THEMES[i][0], Config.THEMES[i][1]);
            if (Input.leftClick && Input.over(cx - 3, y + 8, 18, 18)) Config.data.theme = i;
        }
        float lx = tx + Config.THEMES.length * 22 + 8;
        c.gradient(lx + (en ? 28 : 0), y + 7, 26, 20, 6, Config.from(), Config.to());
        c.centered("RU", lx + 13, y + 17, 10, true, Canvas.TEXT);
        c.centered("EN", lx + 41, y + 17, 10, true, Canvas.TEXT);
        if (Input.leftClick && Input.over(lx, y + 7, 54, 20)) Config.data.english = Input.x > lx + 27;
    }
}
