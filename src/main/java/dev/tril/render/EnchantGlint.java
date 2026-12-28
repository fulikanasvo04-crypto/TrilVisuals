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
 * Renders a smooth holographic GLSL energy wave enchantment glint directly onto
 * the item & armor glint textures via an offscreen FBO (zero per-pixel CPU loop),
 * and cleanly restores vanilla textures when toggled off.
 */
public final class EnchantGlint {
    private static final Identifier GLINT_ITEM = Identifier.withDefaultNamespace("textures/misc/enchanted_glint_item.png");
    private static final Identifier GLINT_ARMOR = Identifier.withDefaultNamespace("textures/misc/enchanted_glint_armor.png");
    private static final int SIZE = 128;

    private static final String VERTEX = """
            #version 330 core
            out vec2 uv;
            void main() {
                uv = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);
                gl_Position = vec4(uv * 2.0 - 1.0, 0.0, 1.0);
            }
            """;

    private static final String FRAGMENT = """
            #version 330 core
            in vec2 uv;
            out vec4 color;
            uniform float time;
            uniform float intensity;
            uniform vec3 colA;
            uniform vec3 colB;
            uniform float mode;
            void main() {
                // Seamless tiled coordinates so glint scrolls cleanly on items and armor
                vec2 p = uv * 6.2831853;
                float flow1 = sin(p.x * 2.0 + p.y * 1.0 + time * 1.35);
                float flow2 = sin(p.x * 3.0 - p.y * 2.0 - time * 0.95) * 0.55;
                float flow3 = cos(p.x * 1.0 + p.y * 4.0 + time * 1.80) * 0.35;
                float wave = clamp((flow1 + flow2 + flow3) * 0.34 + 0.48, 0.0, 1.0);

                // Crisp holographic sheen bands
                float bandA = pow(max(0.0, sin((p.x + p.y) * 1.0 + time * 1.7)), 4.0);
                float bandB = pow(max(0.0, sin((p.x * 2.0 - p.y) * 1.0 - time * 1.25)), 6.0);
                float energy = pow(wave, 1.9) * 0.72 + bandA * 0.52 + bandB * 0.38;

                float grad = 0.5 + 0.5 * sin(p.x + p.y + time * 1.2);
                vec3 base = mix(colA, colB, grad);
                if (mode > 0.5 && mode < 1.5) {
                    // Extra iridescent shift in chroma mode
                    float h = fract(uv.x + uv.y * 0.5 + time * 0.16);
                    vec3 prism = clamp(abs(fract(h + vec3(0.0, 0.6667, 0.3333)) * 6.0 - 3.0) - 1.0, 0.0, 1.0);
                    base = mix(base, prism, 0.55);
                }
                vec3 lit = base * energy * intensity + vec3(1.0) * (bandB * 0.22 * intensity);
                color = vec4(clamp(lit, 0.0, 1.0), 1.0);
            }
            """;

    private static int program, vao, fbo;
    private static int uTime = -1, uIntensity = -1, uColA = -1, uColB = -1, uMode = -1;
    private static boolean failed, wasCustom;
    private static long lastFrame;
    private static ByteBuffer vanillaItem, vanillaArmor;
    private static int vanillaItemW, vanillaItemH, vanillaArmorW, vanillaArmorH;

    private EnchantGlint() {}

    public static void update() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        if (!Modules.CUSTOM_ENCHANT.enabled) {
            if (wasCustom) {
                restoreVanilla(mc);
                wasCustom = false;
            }
            return;
        }
        if (failed) return;

        long now = System.currentTimeMillis();
        if (now - lastFrame < 16) return;
        lastFrame = now;

        var m = Modules.CUSTOM_ENCHANT;
        int mode = m.getInt("color", 0);
        float intensity = Math.clamp(m.getFloat("intensity", 120f) / 100f, 0.15f, 2.5f);
        double speed = m.getFloat("speed", 1.2f);
        float time = (float) (((now % 1_000_000L) / 1000.0) * speed);

        int c1, c2;
        if (mode == 1) {
            c1 = 0xFF000000 | java.awt.Color.HSBtoRGB((float) ((time * 0.22) % 1.0), 0.85f, 1f);
            c2 = 0xFF000000 | java.awt.Color.HSBtoRGB((float) ((time * 0.22 + 0.34) % 1.0), 0.85f, 1f);
        } else if (mode == 2) {
            int custom = Geo.rgb(m.getFloat("r", 255), m.getFloat("g", 100), m.getFloat("b", 40));
            c1 = custom;
            c2 = Geo.lerp(custom, 0xFFFFFFFF, 0.38f);
        } else {
            c1 = Config.from();
            c2 = Config.to();
        }

