package dev.tril.render;

import com.mojang.blaze3d.opengl.GlTexture;
import dev.tril.config.Config;
import dev.tril.modules.Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;
import org.lwjgl.BufferUtils;

import java.nio.ByteBuffer;

import static org.lwjgl.opengl.GL33C.*;

/**
 * Dynamically recolors enchantment glint textures (item + armor) via OpenGL.
 */
public final class EnchantGlint {
    private static final Identifier GLINT_ITEM = Identifier.withDefaultNamespace("textures/misc/enchanted_glint_item.png");
    private static final Identifier GLINT_ARMOR = Identifier.withDefaultNamespace("textures/misc/enchanted_glint_armor.png");
    private static final int SIZE = 128;
    private static final ByteBuffer BUFFER = BufferUtils.createByteBuffer(SIZE * SIZE * 4);
    private static final float[] NOISE = new float[SIZE * SIZE];
    private static long lastUpload;
    private static boolean built;

    private EnchantGlint() {}

    private static void buildBasePattern() {
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                float u = x / (float) SIZE, v = y / (float) SIZE;
                double w1 = Math.sin((u * 3.0 + v * 2.0) * Math.PI * 2.0);
                double w2 = Math.sin((u * 5.0 - v * 4.0) * Math.PI * 2.0) * 0.5;
                double w3 = Math.cos((u * 2.0 + v * 6.0) * Math.PI * 2.0) * 0.35;
                float val = (float) Math.clamp((w1 + w2 + w3) * 0.32 + 0.52, 0.0, 1.0);
                NOISE[y * SIZE + x] = (float) Math.pow(val, 2.1);
            }
        }
        built = true;
    }

    public static void update() {
        if (!Modules.CUSTOM_ENCHANT.enabled) return;
        long now = System.currentTimeMillis();
        if (now - lastUpload < 33) return;
        lastUpload = now;
        if (!built) buildBasePattern();

        var m = Modules.CUSTOM_ENCHANT;
        int mode = m.getInt("color", 0);
        float intensity = m.getFloat("intensity", 120f) / 100f;
        double speed = m.getFloat("speed", 1.2f);
        double time = (now % 1_000_000L) / 1000.0 * speed;

        int c1, c2;
        if (mode == 1) {
            c1 = 0xFF000000 | java.awt.Color.HSBtoRGB((float) ((time * 0.25) % 1.0), 0.85f, 1f);
            c2 = 0xFF000000 | java.awt.Color.HSBtoRGB((float) ((time * 0.25 + 0.35) % 1.0), 0.85f, 1f);
        } else if (mode == 2) {
            c1 = c2 = Geo.rgb(m.getFloat("r", 255), m.getFloat("g", 100), m.getFloat("b", 40));
        } else {
            c1 = Config.from();
            c2 = Config.to();
        }

        BUFFER.clear();
        for (int i = 0; i < SIZE * SIZE; i++) {
            float x = (i % SIZE) / (float) SIZE;
            float y = (i / SIZE) / (float) SIZE;
            float mix = 0.5f + 0.5f * (float) Math.sin((x + y) * 6.283 + time * 1.4);
            int col = Geo.lerp(c1, c2, mix);
            float lum = NOISE[i] * intensity;
            int r = Math.min(255, Math.round(((col >> 16) & 255) * lum));
            int g = Math.min(255, Math.round(((col >> 8) & 255) * lum));
            int b = Math.min(255, Math.round((col & 255) * lum));
            BUFFER.put((byte) r).put((byte) g).put((byte) b).put((byte) 255);
        }
        BUFFER.flip();

        Minecraft mc = Minecraft.getInstance();
        try (GlState ignored = new GlState()) {
            uploadTo(mc, GLINT_ITEM);
            uploadTo(mc, GLINT_ARMOR);
        } catch (Throwable ignored) {}
    }

    private static void uploadTo(Minecraft mc, Identifier id) {
        AbstractTexture tex = mc.getTextureManager().getTexture(id);
        if (tex != null && tex.getTexture() instanceof GlTexture gl) {
            BUFFER.rewind();
            glBindTexture(GL_TEXTURE_2D, gl.glId());
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, SIZE, SIZE, 0, GL_RGBA, GL_UNSIGNED_BYTE, BUFFER);
        }
    }
}
