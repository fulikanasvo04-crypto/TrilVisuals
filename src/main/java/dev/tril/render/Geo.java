package dev.tril.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

/** Small helpers for POSITION_COLOR quads. */
final class Geo {
    /** Emits both windings, so the quad is visible from either side. */
    static void quad(VertexConsumer vc, PoseStack.Pose pose, float[] a, int ca, float[] b, int cb, float[] c, int cc, float[] d, int cd) {
        v(vc, pose, a, ca); v(vc, pose, b, cb); v(vc, pose, c, cc); v(vc, pose, d, cd);
        v(vc, pose, d, cd); v(vc, pose, c, cc); v(vc, pose, b, cb); v(vc, pose, a, ca);
    }

    private static void v(VertexConsumer vc, PoseStack.Pose pose, float[] p, int color) {
        vc.addVertex(pose, p[0], p[1], p[2]).setColor(color);
    }

    static int lerp(int a, int b, float t) {
        t = Math.clamp(t, 0f, 1f);
        int r = (int) (((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
        int g = (int) (((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        int bl = (int) ((a & 255) + ((b & 255) - (a & 255)) * t);
        return 0xFF000000 | r << 16 | g << 8 | bl;
    }

    static int alpha(int color, float a) {
        return (int) (Math.clamp(a, 0f, 1f) * 255) << 24 | color & 0xFFFFFF;
    }

    static int rgb(float r, float g, float b) {
        return 0xFF000000 | (int) r << 16 | (int) g << 8 | (int) b;
    }
}
