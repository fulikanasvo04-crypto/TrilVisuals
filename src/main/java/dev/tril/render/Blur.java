package dev.tril.render;

import static org.lwjgl.opengl.GL33C.*;

/**
 * Separable Gaussian blur of the window at quarter resolution.
 * Renders once per frame into reusable FBOs (recreated only on window resize)
 * and reuses the blurred texture across every HUD card, TotemBar, TargetHUD, and ClickGUI.
 * Uses hardware bilinear tap pairing for mathematically identical blur with 9 fetches instead of 17
 * and zero per-pixel exp() calls.
 */
final class Blur {
    private static final String VERTEX = """
            #version 330 core
            out vec2 uv;
            void main() {
                uv = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);
                gl_Position = vec4(uv * 2.0 - 1.0, 0.0, 1.0);
            }""";
    private static final String FRAGMENT = """
            #version 330 core
            in vec2 uv;
            out vec4 color;
            uniform sampler2D tex;
            uniform vec2 dir;
            // Exact normalized bilinear pairs for exp(-(i*i)/32.0), i in [-8..8]
            const float W0 = 0.10315262;
            const float W1 = 0.19101081, O1 = 1.47657965;
            const float W2 = 0.14042891, O2 = 3.44552954;
            const float W3 = 0.08071546, O3 = 5.41489885;
            const float W4 = 0.03626851, O4 = 7.38491214;
            void main() {
                vec3 sum = texture(tex, uv).rgb * W0;
                vec2 d1 = dir * O1, d2 = dir * O2, d3 = dir * O3, d4 = dir * O4;
                sum += (texture(tex, uv + d1).rgb + texture(tex, uv - d1).rgb) * W1;
                sum += (texture(tex, uv + d2).rgb + texture(tex, uv - d2).rgb) * W2;
                sum += (texture(tex, uv + d3).rgb + texture(tex, uv - d3).rgb) * W3;
                sum += (texture(tex, uv + d4).rgb + texture(tex, uv - d4).rgb) * W4;
                color = vec4(sum, 1.0);
            }""";
    private final int program = glCreateProgram(), vao = glGenVertexArrays();
    private final int[] tex = new int[2], fbo = new int[2];
    private final int dir;
    int width, height;
    private int lastFrameId = -1;
    private int lastRounds = -1;

    Blur() {
        for (int[] s : new int[][]{{GL_VERTEX_SHADER, 0}, {GL_FRAGMENT_SHADER, 1}}) {
            int shader = glCreateShader(s[0]);
            glShaderSource(shader, s[1] == 0 ? VERTEX : FRAGMENT);
            glCompileShader(shader);
            if (glGetShaderi(shader, GL_COMPILE_STATUS) == GL_FALSE) throw new IllegalStateException(glGetShaderInfoLog(shader));
            glAttachShader(program, shader);
            glDeleteShader(shader);
        }
        glLinkProgram(program);
        if (glGetProgrami(program, GL_LINK_STATUS) == GL_FALSE) throw new IllegalStateException(glGetProgramInfoLog(program));
        dir = glGetUniformLocation(program, "dir");
        int texLoc = glGetUniformLocation(program, "tex");
        glUseProgram(program);
        glUniform1i(texLoc, 0); // texture unit 0 never changes
    }

    int texture() { return tex[0]; }

    /** Invalidates the per-frame cache when a new overlay frame begins. */
    void beginFrame(int frameId) {
        if (frameId != lastFrameId) lastRounds = -1;
    }

    /** Returns true only when the window size actually changed and FBOs were recreated. */
    boolean resize(int windowWidth, int windowHeight) {
        int w = Math.max(1, windowWidth / 4), h = Math.max(1, windowHeight / 4);
        if (w == width && h == height && tex[0] != 0) return false;
        width = w;
        height = h;
        lastRounds = -1;
        for (int i = 0; i < 2; i++) {
            if (tex[i] != 0) glDeleteTextures(tex[i]);
            if (fbo[i] != 0) glDeleteFramebuffers(fbo[i]);
            tex[i] = glGenTextures();
            glBindTexture(GL_TEXTURE_2D, tex[i]);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, w, h, 0, GL_RGBA, GL_UNSIGNED_BYTE, 0L);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
            fbo[i] = glGenFramebuffers();
            glBindFramebuffer(GL_FRAMEBUFFER, fbo[i]);
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, tex[i], 0);
        }
        return true;
    }

    /** Renders the blur once for the given frameId and reuses the FBO texture for every card. */
    void render(int windowWidth, int windowHeight, int rounds, int frameId) {
        if (rounds <= 0 || tex[0] == 0) return;
        if (frameId == lastFrameId && rounds <= lastRounds) return;
        lastFrameId = frameId;
        lastRounds = rounds;

        glDisable(GL_BLEND);
        glDisable(GL_DEPTH_TEST);
        glDisable(GL_CULL_FACE);
        glDisable(GL_SCISSOR_TEST);
        glDisable(GL_STENCIL_TEST);
        glColorMask(true, true, true, true);
        glBindFramebuffer(GL_READ_FRAMEBUFFER, 0);
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, fbo[0]);
        glBlitFramebuffer(0, 0, windowWidth, windowHeight, 0, 0, width, height, GL_COLOR_BUFFER_BIT, GL_LINEAR);
        glUseProgram(program);
        glBindVertexArray(vao);
        glActiveTexture(GL_TEXTURE0);
        glViewport(0, 0, width, height);
        float invW = 1f / width, invH = 1f / height;
        int totalPasses = rounds * 2; // even, so result always lands in tex[0]
        for (int pass = 0; pass < totalPasses; pass++) {
            int source = pass & 1;
            glBindFramebuffer(GL_FRAMEBUFFER, fbo[1 - source]);
            glBindTexture(GL_TEXTURE_2D, tex[source]);
            if (source == 0) glUniform2f(dir, invW, 0f);
            else glUniform2f(dir, 0f, invH);
            glDrawArrays(GL_TRIANGLES, 0, 3);
        }
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        glViewport(0, 0, windowWidth, windowHeight);
    }
}
