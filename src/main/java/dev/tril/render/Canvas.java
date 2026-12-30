package dev.tril.render;

import org.lwjgl.nanovg.NVGColor;
import org.lwjgl.nanovg.NVGPaint;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.lwjgl.nanovg.NanoVG.*;
import static org.lwjgl.nanovg.NanoVGGL3.*;
import static org.lwjgl.opengl.GL33C.*;

/**
 * The only drawing surface of the mod. Colours are ARGB, coordinates are scaled UI units.
 * Uses persistent native color/paint structs (zero MemoryStack push/pop churn), an LRU text-width
 * cache, font-state deduplication, single-pass per-frame reusable Blur, and batched polyline/segment helpers.
 */
public final class Canvas {
    public static final int TEXT = 0xFFF5F6F8, MUTED = 0xFF8B8F9C, GRAPHITE = 0xD914151A, OUTLINE = 0xFF2A2D37;
    private static final int[] HEAD_OFFSETS = {8, 40};
    private static final float[][] DIAMOND_PASSES = {{14, 0.07f}, {10, 0.11f}, {7, 0.18f}, {4.5f, 0.45f}, {2.6f, 1f}, {1f, 1f}};
    private static final int MAX_TEXT_CACHE = 512;

    public float width, height;
    /** Pairs of blur passes; 0 skips blur completely for this frame. */
    public int blurRounds = 2;

    private final long vg = nvgCreate(NVG_ANTIALIAS);
    private final Blur blur = new Blur();
    private int blurImage;
    private int frameId;

    // Persistent native structs avoid thousands of MemoryStack.stackPush()/pop() calls per frame.
    private final NVGColor colA = NVGColor.calloc();
    private final NVGColor colB = NVGColor.calloc();
    private final NVGPaint paintA = NVGPaint.calloc();
    private final NVGPaint paintB = NVGPaint.calloc();
    private final float[] orbitPts = new float[97 * 2];

    // Font state cache (invalidated on frame begin and push/pop)
    private int lastBold = -1;
    private float lastFontSize = -1f;
    private int lastAlign = -1;
    private float lastSpacing = 0f;

    // Bounded LRU text width cache with zero-allocation probe key
    private static final class TextKey {
        String text;
        int sizeBits;
        boolean bold;

        TextKey(String text, int sizeBits, boolean bold) {
            this.text = text;
            this.sizeBits = sizeBits;
            this.bold = bold;
        }

        void set(String text, int sizeBits, boolean bold) {
            this.text = text;
            this.sizeBits = sizeBits;
            this.bold = bold;
        }

