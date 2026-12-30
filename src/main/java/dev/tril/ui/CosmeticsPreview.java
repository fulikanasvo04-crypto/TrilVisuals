package dev.tril.ui;

import com.mojang.blaze3d.opengl.GlTexture;
import dev.tril.config.Config;
import dev.tril.modules.Modules;
import dev.tril.render.Canvas;
import dev.tril.render.CosmeticsModel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Rotatable 3D showcase: the player's skin and the selected cosmetics, projected and depth-sorted for NanoVG. */
final class CosmeticsPreview {
    private static final float PIXEL = 0.9375f / 16f;
    private static final double PITCH_COS = Math.cos(0.14), PITCH_SIN = Math.sin(0.14);
    private static final Map<Integer, Integer> images = new HashMap<>();
    private static final List<Face> faces = new ArrayList<>();

    /** Player parts: x, y, z, width, height, depth (skin pixels), then base and outer layer texture origins. */
    private static final int[][] PARTS = {
            {-4, 24, -4, 8, 8, 8, 0, 0, 32, 0},
            {-4, 12, -2, 8, 12, 4, 16, 16, 16, 32},
            {4, 12, -2, 4, 12, 4, 40, 16, 40, 32},
            {-8, 12, -2, 4, 12, 4, 32, 48, 48, 48},
            {0, 0, -2, 4, 12, 4, 0, 16, 0, 32},
            {-4, 0, -2, 4, 12, 4, 16, 48, 0, 48}};

    private static double yaw = 0.55, phase;
    private static float lastX;
    private static boolean dragging;

    private interface Face {
        float depth();

        void draw(Canvas c);
    }

    private record Quad(float depth, float[] p, int c0, int c1, int c2, int c3) implements Face {
        public void draw(Canvas c) {
            c.quad3d(p, c0, c1, c2, c3);
        }
    }

    private record Skin(float depth, int image, int u, int v, int w, int h, float[] a, float[] b, float[] d,
                        float shade) implements Face {
        public void draw(Canvas c) {
            c.skinFace(image, u, v, w, h, a[0], a[1], b[0], b[1], d[0], d[1], shade);
        }
    }

    /** Orthographic camera: at() returns screen x, screen y and depth (larger = nearer). */
    private static final class View extends CosmeticsModel.Body {
        private final float cx, ground, scale;

        View(float cx, float ground, float scale) {
            this.cx = cx;
            this.ground = ground;
            this.scale = scale;
        }

        @Override
        public float[] at(double x, double y, double z) {
            double cos = Math.cos(yaw), sin = Math.sin(yaw);
            double rx = x * cos + z * sin, rz = -x * sin + z * cos;
            return new float[]{
                    (float) (cx - rx * scale),
                    (float) (ground - (y * PITCH_COS - rz * PITCH_SIN) * scale),
                    (float) (rz * PITCH_COS + y * PITCH_SIN)};
        }

        @Override
        public void quad(float[] a, int ca, float[] b, int cb, float[] c, int cc, float[] d, int cd) {
            faces.add(new Quad((a[2] + b[2] + c[2] + d[2]) / 4,
                    new float[]{a[0], a[1], b[0], b[1], c[0], c[1], d[0], d[1]}, ca, cb, cc, cd));
        }
    }

    static void draw(Canvas c, float x, float y, float w, float h, float dt) {
        var m = Modules.COSMETICS;
        c.gradient(x, y, w, h, 12, Config.from() & 0x00FFFFFF | 0x2A000000, Config.to() & 0x00FFFFFF | 0x12000000);
        c.roundedOutline(x, y, w, h, 12, 1, 0x40FFFFFF);

        if (!Input.left) dragging = false;
        if (Input.leftClick && Input.over(x, y, w, h)) {
            dragging = true;
            lastX = Input.x;
        }
        if (dragging) {
            yaw -= (Input.x - lastX) * 0.022;
            lastX = Input.x;
        }

        float speed = m.getFloat("speed", 100f) / 100f;
        phase += dt * 2.6 * speed;
        double time = (System.currentTimeMillis() % 1_000_000) / 1000.0 * speed;
        float scale = Math.min(w / 2.55f, (h - 70) / 2.35f);
        View view = new View(x + w / 2, y + h - 46, scale);

        c.clip(x, y, w, h);
        c.fillDisc(x + w / 2, y + h - 46, scale * 0.75f, scale * 0.13f, 0, Config.accent() & 0x00FFFFFF | 0x66000000,
                Config.accent() & 0x00FFFFFF);
        faces.clear();
        player(c, view);
        // Same anchor heights as a standing player in the world
        CosmeticsModel.draw(view, time, 1.90f, 1.78f, 1.42f, 0f, 0f, (float) phase, false);
        if (m.getInt("acc", 1) == 4) orb(view, time, m.getFloat("size", 100f) / 100f);
        faces.sort(Comparator.comparingDouble(Face::depth));
        for (Face face : faces) face.draw(c);
        c.unclip();

        c.centered(Text.t("Зажмите ЛКМ и крутите", "Drag to rotate"), x + w / 2, y + h - 16, 9.5f, false, Canvas.MUTED);
        if (!m.enabled) c.centered(Text.t("Косметика выключена", "Cosmetics are off"), x + w / 2, y + 16, 9.5f, true, Canvas.MUTED);
    }

