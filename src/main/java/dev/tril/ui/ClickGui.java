package dev.tril.ui;

import dev.tril.config.Config;
import dev.tril.modules.Module;
import dev.tril.modules.Modules;
import dev.tril.modules.Setting;
import dev.tril.render.Canvas;
import dev.tril.render.Spring;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** Split inspector: category rail, module list, settings of the selected module. */
final class ClickGui {
    private static final float W = 655, H = 400, RAIL = 135, LIST = 270, SIDE = W - RAIL - LIST;
    private static final int STYLE = 3;
    private static final String[] TABS = {"Visuals", "Utils", "Hud", "Style"};
    private static final String[] TABS_RU = {"Визуалы", "Утилиты", "Интерфейс", "Стиль / Темы"};
    private static final String[] ICONS = {"eye", "tool", "layout", "sliders"};
    private static final int CARD = 0x14FFFFFF, HOVER = 0x22FFFFFF, LINE = 0x22FFFFFF;

    private static final Spring appear = new Spring(0), tabY = new Spring(0);
    private static final TextField search = new TextField(24, null);
    private static int tab;
    private static Module selected;
    private static Setting binding;
    /** Whatever slider is being dragged: a Setting or a style slider name. */
    private static Object dragged;
    private static float listScroll, listLimit, sideScroll, sideLimit, originX, originY;
    private static boolean open;

    static void close() {
        if (!open) return;
        open = false;
        appear.value = appear.target = 0;
        dragged = binding = null;
        Config.save();
    }

    /** True while the cursor is over the window, so HUD widgets behind it are not grabbed. */
    static boolean covers() {
        return open && Input.over(originX, originY, W, H);
    }

    static void scroll(float amount) {
        if (Input.over(originX + RAIL, originY, LIST, H)) listScroll = Math.clamp(listScroll - amount * 26, 0, listLimit);
        else if (Input.over(originX + RAIL + LIST, originY, SIDE, H)) sideScroll = Math.clamp(sideScroll - amount * 26, 0, sideLimit);
    }

    static boolean key(int key) {
        if (binding == null) return false;
        binding.value = key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_DELETE ? 0 : key;
        binding = null;
        return true;
    }

    private static float speed(float base) { return base * Config.data.uiSpeed / 100f; }

    /** Dim and blur of the game, drawn before the HUD. */
    static void backdrop(Canvas c, float dt) {
        open = true;
        originX = Math.round((c.width - W) / 2);
        originY = Math.round((c.height - H) / 2);
        appear.target = 1;
        float a = appear.update(dt, speed(14));
        if (Config.data.blur) c.backdrop(a * Math.min(1, 0.3f + Config.data.blurStrength / 10));
        c.alpha(a);
        c.rect(0, 0, c.width, c.height, 0, Config.data.blur ? 0x40000000 : 0x80000000);
        c.alpha(1);
    }

    static void draw(Canvas c, float dt) {
        pollMouseBind();
        if (!Input.left) dragged = null;
        float a = appear.value, x = originX, y = originY + (1 - a) * 18;
        c.alpha(a);
        c.glass(x, y, W, H, Config.data.glass / 100f, Config.from(), Config.to());
        c.rect(x + RAIL, y + 12, 1, H - 24, 0, LINE);
        c.rect(x + RAIL + LIST, y + 12, 1, H - 24, 0, LINE);
        rail(c, x, y, a, dt);
        if (tab == STYLE) {
            listLimit = sideLimit = 0;
            presets(c, x + RAIL, y);
            custom(c, x + RAIL + LIST, y);
        } else {
            Module hovered = list(c, x + RAIL, y, dt);
            inspector(c, x + RAIL + LIST, y);
            description(c, x + RAIL, y + H - 42, hovered);
        }
        c.alpha(1);
    }

