package dev.tril.render;

import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.tril.config.Config;
import dev.tril.modules.Modules;
import net.minecraft.client.Minecraft;

import static org.lwjgl.opengl.GL33C.*;

/**
 * Enhanced GLSL optical shader pass over first-person hands & held items.
 * Modes: Theme, Chroma, Pulse, Neon Rim, Starlight, Custom, Aurora, Hologram.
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
            uniform float time, opacity, glow;
            uniform int mode;

            float mask(vec2 p) { return step(0.000001, texture(depthTex, p).r); }

            vec3 hue(float h) { return clamp(abs(mod(h * 6.0 + vec3(0.0, 4.0, 2.0), 6.0) - 3.0) - 1.0, 0.0, 1.0); }

            float hash(vec2 p) {
                return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123);
            }

            void main() {
                float inside = mask(uv), innerRing = 0.0, midRing = 0.0, wide = 0.0;
                for (int i = 0; i < 12; i++) {
                    float a = float(i) * 0.5235988;
                    vec2 dir = vec2(cos(a), sin(a)) * texel;
                    innerRing += mask(uv + dir * 2.2);
                    midRing += mask(uv + dir * 6.0);
                    wide += mask(uv + dir * 13.5);
                }
                innerRing /= 12.0;
                midRing /= 12.0;
                wide /= 12.0;
                if (inside < 0.5 && innerRing <= 0.0 && midRing <= 0.0 && wide <= 0.0) discard;

                float wave = 0.5 + 0.5 * sin((uv.x * 1.15 + uv.y) * 8.0 - time * 2.1);
                vec3 tint = mix(colorA, colorB, wave);
                if (mode == 1) tint = hue(fract((uv.x + uv.y) * 0.65 - time * 0.16)); // Chroma
                float pulse = mode == 2 ? (0.48 + 0.52 * sin(time * 3.4 - uv.y * 3.0)) : 1.0; // Travelling Pulse

                float rim = inside > 0.5 ? (1.0 - innerRing * 0.65 - midRing * 0.35) : (innerRing * 0.95 + midRing * 0.58 + wide * 0.34);
                float sheen = pow(0.5 + 0.5 * sin((uv.x - uv.y) * 24.0 + time * 2.8), 8.0);
                float sparkle = 0.0;

                if (mode == 4) { // Starlight (cross-glint sparkles)
                    vec2 grid = floor(uv * 54.0);
                    vec2 local = fract(uv * 54.0) - 0.5;
                    float h = hash(grid);
                    if (h > 0.89) {
                        float tw = 0.5 + 0.5 * sin(time * (3.0 + h * 4.5) + h * 62.8);
                        float crossStar = max(smoothstep(0.08, 0.0, abs(local.x)) * smoothstep(0.42, 0.0, abs(local.y)),
                                              smoothstep(0.08, 0.0, abs(local.y)) * smoothstep(0.42, 0.0, abs(local.x)));
                        sparkle = (smoothstep(0.22, 0.0, length(local)) + crossStar * 0.85) * tw * inside;
                    }
                    tint = mix(mix(colorA, colorB, 0.5 + 0.5 * sin(uv.y * 5.0 + time)), vec3(0.96, 0.98, 1.0), clamp(sparkle, 0.0, 1.0));
                } else if (mode == 6) { // Aurora flowing ribbons
                    float bandA = 0.5 + 0.5 * sin(uv.x * 7.5 + sin(uv.y * 5.0 - time * 1.4) * 1.8 - time * 1.2);
                    float bandB = 0.5 + 0.5 * cos(uv.y * 6.5 - time * 1.6 + uv.x * 3.0);
                    vec3 aur = mix(vec3(0.10, 0.98, 0.68), vec3(0.22, 0.72, 1.0), bandA);
                    tint = mix(aur, vec3(0.68, 0.34, 1.0), bandB * 0.65);
                } else if (mode == 7) { // Hologram scanlines + sweeping beam
                    float scan = 0.5 + 0.5 * sin(uv.y * 260.0 + time * 8.0);
                    float sweep = pow(0.5 + 0.5 * sin(uv.y * 6.0 - time * 2.5), 10.0);
                    tint = mix(colorA, vec3(0.65, 0.96, 1.0), 0.45 + 0.45 * sweep);
                    sheen = max(sheen, sweep * 0.85) * (0.65 + 0.35 * scan);
                }

                float alpha;
                vec3 outCol = tint + sheen * 0.36 * inside + vec3(1.0) * sparkle * 0.55;
                if (mode == 3) { // Razor-sharp Neon Rim
                    float edge = inside > 0.5 ? smoothstep(0.04, 0.52, 1.0 - innerRing) : (innerRing * 1.25 + midRing * 0.82 + wide * 0.45);
                    alpha = inside > 0.5 ? (0.06 + edge * 0.94 * (0.65 + glow * 0.65)) : edge * (0.68 + glow * 0.78);
                    outCol = mix(tint, vec3(1.0), edge * 0.55 * inside);
                } else if (mode == 7) { // Hologram alpha structure
                    float holoScan = 0.45 + 0.55 * step(0.32, fract(uv.y * 90.0 + time * 1.5));
                    alpha = inside > 0.5 ? ((0.18 + 0.55 * rim + 0.35 * sheen) * holoScan) : (rim * (0.85 + glow * 0.75));
                } else {
                    float body = inside > 0.5
                            ? (0.20 + 0.62 * rim * (0.55 + glow * 0.65) + 0.28 * sheen + sparkle * 0.75)
                            : (rim * (0.82 + glow * 0.85));
                    alpha = body;
                }
                color = vec4(outCol, clamp(alpha * opacity * pulse, 0.0, 0.92));
            }
            """;

    private static int program, vao, fbo, sampler;
    private static boolean failed, ready;

    private static boolean wanted() {
        Minecraft mc = Minecraft.getInstance();
        return !failed && Modules.HAND_SHADERS.enabled && mc.player != null && mc.options.getCameraType().isFirstPerson();
    }

    public static void prepare() {
        ready = false;
        if (!wanted()) return;
        RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        if (!(main.getDepthTexture() instanceof GlTexture) || !(main.getColorTexture() instanceof GlTexture)) return;
        RenderSystem.getDevice().createCommandEncoder().clearDepthTexture(main.getDepthTexture(), 0.0);
        ready = true;
    }

    public static void apply() {
        if (!ready || !wanted()) return;
        ready = false;
        RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        if (!(main.getDepthTexture() instanceof GlTexture depth) || !(main.getColorTexture() instanceof GlTexture target)) return;
        try (GlState ignored = new GlState()) {
            if (program == 0) init();
            var m = Modules.HAND_SHADERS;
            int mode = m.getInt("mode", 0);
            int a = Config.from(), b = Config.to();
            if (mode == 5) a = b = Geo.rgb(m.getFloat("r", 255), m.getFloat("g", 90), m.getFloat("b", 180));
            double time = (System.currentTimeMillis() % 1_000_000) / 1000.0 * m.getFloat("speed", 1.5f);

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
            glUniform1f(glGetUniformLocation(program, "opacity"), m.getFloat("alpha", 65f) / 100f);
            glUniform1f(glGetUniformLocation(program, "glow"), m.getFloat("glow", 85f) / 100f);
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
