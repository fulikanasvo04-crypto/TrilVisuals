package dev.tril.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

/** Small helpers for POSITION_COLOR quads. */
final class Geo {
    /** Emits both windings, so the quad is visible from either side. */
    static void quad(VertexConsumer vc, PoseStack.Pose pose, float[] a, int ca, float[] b, int cb, float[] c, int cc, float[] d, int cd) {
        quadRaw(vc, pose, a[0], a[1], a[2], ca, b[0], b[1], b[2], cb, c[0], c[1], c[2], cc, d[0], d[1], d[2], cd);
    }

    /** Zero-allocation double-sided quad emitter taking raw primitive coordinates. */
    static void quadRaw(VertexConsumer vc, PoseStack.Pose pose,
                        float ax, float ay, float az, int ca,
                        float bx, float by, float bz, int cb,
                        float cx, float cy, float cz, int cc,
                        float dx, float dy, float dz, int cd) {
        vc.addVertex(pose, ax, ay, az).setColor(ca);
        vc.addVertex(pose, bx, by, bz).setColor(cb);
        vc.addVertex(pose, cx, cy, cz).setColor(cc);
        vc.addVertex(pose, dx, dy, dz).setColor(cd);
        vc.addVertex(pose, dx, dy, dz).setColor(cd);
        vc.addVertex(pose, cx, cy, cz).setColor(cc);
        vc.addVertex(pose, bx, by, bz).setColor(cb);
        vc.addVertex(pose, ax, ay, az).setColor(ca);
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
