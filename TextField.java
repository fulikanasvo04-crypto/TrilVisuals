package dev.tril.ui;

import dev.tril.config.Config;
import dev.tril.render.Canvas;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

public final class TextField {
    private static TextField focused;
    public final StringBuilder text = new StringBuilder();
    private final int max;
    private final String allowed;

    TextField(int max, String allowed) {
        this.max = max;
        this.allowed = allowed;
    }

    void draw(Canvas c, float x, float y, float w, String hint) {
        if (Input.leftClick) {
            if (Input.over(x, y, w, 26)) focused = this;
            else if (focused == this) focused = null;
        }
        boolean on = focused == this;
        c.rect(x, y, w, 26, 7, on ? Config.from() : Canvas.OUTLINE);
        c.rect(x + 1, y + 1, w - 2, 24, 6, 0xFF1B1D24);
        String shown = text.toString();
        while (c.textWidth(shown, 11, false) > w - 22) shown = shown.substring(1);
        c.text(shown.isEmpty() && !on ? hint : shown, x + 9, y + 13.5f, 11, false, shown.isEmpty() ? Canvas.MUTED : Canvas.TEXT);
        if (on && System.currentTimeMillis() / 500 % 2 == 0)
            c.rect(x + 10 + c.textWidth(shown, 11, false), y + 7, 1, 12, 0, Canvas.TEXT);
    }

    private void append(int codepoint) {
        if (text.length() < max && codepoint >= 32 && (allowed == null || String.valueOf(Character.toChars(codepoint)).matches(allowed)))
            text.appendCodePoint(codepoint);
    }

    static boolean typed(int codepoint) {
        if (focused == null) return false;
        focused.append(codepoint);
        return true;
    }

    static boolean key(int key) {
        if (focused == null) return false;
        long window = Minecraft.getInstance().getWindow().handle();
        if (key == GLFW.GLFW_KEY_BACKSPACE && !focused.text.isEmpty()) focused.text.setLength(focused.text.length() - 1);
        if (key == GLFW.GLFW_KEY_V && (GLFW.glfwGetKey(window, GLFW.GLFW_KEY_LEFT_CONTROL) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(window, GLFW.GLFW_KEY_RIGHT_CONTROL) == GLFW.GLFW_PRESS)) {
            String clip = GLFW.glfwGetClipboardString(window);
            if (clip != null) clip.strip().codePoints().forEach(focused::append);
        }
        return key != GLFW.GLFW_KEY_ESCAPE;
    }

    static void blur() { focused = null; }
}