    /** The world's orb pet follows the player; here it simply hovers by the shoulder. */
    private static void orb(View view, double time, float size) {
        double cy = 1.7 + Math.sin(time * 2.5) * 0.1, r = 0.12 * size;
        int color = Config.accent();
        for (int i = 0; i < 16; i++) {
            double a = Math.PI * 2 * i / 16 + time * 2.4, b = a + Math.PI / 8;
            view.quad(view.at(0.68 + Math.cos(a) * r * 1.7, cy + Math.sin(a) * r * 0.5, Math.sin(a) * r * 1.7), color,
                    view.at(0.68 + Math.cos(b) * r * 1.7, cy + Math.sin(b) * r * 0.5, Math.sin(b) * r * 1.7), color,
                    view.at(0.68 + Math.cos(b) * r * 1.4, cy + Math.sin(b) * r * 0.4, Math.sin(b) * r * 1.4), color,
                    view.at(0.68 + Math.cos(a) * r * 1.4, cy + Math.sin(a) * r * 0.4, Math.sin(a) * r * 1.4), color);
        }
        float[] top = view.at(0.68, cy + r, 0), bottom = view.at(0.68, cy - r, 0);
        float[] left = view.at(0.68 - r, cy, 0), right = view.at(0.68 + r, cy, 0);
        view.quad(top, 0xFFFFFFFF, right, color, bottom, color, left, 0xFFFFFFFF);
    }

    private static void player(Canvas c, View view) {
        Minecraft mc = Minecraft.getInstance();
        Identifier id = mc.player != null ? mc.player.getSkin().body().texturePath()
                : DefaultPlayerSkin.get(mc.getUser().getProfileId()).body().texturePath();
        var texture = mc.getTextureManager().getTexture(id);
        if (texture == null || !(texture.getTexture() instanceof GlTexture gl)) return;
        int glId = gl.glId();
        c.nearest(glId);
        Integer image = images.get(glId);
        if (image == null) images.put(glId, image = c.wrapTexture(glId, 64, 64));

        for (int[] part : PARTS) {
            box(view, image, part, part[6], part[7], 0);
            box(view, image, part, part[8], part[9], part[1] == 24 ? 0.5f : 0.25f);
        }
    }

    private static void box(View view, int image, int[] part, int u, int v, float grow) {
        int w = part[3], h = part[4], d = part[5];
        double x0 = (part[0] - grow) * PIXEL, x1 = (part[0] + w + grow) * PIXEL;
        double y0 = (part[1] - grow) * PIXEL, y1 = (part[1] + h + grow) * PIXEL;
        double z0 = (part[2] - grow) * PIXEL, z1 = (part[2] + d + grow) * PIXEL;
        double sin = Math.sin(yaw), cos = Math.cos(yaw);
        // front, back, right, left, top: each drawn only when its normal points at the camera
        if (cos > 0) face(view, image, u + d, v + d, w, h, view.at(x1, y1, z1), view.at(x0, y1, z1), view.at(x1, y0, z1), 1f);
        if (cos < 0) face(view, image, u + 2 * d + w, v + d, w, h, view.at(x0, y1, z0), view.at(x1, y1, z0), view.at(x0, y0, z0), 0.9f);
        if (sin < 0) face(view, image, u, v + d, d, h, view.at(x1, y1, z0), view.at(x1, y1, z1), view.at(x1, y0, z0), 0.76f);
        if (sin > 0) face(view, image, u + d + w, v + d, d, h, view.at(x0, y1, z1), view.at(x0, y1, z0), view.at(x0, y0, z1), 0.76f);
        face(view, image, u + d, v, w, d, view.at(x1, y1, z0), view.at(x0, y1, z0), view.at(x1, y1, z1), 1f);
    }

    private static void face(View view, int image, int u, int v, int w, int h, float[] a, float[] b, float[] d, float shade) {
        // centre of the parallelogram = middle of the b-d diagonal
        faces.add(new Skin((b[2] + d[2]) / 2, image, u, v, w, h, a, b, d, shade));
    }
}
