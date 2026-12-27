package dev.tril.game;

import dev.tril.modules.Modules;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;

/**
 * 360° camera freelook without rotating the player entity.
 * Works via {@code EntityTurnMixin} (mouse delta capture) and
 * {@code CameraMixin} (overriding {@code Camera.setRotation} yaw/pitch).
 */
public final class Freelook {
    private static boolean active;
    private static boolean wasDown;
    private static boolean switchedCamera;
    private static CameraType savedCamera = CameraType.FIRST_PERSON;
    private static float yaw;
    private static float pitch;

    private Freelook() {}

    public static boolean active() { return active; }

    public static float yaw() { return yaw; }

    public static float pitch() { return pitch; }

    public static boolean interceptTurn(double yRot, double xRot) {
        if (!active) return false;
        float inv = Modules.FREELOOK.getBool("invertY", false) ? -1f : 1f;
        yaw += (float) yRot * 0.15f;
        pitch = Math.clamp(pitch + (float) xRot * 0.15f * inv, -90f, 90f);
        return true;
    }

    static void tick(Minecraft mc) {
        var m = Modules.FREELOOK;
        if (!m.enabled || mc.player == null || mc.level == null) {
            deactivate(mc);
            wasDown = false;
            return;
        }
        boolean free = mc.gui.screen() == null;
        int bind = m.get("bind").index();
        boolean down = free && bind > 0 && Keys.down(mc, bind);
        int mode = m.getInt("mode", 0);

        if (mode == 0) { // Hold
            if (down && !active) activate(mc);
            else if (!down && active) deactivate(mc);
        } else { // Toggle
            if (!free) {
                if (active) deactivate(mc);
            } else if (down && !wasDown) {
                if (active) deactivate(mc);
                else activate(mc);
            }
        }
        wasDown = down;
    }

    private static void activate(Minecraft mc) {
        if (mc.player == null) return;
        yaw = mc.player.getYRot();
        pitch = mc.player.getXRot();
        savedCamera = mc.options.getCameraType();
        switchedCamera = false;
        if (Modules.FREELOOK.getBool("thirdPerson", true) && savedCamera != CameraType.THIRD_PERSON_BACK) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            switchedCamera = true;
        }
        active = true;
    }

    private static void deactivate(Minecraft mc) {
        if (!active) return;
        active = false;
        if (switchedCamera && mc.options != null) {
            mc.options.setCameraType(savedCamera);
        }
        switchedCamera = false;
    }
}