        try (GlState ignored = new GlState()) {
            if (program == 0) init();
            if (vanillaItem == null) vanillaItem = backupTexture(mc, GLINT_ITEM, true);
            if (vanillaArmor == null) vanillaArmor = backupTexture(mc, GLINT_ARMOR, false);

            renderToTexture(mc, GLINT_ITEM, time, intensity, c1, c2, mode);
            renderToTexture(mc, GLINT_ARMOR, time * 0.85f, intensity, c1, c2, mode);
            wasCustom = true;
        } catch (Throwable t) {
            failed = true;
            t.printStackTrace();
        }
    }

    private static void renderToTexture(Minecraft mc, Identifier id, float time, float intensity, int c1, int c2, int mode) {
        AbstractTexture tex = mc.getTextureManager().getTexture(id);
        if (tex == null || !(tex.getTexture() instanceof GlTexture gl)) return;

        int glId = gl.glId();
        glBindTexture(GL_TEXTURE_2D, glId);
        int w = glGetTexLevelParameteri(GL_TEXTURE_2D, 0, GL_TEXTURE_WIDTH);
        int h = glGetTexLevelParameteri(GL_TEXTURE_2D, 0, GL_TEXTURE_HEIGHT);
        if (w <= 0 || h <= 0) {
            w = SIZE;
            h = SIZE;
        }

        glBindFramebuffer(GL_FRAMEBUFFER, fbo);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, glId, 0);
        if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, 0, 0);
            return;
        }

        glViewport(0, 0, w, h);
        glDisable(GL_DEPTH_TEST);
        glDisable(GL_CULL_FACE);
        glDisable(GL_SCISSOR_TEST);
        glDisable(GL_BLEND);
        glColorMask(true, true, true, true);

        glUseProgram(program);
        glBindVertexArray(vao);
        glUniform1f(uTime, time);
        glUniform1f(uIntensity, intensity);
        glUniform3f(uColA, ((c1 >> 16) & 255) / 255f, ((c1 >> 8) & 255) / 255f, (c1 & 255) / 255f);
        glUniform3f(uColB, ((c2 >> 16) & 255) / 255f, ((c2 >> 8) & 255) / 255f, (c2 & 255) / 255f);
        glUniform1f(uMode, mode);
        glDrawArrays(GL_TRIANGLES, 0, 3);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, 0, 0);
    }

    private static ByteBuffer backupTexture(Minecraft mc, Identifier id, boolean isItem) {
        AbstractTexture tex = mc.getTextureManager().getTexture(id);
        if (tex == null || !(tex.getTexture() instanceof GlTexture gl)) return null;
        glBindTexture(GL_TEXTURE_2D, gl.glId());
        int w = glGetTexLevelParameteri(GL_TEXTURE_2D, 0, GL_TEXTURE_WIDTH);
        int h = glGetTexLevelParameteri(GL_TEXTURE_2D, 0, GL_TEXTURE_HEIGHT);
        if (w <= 0 || h <= 0 || w > 512 || h > 512) return null;
        ByteBuffer buf = BufferUtils.createByteBuffer(w * h * 4);
        glGetTexImage(GL_TEXTURE_2D, 0, GL_RGBA, GL_UNSIGNED_BYTE, buf);
        buf.rewind();
        if (isItem) { vanillaItemW = w; vanillaItemH = h; }
        else { vanillaArmorW = w; vanillaArmorH = h; }
        return buf;
    }

    private static void restoreVanilla(Minecraft mc) {
        try (GlState ignored = new GlState()) {
            uploadBackup(mc, GLINT_ITEM, vanillaItem, vanillaItemW, vanillaItemH);
            uploadBackup(mc, GLINT_ARMOR, vanillaArmor, vanillaArmorW, vanillaArmorH);
        } catch (Throwable ignored) {}
    }

    private static void uploadBackup(Minecraft mc, Identifier id, ByteBuffer buf, int w, int h) {
        if (buf == null || w <= 0 || h <= 0) return;
        AbstractTexture tex = mc.getTextureManager().getTexture(id);
        if (tex == null || !(tex.getTexture() instanceof GlTexture gl)) return;
        buf.rewind();
        glBindTexture(GL_TEXTURE_2D, gl.glId());
        glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, w, h, GL_RGBA, GL_UNSIGNED_BYTE, buf);
    }

    private static void init() {
        int vs = compile(GL_VERTEX_SHADER, VERTEX);
        int fs = compile(GL_FRAGMENT_SHADER, FRAGMENT);
        int id = glCreateProgram();
        glAttachShader(id, vs);
        glAttachShader(id, fs);
        glLinkProgram(id);
        if (glGetProgrami(id, GL_LINK_STATUS) == GL_FALSE) {
            String log = glGetProgramInfoLog(id);
            glDeleteShader(vs);
            glDeleteShader(fs);
            glDeleteProgram(id);
            throw new IllegalStateException("EnchantGlint link failed: " + log);
        }
        glDeleteShader(vs);
        glDeleteShader(fs);
        uTime = glGetUniformLocation(id, "time");
        uIntensity = glGetUniformLocation(id, "intensity");
        uColA = glGetUniformLocation(id, "colA");
        uColB = glGetUniformLocation(id, "colB");
        uMode = glGetUniformLocation(id, "mode");
        vao = glGenVertexArrays();
        fbo = glGenFramebuffers();
        program = id;
    }

    private static int compile(int type, String src) {
        int s = glCreateShader(type);
        glShaderSource(s, src);
        glCompileShader(s);
        if (glGetShaderi(s, GL_COMPILE_STATUS) == GL_FALSE) {
            String log = glGetShaderInfoLog(s);
            glDeleteShader(s);
            throw new IllegalStateException("EnchantGlint compile failed: " + log);
        }
        return s;
    }
}
