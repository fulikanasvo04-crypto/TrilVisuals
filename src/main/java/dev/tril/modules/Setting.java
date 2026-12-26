package dev.tril.modules;

import java.util.function.BooleanSupplier;

/** One ClickGUI option. Toggles are 0/1, modes are an index, keys are a GLFW code (0 = none). */
public final class Setting {
    public enum Type { SLIDER, TOGGLE, MODE, KEY }

    public final Type type;
    public final String id, ru, en;
    public final float min, max, step;
    public String[] ruModes, enModes;
    public BooleanSupplier visible = () -> true;
    public float value;

    Setting(Type type, String id, String ru, String en, float value, float min, float max, float step) {
        this.type = type;
        this.id = id;
        this.ru = ru;
        this.en = en;
        this.value = value;
        this.min = min;
        this.max = max;
        this.step = step;
    }

    public boolean on() { return value > 0.5f; }
    public int index() { return (int) value; }

    public void set(float raw) {
        value = Math.clamp(Math.round(raw / step) * step, min, max);
    }
}
