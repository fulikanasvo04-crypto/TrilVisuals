package dev.tril.config;

import com.google.gson.Gson;
import dev.tril.modules.Module;
import dev.tril.modules.Modules;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

public final class Config {
    public static final int[][] THEMES = {
            {0xFFF97316, 0xFFFBBF24}, {0xFFFF512F, 0xFFF59E0B}, {0xFFEC4899, 0xFFA855F7},
            {0xFF06B6D4, 0xFF3B82F6}, {0xFF10B981, 0xFFA3E635}};
    public static Data data = new Data();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("trilvisuals.json");

    public static final class Data {
        public int theme;
        public boolean english;
        public Map<String, Boolean> modules = new HashMap<>();
        public Map<String, Float> values = new HashMap<>();
        public Map<String, float[]> positions = new HashMap<>();
        public java.util.List<String> accounts = new java.util.ArrayList<>();
        public java.util.Set<String> friends = new java.util.HashSet<>();
        public String clientId = "";
        public String account = "";
    }

    public static int from() { return THEMES[data.theme][0]; }
    public static int to() { return THEMES[data.theme][1]; }

    public static void load() {
        try {
            if (Files.exists(FILE)) {
                Data read = new Gson().fromJson(Files.readString(FILE), Data.class);
                if (read != null) data = read;
            }
        } catch (IOException | RuntimeException e) {
            System.err.println("[TrilVisuals] Config not loaded: " + e);
        }
        data.theme = Math.floorMod(data.theme, THEMES.length);
        for (Module m : Modules.ALL) {
            m.enabled = data.modules.getOrDefault(m.name, m.enabled);
            m.value = data.values.getOrDefault(m.name, m.value);
        }
    }

    public static void save() {
        for (Module m : Modules.ALL) {
            data.modules.put(m.name, m.enabled);
            data.values.put(m.name, m.value);
        }
        try {
            Files.writeString(FILE, new Gson().toJson(data));
        } catch (IOException e) {
            System.err.println("[TrilVisuals] Config not saved: " + e);
        }
    }
}
