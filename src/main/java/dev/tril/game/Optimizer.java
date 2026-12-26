package dev.tril.game;

import dev.tril.config.Config;
import dev.tril.modules.Modules;
import net.minecraft.client.Minecraft;

public final class Optimizer {
    public static boolean on(String setting) {
        return Modules.OPTIMIZATION.enabled && Modules.OPTIMIZATION.get(setting).on();
    }

    /** Entity shadows are a vanilla option: switch it off and restore the old value afterwards. */
    static void tick(Minecraft mc) {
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
    }
}
