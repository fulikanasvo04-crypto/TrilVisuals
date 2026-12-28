package dev.tril.ui;

import dev.tril.config.Config;
import dev.tril.game.ElytraSwap;
import dev.tril.game.MiddleClickPearl;
import dev.tril.game.ItemScroller;
import dev.tril.render.Canvas;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import org.lwjgl.glfw.GLFW;

public final class Overlay {
    private static Canvas canvas;
    private static long last;
    private static boolean failed, presented;
    private static float currentScale = 1;

    /** Framebuffer pixels per overlay unit. */
    static float scale() { return currentScale; }

    /** True once the OpenGL hook has run and nothing has failed. */
    public static boolean healthy() { return presented && !failed; }

    /** Mouse wheel over the ClickGUI. */
    public static void scrollGui(double amount) { ClickGui.scroll((float) amount); }

    public static void frame() {
        Minecraft mc = Minecraft.getInstance();
        if (failed || mc == null || mc.gui == null) return;
        presented = true;
        ItemScroller.drag(mc);
        ElytraSwap.poll(mc);
        dev.tril.game.AutoSwap.poll(mc);
        MiddleClickPearl.poll(mc);
        long now = System.nanoTime();
        float dt = Math.min((now - last) / 1.0e9f, 0.05f);
        last = now;
        var screen = mc.gui.screen();
        boolean clickGui = screen instanceof ClickScreen, menu = screen instanceof MenuScreen;
        boolean fromMenu = clickGui && mc.player == null;
        if (!clickGui) ClickGui.close();
        boolean hud = mc.player != null && mc.level != null && (screen == null || clickGui || screen instanceof ChatScreen);
        if (!hud && !clickGui && !menu) return;

        long window = mc.getWindow().handle();
        int[] fw = new int[1], fh = new int[1], ww = new int[1], wh = new int[1];
        GLFW.glfwGetFramebufferSize(window, fw, fh);
        GLFW.glfwGetWindowSize(window, ww, wh);
        if (fw[0] == 0 || fh[0] == 0 || ww[0] == 0) return;
        float scale = Math.max(1, Math.min(fh[0] / 540f, fw[0] / 800f));
        currentScale = scale;
        Input.poll(window, (float) fw[0] / ww[0], scale);
        try {
            if (canvas == null) canvas = Canvas.create();
            if (hud && (ArmorHud.needsSnapshot() || TargetItems.needsSnapshot())) canvas.snapshotNextFrame();
            // stronger blur only while the menu asks for it
            canvas.blurRounds = clickGui && Config.data.blur ? 1 + Math.round(Config.data.blurStrength / 2) : 2;
            canvas.frame(fw[0], fh[0], scale, (menu || fromMenu) ? () -> MainMenu.background(canvas) : null, () -> {
                if (menu) MainMenu.draw(canvas, mc, dt);
                if (clickGui) ClickGui.backdrop(canvas, dt); // under the HUD, so widgets stay sharp
                if (hud) Hud.draw(canvas, mc, dt, screen != null, screen == null);
                if (clickGui) ClickGui.draw(canvas, dt);
            });
        } catch (RuntimeException e) {
            failed = true; // log once instead of crashing every frame
            e.printStackTrace();
        }
    }
}
