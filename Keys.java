package dev.tril.game;

import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

/** A bound code is a GLFW key, or a mouse button when it is 0..7; 0 means "not bound". */
final class Keys {
    static boolean down(Minecraft mc, int code) {
        if (code <= 0 || mc.getWindow() == null) return false;
        long window = mc.getWindow().handle();
        return code <= GLFW.GLFW_MOUSE_BUTTON_LAST
                ? GLFW.glfwGetMouseButton(window, code) == GLFW.GLFW_PRESS
                : GLFW.glfwGetKey(window, code) == GLFW.GLFW_PRESS;
    }
}
