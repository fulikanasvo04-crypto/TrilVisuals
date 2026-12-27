package dev.tril.game;

import dev.tril.config.Config;
import dev.tril.modules.Modules;
import net.minecraft.client.Minecraft;

public final class Optimizer {
    public static boolean on(String setting) {
        return Modules.OPTIMIZATION.enabled && Modules.OPTIMIZATION.getBool(setting, false);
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
