package dev.tril.ui;

import org.lwjgl.glfw.GLFW;

/** Mouse state polled once per frame, in UI units. */
public final class Input {
    public static float x, y;
    public static boolean left, right, leftClick, rightClick;

    static void poll(long window, float pixelsPerPoint, float scale) {
        double[] px = new double[1], py = new double[1];
        GLFW.glfwGetCursorPos(window, px, py);
        x = (float) px[0] * pixelsPerPoint / scale;
        y = (float) py[0] * pixelsPerPoint / scale;
        boolean l = GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        boolean r = GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
        leftClick = l && !left;
        rightClick = r && !right;
        left = l;
        right = r;
    }

    public static boolean over(float rx, float ry, float w, float h) {
        return x >= rx && x < rx + w && y >= ry && y < ry + h;
    }
}
