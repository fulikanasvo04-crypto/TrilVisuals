package dev.tril.render;

import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.tril.modules.Modules;
import net.minecraft.client.Minecraft;

import static org.lwjgl.opengl.GL33C.*;

/** Subtle GLSL horizon atmospheric haze pass for CustomWorld. */
public final class WorldShader {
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
            uniform vec3 hazeColor;
            uniform float density;
            uniform float time;
            void main() {
                float d = texture(depthTex, uv).r;
                float farFactor = smoothstep(0.92, 0.9995, d);
                float horizon = exp(-abs(uv.y - 0.50) * 5.2);
                float shimmer = 0.85 + 0.15 * sin(uv.x * 6.0 + time * 0.45);
                float a = farFactor * horizon * density * shimmer;
                if (a < 0.004) discard;
                color = vec4(hazeColor, clamp(a, 0.0, 0.55));
            }
            """;
    private static int program, vao, fbo, sampler;
    private static boolean failed;

    private WorldShader() {}

    public static void apply() {
        if (failed || !Modules.CUSTOM_WORLD.enabled || !Modules.CUSTOM_WORLD.getBool("haze", true)) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        RenderTarget main = mc.gameRenderer.mainRenderTarget();
        if (!(main.getDepthTexture() instanceof GlTexture depth) || !(main.getColorTexture() instanceof GlTexture target)) return;

        try (GlState ignored = new GlState()) {
            if (program == 0) init();
            int c = SkyDome.horizon();
            float time = (System.currentTimeMillis() % 1_000_000L) / 1000f;
            float dens = Modules.CUSTOM_WORLD.getFloat("fogDensity", 42f) / 100f * 0.48f;

            glBindFramebuffer(GL_FRAMEBUFFER, fbo);
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, target.glId(), 0);
            glViewport(0, 0, main.width, main.height);
            glDisable(GL_DEPTH_TEST);
            glDisable(GL_CULL_FACE);
            glDisable(GL_SCISSOR_TEST);
            glColorMask(true, true, true, true);
            glEnable(GL_BLEND);
            glBlendFuncSeparate(GL_SRC_ALPHA, GL_ONE, GL_ZERO, GL_ONE);

            glUseProgram(program);
            glBindVertexArray(vao);
            glBindTexture(GL_TEXTURE_2D, depth.glId());
            glBindSampler(0, sampler);
            glUniform1i(glGetUniformLocation(program, "depthTex"), 0);
            glUniform3f(glGetUniformLocation(program, "hazeColor"), ((c >> 16) & 255) / 255f, ((c >> 8) & 255) / 255f, (c & 255) / 255f);
            glUniform1f(glGetUniformLocation(program, "density"), dens);
            glUniform1f(glGetUniformLocation(program, "time"), time);
            glDrawArrays(GL_TRIANGLES, 0, 3);
        } catch (RuntimeException e) {
            failed = true;
            e.printStackTrace();
        }
    }

    private static void init() {
        int vs = glCreateShader(GL_VERTEX_SHADER);
        glShaderSource(vs, VERTEX);
        glCompileShader(vs);
        int fs = glCreateShader(GL_FRAGMENT_SHADER);
        glShaderSource(fs, FRAGMENT);
        glCompileShader(fs);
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
        program = id;
    }
}
