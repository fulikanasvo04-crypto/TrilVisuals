package dev.tril.render;

import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.tril.config.Config;
import dev.tril.modules.Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static org.lwjgl.opengl.GL33C.*;

/**
 * Enhanced GLSL optical shader pass over first-person hands & held items.
 * Preserves all original modes (0..7): Theme, Chroma, Pulse, Neon Rim, Starlight, Custom, Aurora, Hologram.
 * Adds modes (8..12): Nothing, Fill, Shader, Mirror, Shader + Mirror.
 * Supports Auto Theme color (from ThemePicker/Config), Auto Item color, Glow toggle, Outline toggle & width.
 */
public final class HandShader {
    private static final int MODE_NOTHING = 8;
    private static final int MODE_FILL = 9;
    private static final int MODE_SHADER = 10;
    private static final int MODE_MIRROR = 11;
    private static final int MODE_SHADER_MIRROR = 12;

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
            uniform sampler2D colorTex;
            uniform vec3 colorA, colorB;
            uniform vec2 texel;
            uniform float time, opacity, glow, outlineWidth;
            uniform int mode, glowOn, outlineOn;

            float mask(vec2 p) { return step(0.000001, texture(depthTex, p).r); }

            vec3 hue(float h) { return clamp(abs(mod(h * 6.0 + vec3(0.0, 4.0, 2.0), 6.0) - 3.0) - 1.0, 0.0, 1.0); }

