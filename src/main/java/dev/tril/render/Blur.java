package dev.tril.render;

import static org.lwjgl.opengl.GL33C.*;

/** Two-pass Gaussian blur of the window at quarter resolution. */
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
            void main() {
                vec3 sum = vec3(0.0);
                float total = 0.0;
                for (int i = -8; i <= 8; i++) {
                    float w = exp(-float(i * i) / 32.0);
                    sum += texture(tex, uv + dir * float(i)).rgb * w;
                    total += w;
                }
                color = vec4(sum / total, 1.0);
            }""";
    private final int program = glCreateProgram(), vao = glGenVertexArrays();
    private final int[] tex = new int[2], fbo = new int[2];
    private final int dir;
    int width, height;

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
    }

    int texture() { return tex[0]; }

    /** Returns true when the textures were recreated. */
    boolean resize(int windowWidth, int windowHeight) {
        int w = Math.max(1, windowWidth / 4), h = Math.max(1, windowHeight / 4);
        if (w == width && h == height) return false;
        width = w;
        height = h;
        for (int i = 0; i < 2; i++) {
            if (tex[i] != 0) { glDeleteTextures(tex[i]); glDeleteFramebuffers(fbo[i]); }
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

    void render(int windowWidth, int windowHeight, int rounds) {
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
        glViewport(0, 0, width, height);
        for (int pass = 0; pass < rounds * 2; pass++) { // even, so the result ends up in tex[0]
            int source = pass % 2;
            glBindFramebuffer(GL_FRAMEBUFFER, fbo[1 - source]);
            glBindTexture(GL_TEXTURE_2D, tex[source]);
            glUniform2f(dir, source == 0 ? 1f / width : 0, source == 1 ? 1f / height : 0);
            glDrawArrays(GL_TRIANGLES, 0, 3);
        }
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        glViewport(0, 0, windowWidth, windowHeight);
    }
}
