package dev.tril.render;

import static org.lwjgl.opengl.GL33C.*;

/** Saves and restores everything the overlay touches, so the game's cached GL state stays valid. */
final class GlState implements AutoCloseable {
    private static final int[] CAPS = {GL_BLEND, GL_DEPTH_TEST, GL_CULL_FACE, GL_STENCIL_TEST, GL_SCISSOR_TEST, GL_FRAMEBUFFER_SRGB};
    private static final int[] PIXEL = {GL_UNPACK_ALIGNMENT, GL_UNPACK_ROW_LENGTH, GL_UNPACK_SKIP_PIXELS, GL_UNPACK_SKIP_ROWS};
    private final boolean[] caps = new boolean[CAPS.length];
    private final int[] pixel = new int[PIXEL.length];
    private final int program = i(GL_CURRENT_PROGRAM), vao = i(GL_VERTEX_ARRAY_BINDING), vbo = i(GL_ARRAY_BUFFER_BINDING),
            ubo = i(GL_UNIFORM_BUFFER_BINDING), ubo0 = glGetIntegeri(GL_UNIFORM_BUFFER_BINDING, 0),
            uboStart = glGetIntegeri(GL_UNIFORM_BUFFER_START, 0), uboSize = glGetIntegeri(GL_UNIFORM_BUFFER_SIZE, 0),
            unpack = i(GL_PIXEL_UNPACK_BUFFER_BINDING), active = i(GL_ACTIVE_TEXTURE),
            readFbo = i(GL_READ_FRAMEBUFFER_BINDING), drawFbo = i(GL_DRAW_FRAMEBUFFER_BINDING),
            srcRgb = i(GL_BLEND_SRC_RGB), dstRgb = i(GL_BLEND_DST_RGB), srcA = i(GL_BLEND_SRC_ALPHA), dstA = i(GL_BLEND_DST_ALPHA),
            eqRgb = i(GL_BLEND_EQUATION_RGB), eqA = i(GL_BLEND_EQUATION_ALPHA), stencilMask = i(GL_STENCIL_WRITEMASK),
            stencilFunc = i(GL_STENCIL_FUNC), stencilRef = i(GL_STENCIL_REF), stencilValue = i(GL_STENCIL_VALUE_MASK),
            stencilFail = i(GL_STENCIL_FAIL), depthFail = i(GL_STENCIL_PASS_DEPTH_FAIL), depthPass = i(GL_STENCIL_PASS_DEPTH_PASS),
            frontFace = i(GL_FRONT_FACE), cullMode = i(GL_CULL_FACE_MODE);
    private final int texture, sampler;
    private final int[] viewport = new int[4], colorMask = new int[4];

    private static int i(int name) { return glGetInteger(name); }

    GlState() {
        for (int k = 0; k < CAPS.length; k++) caps[k] = glIsEnabled(CAPS[k]);
        for (int k = 0; k < PIXEL.length; k++) pixel[k] = i(PIXEL[k]);
        glGetIntegerv(GL_VIEWPORT, viewport);
        glGetIntegerv(GL_COLOR_WRITEMASK, colorMask);
        glActiveTexture(GL_TEXTURE0);
        texture = i(GL_TEXTURE_BINDING_2D);
        sampler = i(GL_SAMPLER_BINDING);
        glBindSampler(0, 0);
        glBindBuffer(GL_PIXEL_UNPACK_BUFFER, 0);
        glDisable(GL_FRAMEBUFFER_SRGB);
    }

    @Override
    public void close() {
        glUseProgram(program);
        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        if (ubo0 != 0 && uboSize > 0) glBindBufferRange(GL_UNIFORM_BUFFER, 0, ubo0, uboStart, uboSize);
        else glBindBufferBase(GL_UNIFORM_BUFFER, 0, ubo0);
        glBindBuffer(GL_UNIFORM_BUFFER, ubo);
        glBindBuffer(GL_PIXEL_UNPACK_BUFFER, unpack);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, texture);
        glBindSampler(0, sampler);
        glActiveTexture(active);
        glBindFramebuffer(GL_READ_FRAMEBUFFER, readFbo);
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, drawFbo);
        glBlendFuncSeparate(srcRgb, dstRgb, srcA, dstA);
        glBlendEquationSeparate(eqRgb, eqA);
        glStencilMask(stencilMask);
        glStencilFunc(stencilFunc, stencilRef, stencilValue);
        glStencilOp(stencilFail, depthFail, depthPass);
        glFrontFace(frontFace);
        glCullFace(cullMode);
        for (int k = 0; k < CAPS.length; k++) { if (caps[k]) glEnable(CAPS[k]); else glDisable(CAPS[k]); }
        for (int k = 0; k < PIXEL.length; k++) glPixelStorei(PIXEL[k], pixel[k]);
        glViewport(viewport[0], viewport[1], viewport[2], viewport[3]);
        glColorMask(colorMask[0] != 0, colorMask[1] != 0, colorMask[2] != 0, colorMask[3] != 0);
    }
}
