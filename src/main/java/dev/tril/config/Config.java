package dev.tril.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.tril.modules.Module;
import dev.tril.modules.Modules;
import dev.tril.modules.Setting;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

public final class Config {
    /** Presets; the index after the last one is the custom gradient. */
    public static final int[][] THEMES = {
            {0xFFF97316, 0xFFA855F7}, {0xFFFF2BD6, 0xFF22D3EE}, {0xFF1D4ED8, 0xFF2DD4BF}, {0xFFFF2D3D, 0xFF8E0E2E},
            {0xFF10B981, 0xFFA7F3D0}, {0xFFB455FF, 0xFF4F46E5}, {0xFFFFD23F, 0xFFF97316}, {0xFFF0FAFF, 0xFF7DD3FC},
            {0xFFFFB3D1, 0xFFC4A1FF}, {0xFFB6FF2E, 0xFF059669}, {0xFFE11D2A, 0xFF4A0614}, {0xFFF8FAFC, 0xFF6B7280}};
    public static final String[] THEME_NAMES = {"Sunset", "Cyberpunk", "Ocean", "Crimson", "Emerald", "Amethyst", "Gold", "Ice",
            "Sakura", "Toxic", "BloodMoon", "Monochrome", "Custom"};
    public static final int CUSTOM = THEMES.length;
    public static final List<String> BUILTIN_PRESETS = List.of("Default", "PvP Clean");
    public static Data data = new Data();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_DIR = FabricLoader.getInstance().getConfigDir();
    private static final Path FILE = CONFIG_DIR.resolve("trilvisuals.json");
    private static final Path PRESETS_DIR = CONFIG_DIR.resolve("trilvisuals_presets");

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
        public Map<String, String> strings = new HashMap<>();
        public Map<String, float[]> positions = new HashMap<>();
        public List<String> accounts = new ArrayList<>();
        public java.util.Set<String> friends = new java.util.HashSet<>();
        public String clientId = "";
        public String account = "";
        /** Vanilla options saved before Optimization changed them. */
        public Boolean shadowsBefore;
        public Integer fpsBefore;
    }

    public static final class Preset {
        public String themeName;
        public int theme;
        public int color1, color2;
        public Map<String, Boolean> modules = new HashMap<>();
        public Map<String, Float> values = new HashMap<>();
        public Map<String, String> strings = new HashMap<>();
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
                Data read = GSON.fromJson(Files.readString(FILE), Data.class);
                if (read != null) data = read;
            }
        } catch (IOException | RuntimeException e) {
            System.err.println("[TrilVisuals] Config not loaded: " + e);
        }
        if (data.modules == null) data.modules = new HashMap<>();
        if (data.values == null) data.values = new HashMap<>();
        if (data.strings == null) data.strings = new HashMap<>();
        if (data.positions == null) data.positions = new HashMap<>();
        if (data.accounts == null) data.accounts = new ArrayList<>();
        if (data.friends == null) data.friends = new java.util.HashSet<>();
        if (data.clientId == null) data.clientId = "";
        if (data.account == null) data.account = "";

        int named = java.util.Arrays.asList(THEME_NAMES).indexOf(data.themeName);
        data.theme = named >= 0 ? named : Math.floorMod(data.theme, THEME_NAMES.length);
        if (data.color1 < 0) data.color1 = hue(data.hue1) & 0xFFFFFF;
        if (data.color2 < 0) data.color2 = hue(data.hue2) & 0xFFFFFF;
        for (Module m : Modules.ALL) {
            m.enabled = data.modules.getOrDefault(m.name, m.enabled);
            for (Setting s : m.settings) {
                if (s.type == Setting.Type.TEXT) {
                    String saved = data.strings.get(m.name + "." + s.id);
                    if (saved != null) s.setText(saved);
                    continue;
                }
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
            for (Setting s : m.settings) {
                if (s.type == Setting.Type.TEXT) data.strings.put(m.name + "." + s.id, s.textValue);
                else data.values.put(m.name + "." + s.id, s.value);
            }
        }
        try {
            Files.writeString(FILE, GSON.toJson(data));
        } catch (IOException e) {
            System.err.println("[TrilVisuals] Config not saved: " + e);
        }
    }

    private static String cleanPresetName(String raw) {
        if (raw == null) return "";
        return raw.replaceAll("[^A-Za-z0-9_\\- ]", "").trim();
    }

    public static List<String> listPresets() {
        List<String> list = new ArrayList<>(BUILTIN_PRESETS);
        if (!Files.isDirectory(PRESETS_DIR)) return list;
        try (Stream<Path> files = Files.list(PRESETS_DIR)) {
            List<String> custom = new ArrayList<>();
            files.filter(p -> p.toString().endsWith(".json")).forEach(p -> {
                String name = p.getFileName().toString();
                name = name.substring(0, name.length() - 5);
                if (!BUILTIN_PRESETS.contains(name)) custom.add(name);
            });
            Collections.sort(custom, String.CASE_INSENSITIVE_ORDER);
            list.addAll(custom);
        } catch (IOException ignored) {}
        return list;
    }

    public static boolean isBuiltinPreset(String name) {
        return BUILTIN_PRESETS.contains(name);
    }

    public static boolean savePreset(String rawName) {
        String name = cleanPresetName(rawName);
        if (name.isEmpty() || isBuiltinPreset(name)) return false;
        Preset p = new Preset();
        p.theme = data.theme;
        p.themeName = THEME_NAMES[data.theme];
        p.color1 = data.color1;
        p.color2 = data.color2;
        for (Module m : Modules.ALL) {
            p.modules.put(m.name, m.enabled);
            for (Setting s : m.settings) {
                if (s.type == Setting.Type.TEXT) p.strings.put(m.name + "." + s.id, s.textValue);
                else p.values.put(m.name + "." + s.id, s.value);
            }
        }
        try {
            Files.createDirectories(PRESETS_DIR);
            Files.writeString(PRESETS_DIR.resolve(name + ".json"), GSON.toJson(p));
            return true;
        } catch (IOException e) {
            System.err.println("[TrilVisuals] Preset not saved: " + e);
            return false;
        }
    }

    public static boolean loadPreset(String name) {
        if ("Default".equals(name)) {
            applyDefaultPreset();
            save();
            return true;
        }
        if ("PvP Clean".equals(name)) {
            applyPvpCleanPreset();
            save();
            return true;
        }
        Path path = PRESETS_DIR.resolve(cleanPresetName(name) + ".json");
        if (!Files.exists(path)) return false;
        try {
            Preset p = GSON.fromJson(Files.readString(path), Preset.class);
            if (p == null) return false;
            int named = java.util.Arrays.asList(THEME_NAMES).indexOf(p.themeName);
            data.theme = named >= 0 ? named : Math.floorMod(p.theme, THEME_NAMES.length);
            if (p.color1 >= 0) data.color1 = p.color1;
            if (p.color2 >= 0) data.color2 = p.color2;
            for (Module m : Modules.ALL) {
                if (p.modules != null && p.modules.containsKey(m.name)) m.enabled = p.modules.get(m.name);
                for (Setting s : m.settings) {
                    if (s.type == Setting.Type.TEXT) {
                        if (p.strings != null && p.strings.containsKey(m.name + "." + s.id))
                            s.setText(p.strings.get(m.name + "." + s.id));
                    } else if (p.values != null && p.values.containsKey(m.name + "." + s.id)) {
                        s.set(p.values.get(m.name + "." + s.id));
                    }
                }
            }
            save();
            return true;
        } catch (IOException | RuntimeException e) {
            System.err.println("[TrilVisuals] Preset not loaded: " + e);
            return false;
        }
    }

    public static boolean deletePreset(String name) {
        if (isBuiltinPreset(name)) return false;
        Path path = PRESETS_DIR.resolve(cleanPresetName(name) + ".json");
        try {
            return Files.deleteIfExists(path);
        } catch (IOException e) {
            return false;
        }
    }

    private static void applyDefaultPreset() {
        data.theme = 0; // Sunset
        for (Module m : Modules.ALL) {
            m.enabled = switch (m.name) {
                case "TargetESP", "JumpCircle", "HitMarker", "LowHP", "Zoom", "Friends",
                     "WaterMark", "TargetHUD", "HelperBinds", "Potions", "NearBy",
                     "Cooldowns", "Armor", "Info", "Notifications", "KeyCaps" -> true;
                default -> false;
            };
        }
        Modules.TARGET_ESP.get("mode").set(0);
        Modules.COSMETICS.get("halo").set(1);
        Modules.COSMETICS.get("halomode").set(0);
        Modules.COSMETICS.get("wingmode").set(0);
        Modules.SKY_SHADERS.get("mode").set(1);
        Modules.HAND_SHADERS.get("mode").set(0);
        Modules.BLOCK_OVERLAY.get("mode").set(2);
        Modules.KILL_EFFECT.get("mode").set(0);
    }

    private static void applyPvpCleanPreset() {
        data.theme = 1; // Cyberpunk
        for (Module m : Modules.ALL) {
            m.enabled = switch (m.name) {
                case "TargetESP", "HitMarker", "Crosshair", "LowHP", "Zoom", "BlockOverlay",
                     "KillEffect", "CustomHitBox", "SwingAnimation", "Optimization",
                     "AutoSprint", "Friends", "AutoRespawn", "DeathCoords", "WaterMark",
                     "TargetHUD", "Potions", "Armor", "Cooldowns", "Notifications" -> true;
                default -> false;
            };
        }
        Modules.OPTIMIZATION.get("particles").set(1);
        Modules.OPTIMIZATION.get("keep_crits").set(1);
        Modules.OPTIMIZATION.get("fire").set(1);
        Modules.OPTIMIZATION.get("weather").set(1);
        Modules.OPTIMIZATION.get("shadows").set(1);
        Modules.OPTIMIZATION.get("falling").set(1);
        Modules.OPTIMIZATION.get("fog").set(1);
        Modules.OPTIMIZATION.get("unfocused_fps").set(1);
        Modules.OPTIMIZATION.get("drops").set(24);
        Modules.OPTIMIZATION.get("entities").set(48);
        Modules.CROSSHAIR.get("mode").set(3);
        Modules.HIT_MARKER.get("mode").set(0);
        Modules.HIT_MARKER.get("color").set(2);
        Modules.KILL_EFFECT.get("mode").set(0);
        Modules.BLOCK_OVERLAY.get("mode").set(1);
        Modules.SWING.get("mode").set(1);
    }
}
