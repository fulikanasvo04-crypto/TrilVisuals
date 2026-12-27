package dev.tril.render;

import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.tril.config.Config;
import dev.tril.modules.Modules;
import net.minecraft.client.Minecraft;

import static org.lwjgl.opengl.GL33C.*;

/**
 * GLSL pass over the first-person hands. The depth buffer is cleared before the hands are drawn,
 * so afterwards every pixel with depth above 0 (reverse-Z) belongs to an arm or a held item.
 * OpenGL backend only.
 */
public final class HandShader {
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
            uniform sampler2D depthTex;
            uniform vec3 colorA, colorB;
            uniform vec2 texel;
            uniform float time, intensity;
            uniform int mode;

            float mask(vec2 p) { return step(0.000001, texture(depthTex, p).r); }

            vec3 hue(float h) { return clamp(abs(mod(h * 6.0 + vec3(0.0, 4.0, 2.0), 6.0) - 3.0) - 1.0, 0.0, 1.0); }

            void main() {
                float inside = mask(uv), around = 0.0;
                for (int i = 0; i < 12; i++) {
                    float a = float(i) * 0.5235988;
                    vec2 dir = vec2(cos(a), sin(a)) * texel;
                    around += mask(uv + dir * 3.0) + mask(uv + dir * 8.0);
                }
                around /= 24.0;
                if (inside < 0.5 && around <= 0.0) discard;

                float wave = 0.5 + 0.5 * sin((uv.x + uv.y) * 7.0 - time * 2.0);
                vec3 tint = mix(colorA, colorB, wave);
                if (mode == 1) tint = hue(fract((uv.x + uv.y) * 0.6 - time * 0.15));
                float pulse = mode == 2 ? 0.55 + 0.45 * sin(time * 3.0) : 1.0;

                float rim = inside > 0.5 ? 1.0 - around : around;
                float sheen = pow(0.5 + 0.5 * sin((uv.x - uv.y) * 28.0 + time * 2.5), 8.0);
                float alpha = inside > 0.5 ? 0.28 + 0.6 * rim + 0.22 * sheen : rim * 1.4;
                color = vec4(tint + sheen * 0.3 * inside, clamp(alpha * intensity * pulse, 0.0, 0.85));
            }
            """;

    private static int program, vao, fbo, sampler;
    private static boolean failed, ready;

    private static boolean wanted() {
        Minecraft mc = Minecraft.getInstance();
        return !failed && Modules.HAND_SHADERS.enabled && mc.player != null && mc.options.getCameraType().isFirstPerson();
    }

    /** Before the hand pass. */
    public static void prepare() {
        ready = false;
        if (!wanted()) return;
        RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        if (!(main.getDepthTexture() instanceof GlTexture) || !(main.getColorTexture() instanceof GlTexture)) return;
        RenderSystem.getDevice().createCommandEncoder().clearDepthTexture(main.getDepthTexture(), 0.0);
        ready = true;
    }

    /** After the level and hands, before any GUI, so inventory items are never tinted. */
    public static void apply() {
        if (!ready || !wanted()) return;
        ready = false;
        RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        if (!(main.getDepthTexture() instanceof GlTexture depth) || !(main.getColorTexture() instanceof GlTexture target)) return;
        try (GlState ignored = new GlState()) {
            if (program == 0) init();
            var m = Modules.HAND_SHADERS;
            int mode = m.get("mode").index();
            int a = Config.from(), b = Config.to();
            if (mode == 3) a = b = Geo.rgb(m.get("r").value, m.get("g").value, m.get("b").value);
            double time = (System.currentTimeMillis() % 1_000_000) / 1000.0 * m.get("speed").value;

            glBindFramebuffer(GL_FRAMEBUFFER, fbo);
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, target.glId(), 0);
            glViewport(0, 0, main.width, main.height);
            glDisable(GL_DEPTH_TEST);
            glDisable(GL_CULL_FACE);
            glDisable(GL_SCISSOR_TEST);
            glDisable(GL_STENCIL_TEST);
            glColorMask(true, true, true, true);
            glEnable(GL_BLEND);
            glBlendEquation(GL_FUNC_ADD);
            glBlendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ZERO, GL_ONE);
            glUseProgram(program);
            glBindVertexArray(vao);
            glBindTexture(GL_TEXTURE_2D, depth.glId());
            glBindSampler(0, sampler);
            uniform3("colorA", a);
            uniform3("colorB", b);
            glUniform1i(glGetUniformLocation(program, "depthTex"), 0);
            glUniform1i(glGetUniformLocation(program, "mode"), mode);
            glUniform2f(glGetUniformLocation(program, "texel"), 1f / main.width, 1f / main.height);
            glUniform1f(glGetUniformLocation(program, "time"), (float) time);
            glUniform1f(glGetUniformLocation(program, "intensity"), m.get("alpha").value / 100f);
            glDrawArrays(GL_TRIANGLES, 0, 3);
        } catch (RuntimeException e) {
            failed = true;
            e.printStackTrace();
        }
    }

    private static void uniform3(String name, int c) {
        glUniform3f(glGetUniformLocation(program, name), ((c >> 16) & 255) / 255f, ((c >> 8) & 255) / 255f, (c & 255) / 255f);
    }

    private static void init() {
        int vs = compile(GL_VERTEX_SHADER, VERTEX), fs = compile(GL_FRAGMENT_SHADER, FRAGMENT);
        int id = glCreateProgram();
        glAttachShader(id, vs);
        glAttachShader(id, fs);
        glLinkProgram(id);
        if (glGetProgrami(id, GL_LINK_STATUS) == GL_FALSE) throw new IllegalStateException(glGetProgramInfoLog(id));
        glDeleteShader(vs);
        glDeleteShader(fs);
        vao = glGenVertexArrays();
        fbo = glGenFramebuffers();
        sampler = glGenSamplers();
        glSamplerParameteri(sampler, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glSamplerParameteri(sampler, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        glSamplerParameteri(sampler, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glSamplerParameteri(sampler, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        program = id;
    }

    private static int compile(int type, String source) {
        int id = glCreateShader(type);
        glShaderSource(id, source);
        glCompileShader(id);
        if (glGetShaderi(id, GL_COMPILE_STATUS) == GL_FALSE) throw new IllegalStateException(glGetShaderInfoLog(id));
        return id;
    }
}
