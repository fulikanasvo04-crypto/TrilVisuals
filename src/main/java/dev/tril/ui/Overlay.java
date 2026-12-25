package dev.tril.ui;

import dev.tril.render.Canvas;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import org.lwjgl.glfw.GLFW;

public final class Overlay {
    private static Canvas canvas;
    private static long last;
    private static boolean failed, presented;

    /** True once the OpenGL hook has run and nothing has failed. */
    public static boolean healthy() { return presented && !failed; }

    public static void frame() {
        Minecraft mc = Minecraft.getInstance();
        if (failed || mc == null || mc.gui == null) return;
        presented = true;
        long now = System.nanoTime();
        float dt = Math.min((now - last) / 1.0e9f, 0.05f);
        last = now;
        var screen = mc.gui.screen();
        boolean clickGui = screen instanceof ClickScreen, menu = screen instanceof MenuScreen;
        if (!clickGui) ClickGui.close();
        boolean hud = mc.player != null && mc.level != null && (screen == null || clickGui || screen instanceof ChatScreen);
        if (!hud && !clickGui && !menu) return;

        long window = mc.getWindow().handle();
        int[] fw = new int[1], fh = new int[1], ww = new int[1], wh = new int[1];
        GLFW.glfwGetFramebufferSize(window, fw, fh);
        GLFW.glfwGetWindowSize(window, ww, wh);
        if (fw[0] == 0 || fh[0] == 0 || ww[0] == 0) return;
        float scale = Math.max(1, Math.min(fh[0] / 540f, fw[0] / 800f));
        Input.poll(window, (float) fw[0] / ww[0], scale);
        try {
            if (canvas == null) canvas = Canvas.create();
            canvas.frame(fw[0], fh[0], scale, menu ? () -> MainMenu.background(canvas) : null, () -> {
                if (menu) MainMenu.draw(canvas, mc, dt);
                if (hud) Hud.draw(canvas, mc, dt, screen != null, screen == null);
                if (clickGui) ClickGui.draw(canvas, dt);
            });
        } catch (RuntimeException e) {
            failed = true; // log once instead of crashing every frame
            e.printStackTrace();
        }
    }
}