        @Override
        public int hashCode() {
            int h = text.hashCode();
            h = 31 * h + sizeBits;
            return 31 * h + (bold ? 1 : 0);
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof TextKey other)) return false;
            return bold == other.bold && sizeBits == other.sizeBits && text.equals(other.text);
        }
    }

    private final TextKey probeKey = new TextKey("", 0, false);
    private final LinkedHashMap<TextKey, Float> textWidthCache = new LinkedHashMap<>(128, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<TextKey, Float> eldest) {
            return size() > MAX_TEXT_CACHE;
        }
    };

    /** Creates the context without leaking GL state changes into the game. */
    public static Canvas create() {
        try (GlState ignored = GlState.acquire()) {
            return new Canvas();
        }
    }

    private Canvas() {
        if (vg == 0) throw new IllegalStateException("NanoVG init failed");
        font("medium", "Montserrat-Medium.ttf");
        font("bold", "Montserrat-Bold.ttf");
    }

    private void font(String name, String file) {
        try (InputStream in = Canvas.class.getResourceAsStream("/assets/trilvisuals/fonts/" + file)) {
            if (in == null) throw new IllegalStateException("Missing font " + file);
            byte[] bytes = in.readAllBytes();
            ByteBuffer data = MemoryUtil.memAlloc(bytes.length).put(bytes).flip(); // lives as long as the context
            if (nvgCreateFontMem(vg, name, data, false) == -1) throw new IllegalStateException("Bad font " + file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void resetFontState() {
        lastBold = -1;
        lastFontSize = -1f;
        lastAlign = -1;
        lastSpacing = 0f;
    }

    private void applyFont(boolean bold, float size, int align) {
        int b = bold ? 1 : 0;
        if (lastBold != b) {
            nvgFontFace(vg, bold ? "bold" : "medium");
            lastBold = b;
        }
        if (lastFontSize != size) {
            nvgFontSize(vg, size);
            lastFontSize = size;
        }
        if (align != 0 && lastAlign != align) {
            nvgTextAlign(vg, align);
            lastAlign = align;
        }
    }

    private float tx, ty, ts = 1;
    private int snapshotTexture, snapshotFbo, snapshotImage, snapshotWidth, snapshotHeight;
    private boolean snapshotRequested;

    /** Keep a copy of the game frame, taken before the overlay draws, for stamp(). */
    public void snapshotNextFrame() { snapshotRequested = true; }

    private void snapshot(int w, int h) {
        if (w != snapshotWidth || h != snapshotHeight) {
            if (snapshotImage != 0) {
                nvgDeleteImage(vg, snapshotImage);
                glDeleteFramebuffers(snapshotFbo);
                glDeleteTextures(snapshotTexture);
            }
            snapshotWidth = w;
            snapshotHeight = h;
            snapshotTexture = glGenTextures();
            glBindTexture(GL_TEXTURE_2D, snapshotTexture);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, w, h, 0, GL_RGBA, GL_UNSIGNED_BYTE, 0L);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
            snapshotFbo = glGenFramebuffers();
            glBindFramebuffer(GL_FRAMEBUFFER, snapshotFbo);
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, snapshotTexture, 0);
            snapshotImage = nvglCreateImageFromHandle(vg, snapshotTexture, w, h, NVG_IMAGE_FLIPY | NVG_IMAGE_NODELETE);
        }
        glDisable(GL_SCISSOR_TEST);
        glBindFramebuffer(GL_READ_FRAMEBUFFER, 0);
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, snapshotFbo);
        glBlitFramebuffer(0, 0, w, h, 0, 0, w, h, GL_COLOR_BUFFER_BIT, GL_NEAREST);
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
    }

    /** Copies a square of the snapshot to another place; all values are absolute overlay units. */
    public void stamp(float sx, float sy, float sourceSize, float dx, float dy, float size, float radius) {
        if (snapshotImage == 0) return;
        float k = size / sourceSize;
        NVGPaint p = nvgImagePattern(vg, dx - sx * k, dy - sy * k, width * k, height * k, 0, snapshotImage, 1, paintA);
        nvgBeginPath(vg);
        nvgRoundedRect(vg, dx, dy, size, size, radius);
        nvgFillPaint(vg, p);
        nvgFill(vg);
    }

    /** background (optional) is drawn first, so panels in ui blur it too. */
    public void frame(int fbWidth, int fbHeight, float scale, Runnable background, Runnable ui) {
        width = fbWidth / scale;
        height = fbHeight / scale;
        frameId++;
        try (GlState ignored = GlState.acquire()) {
            blur.beginFrame(frameId);
            if (blur.resize(fbWidth, fbHeight)) {
                if (blurImage != 0) nvgDeleteImage(vg, blurImage);
                blurImage = nvglCreateImageFromHandle(vg, blur.texture(), blur.width, blur.height, NVG_IMAGE_FLIPY | NVG_IMAGE_NODELETE);
            }
            if (snapshotRequested) snapshot(fbWidth, fbHeight);
            snapshotRequested = false;
            if (background != null) {
                glBindFramebuffer(GL_FRAMEBUFFER, 0);
                glViewport(0, 0, fbWidth, fbHeight);
                glColorMask(true, true, true, true);
                resetFontState();
                nvgBeginFrame(vg, width, height, scale);
                background.run();
                nvgEndFrame(vg);
            }
            // Single blur pass reused by every panel, glass card, TargetHUD, TotemBar & ClickGUI
            if (blurRounds > 0) blur.render(fbWidth, fbHeight, blurRounds, frameId);
            resetFontState();
            nvgBeginFrame(vg, width, height, scale);
            ui.run();
            nvgEndFrame(vg);
            restoreFilters(); // NanoVG samples the textures during the flush above
        }
    }

    public void push(float x, float y, float scale) {
        nvgSave(vg);
        nvgTranslate(vg, x, y);
        nvgScale(vg, scale, scale);
        tx = x;
        ty = y;
        ts = scale;
        resetFontState();
    }

    public void pop() {
        nvgRestore(vg);
        tx = ty = 0;
        ts = 1;
        resetFontState();
    }

    private static NVGColor color(int argb, NVGColor out) {
        return nvgRGBAf(((argb >> 16) & 255) * (1f / 255f), ((argb >> 8) & 255) * (1f / 255f),
                (argb & 255) * (1f / 255f), (argb >>> 24) * (1f / 255f), out);
    }

    public void alpha(float a) { nvgGlobalAlpha(vg, Math.clamp(a, 0, 1)); }

    public void rect(float x, float y, float w, float h, float r, int argb) {
        nvgBeginPath(vg);
        nvgRoundedRect(vg, x, y, w, h, r);
        nvgFillColor(vg, color(argb, colA));
        nvgFill(vg);
    }

    public void gradient(float x, float y, float w, float h, float r, int from, int to) {
        NVGPaint p = nvgLinearGradient(vg, x, y, x + w, y + h * 0.3f, color(from, colA), color(to, colB), paintA);
        nvgBeginPath(vg);
        nvgRoundedRect(vg, x, y, w, h, r);
        nvgFillPaint(vg, p);
        nvgFill(vg);
    }

    /** Soft shadow, blurred backdrop, graphite tint and a thin outline. */
    public void panel(float x, float y, float w, float h) {
        NVGPaint shadow = nvgBoxGradient(vg, x, y + 4, w, h, 14, 20, color(0x80000000, colA), color(0, colB), paintA);
        nvgBeginPath(vg);
        nvgRect(vg, x - 20, y - 16, w + 40, h + 40);
        nvgFillPaint(vg, shadow);
        nvgFill(vg);
        if (blurImage != 0 && blurRounds > 0) {
            NVGPaint back = nvgImagePattern(vg, -tx / ts, -ty / ts, width / ts, height / ts, 0, blurImage, 1, paintA);
            nvgBeginPath(vg);
            nvgRoundedRect(vg, x, y, w, h, 11);
            nvgFillPaint(vg, back);
            nvgFill(vg);
        }
        rect(x, y, w, h, 11, GRAPHITE);
        nvgBeginPath(vg);
        nvgRoundedRect(vg, x + 0.5f, y + 0.5f, w - 1, h - 1, 10.5f);
        nvgStrokeColor(vg, color(OUTLINE, colA));
        nvgStrokeWidth(vg, 1);
        nvgStroke(vg);
    }

    /** The blurred game frame over the whole screen. */
    public void backdrop(float alpha) {
        if (blurImage == 0) return;
        NVGPaint p = nvgImagePattern(vg, 0, 0, width, height, 0, blurImage, alpha, paintA);
        nvgBeginPath(vg);
        nvgRect(vg, 0, 0, width, height);
        nvgFillPaint(vg, p);
        nvgFill(vg);
    }

    /** Frosted glass window: shadow, blur, dark tint and a 1px gradient border. */
    public void glass(float x, float y, float w, float h, float opacity, int from, int to) {
        NVGPaint shadow = nvgBoxGradient(vg, x, y + 6, w, h, 16, 28, color(0x90000000, colA), color(0, colB), paintA);
        nvgBeginPath(vg);
        nvgRect(vg, x - 30, y - 24, w + 60, h + 60);
        nvgRoundedRect(vg, x, y, w, h, 14);
        nvgPathWinding(vg, NVG_HOLE);
        nvgFillPaint(vg, shadow);
        nvgFill(vg);
        if (blurImage != 0 && blurRounds > 0) {
            NVGPaint back = nvgImagePattern(vg, 0, 0, width, height, 0, blurImage, 1, paintA);
            nvgBeginPath(vg);
            nvgRoundedRect(vg, x, y, w, h, 14);
            nvgFillPaint(vg, back);
            nvgFill(vg);
        }
        rect(x, y, w, h, 14, (int) (Math.clamp(opacity, 0, 1) * 255) << 24 | 0x101117);
        NVGPaint edge = nvgLinearGradient(vg, x, y, x + w, y + h, color(from, colA), color(to, colB), paintA);
        nvgBeginPath(vg);
        nvgRoundedRect(vg, x + 0.5f, y + 0.5f, w - 1, h - 1, 13.5f);
        nvgStrokePaint(vg, edge);
        nvgStrokeWidth(vg, 1);
        nvgStroke(vg);
    }

    public float textWidth(String text, float size, boolean bold) {
        if (text == null || text.isEmpty()) return 0f;
        int sizeBits = Float.floatToRawIntBits(size);
        probeKey.set(text, sizeBits, bold);
        Float cached = textWidthCache.get(probeKey);
        if (cached != null) return cached;
        applyFont(bold, size, 0);
        float w = nvgTextBounds(vg, 0, 0, text, (FloatBuffer) null);
        textWidthCache.put(new TextKey(text, sizeBits, bold), w);
        return w;
    }

    /** Draws text vertically centred on y. */
    public void text(String text, float x, float y, float size, boolean bold, int argb) {
        if (text == null || text.isEmpty()) return;
        applyFont(bold, size, NVG_ALIGN_LEFT | NVG_ALIGN_MIDDLE);
        nvgFillColor(vg, color(argb, colA));
        nvgText(vg, x, y, text);
    }

    public void centered(String text, float cx, float y, float size, boolean bold, int argb) {
        text(text, cx - textWidth(text, size, bold) * 0.5f, y, size, bold, argb);
    }

    /** Red vignette used by LowHP. */
    public void vignette(int argb) {
        NVGPaint p = nvgRadialGradient(vg, width * 0.5f, height * 0.5f, height * 0.35f, width * 0.65f,
                color(argb & 0x00FFFFFF, colA), color(argb, colB), paintA);
        nvgBeginPath(vg);
        nvgRect(vg, 0, 0, width, height);
        nvgFillPaint(vg, p);
        nvgFill(vg);
    }

    /** 1px rounded gradient stroke border. */
    public void gradientBorder(float x, float y, float w, float h, float r, float width, int from, int to) {
        NVGPaint edge = nvgLinearGradient(vg, x, y, x + w, y + h, color(from, colA), color(to, colB), paintA);
        nvgBeginPath(vg);
        nvgRoundedRect(vg, x + width * 0.5f, y + width * 0.5f, w - width, h - width, Math.max(0, r - width * 0.5f));
        nvgStrokePaint(vg, edge);
        nvgStrokeWidth(vg, width);
        nvgStroke(vg);
    }

    /** Soft dark glass panel with a 1px theme gradient border. */
    public void glassPanel(float x, float y, float w, float h, float r, int fillArgb, int from, int to) {
        NVGPaint shadow = nvgBoxGradient(vg, x, y + 4, w, h, r + 3, 18, color(0x80000000, colA), color(0, colB), paintA);
        nvgBeginPath(vg);
        nvgRect(vg, x - 18, y - 14, w + 36, h + 36);
        nvgFillPaint(vg, shadow);
        nvgFill(vg);
        if (blurImage != 0 && blurRounds > 0) {
            NVGPaint back = nvgImagePattern(vg, -tx / ts, -ty / ts, width / ts, height / ts, 0, blurImage, 1, paintA);
            nvgBeginPath(vg);
            nvgRoundedRect(vg, x, y, w, h, r);
            nvgFillPaint(vg, back);
            nvgFill(vg);
        }
        rect(x, y, w, h, r, fillArgb);
        gradientBorder(x, y, w, h, r, 1f, from, to);
    }

    /** Glowing text with a soft blurred halo behind it. */
    public void glowText(String text, float x, float y, float size, boolean bold, int argb, int glowArgb, float blur) {
        if (text == null || text.isEmpty()) return;
        applyFont(bold, size, NVG_ALIGN_LEFT | NVG_ALIGN_MIDDLE);
        nvgFontBlur(vg, blur);
        nvgFillColor(vg, color(glowArgb, colA));
        nvgText(vg, x, y, text);
        nvgFontBlur(vg, 0);
        nvgFillColor(vg, color(argb, colA));
        nvgText(vg, x, y, text);
    }

    /** Faceted vector crystal/diamond mark with soft theme glow. */
    public void crystal(float cx, float cy, float size, int from, int to) {
        float h = size * 0.56f, w = size * 0.44f;
        glow(cx, cy, size * 0.95f, (0x55 << 24) | (from & 0xFFFFFF));
        poly(from, to, cx, cy - h, cx + w, cy - h * 0.08f, cx, cy + h * 0.25f);
        poly(to, from, cx, cy - h, cx, cy + h * 0.25f, cx - w, cy - h * 0.08f);
        poly(0xDDFFFFFF, from, cx, cy - h, cx + w * 0.42f, cy - h * 0.05f, cx, cy - h * 0.2f);
        poly(to, from, cx - w, cy - h * 0.08f, cx, cy + h * 0.25f, cx, cy + h);
        poly(from, 0xFFFFFFFF, cx + w, cy - h * 0.08f, cx, cy + h, cx, cy + h * 0.25f);
        line(Math.max(0.8f, size * 0.055f), 0xB8FFFFFF, cx, cy - h, cx + w, cy - h * 0.08f, cx, cy + h, cx - w, cy - h * 0.08f, cx, cy - h);
    }

    /** Smooth elliptical orbital arc reusing preallocated vertex buffer. */
    public void orbit(float cx, float cy, float rx, float ry, float rot, float start, float end, float width, int argb) {
        int steps = 96;
        float cs = (float) Math.cos(rot), sn = (float) Math.sin(rot);
        float span = end - start;
        for (int i = 0; i <= steps; i++) {
            float a = start + span * i / steps;
            float lx = (float) Math.cos(a) * rx, ly = (float) Math.sin(a) * ry;
            orbitPts[i * 2] = cx + lx * cs - ly * sn;
            orbitPts[i * 2 + 1] = cy + lx * sn + ly * cs;
        }
        batchPolyline(width, argb, orbitPts, (steps + 1) * 2, false);
    }

    public void circleGlow(float cx, float cy, float r, int argb) {
        glow(cx, cy, r, argb);
    }

    /** Switches NanoVG between additive optical bloom (NVG_LIGHTER) and normal alpha blending. */
    public void additive(boolean on) {
        nvgGlobalCompositeOperation(vg, on ? NVG_LIGHTER : NVG_SOURCE_OVER);
    }

    /** Filled arbitrary polygon (e.g. projected ground discs, energy rings, beams). */
    public void fillPoly(int argb, float... p) {
        fillPolyCount(argb, p, p.length);
    }

    /** Filled polygon using only the first floatCount values of a reusable buffer. */
    public void fillPolyCount(int argb, float[] p, int floatCount) {
        if (floatCount < 6) return;
        nvgBeginPath(vg);
        nvgMoveTo(vg, p[0], p[1]);
        for (int i = 2; i < floatCount; i += 2) nvgLineTo(vg, p[i], p[i + 1]);
        nvgClosePath(vg);
        nvgFillColor(vg, color(argb, colA));
        nvgFill(vg);
    }

    /** Soft vertical gradient quad used for light beams and energy pillars. */
    public void gradQuad(int bottomCol, int topCol, float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3) {
        float bx = (x0 + x1) * 0.5f, by = (y0 + y1) * 0.5f;
        float tx = (x2 + x3) * 0.5f, ty = (y2 + y3) * 0.5f;
        NVGPaint paint = nvgLinearGradient(vg, bx, by, tx, ty, color(bottomCol, colA), color(topCol, colB), paintA);
        nvgBeginPath(vg);
        nvgMoveTo(vg, x0, y0);
        nvgLineTo(vg, x1, y1);
        nvgLineTo(vg, x2, y2);
        nvgLineTo(vg, x3, y3);
        nvgClosePath(vg);
        nvgFillPaint(vg, paint);
        nvgFill(vg);
    }

    /** Multi-pass glowing line segment with hot bright core. */
    public void glowSegment(float x0, float y0, float x1, float y1, float width, int argb, int coreArgb) {
        nvgBeginPath(vg);
        nvgMoveTo(vg, x0, y0);
        nvgLineTo(vg, x1, y1);
        nvgLineCap(vg, NVG_ROUND);
        nvgLineJoin(vg, NVG_ROUND);
        nvgStrokeColor(vg, color(fadeAlpha(argb, 0.22f), colA));
        nvgStrokeWidth(vg, width * 2.8f);
        nvgStroke(vg);
        nvgStrokeColor(vg, color(fadeAlpha(argb, 0.55f), colA));
        nvgStrokeWidth(vg, width * 1.4f);
        nvgStroke(vg);
        nvgStrokeColor(vg, color(coreArgb, colA));
        nvgStrokeWidth(vg, Math.max(0.9f, width * 0.65f));
        nvgStroke(vg);
    }

    /** Translucent glowing bokeh orb with crisp Fresnel ring and hot white core. */
    public void orbBokeh(float cx, float cy, float r, int argb, float glowAmt) {
        if (glowAmt > 0f) {
            glow(cx, cy, r * (2.1f + glowAmt * 1.1f), fadeAlpha(argb, 0.34f * glowAmt));
        }
        float aNorm = (argb >>> 24) * (1f / 255f);
        NVGPaint p = nvgRadialGradient(vg, cx, cy, r * 0.1f, r,
                color(fadeAlpha(0xFFFFFFFF, aNorm * 0.92f), colA),
                color(fadeAlpha(argb, 0.22f), colB), paintA);
        nvgBeginPath(vg);
        nvgCircle(vg, cx, cy, r);
        nvgFillPaint(vg, p);
        nvgFill(vg);
        ring(cx, cy, r * 0.92f, Math.max(0.7f, r * 0.10f), fadeAlpha(argb, 0.65f));
        glow(cx, cy, r * 0.48f, fadeAlpha(0xFFFFFFFF, aNorm * 0.85f));
    }

    /** Sleek concave 4-point star flare (astroid) with optical bloom. */
    public void starFlare(float cx, float cy, float r, float rot, int argb, float glowAmt) {
        float a = (argb >>> 24) * (1f / 255f);
        if (glowAmt > 0f) glow(cx, cy, r * (1.8f + glowAmt * 1.2f), fadeAlpha(argb, 0.38f * glowAmt));
        nvgSave(vg);
        nvgTranslate(vg, cx, cy);
        nvgRotate(vg, rot);
        float pinch = r * 0.20f;
        nvgBeginPath(vg);
        nvgMoveTo(vg, 0, -r);
        nvgQuadTo(vg, pinch, -pinch, r, 0);
        nvgQuadTo(vg, pinch, pinch, 0, r);
        nvgQuadTo(vg, -pinch, pinch, -r, 0);
        nvgQuadTo(vg, -pinch, -pinch, 0, -r);
        nvgClosePath(vg);
        NVGPaint p = nvgRadialGradient(vg, 0, 0, 0, r,
                color(fadeAlpha(0xFFFFFFFF, a), colA),
                color(fadeAlpha(argb, 0.35f), colB), paintA);
        nvgFillPaint(vg, p);
        nvgFill(vg);
        nvgStrokeWidth(vg, Math.max(0.6f, r * 0.08f));
        nvgStrokeColor(vg, color(fadeAlpha(argb, 0.8f), colA));
        nvgStroke(vg);
        nvgRestore(vg);
    }

    /** Soft curved sakura petal with sheen gradient and delicate halo. */
    public void petal(float cx, float cy, float r, float rot, int argb, float glowAmt) {
        float a = (argb >>> 24) * (1f / 255f);
        if (glowAmt > 0f) glow(cx, cy, r * (1.6f + glowAmt * 0.9f), fadeAlpha(argb, 0.28f * glowAmt));
        nvgSave(vg);
        nvgTranslate(vg, cx, cy);
        nvgRotate(vg, rot);
        nvgBeginPath(vg);
        nvgMoveTo(vg, 0, r * 0.95f);
        nvgBezierTo(vg, -r * 0.95f, r * 0.35f, -r * 0.85f, -r * 0.72f, -r * 0.16f, -r * 0.85f);
        nvgLineTo(vg, 0, -r * 0.62f);
        nvgLineTo(vg, r * 0.16f, -r * 0.85f);
        nvgBezierTo(vg, r * 0.85f, -r * 0.72f, r * 0.95f, r * 0.35f, 0, r * 0.95f);
        nvgClosePath(vg);
        NVGPaint p = nvgLinearGradient(vg, 0, -r * 0.85f, 0, r * 0.95f,
                color(fadeAlpha(0xFFFFFFFF, a * 0.92f), colA),
                color(fadeAlpha(argb, 0.85f), colB), paintA);
        nvgFillPaint(vg, p);
        nvgFill(vg);
        nvgStrokeWidth(vg, Math.max(0.6f, r * 0.08f));
        nvgStrokeColor(vg, color(fadeAlpha(argb, 0.7f), colA));
        nvgStroke(vg);
        nvgRestore(vg);
    }

    /** Plump glowing heart particle with specular shine. */
    public void heart(float cx, float cy, float r, float rot, int argb, float glowAmt) {
        float a = (argb >>> 24) * (1f / 255f);
        if (glowAmt > 0f) glow(cx, cy, r * (1.7f + glowAmt), fadeAlpha(argb, 0.32f * glowAmt));
        nvgSave(vg);
        nvgTranslate(vg, cx, cy);
        nvgRotate(vg, rot);
        nvgBeginPath(vg);
        nvgMoveTo(vg, 0, r * 0.82f);
        nvgBezierTo(vg, -r * 1.15f, r * 0.12f, -r * 1.05f, -r * 0.92f, 0, -r * 0.30f);
        nvgBezierTo(vg, r * 1.05f, -r * 0.92f, r * 1.15f, r * 0.12f, 0, r * 0.82f);
        nvgClosePath(vg);
        NVGPaint p = nvgRadialGradient(vg, -r * 0.25f, -r * 0.30f, 0, r * 1.3f,
                color(fadeAlpha(0xFFFFFFFF, a * 0.92f), colA),
                color(argb, colB), paintA);
        nvgFillPaint(vg, p);
        nvgFill(vg);
        nvgRestore(vg);
    }

    private static final float[] SNOW_COS = {1f, 0.5f, -0.5f, -1f, -0.5f, 0.5f};
    private static final float[] SNOW_SIN = {0f, 0.8660254f, 0.8660254f, 0f, -0.8660254f, -0.8660254f};

    /** Delicate 6-branch crystalline snowflake with side chevrons and frosty halo. */
    public void snowflake(float cx, float cy, float r, float rot, int argb, float glowAmt) {
        float a = (argb >>> 24) * (1f / 255f);
        if (glowAmt > 0f) glow(cx, cy, r * (1.6f + glowAmt * 0.9f), fadeAlpha(argb, 0.30f * glowAmt));
        nvgSave(vg);
        nvgTranslate(vg, cx, cy);
        nvgRotate(vg, rot);
        float w = Math.max(0.7f, r * 0.11f);
        float b1 = r * 0.56f, l1 = r * 0.28f;
        float tip = b1 + l1 * 0.7f;
        nvgBeginPath(vg);
        for (int i = 0; i < 6; i++) {
            float dx = SNOW_COS[i], dy = SNOW_SIN[i];
            float px = -dy, py = dx;
            nvgMoveTo(vg, 0, 0);
            nvgLineTo(vg, dx * r, dy * r);
            nvgMoveTo(vg, dx * b1 + px * l1, dy * b1 + py * l1);
            nvgLineTo(vg, dx * tip, dy * tip);
            nvgLineTo(vg, dx * b1 - px * l1, dy * b1 - py * l1);
        }
        nvgStrokeWidth(vg, w);
        nvgLineCap(vg, NVG_ROUND);
        nvgLineJoin(vg, NVG_ROUND);
        nvgStrokeColor(vg, color(argb, colA));
        nvgStroke(vg);
        glow(0, 0, r * 0.36f, fadeAlpha(0xFFFFFFFF, a * 0.9f));
        nvgRestore(vg);
    }

    /** Faceted glowing crystal shard particle. */
    public void crystalShard(float cx, float cy, float r, float rot, int argb, float glowAmt) {
        float a = (argb >>> 24) * (1f / 255f);
        if (glowAmt > 0f) glow(cx, cy, r * (1.7f + glowAmt), fadeAlpha(argb, 0.34f * glowAmt));
        nvgSave(vg);
        nvgTranslate(vg, cx, cy);
        nvgRotate(vg, rot);
        float w = r * 0.58f;
        nvgBeginPath(vg);
        nvgMoveTo(vg, 0, -r);
        nvgLineTo(vg, w, 0);
        nvgLineTo(vg, 0, r);
        nvgLineTo(vg, -w, 0);
        nvgClosePath(vg);
        NVGPaint p = nvgLinearGradient(vg, -w, -r, w, r,
                color(fadeAlpha(0xFFFFFFFF, a * 0.95f), colA),
                color(argb, colB), paintA);
        nvgFillPaint(vg, p);
        nvgFill(vg);
        nvgStrokeWidth(vg, Math.max(0.6f, r * 0.09f));
        nvgStrokeColor(vg, color(fadeAlpha(0xFFFFFFFF, a * 0.72f), colA));
        nvgStroke(vg);
        nvgRestore(vg);
    }

    /** Velocity-stretched glowing spark streak oriented from tail to head. */
    public void sparkStreak(float x0, float y0, float x1, float y1, float width, int argb, float glowAmt) {
        float a = (argb >>> 24) * (1f / 255f);
        if (glowAmt > 0f) glow(x1, y1, width * (3.0f + glowAmt * 2.0f), fadeAlpha(argb, 0.35f * glowAmt));
        NVGPaint p = nvgLinearGradient(vg, x0, y0, x1, y1,
                color(argb & 0x00FFFFFF, colA),
                color(argb, colB), paintA);
        nvgBeginPath(vg);
        nvgMoveTo(vg, x0, y0);
        nvgLineTo(vg, x1, y1);
        nvgStrokeWidth(vg, width * 2.2f);
        nvgLineCap(vg, NVG_ROUND);
        nvgStrokePaint(vg, p);
        nvgStroke(vg);
        NVGPaint core = nvgLinearGradient(vg, x0, y0, x1, y1,
                color(argb & 0x00FFFFFF, colA),
                color(fadeAlpha(0xFFFFFFFF, a), colB), paintB);
        nvgStrokeWidth(vg, Math.max(0.7f, width * 0.85f));
        nvgStrokePaint(vg, core);
        nvgStroke(vg);
    }

    /** Filled soft translucent disc (e.g. blurred drone rotor blades, explosion flash cores). */
    public void fillDisc(float cx, float cy, float rx, float ry, float rot, int innerArgb, int outerArgb) {
        nvgSave(vg);
        nvgTranslate(vg, cx, cy);
        nvgRotate(vg, rot);
        NVGPaint p = nvgRadialGradient(vg, 0, 0, 0, Math.max(rx, ry),
                color(innerArgb, colA), color(outerArgb, colB), paintA);
        nvgBeginPath(vg);
        nvgEllipse(vg, 0, 0, rx, ry);
        nvgFillPaint(vg, p);
        nvgFill(vg);
        nvgRestore(vg);
    }

    private static int fadeAlpha(int argb, float mult) {
        int a = Math.clamp(Math.round(((argb >>> 24) & 0xFF) * mult), 0, 255);
        return (a << 24) | (argb & 0x00FFFFFF);
    }

    public void line(float width, int argb, float... points) {
        batchPolyline(width, argb, points, points.length, false);
    }

    /** Batched single-draw-call polyline using only the first floatCount floats of a reusable buffer. */
    public void batchPolyline(float width, int argb, float[] points, int floatCount, boolean close) {
        if (floatCount < 4) return;
        nvgBeginPath(vg);
        nvgMoveTo(vg, points[0], points[1]);
        for (int i = 2; i < floatCount; i += 2) nvgLineTo(vg, points[i], points[i + 1]);
        if (close) nvgClosePath(vg);
        nvgStrokeColor(vg, color(argb, colA));
        nvgStrokeWidth(vg, width);
        nvgLineCap(vg, NVG_ROUND);
        nvgLineJoin(vg, NVG_ROUND);
        nvgStroke(vg);
    }

    /** Batched single-draw-call disconnected line segments (4 floats per segment: x0,y0,x1,y1). */
    public void batchSegments(float width, int argb, float[] segs, int segCount) {
        if (segCount <= 0) return;
        nvgBeginPath(vg);
        int end = segCount * 4;
        for (int i = 0; i < end; i += 4) {
            nvgMoveTo(vg, segs[i], segs[i + 1]);
            nvgLineTo(vg, segs[i + 2], segs[i + 3]);
        }
        nvgStrokeColor(vg, color(argb, colA));
        nvgStrokeWidth(vg, width);
        nvgLineCap(vg, NVG_ROUND);
        nvgLineJoin(vg, NVG_ROUND);
        nvgStroke(vg);
    }

    /** Convex polygon with a diagonal gradient. */
    public void poly(int from, int to, float... p) {
        polyCount(from, to, p, p.length);
    }

    /** Convex polygon with a diagonal gradient from a reusable float buffer. */
    public void polyCount(int from, int to, float[] p, int floatCount) {
        if (floatCount < 6) return;
        nvgBeginPath(vg);
        nvgMoveTo(vg, p[0], p[1]);
        for (int i = 2; i < floatCount; i += 2) nvgLineTo(vg, p[i], p[i + 1]);
        nvgClosePath(vg);
        nvgFillPaint(vg, nvgLinearGradient(vg, p[0], p[1], p[floatCount - 2], p[floatCount - 1] + 1,
                color(from, colA), color(to, colB), paintA));
        nvgFill(vg);
    }

    public void ring(float cx, float cy, float r, float width, int argb) {
        nvgBeginPath(vg);
        nvgCircle(vg, cx, cy, r);
        nvgStrokeColor(vg, color(argb, colA));
        nvgStrokeWidth(vg, width);
        nvgStroke(vg);
    }

    public void glow(float cx, float cy, float r, int argb) {
        NVGPaint p = nvgRadialGradient(vg, cx, cy, 0, r, color(argb, colA), color(argb & 0xFFFFFF, colB), paintA);
        nvgBeginPath(vg);
        nvgCircle(vg, cx, cy, r);
        nvgFillPaint(vg, p);
        nvgFill(vg);
    }

    public void spaced(String text, float x, float y, float size, float spacing, int argb) {
        if (lastSpacing != spacing) {
            nvgTextLetterSpacing(vg, spacing);
            lastSpacing = spacing;
        }
        text(text, x, y, size, true, argb);
        nvgTextLetterSpacing(vg, 0);
        lastSpacing = 0f;
    }

    /** Wraps a game GL texture; the game keeps ownership. */
    public int wrapTexture(int glId, int w, int h) {
        glBindTexture(GL_TEXTURE_2D, glId);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        return nvglCreateImageFromHandle(vg, glId, w, h, NVG_IMAGE_NEAREST | NVG_IMAGE_NODELETE);
    }

    // Stores packed (minFilter << 32) | (magFilter & 0xFFFFFFFFL) to avoid allocating int[2] every frame.
    private final Map<Integer, Long> filters = new HashMap<>();

    private void restoreFilters() {
        if (filters.isEmpty()) return;
        for (var e : filters.entrySet()) {
            long packed = e.getValue();
            int min = (int) (packed >>> 32);
            int mag = (int) packed;
            glBindTexture(GL_TEXTURE_2D, e.getKey());
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, min);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, mag);
        }
        filters.clear();
    }

    /** The game may reset filtering on its textures, so this is applied before every draw. */
    public void nearest(int glId) {
        if (filters.containsKey(glId)) return;
        glBindTexture(GL_TEXTURE_2D, glId);
        int min = glGetTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER);
        int mag = glGetTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER);
        if (min == GL_NEAREST && mag == GL_NEAREST) return;
        filters.put(glId, ((long) min << 32) | (mag & 0xFFFFFFFFL));
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
    }

    /** Decodes a PNG into a pixel-crisp image; returns 0 if it cannot be read. Call only inside frame(). */
    public int loadImage(byte[] png) {
        ByteBuffer data = MemoryUtil.memAlloc(png.length).put(png).flip();
        try {
            return nvgCreateImageMem(vg, NVG_IMAGE_NEAREST, data);
        } finally {
            MemoryUtil.memFree(data);
        }
    }

    public void image(int image, float x, float y, float size) {
        NVGPaint p = nvgImagePattern(vg, x, y, size, size, 0, image, 1, paintA);
        nvgBeginPath(vg);
        nvgRect(vg, x, y, size, size);
        nvgFillPaint(vg, p);
        nvgFill(vg);
    }

    public void deleteImage(int image) { nvgDeleteImage(vg, image); }

    /** Round version of face(). */
    public void faceCircle(int image, float cx, float cy, float r) {
        float x = cx - r, y = cy - r, k = r * 2 / 8;
        for (int u : HEAD_OFFSETS) { // head, then hat layer
            NVGPaint p = nvgImagePattern(vg, x - u * k, y - 8 * k, 64 * k, 64 * k, 0, image, 1, paintA);
            nvgBeginPath(vg);
            nvgCircle(vg, cx, cy, r);
            nvgFillPaint(vg, p);
            nvgFill(vg);
        }
    }

    /** Draws the 8x8 face of a 64x64 skin. */
    public void face(int image, float x, float y, float size) {
        face(image, x, y, size, 5f);
    }

    /** Draws the 8x8 face of a 64x64 skin with custom corner rounding. */
    public void face(int image, float x, float y, float size, float radius) {
        float k = size / 8;
        for (int u : HEAD_OFFSETS) { // head, then hat layer
            NVGPaint p = nvgImagePattern(vg, x - u * k, y - 8 * k, 64 * k, 64 * k, 0, image, 1, paintA);
            nvgBeginPath(vg);
            nvgRoundedRect(vg, x, y, size, size, radius);
            nvgFillPaint(vg, p);
            nvgFill(vg);
        }
    }

    /** Flat or two-tone quad for software 3D; points are x0,y0..x3,y3. */
    public void quad3d(float[] p, int c0, int c1, int c2, int c3) {
        nvgSave(vg);
        nvgShapeAntiAlias(vg, false);
        nvgBeginPath(vg);
        nvgMoveTo(vg, p[0], p[1]);
        for (int i = 2; i < 8; i += 2) nvgLineTo(vg, p[i], p[i + 1]);
        nvgClosePath(vg);
        int from = mix(c0, c1), to = mix(c2, c3);
        float sx = (p[0] + p[2]) / 2, sy = (p[1] + p[3]) / 2, ex = (p[4] + p[6]) / 2, ey = (p[5] + p[7]) / 2;
        if (from != to && Math.abs(ex - sx) + Math.abs(ey - sy) > 0.5f) {
            nvgFillPaint(vg, nvgLinearGradient(vg, sx, sy, ex, ey, color(from, colA), color(to, colB), paintA));
        } else {
            nvgFillColor(vg, color(mix(from, to), colA));
        }
        nvgFill(vg);
        nvgRestore(vg);
    }

    private static int mix(int a, int b) {
        return (((a >>> 1) & 0x7F7F7F7F) + ((b >>> 1) & 0x7F7F7F7F));
    }

    /**
     * Maps a texel rectangle of a 64x64 skin onto a parallelogram:
     * (x0,y0) = texture top-left, (x1,y1) = top-right, (x2,y2) = bottom-left.
     */
    public void skinFace(int image, int u, int v, int w, int h, float x0, float y0, float x1, float y1,
                         float x2, float y2, float shade) {
        float a = (x1 - x0) / w, b = (y1 - y0) / w, c = (x2 - x0) / h, d = (y2 - y0) / h;
        if (Math.abs(a * d - b * c) < 0.01f) return;
        nvgSave(vg);
        nvgShapeAntiAlias(vg, false);
        nvgTransform(vg, a, b, c, d, x0, y0);
        NVGPaint paint = nvgImagePattern(vg, -u, -v, 64, 64, 0, image, 1, paintA);
        paint.innerColor().r(shade).g(shade).b(shade);
        paint.outerColor().r(shade).g(shade).b(shade);
        nvgBeginPath(vg);
        nvgRect(vg, 0, 0, w, h);
        nvgFillPaint(vg, paint);
        nvgFill(vg);
        nvgRestore(vg);
    }

    public void clip(float x, float y, float w, float h) { nvgScissor(vg, x, y, w, h); }

    public void unclip() { nvgResetScissor(vg); }

    /** Four rounded corner brackets of a rotated square, with a neon bloom made of layered strokes. */
    public void diamond(float cx, float cy, float half, float angle, int argb) {
        nvgSave(vg);
        nvgTranslate(vg, cx, cy);
        nvgRotate(vg, angle);
        float arm = half * 0.55f, round = half * 0.22f;
        nvgBeginPath(vg);
        for (int corner = 0; corner < 4; corner++) {
            nvgSave(vg);
            nvgRotate(vg, (float) (corner * Math.PI * 0.5));
            nvgMoveTo(vg, half - arm, -half);
            nvgArcTo(vg, half, -half, half, -half + arm, round);
            nvgLineTo(vg, half, -half + arm);
            nvgRestore(vg);
        }
        nvgLineCap(vg, NVG_ROUND);
        for (int i = 0; i < DIAMOND_PASSES.length; i++) {
            int rgb = i == DIAMOND_PASSES.length - 1 ? 0xFFFFFF : (argb & 0xFFFFFF);
            nvgStrokeWidth(vg, DIAMOND_PASSES[i][0]);
            nvgStrokeColor(vg, color(((int) (DIAMOND_PASSES[i][1] * 255) << 24) | rgb, colA));
            nvgStroke(vg);
        }
        nvgRestore(vg);
    }

    /** Vector icons on a 16x16 grid. */
    public void icon(String name, float x, float y, float size, int c) {
        nvgSave(vg);
        nvgTranslate(vg, x, y);
        nvgScale(vg, size / 16, size / 16);
        switch (name) {
            case "globe" -> { ring(8, 8, 7, 1.4f, c); line(1.2f, c, 1, 8, 15, 8); line(1.2f, c, 8, 1, 5, 5, 5, 11, 8, 15, 11, 11, 11, 5, 8, 1); }
            case "swap" -> { line(1.6f, c, 2, 5, 14, 5, 11, 2); line(1.6f, c, 14, 11, 2, 11, 5, 14); }
            case "user" -> { ring(8, 5, 3, 1.5f, c); line(1.5f, c, 2, 15, 3, 11, 6, 10, 10, 10, 13, 11, 14, 15); }
            case "sliders" -> { for (int i = 0; i < 3; i++) { line(1.4f, c, 2, 3 + i * 5, 14, 3 + i * 5); ring(i == 1 ? 11 : 5, 3 + i * 5, 1.6f, 1.6f, c); } }
            case "power" -> { line(1.7f, c, 8, 1, 8, 8); line(1.7f, c, 5, 3.5f, 2, 7, 2.5f, 11, 5, 14, 8, 15, 11, 14, 13.5f, 11, 14, 7, 11, 3.5f); }
            case "search" -> { ring(7, 7, 5, 1.6f, c); line(1.8f, c, 11, 11, 15, 15); }
            case "eye" -> { line(1.4f, c, 1, 8, 4, 4, 8, 3, 12, 4, 15, 8, 12, 12, 8, 13, 4, 12, 1, 8); ring(8, 8, 2.2f, 1.6f, c); }
            case "tool" -> { line(2.4f, c, 2, 14, 9, 7); ring(11, 5, 3.2f, 1.7f, c); }
            case "layout" -> { line(1.4f, c, 2, 2, 14, 2, 14, 14, 2, 14, 2, 2); line(1.4f, c, 2, 6, 14, 6); line(1.4f, c, 6, 6, 6, 14); }
            case "flask" -> { line(1.5f, c, 6, 1, 10, 1); line(1.5f, c, 6.5f, 1, 6.5f, 6, 2, 14, 4, 15, 12, 15, 14, 14, 9.5f, 6, 9.5f, 1); line(1.5f, c, 4, 11, 12, 11); }
            case "timer" -> { ring(8, 9, 6, 1.5f, c); line(1.5f, c, 6, 1, 10, 1); line(1.5f, c, 8, 9, 8, 5.5f); }
            case "people" -> { ring(6, 5, 2.6f, 1.4f, c); line(1.4f, c, 1, 14, 3, 10, 9, 10, 11, 14); ring(12, 6, 2, 1.2f, c); line(1.2f, c, 12, 10, 15, 13); }
            case "clock" -> { ring(8, 8, 7, 1.5f, c); line(1.5f, c, 8, 4, 8, 8, 11, 10); }
            case "bolt" -> line(1.7f, c, 10, 1, 3, 9, 8, 9, 6, 15, 13, 7, 8, 7, 10, 1);
            case "shield" -> line(1.5f, c, 8, 1, 14, 3, 13, 10, 8, 15, 3, 10, 2, 3, 8, 1);
            case "trap" -> { line(1.5f, c, 2, 3, 14, 3, 14, 13, 2, 13, 2, 3); line(1.3f, c, 6, 3, 6, 13); line(1.3f, c, 10, 3, 10, 13); }
            case "pearl" -> { ring(8, 8, 6, 1.6f, c); glow(6, 6, 4, c); }
            case "rocket" -> { line(1.5f, c, 8, 1, 11, 5, 11, 11, 5, 11, 5, 5, 8, 1); line(1.5f, c, 8, 11, 8, 15); line(1.4f, c, 5, 9, 3, 12); line(1.4f, c, 11, 9, 13, 12); }
            case "trash" -> { line(1.4f, c, 2, 4, 14, 4); line(1.4f, c, 4, 4, 5, 15, 11, 15, 12, 4); line(1.4f, c, 6, 4, 6, 1.5f, 10, 1.5f, 10, 4); }
            case "check" -> line(2, c, 2, 9, 6, 13, 14, 3);
            case "back" -> line(1.8f, c, 9, 2, 3, 8, 9, 14, 3, 8, 15, 8);
            case "arrow" -> line(1.8f, c, 5, 2, 11, 8, 5, 14);
            default -> ring(8, 8, 5, 2, c);
        }
        nvgRestore(vg);
    }

    /** Gradient text (used by Neon / Minimal TargetHUD). */
    public void gradientText(String text, float x, float y, float size, boolean bold, int from, int to) {
        if (text == null || text.isEmpty()) return;
        float w = Math.max(1f, textWidth(text, size, bold));
        applyFont(bold, size, NVG_ALIGN_LEFT | NVG_ALIGN_MIDDLE);
        NVGPaint p = nvgLinearGradient(vg, x, y, x + w, y, color(from, colA), color(to, colB), paintA);
        nvgFillPaint(vg, p);
        nvgText(vg, x, y, text);
    }

    /** Gradient text with soft outer glow. */
    public void glowGradientText(String text, float x, float y, float size, boolean bold, int from, int to, int glowArgb, float blur) {
        if (text == null || text.isEmpty()) return;
        applyFont(bold, size, NVG_ALIGN_LEFT | NVG_ALIGN_MIDDLE);
        nvgFontBlur(vg, blur);
        nvgFillColor(vg, color(glowArgb, colA));
        nvgText(vg, x, y, text);
        nvgFontBlur(vg, 0);
        gradientText(text, x, y, size, bold, from, to);
    }

    /** Solid rounded stroke outline. */
    public void roundedOutline(float x, float y, float w, float h, float r, float strokeWidth, int argb) {
        nvgBeginPath(vg);
        nvgRoundedRect(vg, x + strokeWidth * 0.5f, y + strokeWidth * 0.5f,
                w - strokeWidth, h - strokeWidth, Math.max(0, r - strokeWidth * 0.5f));
        nvgStrokeColor(vg, color(argb, colA));
        nvgStrokeWidth(vg, strokeWidth);
        nvgStroke(vg);
    }

    /** Smooth circular arc for CooldownTimer and HUD indicators. */
    public void arc(float cx, float cy, float r, float startAngle, float endAngle, float width, int argb) {
        nvgBeginPath(vg);
        nvgArc(vg, cx, cy, r, startAngle, endAngle, NVG_CW);
        nvgLineCap(vg, NVG_ROUND);
        nvgStrokeColor(vg, color(argb, colA));
        nvgStrokeWidth(vg, width);
        nvgStroke(vg);
    }

    /** Detailed golden-emerald vector Totem of Undying rendered natively in NanoVG with bevels and specular highlights. */
    public void totemIcon(float cx, float cy, float size, int from, int to) {
        float u = size / 16f;
        int rF = (from >> 16) & 255, gF = (from >> 8) & 255, bF = from & 255;
        boolean muted = Math.abs(rF - gF) < 18 && Math.abs(gF - bF) < 18;
        boolean alert = !muted && rF > 200 && gF < 110 && bF < 110;

        int goldTop = muted ? 0xFF9CA3AF : (alert ? 0xFFFFD0A0 : 0xFFFFF0A8);
        int goldMid = muted ? 0xFF6B7280 : (alert ? 0xFFFF9B54 : 0xFFF5B82E);
        int goldDeep = muted ? 0xFF4B5563 : (alert ? 0xFFB8472A : 0xFFB87414);
        int bronze = muted ? 0xFF374151 : (alert ? 0xFF7A2622 : 0xFF7D4B0C);
        int rim = muted ? 0x66E5E7EB : 0x99FFF8D2;
        int eyeCore = muted ? 0xFF4B5563 : (alert ? 0xFFFF3D57 : 0xFF10F5A0);
        int eyeGlow = muted ? 0x226B7280 : (alert ? 0x66FF2D46 : 0x7710F5A0);
        int eyeSpec = muted ? 0x55FFFFFF : 0xEEFFFFFF;

        if (!muted) {
            glow(cx, cy, size * 0.72f, ((alert ? 0x44 : 0x30) << 24) | ((alert ? from : 0xFFD24D) & 0xFFFFFF));
        }

        // Darker bronze back-shadow layer for sculpted thickness
        nvgBeginPath(vg);
        nvgMoveTo(vg, cx - 7.3f * u, cy - 1.1f * u);
        nvgLineTo(vg, cx - 1.9f * u, cy - 0.1f * u);
        nvgLineTo(vg, cx - 1.9f * u, cy + 2.9f * u);
        nvgLineTo(vg, cx - 5.5f * u, cy + 1.9f * u);
        nvgClosePath(vg);
        nvgMoveTo(vg, cx + 7.3f * u, cy - 1.1f * u);
        nvgLineTo(vg, cx + 1.9f * u, cy - 0.1f * u);
        nvgLineTo(vg, cx + 1.9f * u, cy + 2.9f * u);
        nvgLineTo(vg, cx + 5.5f * u, cy + 1.9f * u);
        nvgClosePath(vg);
        nvgRoundedRect(vg, cx - 3.9f * u, cy - 5.8f * u, 7.8f * u, 6.2f * u, 1.9f * u);
        nvgRoundedRect(vg, cx - 2.85f * u, cy - 0.3f * u, 5.7f * u, 7.2f * u, 1.6f * u);
        nvgFillColor(vg, color(bronze, colA));
        nvgFill(vg);

        // Outstretched beveled wings
        NVGPaint wingPaint = nvgLinearGradient(vg, cx - 7.4f * u, cy - 2f * u, cx + 7.4f * u, cy + 2.8f * u,
                color(goldTop, colA), color(goldDeep, colB), paintA);
        nvgBeginPath(vg);
        nvgMoveTo(vg, cx - 7.2f * u, cy - 1.6f * u);
        nvgLineTo(vg, cx - 2.0f * u, cy - 0.6f * u);
        nvgLineTo(vg, cx - 2.0f * u, cy + 2.2f * u);
        nvgLineTo(vg, cx - 5.6f * u, cy + 1.2f * u);
        nvgClosePath(vg);
        nvgMoveTo(vg, cx + 7.2f * u, cy - 1.6f * u);
        nvgLineTo(vg, cx + 2.0f * u, cy - 0.6f * u);
        nvgLineTo(vg, cx + 2.0f * u, cy + 2.2f * u);
        nvgLineTo(vg, cx + 5.6f * u, cy + 1.2f * u);
        nvgClosePath(vg);
        nvgFillPaint(vg, wingPaint);
        nvgFill(vg);

        // Wing feather accent ridges
        nvgBeginPath(vg);
        nvgMoveTo(vg, cx - 6.0f * u, cy - 0.6f * u);
        nvgLineTo(vg, cx - 2.5f * u, cy + 0.1f * u);
        nvgMoveTo(vg, cx + 6.0f * u, cy - 0.6f * u);
        nvgLineTo(vg, cx + 2.5f * u, cy + 0.1f * u);
        nvgStrokeWidth(vg, Math.max(0.6f, 0.75f * u));
        nvgStrokeColor(vg, color(bronze, colA));
        nvgStroke(vg);

        // Main sculpted metallic torso & head gradient
        NVGPaint bodyPaint = nvgLinearGradient(vg, cx - 3.6f * u, cy - 6.4f * u, cx + 3.6f * u, cy + 6.4f * u,
                color(goldTop, colA), color(goldDeep, colB), paintA);
        nvgBeginPath(vg);
        nvgRoundedRect(vg, cx - 3.7f * u, cy - 6.3f * u, 7.4f * u, 6.0f * u, 1.8f * u);
        nvgRoundedRect(vg, cx - 2.65f * u, cy - 0.7f * u, 5.3f * u, 7.1f * u, 1.45f * u);
        nvgFillPaint(vg, bodyPaint);
        nvgFill(vg);

        // Inner raised chest plate + crossed arms groove
        nvgBeginPath(vg);
        nvgRoundedRect(vg, cx - 1.85f * u, cy + 0.6f * u, 3.7f * u, 2.7f * u, 0.7f * u);
        nvgFillColor(vg, color(goldMid, colA));
        nvgFill(vg);
        nvgBeginPath(vg);
        nvgMoveTo(vg, cx - 1.85f * u, cy + 1.9f * u);
        nvgLineTo(vg, cx + 1.85f * u, cy + 1.9f * u);
        nvgStrokeWidth(vg, Math.max(0.55f, 0.7f * u));
        nvgStrokeColor(vg, color(bronze, colA));
        nvgStroke(vg);

        // Nose ridge & top-edge specular sheen
        nvgBeginPath(vg);
        nvgRoundedRect(vg, cx - 0.65f * u, cy - 2.3f * u, 1.3f * u, 1.9f * u, 0.4f * u);
        nvgFillColor(vg, color(goldDeep, colA));
        nvgFill(vg);
        nvgBeginPath(vg);
        nvgMoveTo(vg, cx - 2.6f * u, cy - 5.6f * u);
        nvgLineTo(vg, cx + 2.6f * u, cy - 5.6f * u);
        nvgStrokeWidth(vg, Math.max(0.6f, 0.85f * u));
        nvgStrokeColor(vg, color(rim, colA));
        nvgLineCap(vg, NVG_ROUND);
        nvgStroke(vg);

        // Dark recessed eye sockets + glowing emerald eyes + specular dots
        float exL = cx - 1.5f * u, exR = cx + 1.5f * u, ey = cy - 3.3f * u;
        nvgBeginPath(vg);
        nvgCircle(vg, exL, ey, 1.25f * u);
        nvgCircle(vg, exR, ey, 1.25f * u);
        nvgFillColor(vg, color(0xFF1A1610, colA));
        nvgFill(vg);

        if (!muted) {
            glow(exL, ey, 2.3f * u, eyeGlow);
            glow(exR, ey, 2.3f * u, eyeGlow);
        }
        nvgBeginPath(vg);
        nvgCircle(vg, exL, ey, 0.88f * u);
        nvgCircle(vg, exR, ey, 0.88f * u);
        nvgFillColor(vg, color(eyeCore, colA));
        nvgFill(vg);

        nvgBeginPath(vg);
        nvgCircle(vg, exL - 0.28f * u, ey - 0.28f * u, 0.30f * u);
        nvgCircle(vg, exR - 0.28f * u, ey - 0.28f * u, 0.30f * u);
        nvgFillColor(vg, color(eyeSpec, colA));
        nvgFill(vg);

        if (!muted) {
            nvgBeginPath(vg);
            nvgMoveTo(vg, cx, cy + 4.1f * u);
            nvgLineTo(vg, cx + 0.72f * u, cy + 4.85f * u);
            nvgLineTo(vg, cx, cy + 5.6f * u);
            nvgLineTo(vg, cx - 0.72f * u, cy + 4.85f * u);
            nvgClosePath(vg);
            nvgFillColor(vg, color(eyeCore, colA));
            nvgFill(vg);
        }
    }
}
