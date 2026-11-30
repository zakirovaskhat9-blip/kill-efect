package dev.killeffect.visual;

import net.minecraft.world.phys.Vec3;

import static dev.killeffect.visual.EffectRender.Mesh;

final class Geometry {
    static final double TAU = 2 * Math.PI;

    private Geometry() {}

    static Vec3 polar(double angle, double radius, double y) {
        return new Vec3(Math.cos(angle) * radius, y, Math.sin(angle) * radius);
    }

    static void cylinder(Mesh mesh, int sides, double y0, double y1, double radius0, double radius1,
                         int color0, int color1) {
        for (int i = 0; i < sides; i++) {
            double a = i * TAU / sides;
            double b = (i + 1) * TAU / sides;
            mesh.vertex(polar(a, radius0, y0), color0);
            mesh.vertex(polar(b, radius0, y0), color0);
            mesh.vertex(polar(b, radius1, y1), color1);
            mesh.vertex(polar(a, radius1, y1), color1);
        }
    }

    static void rod(Mesh mesh, Vec3 start, Vec3 end, double from, double to, int sides, int color) {
        Vec3 axis = end.subtract(start).normalize();
        Vec3 right = axis.cross(Math.abs(axis.y) > .9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
        Vec3 up = axis.cross(right);
        Vec3 previous = right;
        for (int side = 1; side <= sides; side++) {
            double angle = side * TAU / sides;
            Vec3 next = right.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
            mesh.quad(start.add(previous.scale(from)), start.add(next.scale(from)),
                end.add(next.scale(to)), end.add(previous.scale(to)), color);
            previous = next;
        }
    }

    static void horizontalSprite(Mesh mesh, Vec3 center, double radius, double angle, int color) {
        double x = Math.cos(angle) * radius;
        double z = Math.sin(angle) * radius;
        mesh.texQuad(center.add(-x + z, 0, -z - x), center.add(x + z, 0, z - x),
            center.add(x - z, 0, z + x), center.add(-x - z, 0, -z + x), color);
    }

    static void billboard(Mesh mesh, Vec3 center, double width, double height, Vec3 right, Vec3 up,
                          double angle, int color) {
        Vec3 x = right.scale(Math.cos(angle) * width).add(up.scale(Math.sin(angle) * width));
        Vec3 y = up.scale(Math.cos(angle) * height).subtract(right.scale(Math.sin(angle) * height));
        mesh.texQuad(center.subtract(x).add(y), center.add(x).add(y), center.add(x).subtract(y),
            center.subtract(x).subtract(y), color);
    }

    static double noise(long seed, int index) {
        long bits = (seed + index * 0x9E3779B97F4A7C15L) * 0xBF58476D1CE4E5B9L;
        bits = (bits ^ bits >>> 30) * 0x94D049BB133111EBL;
        return ((bits ^ bits >>> 31) >>> 11) * 0x1.0p-53;
    }
}