    private static void rail(Canvas c, float x, float y, float a, float dt) {
        c.spaced("TRIL", x + 14, y + 22, 17, 1.5f, Config.from());
        c.text("Visuals", x + 14 + c.textWidth("TRIL", 17, true) + 10, y + 22, 13, true, Config.accent());
        boolean en = Config.data.english;
        float lx = x + 14, ly = y + 40;
        c.rect(lx, ly, 62, 18, 6, CARD);
        c.gradient(lx + (en ? 31 : 0), ly, 31, 18, 6, Config.from(), Config.to());
        c.centered("RU", lx + 15.5f, ly + 9.5f, 9.5f, true, en ? Canvas.MUTED : Config.onAccent());
        c.centered("EN", lx + 46.5f, ly + 9.5f, 9.5f, true, en ? Config.onAccent() : Canvas.MUTED);
        if (Input.leftClick && Input.over(lx, ly, 62, 18)) Config.data.english = Input.x > lx + 31;

        float top = y + 100;
        tabY.target = tab * 36;
        float at = top + tabY.update(dt, speed(16));
        c.gradient(x + 8, at, RAIL - 16, 30, 9, Config.from(), Config.to());
        for (int i = 0; i < TABS.length; i++) {
            float ty = top + i * 36;
            boolean over = Input.over(x + 8, ty, RAIL - 16, 30);
            if (over && i != tab) c.rect(x + 8, ty, RAIL - 16, 30, 9, CARD);
            int color = Math.abs(at - ty) < 18 ? Config.onAccent() : Canvas.TEXT;
            c.icon(ICONS[i], x + 18, ty + 8, 14, color);
            c.text(Text.t(TABS_RU[i], TABS[i]), x + 39, ty + 15.5f, 10.5f, true, color);
            if (over && Input.leftClick && tab != i) {
                tab = i;
                listScroll = sideScroll = 0;
                selected = null;
                binding = null;
                TextField.blur();
                search.text.setLength(0);
            }
        }

        float by = y + H - 36;
        boolean over = Input.over(x + 8, by, RAIL - 16, 26);
        c.rect(x + 8, by, RAIL - 16, 26, 8, over ? HOVER : CARD);
        c.gradient(x + 15, by + 7, 12, 12, 6, Config.from(), Config.to());
        c.text(Config.THEME_NAMES[Config.data.theme], x + 34, by + 13.5f, 10, true, Canvas.TEXT);
        if (over && Input.leftClick) tab = STYLE;
    }

    private static Module list(Canvas c, float x, float y, float dt) {
        search.draw(c, x + 10, y + 10, LIST - 20, "      " + Text.t("Поиск...", "Search..."));
        if (search.text.isEmpty()) c.icon("search", x + 19, y + 17, 11, Canvas.MUTED);
        String query = search.text.toString().toLowerCase(Locale.ROOT);
        // a query searches every category
        List<Module> shown = Modules.ALL.stream().filter(m -> query.isEmpty()
                ? m.category.equals(TABS[tab]) : m.name.toLowerCase(Locale.ROOT).contains(query)).toList();
        if ((selected == null || !shown.contains(selected)) && !shown.isEmpty()) select(shown.getFirst());

        float top = y + 44, view = H - 44 - 48;
        listLimit = Math.max(0, shown.size() * 34 - 4 - view);
        listScroll = Math.min(listScroll, listLimit);
        Module hovered = null;
        c.clip(x, top, LIST, view);
        float cy = top - listScroll;
        for (Module m : shown) {
            boolean over = Input.y >= top && Input.y < top + view && Input.over(x + 10, cy, LIST - 20, 30);
            m.glow.target = m.enabled ? 1 : 0;
            float on = m.glow.update(dt, speed(18));
            if (m == selected) {
                c.gradient(x + 10, cy, LIST - 20, 30, 8, Config.from(), Config.to());
                c.rect(x + 11, cy + 1, LIST - 22, 28, 7, 0xF01A1C24);
            } else c.rect(x + 10, cy, LIST - 20, 30, 8, over ? HOVER : CARD);
            c.text(m.name, x + 21, cy + 15.5f, 11.5f, true, m.enabled ? Canvas.TEXT : Canvas.MUTED);
            toggle(c, x + LIST - 48, cy + 8, on);
            if (over) {
                hovered = m;
                boolean onName = Input.x < x + 24 + c.textWidth(m.name, 11.5f, true);
                if (Input.rightClick || Input.leftClick && onName) select(m);
                else if (Input.leftClick) flip(m);
            }
            cy += 34;
        }
        c.unclip();
        scrollbar(c, x + LIST - 6, top, view, listScroll, listLimit);
        if (shown.isEmpty()) c.centered(Text.t("Ничего не найдено", "Nothing found"), x + LIST / 2, top + 20, 10.5f, false, Canvas.MUTED);
        return hovered;
    }

