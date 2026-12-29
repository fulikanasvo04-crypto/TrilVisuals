package dev.tril.ui;

import dev.tril.config.Config;
import dev.tril.game.ElytraSwap;
import dev.tril.game.MiddleClickPearl;
import dev.tril.game.ItemScroller;
import dev.tril.render.Canvas;
import dev.tril.visuals.DisorientationZone;
import dev.tril.visuals.TrapZone;
import dev.tril.visuals.Trajectories;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import org.lwjgl.glfw.GLFW;

public final class Overlay {
    private static Canvas canvas;
    private static long last;
    private static boolean failed, presented;
    private static float currentScale = 1;
    private static final int[] FB_W = new int[1], FB_H = new int[1], WIN_W = new int[1], WIN_H = new int[1];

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
        GLFW.glfwGetFramebufferSize(window, FB_W, FB_H);
        GLFW.glfwGetWindowSize(window, WIN_W, WIN_H);
        int fw = FB_W[0], fh = FB_H[0], ww = WIN_W[0];
        if (fw == 0 || fh == 0 || ww == 0) return;
        float scale = Math.max(1, Math.min(fh / 540f, fw / 800f));
        currentScale = scale;
        Input.poll(window, (float) fw / ww, scale);
        try {
            if (canvas == null) canvas = Canvas.create();
            if (hud && (ArmorHud.needsSnapshot() || TargetItems.needsSnapshot())) canvas.snapshotNextFrame();
            // Run the single-pass blur only when at least one blurred screen or HUD card is active
            boolean needsBlur = menu || clickGui || (hud && Hud.needsBlur(screen != null));
            canvas.blurRounds = !needsBlur ? 0 : (clickGui && Config.data.blur ? 1 + Math.round(Config.data.blurStrength / 2) : 2);
            canvas.frame(fw, fh, scale, (menu || fromMenu) ? () -> MainMenu.background(canvas) : null, () -> {
                if (menu) MainMenu.draw(canvas, mc, dt);
                if (clickGui) ClickGui.backdrop(canvas, dt); // under the HUD, so widgets stay sharp
                if (hud) { // under the HUD widgets
                    Trajectories.draw(canvas, mc);
                    TrapZone.draw(canvas, mc, dt);
                    DisorientationZone.draw(canvas, mc, dt);
                }
                if (hud) Hud.draw(canvas, mc, dt, screen != null, screen == null);
                if (clickGui) ClickGui.draw(canvas, dt);
            });
        } catch (RuntimeException e) {
            failed = true; // log once instead of crashing every frame
            e.printStackTrace();
        }
    }
}
