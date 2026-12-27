package dev.tril.config;

import com.google.gson.Gson;
import dev.tril.modules.Module;
import dev.tril.modules.Modules;
import dev.tril.modules.Setting;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

public final class Config {
    /** Presets; the index after the last one is the custom gradient. */
    public static final int[][] THEMES = {
            {0xFFF97316, 0xFFA855F7}, {0xFFFF2BD6, 0xFF22D3EE}, {0xFF1D4ED8, 0xFF2DD4BF}, {0xFFFF2D3D, 0xFF8E0E2E},
            {0xFF10B981, 0xFFA7F3D0}, {0xFFB455FF, 0xFF4F46E5}, {0xFFFFD23F, 0xFFF97316}, {0xFFF0FAFF, 0xFF7DD3FC},
            {0xFFFFB3D1, 0xFFC4A1FF}, {0xFFB6FF2E, 0xFF059669}, {0xFFE11D2A, 0xFF4A0614}, {0xFFF8FAFC, 0xFF6B7280}};
    public static final String[] THEME_NAMES = {"Sunset", "Cyberpunk", "Ocean", "Crimson", "Emerald", "Amethyst", "Gold", "Ice",
            "Sakura", "Toxic", "BloodMoon", "Monochrome", "Custom"};
    public static final int CUSTOM = THEMES.length;
    public static Data data = new Data();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("trilvisuals.json");

    public static final class Data {
        public int theme;
        /** Saved too, so that reordering the presets does not change the selected theme. */
        public String themeName;
        /** Hues (0..1) of the custom gradient. */
        public float hue1 = 0.08f, hue2 = 0.78f;
        /** Custom gradient as 0xRRGGBB; -1 = take it from the old hue settings. */
        public int color1 = -1, color2 = -1;
        /** ClickGUI look. */
        public boolean blur = true;
        public float blurStrength = 5, glass = 80, uiSpeed = 100;
        public boolean english;
        public Map<String, Boolean> modules = new HashMap<>();
        public Map<String, Float> values = new HashMap<>();
        public Map<String, float[]> positions = new HashMap<>();
        public java.util.List<String> accounts = new java.util.ArrayList<>();
        public java.util.Set<String> friends = new java.util.HashSet<>();
        public String clientId = "";
        public String account = "";
        /** Vanilla shadow option before Optimization turned it off. */
        public Boolean shadowsBefore;
    }

    /** Colours of a theme without the transition animation: {from, to}. */
    public static int[] colors(int theme) {
        return theme == CUSTOM ? new int[]{0xFF000000 | data.color1, 0xFF000000 | data.color2} : THEMES[theme];
    }

    public static int hue(float h) {
        return 0xFF000000 | java.awt.Color.HSBtoRGB(h, 0.85f, 1f);
    }

    private static float[] shown;
    private static long shownAt;

    /** Eases the colours towards the selected theme, so every user of from()/to() cross-fades. */
    private static void animate() {
        long now = System.nanoTime();
        if (shown != null && now - shownAt < 1_000_000) return;
        int[] target = colors(data.theme);
        float k = shown == null ? 1 : 1 - (float) Math.exp(-9 * Math.min((now - shownAt) / 1.0e9f, 0.1f));
        if (shown == null) shown = new float[6];
        for (int i = 0; i < 6; i++) {
            int channel = target[i / 3] >> (16 - 8 * (i % 3)) & 255;
            shown[i] += (channel - shown[i]) * k;
        }
        shownAt = now;
    }

    private static int shownColor(int at) {
        animate();
        return 0xFF000000 | Math.round(shown[at]) << 16 | Math.round(shown[at + 1]) << 8 | Math.round(shown[at + 2]);
    }

    public static int from() { return shownColor(0); }
    public static int to() { return shownColor(3); }

    /** to() for text and icons on dark panels: dark colours are lightened so they stay readable. */
    public static int accent() {
        int c = to(), r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
        float light = 0.299f * r + 0.587f * g + 0.114f * b;
        if (light >= 110) return c;
        float t = (110 - light) / (255 - light); // mix towards white
        return 0xFF000000 | (int) (r + (255 - r) * t) << 16 | (int) (g + (255 - g) * t) << 8 | (int) (b + (255 - b) * t);
    }

    /** Text colour for the accent gradient: dark on light themes, white otherwise. */
    public static int onAccent() {
        int a = from(), b = to();
        float light = 0;
        for (int c : new int[]{a, b}) light += 0.299f * (c >> 16 & 255) + 0.587f * (c >> 8 & 255) + 0.114f * (c & 255);
        return light / 2 > 165 ? 0xFF15161C : 0xFFFFFFFF;
    }

    public static void load() {
        try {
            if (Files.exists(FILE)) {
                Data read = new Gson().fromJson(Files.readString(FILE), Data.class);
                if (read != null) data = read;
            }
        } catch (IOException | RuntimeException e) {
            System.err.println("[TrilVisuals] Config not loaded: " + e);
        }
        int named = java.util.Arrays.asList(THEME_NAMES).indexOf(data.themeName);
        data.theme = named >= 0 ? named : Math.floorMod(data.theme, THEME_NAMES.length);
        if (data.color1 < 0) data.color1 = hue(data.hue1) & 0xFFFFFF;
        if (data.color2 < 0) data.color2 = hue(data.hue2) & 0xFFFFFF;
        for (Module m : Modules.ALL) {
            m.enabled = data.modules.getOrDefault(m.name, m.enabled);
            for (Setting s : m.settings) {
                Float saved = data.values.get(m.name + "." + s.id);
                if (saved == null && s.id.equals("main")) saved = data.values.get(m.name); // 1.0.0 format
                if (saved != null) s.set(saved);
            }
        }
    }

    public static void save() {
        data.themeName = THEME_NAMES[data.theme];
        for (Module m : Modules.ALL) {
            data.modules.put(m.name, m.enabled);
            for (Setting s : m.settings) data.values.put(m.name + "." + s.id, s.value);
        }
        try {
            Files.writeString(FILE, new Gson().toJson(data));
        } catch (IOException e) {
            System.err.println("[TrilVisuals] Config not saved: " + e);
        }
    }
}
