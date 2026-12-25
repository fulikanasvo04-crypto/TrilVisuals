package dev.tril.modules;

import dev.tril.config.Config;
import dev.tril.render.Spring;
import java.util.ArrayList;
import java.util.List;

public final class Module {
    public enum SettingType { SLIDER, BOOLEAN, MODE, COLOR }

    public static final int[] PALETTE = {
            0xFF00E5FF, // Неоновый голубой (как на скрине)
            0xFFF97316, // Оранжевый
            0xFFA855F7, // Фиолетовый
            0xFFEC4899, // Розовый
            0xFF10B981, // Изумрудный
            0xFFEF4444, // Красный
            0xFFFFFFFF  // Белый
    };

    public static final class Setting {
        public final String id, ru, en;
        public final SettingType type;
        public float value, min, max, step;
        public final String[] modesRu, modesEn;

        Setting(String id, String ru, String en, SettingType type, float value, float min, float max, float step, String[] modesRu, String[] modesEn) {
            this.id = id;
            this.ru = ru;
            this.en = en;
            this.type = type;
            this.value = value;
            this.min = min;
            this.max = max;
            this.step = step;
            this.modesRu = modesRu;
            this.modesEn = modesEn;
        }
    }

    public final String name, category, ru, en;
    public final Spring glow = new Spring(0), open = new Spring(0);
    public final List<Setting> settings = new ArrayList<>();
    public boolean enabled, expanded;
    public String settingRu, settingEn;
    public float value, min, max;

    Module(String category, String name, boolean enabled, String ru, String en) {
        this.category = category;
        this.name = name;
        this.enabled = enabled;
        this.ru = ru;
        this.en = en;
    }

    // Старый метод (для совместимости со всеми текущими модулями)
    Module slider(String ruLabel, String enLabel, float value, float min, float max) {
        settingRu = ruLabel;
        settingEn = enLabel;
        this.value = value;
        this.min = min;
        this.max = max;
        settings.add(new Setting("main", ruLabel, enLabel, SettingType.SLIDER, value, min, max, 1f, null, null));
        return this;
    }

    // Новые методы для нескольких настроек
    Module slider(String id, String ruLabel, String enLabel, float value, float min, float max, float step) {
        settings.add(new Setting(id, ruLabel, enLabel, SettingType.SLIDER, value, min, max, step, null, null));
        return this;
    }

    Module bool(String id, String ruLabel, String enLabel, boolean def) {
        settings.add(new Setting(id, ruLabel, enLabel, SettingType.BOOLEAN, def ? 1f : 0f, 0f, 1f, 1f, null, null));
        return this;
    }

    Module mode(String id, String ruLabel, String enLabel, int defIndex, String[] ruModes, String[] enModes) {
        settings.add(new Setting(id, ruLabel, enLabel, SettingType.MODE, defIndex, 0f, ruModes.length - 1, 1f, ruModes, enModes));
        return this;
    }

    Module color(String id, String ruLabel, String enLabel) {
        // 0 = Тема клиента, 1..PALETTE.length = кастомные цвета
        settings.add(new Setting(id, ruLabel, enLabel, SettingType.COLOR, 1f, 0f, PALETTE.length, 1f, null, null));
        return this;
    }

    public void setValue(Setting s, float v) {
        s.value = Math.clamp(v, s.min, s.max);
        if (s.type == SettingType.SLIDER && s.step > 0) {
            s.value = Math.round(s.value / s.step) * s.step;
        } else if (s.type != SettingType.SLIDER) {
            s.value = Math.round(s.value);
        }
        if (settings.size() == 1 && "main".equals(s.id)) {
            this.value = s.value;
        }
    }

    public float getFloat(String id, float def) {
        for (Setting s : settings) if (s.id.equals(id)) return s.value;
        return def;
    }

    public int getInt(String id, int def) {
        return Math.round(getFloat(id, def));
    }

    public boolean getBool(String id, boolean def) {
        return getFloat(id, def ? 1f : 0f) >= 0.5f;
    }

    public int getColor(String id, int fallback) {
        int idx = getInt(id, 0);
        if (idx <= 0 || idx > PALETTE.length) return fallback;
        return PALETTE[idx - 1];
    }
}
