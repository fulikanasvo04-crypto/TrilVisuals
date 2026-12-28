package dev.tril.render;

import static org.lwjgl.opengl.GL33C.*;

/** Saves and restores everything the overlay touches, so the game's cached GL state stays valid. */
final class GlState implements AutoCloseable {
    private static final int[] CAPS = {GL_BLEND, GL_DEPTH_TEST, GL_CULL_FACE, GL_STENCIL_TEST, GL_SCISSOR_TEST, GL_FRAMEBUFFER_SRGB,
            GL_POLYGON_OFFSET_FILL, GL_SAMPLE_ALPHA_TO_COVERAGE, GL_COLOR_LOGIC_OP};
    private static final int[] PIXEL = {GL_UNPACK_ALIGNMENT, GL_UNPACK_ROW_LENGTH, GL_UNPACK_SKIP_PIXELS, GL_UNPACK_SKIP_ROWS};

    private static final int POOL_SIZE = 4;
    private static final GlState[] POOL = new GlState[POOL_SIZE];
    private static int poolDepth;

    private final boolean[] caps = new boolean[CAPS.length];
    private final int[] pixel = new int[PIXEL.length];
    private int program, vao, vbo, ubo, ubo0, uboStart, uboSize, unpack, active, readFbo, drawFbo;
    private int srcRgb, dstRgb, srcA, dstA, eqRgb, eqA;
    private int stencilMask, stencilFunc, stencilRef, stencilValue, stencilFail, depthFail, depthPass;
    private int frontFace, cullMode, depthFunc, depthMask;
    private int backMask, backFunc, backRef, backValue, backFail, backDepthFail, backDepthPass;
    private final int[] scissor = new int[4];
    private final float[] clearColor = new float[4];
    private int texture, sampler;
    private final int[] viewport = new int[4], colorMask = new int[4];
    private boolean pooled;

    private static int i(int name) { return glGetInteger(name); }

    /** Zero-allocation pooled capture for hot per-frame render paths. */
    static GlState acquire() {
        GlState s;
        if (poolDepth < POOL_SIZE) {
            s = POOL[poolDepth];
            if (s == null) {
                s = new GlState(true);
                POOL[poolDepth] = s;
            }
            poolDepth++;
            s.pooled = true;
        } else {
            s = new GlState(true);
            s.pooled = false;
        }
        s.capture();
        return s;
    }

    GlState() {
        this.pooled = false;
        capture();
    }

    private GlState(boolean skipCapture) {
        if (!skipCapture) capture();
    }

    private void capture() {
        program = i(GL_CURRENT_PROGRAM);
        vao = i(GL_VERTEX_ARRAY_BINDING);
        vbo = i(GL_ARRAY_BUFFER_BINDING);
        ubo = i(GL_UNIFORM_BUFFER_BINDING);
        ubo0 = glGetIntegeri(GL_UNIFORM_BUFFER_BINDING, 0);
        uboStart = glGetIntegeri(GL_UNIFORM_BUFFER_START, 0);
        uboSize = glGetIntegeri(GL_UNIFORM_BUFFER_SIZE, 0);
        unpack = i(GL_PIXEL_UNPACK_BUFFER_BINDING);
        active = i(GL_ACTIVE_TEXTURE);
        readFbo = i(GL_READ_FRAMEBUFFER_BINDING);
        drawFbo = i(GL_DRAW_FRAMEBUFFER_BINDING);
        srcRgb = i(GL_BLEND_SRC_RGB);
        dstRgb = i(GL_BLEND_DST_RGB);
        srcA = i(GL_BLEND_SRC_ALPHA);
        dstA = i(GL_BLEND_DST_ALPHA);
        eqRgb = i(GL_BLEND_EQUATION_RGB);
        eqA = i(GL_BLEND_EQUATION_ALPHA);
        stencilMask = i(GL_STENCIL_WRITEMASK);
        stencilFunc = i(GL_STENCIL_FUNC);
        stencilRef = i(GL_STENCIL_REF);
        stencilValue = i(GL_STENCIL_VALUE_MASK);
        stencilFail = i(GL_STENCIL_FAIL);
        depthFail = i(GL_STENCIL_PASS_DEPTH_FAIL);
        depthPass = i(GL_STENCIL_PASS_DEPTH_PASS);
        frontFace = i(GL_FRONT_FACE);
        cullMode = i(GL_CULL_FACE_MODE);
        depthFunc = i(GL_DEPTH_FUNC);
        depthMask = i(GL_DEPTH_WRITEMASK);
        backMask = i(GL_STENCIL_BACK_WRITEMASK);
        backFunc = i(GL_STENCIL_BACK_FUNC);
        backRef = i(GL_STENCIL_BACK_REF);
        backValue = i(GL_STENCIL_BACK_VALUE_MASK);
        backFail = i(GL_STENCIL_BACK_FAIL);
        backDepthFail = i(GL_STENCIL_BACK_PASS_DEPTH_FAIL);
        backDepthPass = i(GL_STENCIL_BACK_PASS_DEPTH_PASS);

        for (int k = 0; k < CAPS.length; k++) caps[k] = glIsEnabled(CAPS[k]);
        for (int k = 0; k < PIXEL.length; k++) pixel[k] = i(PIXEL[k]);
        glGetIntegerv(GL_VIEWPORT, viewport);
        glGetIntegerv(GL_SCISSOR_BOX, scissor);
        glGetFloatv(GL_COLOR_CLEAR_VALUE, clearColor);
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
        glStencilMaskSeparate(GL_FRONT, stencilMask);
        glStencilFuncSeparate(GL_FRONT, stencilFunc, stencilRef, stencilValue);
        glStencilOpSeparate(GL_FRONT, stencilFail, depthFail, depthPass);
        glStencilMaskSeparate(GL_BACK, backMask);
        glStencilFuncSeparate(GL_BACK, backFunc, backRef, backValue);
        glStencilOpSeparate(GL_BACK, backFail, backDepthFail, backDepthPass);
        glDepthFunc(depthFunc);
        glDepthMask(depthMask != 0);
        glScissor(scissor[0], scissor[1], scissor[2], scissor[3]);
        glClearColor(clearColor[0], clearColor[1], clearColor[2], clearColor[3]);
        glFrontFace(frontFace);
        glCullFace(cullMode);
        for (int k = 0; k < CAPS.length; k++) { if (caps[k]) glEnable(CAPS[k]); else glDisable(CAPS[k]); }
        for (int k = 0; k < PIXEL.length; k++) glPixelStorei(PIXEL[k], pixel[k]);
        glViewport(viewport[0], viewport[1], viewport[2], viewport[3]);
        glColorMask(colorMask[0] != 0, colorMask[1] != 0, colorMask[2] != 0, colorMask[3] != 0);
        if (pooled && poolDepth > 0) {
            pooled = false;
            poolDepth--;
        }
    }
}