            float hash(vec2 p) {
                return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123);
            }

            vec3 sampleMirror(vec2 p, float t) {
                // Smooth chrome distortion + subtle chromatic dispersion across the reflected screen
                vec2 wave = vec2(
                    sin(p.y * 14.0 + t * 1.45) * 0.012 + cos(p.x * 11.0 - t * 0.9) * 0.006,
                    cos(p.x * 12.0 + t * 1.25) * 0.010 + sin(p.y * 15.0 - t * 1.1) * 0.005
                );
                vec2 reflUv = clamp(vec2(1.0 - p.x, p.y) + wave, vec2(0.002), vec2(0.998));
                vec2 disp = vec2(texel.x * 4.5, texel.y * 2.0);
                float r = texture(colorTex, clamp(reflUv + disp, vec2(0.002), vec2(0.998))).r;
                float g = texture(colorTex, reflUv).g;
                float b = texture(colorTex, clamp(reflUv - disp, vec2(0.002), vec2(0.998))).b;
                vec3 refl = vec3(r, g, b);
                // Boost glossy contrast slightly so the mirror reads like polished liquid glass
                return clamp(pow(max(refl, vec3(0.0)), vec3(0.92)) * 1.14 + vec3(0.05), 0.0, 1.0);
            }

            const vec2 DIRS[12] = vec2[12](
                vec2(1.0, 0.0), vec2(0.8660254, 0.5), vec2(0.5, 0.8660254),
                vec2(0.0, 1.0), vec2(-0.5, 0.8660254), vec2(-0.8660254, 0.5),
                vec2(-1.0, 0.0), vec2(-0.8660254, -0.5), vec2(-0.5, -0.8660254),
                vec2(0.0, -1.0), vec2(0.5, -0.8660254), vec2(0.8660254, -0.5)
            );

            void main() {
                float inside = mask(uv);
                if (inside < 0.5 && glowOn == 0 && outlineOn == 0) discard;
                float innerRing = 0.0, midRing = 0.0, wide = 0.0, strokeRing = 0.0;
                float ow = max(1.0, outlineWidth);
                for (int i = 0; i < 12; i++) {
                    vec2 dir = DIRS[i] * texel;
                    innerRing += mask(uv + dir * 2.2);
                    if (glowOn == 1) {
                        midRing += mask(uv + dir * 6.0);
                        wide += mask(uv + dir * 13.5);
                    }
                    if (outlineOn == 1) {
                        strokeRing += mask(uv + dir * ow);
                    }
                }
                innerRing *= 0.083333336;
                midRing *= 0.083333336;
                wide *= 0.083333336;
                strokeRing *= 0.083333336;

                float outerGlowMask = (glowOn == 1) ? (innerRing * 0.95 + midRing * 0.58 + wide * 0.34) : 0.0;
                float contourEdge = (outlineOn == 1)
                        ? (inside < 0.5 ? smoothstep(0.02, 0.32, strokeRing) : smoothstep(0.02, 0.45, 1.0 - innerRing) * 0.55)
                        : 0.0;

                if (inside < 0.5 && outerGlowMask <= 0.001 && contourEdge <= 0.001) discard;

                float wave = 0.5 + 0.5 * sin((uv.x * 1.15 + uv.y) * 8.0 - time * 2.1);
                vec3 tint = mix(colorA, colorB, wave);
                if (mode == 1) tint = hue(fract((uv.x + uv.y) * 0.65 - time * 0.16)); // Chroma
                float pulse = mode == 2 ? (0.48 + 0.52 * sin(time * 3.4 - uv.y * 3.0)) : 1.0; // Travelling Pulse

                float rim = inside > 0.5 ? (1.0 - innerRing * 0.65 - midRing * 0.35) : outerGlowMask;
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

                float alpha = 0.0;
                vec3 outCol = tint + sheen * 0.36 * inside + vec3(1.0) * sparkle * 0.55;

                if (mode == 8) {
                    // Nothing: keep original hand/item intact; only render optional Glow / Outline
                    alpha = 0.0;
                    outCol = tint;
                } else if (mode == 9) {
                    // Fill: clean smooth tinted translucent fill over the hand & item
                    float fillRim = inside > 0.5 ? smoothstep(0.05, 0.85, 1.0 - innerRing) : 0.0;
                    outCol = mix(colorA, colorB, 0.35 + 0.65 * uv.y) + vec3(0.18) * fillRim;
                    alpha = inside > 0.5 ? (0.72 + 0.22 * fillRim) : 0.0;
                } else if (mode == 10) {
                    // Shader: smooth flowing liquid energy gradient waves
                    float w1 = 0.5 + 0.5 * sin((uv.x * 5.0 + uv.y * 3.5) - time * 2.2);
                    float w2 = 0.5 + 0.5 * cos((uv.x * 3.2 - uv.y * 6.0) + time * 1.7 + w1 * 2.0);
                    float crest = pow(w1 * w2, 1.7);
                    outCol = mix(colorA, colorB, w1);
                    outCol = mix(outCol, vec3(1.0), crest * 0.55 + sheen * 0.25);
                    alpha = inside > 0.5 ? (0.58 + 0.32 * crest + 0.20 * rim) : 0.0;
                } else if (mode == 11) {
                    // Mirror: real screen-space chrome reflection with Fresnel edge highlight
                    vec3 mirror = sampleMirror(uv, time);
                    float fresnel = inside > 0.5 ? smoothstep(0.02, 0.8, 1.0 - innerRing) : 0.0;
                    outCol = mix(mirror, mix(tint, vec3(1.0), 0.45), fresnel * 0.55) + sheen * 0.28 * inside;
                    alpha = inside > 0.5 ? (0.76 + 0.18 * fresnel) : 0.0;
                } else if (mode == 12) {
                    // Shader + Mirror: liquid energy waves blended over real screen-space reflection
                    vec3 mirror = sampleMirror(uv, time);
                    float w1 = 0.5 + 0.5 * sin((uv.x * 5.5 + uv.y * 3.8) - time * 2.3);
                    float w2 = 0.5 + 0.5 * cos((uv.x * 3.4 - uv.y * 5.8) + time * 1.8 + w1 * 2.1);
                    float crest = pow(w1 * w2, 1.6);
                    vec3 energy = mix(colorA, colorB, w1);
                    outCol = mix(mirror * 0.92, energy, 0.46 + 0.24 * crest) + vec3(1.0) * (crest * 0.38 + sheen * 0.24) * inside;
                    alpha = inside > 0.5 ? (0.78 + 0.16 * crest) : 0.0;
                } else if (mode == 3) { // Razor-sharp Neon Rim
                    float edge = inside > 0.5 ? smoothstep(0.04, 0.52, 1.0 - innerRing) : outerGlowMask;
                    alpha = inside > 0.5 ? (0.06 + edge * 0.94 * (0.65 + glow * 0.65)) : 0.0;
                    outCol = mix(tint, vec3(1.0), edge * 0.55 * inside);
                } else if (mode == 7) { // Hologram alpha structure
                    float holoScan = 0.45 + 0.55 * step(0.32, fract(uv.y * 90.0 + time * 1.5));
                    alpha = inside > 0.5 ? ((0.18 + 0.55 * rim + 0.35 * sheen) * holoScan) : 0.0;
                } else {
                    alpha = inside > 0.5
                            ? (0.20 + 0.62 * rim * (0.55 + glow * 0.65) + 0.28 * sheen + sparkle * 0.75)
                            : 0.0;
                }

                // Scale body alpha by user Opacity & travelling Pulse
                float finalAlpha = alpha * opacity * pulse;
                vec3 finalCol = outCol;

                // Additive soft outer Glow pass controlled by the "Глов" toggle
                if (glowOn == 1 && inside < 0.5 && outerGlowMask > 0.001) {
                    float glowAlpha = outerGlowMask * (0.58 + glow * 0.72) * opacity * pulse;
                    if (glowAlpha > finalAlpha) {
                        finalCol = tint;
                        finalAlpha = glowAlpha;
                    }
                }

                // Crisp configurable contour pass controlled by "Обводка" & "Толщина обводки"
                if (outlineOn == 1 && contourEdge > 0.001) {
                    vec3 strokeCol = mix(tint, vec3(1.0), 0.26);
                    float strokeA = clamp(contourEdge * 0.96, 0.0, 1.0);
                    finalCol = mix(finalCol, strokeCol, strokeA);
                    finalAlpha = max(finalAlpha, strokeA);
                }

                if (finalAlpha <= 0.004) discard;
                color = vec4(clamp(finalCol, 0.0, 1.0), clamp(finalAlpha, 0.0, 0.96));
            }
            """;

    private static int program, vao, fbo, sampler, mirrorTex, mirrorFbo, mirrorSampler, mirrorW, mirrorH;
    private static int locDepthTex, locColorTex, locColorA, locColorB, locTexel, locTime, locOpacity, locGlow, locOutlineWidth;
    private static int locMode, locGlowOn, locOutlineOn;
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
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.gameRenderer.mainRenderTarget();
        if (!(main.getDepthTexture() instanceof GlTexture depth) || !(main.getColorTexture() instanceof GlTexture target)) return;

        var m = Modules.HAND_SHADERS;
        int mode = m.getInt("mode", 0);
        boolean glowOn = m.getBool("glowEnabled", true);
        boolean outlineOn = m.getBool("outline", false);
        // Fast skip: Nothing mode with both Glow and Outline disabled needs zero GPU work
        if (mode == MODE_NOTHING && !glowOn && !outlineOn) return;

        try (GlState ignored = GlState.acquire()) {
            if (program == 0) init();

            boolean autoTheme = m.getBool("autoTheme", true);
            boolean autoItem = m.getBool("autoItem", false);
            int[] cols = resolveColors(mc, mode, autoTheme, autoItem, m.getFloat("r", 255), m.getFloat("g", 90), m.getFloat("b", 180));
            int a = cols[0], b = cols[1];

            boolean needsMirror = mode == MODE_MIRROR || mode == MODE_SHADER_MIRROR;
            if (needsMirror) {
                copyMirrorSource(target.glId(), main.width, main.height);
            }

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

            glActiveTexture(GL_TEXTURE0);
            glBindTexture(GL_TEXTURE_2D, depth.glId());
            glBindSampler(0, sampler);
            glUniform1i(locDepthTex, 0);

            if (needsMirror && mirrorTex != 0) {
                glActiveTexture(GL_TEXTURE1);
                glBindTexture(GL_TEXTURE_2D, mirrorTex);
                glBindSampler(1, mirrorSampler);
                glUniform1i(locColorTex, 1);
            } else {
                glUniform1i(locColorTex, 0);
            }

            glUniform3f(locColorA, ((a >> 16) & 255) / 255f, ((a >> 8) & 255) / 255f, (a & 255) / 255f);
            glUniform3f(locColorB, ((b >> 16) & 255) / 255f, ((b >> 8) & 255) / 255f, (b & 255) / 255f);
            glUniform1i(locMode, mode);
            glUniform1i(locGlowOn, glowOn ? 1 : 0);
            glUniform1i(locOutlineOn, outlineOn ? 1 : 0);
            glUniform1f(locOutlineWidth, Math.clamp(m.getFloat("outlineWidth", 2.0f), 1.0f, 5.0f));
            glUniform2f(locTexel, 1f / main.width, 1f / main.height);
            glUniform1f(locTime, (float) time);
            glUniform1f(locOpacity, m.getFloat("alpha", 65f) / 100f);
            glUniform1f(locGlow, m.getFloat("glow", 85f) / 100f);
            glDrawArrays(GL_TRIANGLES, 0, 3);

            if (needsMirror) {
                glActiveTexture(GL_TEXTURE1);
                glBindTexture(GL_TEXTURE_2D, 0);
                glBindSampler(1, 0);
                glActiveTexture(GL_TEXTURE0);
            }
        } catch (RuntimeException e) {
            failed = true;
            e.printStackTrace();
        }
    }

    private static void copyMirrorSource(int srcColorTexId, int w, int h) {
        if (w <= 0 || h <= 0) return;
        if (mirrorTex == 0 || w != mirrorW || h != mirrorH) {
            if (mirrorTex != 0) glDeleteTextures(mirrorTex);
            if (mirrorFbo != 0) glDeleteFramebuffers(mirrorFbo);
            mirrorW = w;
            mirrorH = h;
            mirrorTex = glGenTextures();
            glBindTexture(GL_TEXTURE_2D, mirrorTex);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, w, h, 0, GL_RGBA, GL_UNSIGNED_BYTE, 0L);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
            mirrorFbo = glGenFramebuffers();
            glBindFramebuffer(GL_FRAMEBUFFER, mirrorFbo);
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, mirrorTex, 0);
        }
        glBindFramebuffer(GL_READ_FRAMEBUFFER, fbo);
        glFramebufferTexture2D(GL_READ_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, srcColorTexId, 0);
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, mirrorFbo);
        glDisable(GL_SCISSOR_TEST);
        glBlitFramebuffer(0, 0, w, h, 0, 0, w, h, GL_COLOR_BUFFER_BIT, GL_LINEAR);
    }

    private static final int[] COLOR_PAIR = new int[2];
    private static net.minecraft.world.item.Item cachedItem;
    private static int cachedDynHash, cachedItemColor;

    /** Resolves shader color pair from ThemePicker/Config, held item color, or custom RGB sliders (zero alloc). */
    private static int[] resolveColors(Minecraft mc, int mode, boolean autoTheme, boolean autoItem, float r, float g, float b) {
        if (mode == 5) {
            int custom = Geo.rgb(r, g, b);
            COLOR_PAIR[0] = custom;
            COLOR_PAIR[1] = custom;
            return COLOR_PAIR;
        }
        int c1, c2;
        if (autoItem && mc.player != null) {
            ItemStack main = mc.player.getMainHandItem();
            ItemStack held = !main.isEmpty() ? main : mc.player.getOffhandItem();
            int itemCol = itemColorCached(held);
            if (itemCol != 0) {
                COLOR_PAIR[0] = itemCol;
                COLOR_PAIR[1] = autoTheme ? Config.to() : Geo.lerp(itemCol, 0xFFFFFFFF, 0.42f);
                return COLOR_PAIR;
            }
        }
        if (autoTheme) {
            c1 = Config.from();
            c2 = Config.to();
        } else {
            c1 = Geo.rgb(r, g, b);
            c2 = Geo.lerp(c1, 0xFFFFFFFF, 0.35f);
        }
        COLOR_PAIR[0] = c1;
        COLOR_PAIR[1] = c2;
        return COLOR_PAIR;
    }

    private static int itemColorCached(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;
        var item = stack.getItem();
        var dyed = stack.get(DataComponents.DYED_COLOR);
        var potion = stack.get(DataComponents.POTION_CONTENTS);
        int dyn = (dyed != null ? dyed.rgb() * 31 : 0) ^ (potion != null ? potion.getColor() * 17 : 0);
        if (item == cachedItem && dyn == cachedDynHash) return cachedItemColor;
        cachedItem = item;
        cachedDynHash = dyn;
        cachedItemColor = itemColor(stack);
        return cachedItemColor;
    }

    /** Returns an ARGB tint derived from the held item's color components, material, or type (0 if none). */
    private static int itemColor(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;

        // 1. Dyed items (leather armor, wolf armor, etc.)
        var dyed = stack.get(DataComponents.DYED_COLOR);
        if (dyed != null) return 0xFF000000 | (dyed.rgb() & 0xFFFFFF);

        // 2. Potions / tipped arrows
        var potion = stack.get(DataComponents.POTION_CONTENTS);
        if (potion != null) return 0xFF000000 | (potion.getColor() & 0xFFFFFF);

        // 3. Recognizable iconic PvP items & materials
        if (stack.is(Items.TOTEM_OF_UNDYING)) return 0xFFFFD84A;
        if (stack.is(Items.GOLDEN_APPLE) || stack.is(Items.ENCHANTED_GOLDEN_APPLE)) return 0xFFFFC242;
        if (stack.is(Items.ENDER_PEARL) || stack.is(Items.ENDER_EYE)) return 0xFF28E0B9;
        if (stack.is(Items.END_CRYSTAL)) return 0xFFE36BFF;
        if (stack.is(Items.CHORUS_FRUIT)) return 0xFFB066FF;
        if (stack.is(Items.OBSIDIAN) || stack.is(Items.CRYING_OBSIDIAN)) return 0xFF7B3EFF;
        if (stack.is(Items.SHIELD)) return 0xFF9FB4CC;
        if (stack.is(Items.MACE)) return 0xFF7CE8FF;
        if (stack.is(Items.TRIDENT)) return 0xFF39D9C8;
        if (stack.is(Items.BOW) || stack.is(Items.CROSSBOW)) return 0xFFC59B6D;
        if (stack.is(Items.FIREWORK_ROCKET)) return 0xFFFF5E7E;

        String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        if (path.contains("netherite")) return 0xFF8A7A8F;
        if (path.contains("diamond")) return 0xFF45E8F5;
        if (path.contains("emerald")) return 0xFF2CE87F;
        if (path.contains("gold")) return 0xFFFFCF4A;
        if (path.contains("amethyst")) return 0xFFB968FF;
        if (path.contains("copper")) return 0xFFEB8454;
        if (path.contains("iron") || path.contains("chainmail")) return 0xFFD2DCE8;
        if (path.contains("redstone")) return 0xFFFF3B4E;
        if (path.contains("lapis")) return 0xFF3B7BFF;
        if (path.contains("prismarine")) return 0xFF4CD6C8;
        if (path.contains("blaze") || path.contains("lava") || path.contains("fire")) return 0xFFFF7A2E;
        if (path.contains("sculk") || path.contains("echo")) return 0xFF1BB2C2;
        if (path.contains("red")) return 0xFFFF4B5C;
        if (path.contains("blue") || path.contains("cyan")) return 0xFF3DA9FF;
        if (path.contains("green") || path.contains("lime")) return 0xFF42E67C;
        if (path.contains("purple") || path.contains("magenta")) return 0xFFBA68FF;
        if (path.contains("pink")) return 0xFFFF78C4;
        if (path.contains("orange")) return 0xFFFF9640;
        if (path.contains("yellow")) return 0xFFFFE04A;
        if (path.contains("white")) return 0xFFF2F6FF;

        // 4. Rarity fallback so every non-empty item still adapts harmoniously
        return switch (stack.getRarity()) {
            case UNCOMMON -> 0xFFF2E86B;
            case RARE -> 0xFF5CE1FF;
            case EPIC -> 0xFFD278FF;
            default -> 0;
        };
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

        locDepthTex = glGetUniformLocation(id, "depthTex");
        locColorTex = glGetUniformLocation(id, "colorTex");
        locColorA = glGetUniformLocation(id, "colorA");
        locColorB = glGetUniformLocation(id, "colorB");
        locTexel = glGetUniformLocation(id, "texel");
        locTime = glGetUniformLocation(id, "time");
        locOpacity = glGetUniformLocation(id, "opacity");
        locGlow = glGetUniformLocation(id, "glow");
        locOutlineWidth = glGetUniformLocation(id, "outlineWidth");
        locMode = glGetUniformLocation(id, "mode");
        locGlowOn = glGetUniformLocation(id, "glowOn");
        locOutlineOn = glGetUniformLocation(id, "outlineOn");

        vao = glGenVertexArrays();
        fbo = glGenFramebuffers();
        sampler = glGenSamplers();
        glSamplerParameteri(sampler, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glSamplerParameteri(sampler, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        glSamplerParameteri(sampler, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glSamplerParameteri(sampler, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);

        mirrorSampler = glGenSamplers();
        glSamplerParameteri(mirrorSampler, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glSamplerParameteri(mirrorSampler, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glSamplerParameteri(mirrorSampler, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glSamplerParameteri(mirrorSampler, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);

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
