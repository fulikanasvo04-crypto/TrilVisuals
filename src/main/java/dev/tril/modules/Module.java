package dev.tril.modules;

import dev.tril.render.Spring;

public final class Module {
    public final String name, category, ru, en;
    public final Spring glow = new Spring(0), open = new Spring(0);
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

    Module slider(String ruLabel, String enLabel, float value, float min, float max) {
        settingRu = ruLabel;
        settingEn = enLabel;
        this.value = value;
        this.min = min;
        this.max = max;
        return this;
    }
}
