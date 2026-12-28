package dev.tril.game;

import dev.tril.config.Config;
import dev.tril.modules.Modules;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

public final class Optimizer {
    private static double eyeX, eyeY, eyeZ;
    private static double fwdX, fwdY, fwdZ = 1.0;
    private static double rgtX = 1.0, rgtY, rgtZ;
    private static double upX, upY = 1.0, upZ;
    private static double tanHalfFovY = 0.75, tanHalfFovX = 1.33;
    private static boolean camValid;

    public static boolean on(String setting) {
        return Modules.OPTIMIZATION.enabled && Modules.OPTIMIZATION.getBool(setting, false);
    }

    /** Updates cached camera frustum basis once per frame with zero allocations. */
    public static void updateCamera(Camera cam, double fovDeg, double aspect) {
        if (cam == null) { camValid = false; return; }
        Vec3 pos = cam.position();
        eyeX = pos.x;
        eyeY = pos.y;
        eyeZ = pos.z;
        double yaw = Math.toRadians(cam.yRot());
        double pitch = Math.toRadians(cam.xRot());
        double cosP = Math.cos(pitch);
        fwdX = -Math.sin(yaw) * cosP;
        fwdY = -Math.sin(pitch);
        fwdZ = Math.cos(yaw) * cosP;
        rgtX = -Math.cos(yaw);
        rgtY = 0.0;
        rgtZ = -Math.sin(yaw);
        upX = rgtY * fwdZ - rgtZ * fwdY;
        upY = rgtZ * fwdX - rgtX * fwdZ;
        upZ = rgtX * fwdY - rgtY * fwdX;
        tanHalfFovY = Math.tan(Math.toRadians(Math.clamp(fovDeg, 20.0, 150.0)) * 0.5);
        tanHalfFovX = tanHalfFovY * Math.max(0.5, aspect);
        camValid = true;
    }

    /** Fast zero-allocation view-frustum check with generous padding margin (never pops at screen edges). */
    public static boolean inFrustum(double x, double y, double z, double margin) {
        if (!camValid) return true;
        double dx = x - eyeX, dy = y - eyeY, dz = z - eyeZ;
        double depth = dx * fwdX + dy * fwdY + dz * fwdZ;
        if (depth < -margin) return false;
        double d = Math.max(0.05, depth);
        double side = dx * rgtX + dy * rgtY + dz * rgtZ;
        double maxSide = d * tanHalfFovX + margin * 1.6;
        if (Math.abs(side) > maxSide) return false;
        double vert = dx * upX + dy * upY + dz * upZ;
        double maxVert = d * tanHalfFovY + margin * 1.6;
        return Math.abs(vert) <= maxVert;
    }

    /** Fast squared-distance check against the cached camera eye position. */
    public static boolean withinDistanceSq(double x, double y, double z, double maxDistSq) {
        if (!camValid) return true;
        double dx = x - eyeX, dy = y - eyeY, dz = z - eyeZ;
        return dx * dx + dy * dy + dz * dz <= maxDistSq;
    }

    /** True if a particle at (x, y, z) is behind the player or beyond the active culling distance. */
    public static boolean shouldCullParticle(double x, double y, double z) {
        if (!Modules.OPTIMIZATION.enabled || !camValid) return false;
        double maxDist = Math.max(16.0, Modules.OPTIMIZATION.getFloat("entities", 48f));
        if (!withinDistanceSq(x, y, z, maxDist * maxDist)) return true;
        return !inFrustum(x, y, z, 2.5);
    }

    /** Handles vanilla entity shadows and unfocused FPS limiting without fragile mixins. */
    static void tick(Minecraft mc) {
        if (mc == null || mc.options == null) return;

        // Entity shadows toggle
        var shadows = mc.options.entityShadows();
        if (on("shadows")) {
            if (Config.data.shadowsBefore == null) {
                Config.data.shadowsBefore = shadows.get();
                Config.save();
            }
            if (shadows.get()) shadows.set(false);
        } else if (Config.data.shadowsBefore != null) {
            shadows.set(Config.data.shadowsBefore);
            Config.data.shadowsBefore = null;
            Config.save();
        }

        // Unfocused FPS limiter (caps to 15 FPS when window is minimized/unfocused)
        var fps = mc.options.framerateLimit();
        if (on("unfocused_fps") && !mc.isWindowActive()) {
            if (Config.data.fpsBefore == null) Config.data.fpsBefore = fps.get();
            if (fps.get() != 15) fps.set(15);
        } else if (Config.data.fpsBefore != null) {
            fps.set(Config.data.fpsBefore);
            Config.data.fpsBefore = null;
        }
    }
}
