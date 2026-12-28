package dev.tril.render;

import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.tril.modules.Modules;
import net.minecraft.client.Minecraft;

import static org.lwjgl.opengl.GL33C.*;

/** Subtle GLSL horizon atmospheric haze pass for CustomWorld with cached uniform locations. */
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
                float farFactor = smoothstep(0.90, 0.9992, d);
                float horizon = exp(-abs(uv.y - 0.50) * 4.8);
                float wisp = 0.80 + 0.20 * sin(uv.x * 5.2 + time * 0.35) * cos(uv.y * 4.0 - time * 0.22);
                float scatter = pow(max(0.0, 1.0 - abs(uv.x - 0.5) * 1.45), 2.0) * 0.25;
                float a = farFactor * horizon * density * (wisp + scatter);
                if (a < 0.004) discard;
                vec3 tinted = mix(hazeColor, vec3(1.0), scatter * 0.22);
                color = vec4(tinted, clamp(a, 0.0, 0.56));
            }
            """;
    private static int program, vao, fbo, sampler;
    private static int uDepthTex = -1, uHazeColor = -1, uDensity = -1, uTime = -1;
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
            float dens = Math.clamp(Modules.CUSTOM_WORLD.getFloat("fogDensity", 42f) / 100f * 0.50f, 0f, 0.65f);
            if (dens <= 0.005f) return;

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
            glActiveTexture(GL_TEXTURE0);
            glBindTexture(GL_TEXTURE_2D, depth.glId());
            glBindSampler(0, sampler);
            glUniform1i(uDepthTex, 0);
            glUniform3f(uHazeColor, ((c >> 16) & 255) / 255f, ((c >> 8) & 255) / 255f, (c & 255) / 255f);
            glUniform1f(uDensity, dens);
            glUniform1f(uTime, time);
            glDrawArrays(GL_TRIANGLES, 0, 3);
        } catch (RuntimeException e) {
            failed = true;
            e.printStackTrace();
        }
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
            throw new IllegalStateException("WorldShader link failed: " + log);
        }
        glDeleteShader(vs);
        glDeleteShader(fs);
        uDepthTex = glGetUniformLocation(id, "depthTex");
        uHazeColor = glGetUniformLocation(id, "hazeColor");
        uDensity = glGetUniformLocation(id, "density");
        uTime = glGetUniformLocation(id, "time");
        vao = glGenVertexArrays();
        fbo = glGenFramebuffers();
        sampler = glGenSamplers();
        glSamplerParameteri(sampler, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glSamplerParameteri(sampler, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        program = id;
    }

    private static int compile(int type, String src) {
        int s = glCreateShader(type);
        glShaderSource(s, src);
        glCompileShader(s);
        if (glGetShaderi(s, GL_COMPILE_STATUS) == GL_FALSE) {
            String log = glGetShaderInfoLog(s);
            glDeleteShader(s);
            throw new IllegalStateException("WorldShader compile failed: " + log);
        }
        return s;
    }
}
