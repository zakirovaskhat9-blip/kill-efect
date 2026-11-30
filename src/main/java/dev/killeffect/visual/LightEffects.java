package dev.killeffect.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.killeffect.EffectSettings.Visual;
import net.minecraft.world.phys.Vec3;

import static dev.killeffect.visual.Easing.*;
import static dev.killeffect.visual.EffectRender.Layer.*;
import static dev.killeffect.visual.EffectRender.rgb;
import static dev.killeffect.visual.Geometry.*;

final class LightEffects {
    private LightEffects() {}

    static void heavenly(EffectRender scene, PoseStack pose, Visual style, double p) {
        double alpha = style.opacity * (1 - cue(p, .53, 1, style.speed, style.smoothing))
            * (1 - phase(p, .93, 1, 1));
        var mesh = scene.mesh(pose, LIGHT);
        for (int i = 0; i < 5; i++) {
            double radius = .035 + i * .045;
            int color = rgb(i == 0 ? style.highlight : style.color, style.brightness,
                alpha * (i == 0 ? .95 : .58 / i));
            cylinder(mesh, 28, .016, 96, radius, radius, color, color);
        }
        for (int ring = 0; ring < 6; ring++) {
            double r0 = ring / 6.0, r1 = (ring + 1) / 6.0;
            int inner = rgb(0xFFFFFF, style.brightness, alpha * (1 - phase(r0, 0, 1, 1)));
            int outer = rgb(0xFFFFFF, style.brightness, alpha * (1 - phase(r1, 0, 1, 1)));
            for (int j = 0; j < 32; j++) {
                double a = j * TAU / 32, b = (j + 1) * TAU / 32;
                mesh.vertex(polar(a, r0 * .38, .019), inner);
                mesh.vertex(polar(b, r0 * .38, .019), inner);
                mesh.vertex(polar(b, r1 * .38, .019), outer);
                mesh.vertex(polar(a, r1 * .38, .019), outer);
            }
        }
    }

    static void lightning(EffectRender scene, PoseStack pose, Visual style, long seed, double p, double t, double dist) {
        int count = dist > 1600 ? 17 : 24;
        double tSpeed = t * style.speed;
        double travel = phase(p, 0, .125, style.smoothing);
        double brightness = style.brightness * (.87 + .13 * Math.sin(tSpeed * 66));
        double pulse = .63 + .37 * Math.pow(Math.cos(tSpeed * 21), 8);
        double alpha = style.opacity * pulse * (1 - phase(p, .15, 1, style.smoothing));
        var mesh = scene.mesh(pose, LIGHT);

        Vec3[] trunk = new Vec3[count + 1];
        trunk[0] = Vec3.ZERO;
        double shape = tSpeed * 22;
        int key = (int) shape;
        double blend = phase(shape - key, 0, 1, style.smoothing);
        for (int i = 1; i <= count; i++) {
            double q = i / (double) count;
            double sway = .63 + q * .95;
            double x = change(seed, i * 2, key, blend) * sway + .47 * Math.sin(i * .72);
            double z = change(seed, i * 2 + 1, key, blend) * sway + .63 * Math.cos(i * .53);
            trunk[i] = new Vec3(x, q * 15.5, z);
        }
        for (int i = 1; i <= count; i++) {
            double start = (count - i) / (double) count;
            double reach = unit((travel - start) * count);
            if (reach == 0) continue;
            double width = .048 + noise(seed, i + 120) * .066 + .036 * (1 - i / (double) count);
            bolt(mesh, trunk[i], trunk[i].lerp(trunk[i - 1], reach), width, alpha, brightness, style);
        }

        int branches = dist > 1600 ? 7 : 12;
        for (int j = 0; j < branches; j++) {
            int anchor = 2 + (int) (noise(seed, 200 + j) * (count - 2));
            if ((count - anchor) / (double) count > travel) continue;
            Vec3 from = trunk[anchor];
            double azimuth = j * 2.39996 + noise(seed, 240 + j);
            double length = 1.3 + noise(seed, j + 90) * 3.6;
            double direction = (j % 4 == 0) ? .38 : -.48;
            double width = .009 + noise(seed, 340 + j) * .039;
            int segments = 3 + (int) (noise(seed, 390 + j) * 4);
            for (int i = 1; i <= segments; i++) {
                double q = i / (double) segments;
                double dx = change(seed, 2000 + j * 16 + i * 2, key, blend) * .49;
                double dz = change(seed, 2001 + j * 16 + i * 2, key, blend) * .49;
                Vec3 to = trunk[anchor].add(Math.cos(azimuth) * length * q + dx,
                    length * direction * q + .19 * Math.sin(i * 2.3), Math.sin(azimuth) * length * q + dz);
                bolt(mesh, from, to, width * (1.14 - q), alpha * (.74 - .43 * q), brightness, style);
                if (i == 2 && (j & 1) == 0) {
                    Vec3 twig = to.add(Math.cos(azimuth + .8) * .94, -.61, Math.sin(azimuth + .8) * .94);
                    bolt(mesh, to, twig, width * .42, alpha * .36, brightness, style);
                }
                from = to;
            }
        }

        double flash = phase(p, .077, .114, 1) * (1 - phase(p, .132, .36, 1)) * style.opacity;
        if (flash > .005) {
            var glow = scene.mesh(pose, GLOW);
            horizontalSprite(glow, new Vec3(0, .035, 0), 2.12, 0, rgb(style.color, brightness, flash * .59));
            horizontalSprite(glow, new Vec3(0, .04, 0), .66, .17, rgb(style.highlight, brightness, flash * .9));
            for (int i = 0; i < 11; i++) {
                Vec3 end = polar(i * 2.4, .55 + noise(seed, i + 800), .1 + noise(seed, i + 900) * .63);
                rod(mesh, new Vec3(0, .065, 0).lerp(end, p), end, .024, .001, 4,
                    rgb(style.highlight, brightness, flash * .61));
            }
        }
    }

    private static double change(long seed, int index, int key, double blend) {
        return mix(noise(seed, index + key * 3239), noise(seed, index + (key + 1) * 3239), blend) * 2 - 1;
    }

    private static void bolt(EffectRender.Mesh mesh, Vec3 from, Vec3 to, double width, double alpha,
                             double brightness, Visual style) {
        rod(mesh, from, to, width * .45, width * .46, 5, rgb(style.highlight, brightness, alpha * .87));
        rod(mesh, from, to, width * 1.18, width * 1.22, 5, rgb(style.color, brightness, alpha * .43));
        rod(mesh, from, to, width * 2.75, width * 2.96, 5, rgb(style.color, brightness, alpha * .105));
    }
}