    private static void select(Module m) {
        if (m == selected) return;
        selected = m;
        binding = null;
        sideScroll = 0;
    }

    private static void flip(Module m) {
        m.enabled = !m.enabled;
        Hud.notify(m.name + (m.enabled ? Text.t(" включён", " enabled") : Text.t(" выключен", " disabled")));
    }

    private static void description(Canvas c, float x, float y, Module hovered) {
        c.rect(x + 10, y, LIST - 20, 32, 8, CARD);
        Module m = hovered != null ? hovered : selected;
        if (m == null) return;
        // up to two lines, broken between words
        String first = "", second = "";
        for (String word : Text.t(m.ru, m.en).split(" ")) {
            if (second.isEmpty() && c.textWidth(first + " " + word, 9.5f, false) < LIST - 40) first = (first + " " + word).strip();
            else second = (second + " " + word).strip();
        }
        c.text(first, x + 20, y + (second.isEmpty() ? 16.5f : 11), 9.5f, false, Canvas.MUTED);
        if (!second.isEmpty()) c.text(fit(c, second, LIST - 40, 9.5f), x + 20, y + 23, 9.5f, false, Canvas.MUTED);
    }

    private static void inspector(Canvas c, float x, float y) {
        if (selected == null) return;
        float w = SIDE - 24;
        c.text(fit(c, selected.name, w - 46, 13), x + 12, y + 23, 13, true, Canvas.TEXT);
        float px = x + SIDE - 50;
        if (selected.enabled) c.gradient(px, y + 14, 38, 18, 9, Config.from(), Config.to());
        else c.rect(px, y + 14, 38, 18, 9, CARD);
        c.centered(selected.enabled ? Text.t("ВКЛ", "ON") : Text.t("ВЫКЛ", "OFF"), px + 19, y + 23.5f, 9, true,
                selected.enabled ? Config.onAccent() : Canvas.MUTED);
        if (Input.leftClick && Input.over(px, y + 14, 38, 18)) flip(selected);
        c.rect(x + 12, y + 40, w, 1, 0, LINE);

        float top = y + 46, view = H - 56;
        c.clip(x, top, SIDE, view);
        float sy = top - sideScroll, total = 0;
        boolean live = Input.y >= top && Input.y < top + view;
        for (Setting s : selected.settings) {
            if (!s.visible.getAsBoolean()) continue;
            float h = setting(c, s, x + 12, sy, w, live);
            sy += h;
            total += h;
        }
        c.unclip();
        sideLimit = Math.max(0, total - view);
        sideScroll = Math.min(sideScroll, sideLimit);
        scrollbar(c, x + SIDE - 6, top, view, sideScroll, sideLimit);
        if (total == 0) c.text(Text.t("Нет настроек", "No settings"), x + 12, top + 12, 10, false, Canvas.MUTED);
    }

    /** Draws one setting and returns its height. */
    private static float setting(Canvas c, Setting s, float x, float y, float w, boolean live) {
        String label = Text.t(s.ru, s.en);
        switch (s.type) {
            case SLIDER -> {
                String value = s.step < 1 ? String.format(Locale.ROOT, "%.2f", s.value) : Integer.toString(Math.round(s.value));
                slider(c, s, label, value, x, y, w, (s.value - s.min) / (s.max - s.min), live,
                        part -> s.set(s.min + part * (s.max - s.min)));
                return 30;
            }
            case TOGGLE -> {
                c.text(label, x, y + 12, 10, false, Canvas.TEXT);
                c.rect(x + w - 14, y + 5, 14, 14, 4, CARD);
                if (s.on()) {
                    c.gradient(x + w - 14, y + 5, 14, 14, 4, Config.from(), Config.to());
                    c.icon("check", x + w - 12, y + 7, 10, Config.onAccent());
                }
                if (live && Input.leftClick && Input.over(x, y + 2, w, 20)) s.value = s.on() ? 0 : 1;
                return 24;
            }
            case MODE -> {
                c.text(label, x, y + 8, 10, false, Canvas.MUTED);
                float px = x, py = y + 17;
                for (int i = 0; i < s.ruModes.length; i++) {
                    String name = Text.t(s.ruModes[i], s.enModes[i]);
                    float pw = c.textWidth(name, 9.5f, true) + 16;
                    if (px + pw > x + w && px > x) {
                        px = x;
                        py += 21;
                    }
                    boolean over = live && Input.over(px, py, pw, 18);
                    if (i == s.index()) c.gradient(px, py, pw, 18, 9, Config.from(), Config.to());
                    else c.rect(px, py, pw, 18, 9, over ? HOVER : CARD);
                    c.centered(name, px + pw / 2, py + 9.5f, 9.5f, true, i == s.index() ? Config.onAccent() : Canvas.TEXT);
                    if (over && Input.leftClick) s.value = i;
                    px += pw + 4;
                }
                return py - y + 25;
            }
            default -> {
                c.text(label, x, y + 8, 10, false, Canvas.MUTED);
                c.rect(x, y + 17, w, 20, 6, binding == s ? HOVER : CARD);
                c.centered(binding == s ? Text.t("Нажмите клавишу…", "Press a key…") : keyName(s.index()), x + w / 2, y + 27.5f, 10, true, Canvas.TEXT);
                if (live && Input.leftClick && Input.over(x, y + 17, w, 20)) binding = s;
                return 42;
            }
        }
    }

