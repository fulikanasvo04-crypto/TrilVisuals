package dev.tril.ui;

import dev.tril.config.Config;
import dev.tril.modules.Module;
import dev.tril.modules.Modules;
import dev.tril.render.Canvas;
import dev.tril.render.Spring;
import java.util.Locale;

final class ClickGui {
    private static final float W = 156, ROW = 24;
    private static final Spring appear = new Spring(0);
    private static final boolean[] collapsed = new boolean[3];
    private static final String[] ICONS = {"eye", "tool", "layout"};
    private static final TextField search = new TextField(24, null);
    private static Module draggedMod;
    private static Module.Setting draggedSet;

    static void close() {
        appear.value = appear.target = 0;
        draggedMod = null;
        draggedSet = null;
    }

    private static float settingHeight(Module.Setting s) {
        return s.type == Module.SettingType.SLIDER ? 28f : 22f;
    }

    private static float totalSettingsHeight(Module m) {
        float h = 0;
        for (Module.Setting s : m.settings) h += settingHeight(s);
        return h > 0 ? h + 4 : 0;
    }

    static void draw(Canvas c, float dt) {
        appear.target = 1;
        float a = appear.update(dt, 14);
        c.alpha(a);
        c.rect(0, 0, c.width, c.height, 0, 0x55000000);
        float x = (c.width - 3 * (W + 12) + 12) / 2;
        float top = 48 + (1 - a) * 24;
        Module hovered = null;
        if (!Input.left) {
            draggedMod = null;
            draggedSet = null;
        }
        String query = search.text.toString().toLowerCase();

        for (int i = 0; i < Modules.CATEGORIES.size(); i++, x += W + 12) {
            String category = Modules.CATEGORIES.get(i);
            var shown = Modules.ALL.stream().filter(m -> m.category.equals(category) && m.name.toLowerCase().contains(query)).toList();
            float height = 38;
            if (!collapsed[i]) for (Module m : shown) height += ROW + m.open.value * totalSettingsHeight(m);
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
                    if (Input.rightClick && !m.settings.isEmpty()) m.expanded = !m.expanded;
                }
                m.glow.target = m.enabled ? 1 : 0;
                m.open.target = m.expanded ? 1 : 0;
                float g = m.glow.update(dt, 18), open = m.open.update(dt, 16);
                if (over) c.rect(x + 6, y, W - 12, ROW - 2, 7, 0x18FFFFFF);
                c.alpha(a * g);
                c.gradient(x + 6, y, W - 12, ROW - 2, 7, Config.from(), Config.to());
                c.alpha(a);
                c.text(m.name, x + 15, y + 11.5f, 11.5f, false, m.enabled ? 0xFFFFFFFF : Canvas.MUTED);
                if (!m.settings.isEmpty()) {
                    c.text(m.expanded ? "-" : "+", x + W - 18, y + 11.5f, 11f, true, m.enabled ? 0xFFFFFFFF : Canvas.MUTED);
                }
                y += ROW;

                float fullH = totalSettingsHeight(m);
                if (fullH > 0 && open > 0.01f) {
                    c.alpha(a * open);
                    float sy = y + 2;
                    float sx = x + 14, sw = W - 28;
                    for (Module.Setting s : m.settings) {
                        float sh = settingHeight(s);
                        if (sy - y > fullH * open) break;
                        String label = Text.t(s.ru, s.en);

                        if (s.type == Module.SettingType.SLIDER) {
                            if (Input.leftClick && m.expanded && Input.over(sx, sy + 9, sw, 16)) {
                                draggedMod = m;
                                draggedSet = s;
                            }
                            if (draggedMod == m && draggedSet == s) {
                                float raw = s.min + Math.clamp((Input.x - sx) / sw, 0, 1) * (s.max - s.min);
                                m.setValue(s, raw);
                            }
                            float t = Math.clamp((s.value - s.min) / (s.max - s.min), 0, 1);
                            String valStr = s.step < 1f ? String.format(Locale.US, "%.2f", s.value) : Integer.toString(Math.round(s.value));
                            c.text(label + ": " + valStr, sx, sy + 7, 10, false, Canvas.TEXT);
                            c.rect(sx, sy + 17, sw, 4, 2, Canvas.OUTLINE);
                            c.gradient(sx, sy + 17, Math.max(4, sw * t), 4, 2, Config.from(), Config.to());
                        } else if (s.type == Module.SettingType.BOOLEAN) {
                            boolean on = s.value >= 0.5f;
                            if (Input.leftClick && m.expanded && Input.over(sx - 2, sy, sw + 4, sh)) {
                                m.setValue(s, on ? 0f : 1f);
                                on = !on;
                            }
                            c.text(label, sx, sy + 10, 10, false, on ? Canvas.TEXT : Canvas.MUTED);
                            float bx = sx + sw - 12, by = sy + 4;
                            c.rect(bx, by, 12, 12, 4, Canvas.OUTLINE);
                            if (on) c.gradient(bx + 2, by + 2, 8, 8, 3, Config.from(), Config.to());
                        } else if (s.type == Module.SettingType.MODE) {
                            int idx = Math.clamp(Math.round(s.value), 0, s.modesRu.length - 1);
                            if (Input.leftClick && m.expanded && Input.over(sx - 2, sy, sw + 4, sh)) {
                                int next = (idx + 1) % s.modesRu.length;
                                m.setValue(s, next);
                                idx = next;
                            }
                            String modeName = Text.t(s.modesRu[idx], s.modesEn[idx]);
                            c.text(label, sx, sy + 10, 10, false, Canvas.MUTED);
                            float mw = c.textWidth(modeName, 10, true);
                            c.text(modeName, sx + sw - mw, sy + 10, 10, true, Config.to());
                        } else if (s.type == Module.SettingType.COLOR) {
                            int idx = Math.round(s.value);
                            if (Input.leftClick && m.expanded && Input.over(sx - 2, sy, sw + 4, sh)) {
                                int next = (idx + 1) % (Module.PALETTE.length + 1);
                                m.setValue(s, next);
                                idx = next;
                            }
                            String cName = idx == 0 ? Text.t("Тема", "Theme") : ("#" + idx);
                            c.text(label + ": " + cName, sx, sy + 10, 10, false, Canvas.TEXT);
                            float px = sx + sw - 14, py = sy + 4;
                            if (idx == 0) c.gradient(px, py, 14, 12, 4, Config.from(), Config.to());
                            else c.rect(px, py, 14, 12, 4, Module.PALETTE[idx - 1]);
                        }
                        sy += sh;
                    }
                    c.alpha(a);
                }
                y += open * fullH;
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
