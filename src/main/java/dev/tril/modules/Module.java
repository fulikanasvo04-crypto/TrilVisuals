package dev.tril.modules;

import dev.tril.render.Spring;

import java.util.ArrayList;
import java.util.List;

public final class Module {
    public final String name, category, ru, en;
    public final Spring glow = new Spring(0), open = new Spring(0);
    public final List<Setting> settings = new ArrayList<>();
    public boolean enabled, expanded;

    Module(String category, String name, boolean enabled, String ru, String en) {
        this.category = category;
        this.name = name;
        this.enabled = enabled;
        this.ru = ru;
        this.en = en;
    }

    /** Value of the first setting. */
    public float v() { return settings.getFirst().value; }

    public Setting get(String id) {
        for (Setting s : settings) if (s.id.equals(id)) return s;
        throw new IllegalArgumentException(name + "." + id);
    }

    public boolean getBool(String id, boolean def) {
        for (Setting s : settings) if (s.id.equals(id)) return s.value > 0.5f;
        return def;
    }

    public float getFloat(String id, float def) {
        for (Setting s : settings) if (s.id.equals(id)) return s.value;
        return def;
    }

    public int getInt(String id, int def) {
        for (Setting s : settings) if (s.id.equals(id)) return Math.round(s.value);
        return def;
    }

    public String getText(String id, String def) {
        for (Setting s : settings) if (s.id.equals(id)) return s.textValue;
        return def;
    }

    Module slider(String ruLabel, String enLabel, float value, float min, float max) {
        return slider("main", ruLabel, enLabel, value, min, max, 1);
    }

    Module slider(String id, String ruLabel, String enLabel, float value, float min, float max, float step) {
        settings.add(new Setting(Setting.Type.SLIDER, id, ruLabel, enLabel, value, min, max, step));
        return this;
    }

    Module toggle(String id, String ruLabel, String enLabel, boolean value) {
        settings.add(new Setting(Setting.Type.TOGGLE, id, ruLabel, enLabel, value ? 1 : 0, 0, 1, 1));
        return this;
    }

    Module mode(String id, String ruLabel, String enLabel, int value, String[] ruModes, String[] enModes) {
        Setting s = new Setting(Setting.Type.MODE, id, ruLabel, enLabel, value, 0, ruModes.length - 1, 1);
        s.ruModes = ruModes;
        s.enModes = enModes;
        settings.add(s);
        return this;
    }

    Module key(String id, String ruLabel, String enLabel) {
        settings.add(new Setting(Setting.Type.KEY, id, ruLabel, enLabel, 0, 0, 512, 1));
        return this;
    }

    Module text(String id, String ruLabel, String enLabel, String def, int maxLength) {
        Setting s = new Setting(Setting.Type.TEXT, id, ruLabel, enLabel, 0, 0, 0, 1);
        s.defaultText = def;
        s.textValue = def;
        s.maxLength = maxLength;
        settings.add(s);
        return this;
    }
}