    private static void slider(Canvas c, Object id, String label, String value, float x, float y, float w,
                               float part, boolean live, Consumer<Float> apply) {
        if (live && Input.leftClick && Input.over(x - 3, y + 14, w + 6, 14)) dragged = id;
        if (id.equals(dragged)) apply.accept(Math.clamp((Input.x - x) / w, 0, 1));
        c.text(label, x, y + 8, 10, false, Canvas.TEXT);
        c.text(value, x + w - c.textWidth(value, 10, true), y + 8, 10, true, Config.accent());
        c.rect(x, y + 19, w, 5, 2.5f, CARD);
        c.gradient(x, y + 19, Math.max(5, w * part), 5, 2.5f, Config.from(), Config.to());
        c.rect(x + w * part - 4, y + 17.5f, 8, 8, 4, 0xFFFFFFFF);
    }

    /** Style tab, middle column: the preset tiles. */
    private static void presets(Canvas c, float x, float y) {
        c.text(Text.t("Темы", "Themes"), x + 12, y + 23, 13, true, Canvas.TEXT);
        float tw = (LIST - 24 - 12) / 3;
        for (int i = 0; i <= Config.CUSTOM; i++) {
            boolean custom = i == Config.CUSTOM;
            float tx = custom ? x + 12 : x + 12 + i % 3 * (tw + 6), ty = y + 40 + i / 3 * 69;
            float width = custom ? LIST - 24 : tw, height = custom ? 46 : 63;
            boolean over = Input.over(tx, ty, width, height);
            if (i == Config.data.theme) c.rect(tx - 1.5f, ty - 1.5f, width + 3, height + 3, 9.5f, 0xFFFFFFFF);
            c.rect(tx, ty, width, height, 8, over ? 0xFF2A2D38 : 0xFF1C1E27);
            int[] colors = Config.colors(i);
            c.gradient(tx + 5, ty + 5, width - 10, height - 24, 6, colors[0], colors[1]);
            c.centered(custom ? Text.t("Свой градиент", "Custom") : Config.THEME_NAMES[i], tx + width / 2, ty + height - 9.5f, 9, true, Canvas.TEXT);
            if (over && Input.leftClick) Config.data.theme = i;
        }
    }

    /** Style tab, right column: custom gradient and the look of this menu. */
    private static void custom(Canvas c, float x, float y) {
        float w = SIDE - 24, sx = x + 12, sy = y + 12;
        String[] channel = {"R", "G", "B"};
        for (int n = 0; n < 2; n++) {
            int[] shown = Config.colors(Config.data.theme);
            c.text(Text.t("Цвет ", "Color ") + (n + 1), sx, sy + 6, 11, true, Canvas.TEXT);
            c.rect(sx + w - 30, sy, 30, 12, 4, shown[n]);
            sy += 17;
            for (int k = 0; k < 3; k++) {
                int shift = 16 - 8 * k, value = shown[n] >> shift & 255, number = n;
                String id = "rgb" + n + k;
                if (Input.leftClick && Input.over(sx + 11, sy, w - 36, 16)) dragged = id;
                if (id.equals(dragged)) {
                    // editing a preset starts a custom theme from its colours
                    if (Config.data.theme != Config.CUSTOM) {
                        Config.data.color1 = shown[0] & 0xFFFFFF;
                        Config.data.color2 = shown[1] & 0xFFFFFF;
                        Config.data.theme = Config.CUSTOM;
                    }
                    int next = Math.round(Math.clamp((Input.x - sx - 14) / (w - 42), 0, 1) * 255);
                    int old = number == 0 ? Config.data.color1 : Config.data.color2;
                    int color = old & ~(255 << shift) | next << shift;
                    if (number == 0) Config.data.color1 = color;
                    else Config.data.color2 = color;
                }
                c.text(channel[k], sx, sy + 8, 9.5f, true, Canvas.MUTED);
                float bw = w - 42, part = value / 255f;
                c.gradient(sx + 14, sy + 5, bw, 6, 3, shown[n] & ~(255 << shift), shown[n] | 255 << shift);
                c.rect(sx + 14 + bw * part - 4, sy + 4, 8, 8, 4, 0xFFFFFFFF);
                c.text(Integer.toString(value), sx + w - 20, sy + 8, 9.5f, false, Canvas.TEXT);
                sy += 16;
            }
            sy += 5;
        }

        c.rect(sx, sy, w, 1, 0, LINE);
        sy += 6;
        c.text(Text.t("Блюр фона", "Background blur"), sx, sy + 12, 10, false, Canvas.TEXT);
        toggle(c, sx + w - 26, sy + 5, Config.data.blur ? 1 : 0);
        if (Input.leftClick && Input.over(sx, sy + 2, w, 20)) Config.data.blur = !Config.data.blur;
        sy += 26;
        slider(c, "blur", Text.t("Сила блюра", "Blur strength"), Integer.toString(Math.round(Config.data.blurStrength)),
                sx, sy, w, (Config.data.blurStrength - 1) / 9, true, p -> Config.data.blurStrength = Math.round(1 + p * 9));
        sy += 31;
        slider(c, "glass", Text.t("Плотность стекла", "Glass opacity"), Math.round(Config.data.glass) + "%",
                sx, sy, w, (Config.data.glass - 40) / 60, true, p -> Config.data.glass = Math.round(40 + p * 60));
        sy += 31;
        slider(c, "speed", Text.t("Скорость анимаций", "Animation speed"), Math.round(Config.data.uiSpeed) + "%",
                sx, sy, w, (Config.data.uiSpeed - 50) / 150, true, p -> Config.data.uiSpeed = Math.round(50 + p * 150));
    }

    private static void toggle(Canvas c, float x, float y, float on) {
        c.rect(x, y, 26, 14, 7, 0x40FFFFFF);
        if (on > 0.01f) {
            float a = appear.value;
            c.alpha(a * on);
            c.gradient(x, y, 26, 14, 7, Config.from(), Config.to());
            c.alpha(a);
        }
        c.rect(x + 2 + 12 * on, y + 2, 10, 10, 5, 0xFFFFFFFF);
    }

    private static void scrollbar(Canvas c, float x, float top, float view, float scroll, float limit) {
        if (limit <= 0) return;
        float bar = view * view / (view + limit);
        c.rect(x, top + (view - bar) * scroll / limit, 2, bar, 1, Config.accent());
    }

    private static String fit(Canvas c, String text, float width, float size) {
        if (c.textWidth(text, size, true) <= width) return text;
        while (!text.isEmpty() && c.textWidth(text + "…", size, true) > width) text = text.substring(0, text.length() - 1);
        return text + "…";
    }

    /** Keys arrive through key(); the middle and side mouse buttons are polled here. */
    private static void pollMouseBind() {
        if (binding == null) return;
        long window = Minecraft.getInstance().getWindow().handle();
        for (int button = GLFW.GLFW_MOUSE_BUTTON_MIDDLE; button <= GLFW.GLFW_MOUSE_BUTTON_LAST; button++)
            if (GLFW.glfwGetMouseButton(window, button) == GLFW.GLFW_PRESS) {
                binding.value = button;
                binding = null;
                return;
            }
    }

    private static String keyName(int key) {
        if (key == 0) return Text.t("Не назначена", "None");
        if (key <= GLFW.GLFW_MOUSE_BUTTON_LAST) return Text.t("Мышь ", "Mouse ") + (key + 1);
        String name = GLFW.glfwGetKeyName(key, 0);
        return name != null ? name.toUpperCase(Locale.ROOT) : "KEY " + key;
    }
}
