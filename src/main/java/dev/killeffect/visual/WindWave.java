package dev.killeffect.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.killeffect.EffectSettings.Wind;

import java.util.SplittableRandom;

import static dev.killeffect.visual.Easing.*;
import static dev.killeffect.visual.EffectRender.Layer.*;
import static dev.killeffect.visual.EffectRender.rgb;
import static dev.killeffect.visual.Geometry.TAU;

final class WindWave {
    private record Streak(double angle, double length, double band, double width, double phase,
                          double fade, double curl, int segments, boolean tuft) {}

    private final Streak[] streaks;
    private final Wind style;
    private final double offset;

    WindWave(Wind style, long seed) {
        this.style = style;
        SplittableRandom random = new SplittableRandom(seed);
        offset = random.nextDouble(TAU);
        int main = 16 + (int) (style.detail() * 28);
        int fine = 14 + (int) (style.detail() * 29);
        streaks = new Streak[main + fine];
        for (int i = 0; i < streaks.length; i++) {
            boolean tuft = i >= main;
            double a = (i + random.nextDouble(-.37, .37)) * TAU / (tuft ? fine : main);
            double length = TAU / main * random.nextDouble(.51, 1.49) * (tuft ? .65 : 1.37);
            double band = random.nextDouble(.04, .91);
            double width = Math.min(tuft ? .22 : random.nextDouble(.16, .31), 2 * Math.min(band, 1 - band));
            streaks[i] = new Streak(a, length, band, width, random.nextDouble(TAU), random.nextDouble(.52, .98),
                random.nextDouble(.27, .91) * (random.nextBoolean() ? 1 : -1), tuft ? 8 : 10, tuft);
        }
    }

    void draw(EffectRender scene, PoseStack pose, double p, double distance) {
        double growth = mix(p, p * p * (3 - 2 * p), style.smoothing());
        double front = mix(.52, style.radius(), growth);
        double alpha = style.opacity() * phase(p, 0, .11, .57) * (1 - phase(p, .23, 1, .64));
        if (alpha < .005) return;
        var strand = scene.mesh(pose, ALPHA);
        var glow = scene.mesh(pose, LIGHT);
        boolean lowDetail = distance > 2200;
        double width = style.width() * (.065 + .935 * Math.sqrt(growth));
        int sides = lowDetail ? 64 : 80 + (int)(style.detail() * 64);
        for (int j = 0; j < sides; j++) {
            for (int band = 0; band < 4; band++) {
                frontVertex(strand, j * TAU / sides, band, front, width, p, alpha);
                frontVertex(strand, (j + 1) * TAU / sides, band, front, width, p, alpha);
                frontVertex(strand, (j + 1) * TAU / sides, band + 1, front, width, p, alpha);
                frontVertex(strand, j * TAU / sides, band + 1, front, width, p, alpha);
            }
        }
        for (Streak s : streaks) {
            if (lowDetail && s.tuft()) continue;
            int segments = lowDetail ? s.segments / 2 : s.segments;
            double life = 1 - phase(p, s.fade * .57, Math.min(1, s.fade + .13), .7);
            double intensity = alpha * life;
            if (intensity < .018) continue;
            trace(strand, s, segments, front, width, p, intensity);
            if (!lowDetail && !s.tuft) trace(glow, s, segments, front, width, p, intensity * .26);
        }
    }

    private double irregular(double angle, double p) {
        return .085 * Math.sin(angle * 7 + offset + p * 2) + .048 * Math.sin(angle * 17 - p * 3 + offset);
    }

    private static final double[] BAND = {0, .12, .3, .65, 1};
    private static final double[] DENSITY = {.04, .55, .38, .18, 0};

    private void frontVertex(EffectRender.Mesh mesh, double a, int k, double front, double width, double p, double alpha) {
        double r = Math.max(.02, front - width * (BAND[k] + irregular(a, p) + .14));
        double flow = .82 + .18 * Math.sin(11 * a + offset - p * 4 + BAND[k] * 3);
        mesh.vertex(Math.cos(a) * r, .012 + style.height() * .22, Math.sin(a) * r,
            rgb(style.color(), style.brightness(), alpha * DENSITY[k] * flow));
    }

    private void trace(EffectRender.Mesh mesh, Streak s, int segments, double front, double spread, double p, double alpha) {
        double previousX = 0, previousY = 0, previousZ = 0;
        double previousCos = 0, previousSin = 0, previousWidth = 0, previousAlpha = 0;
        boolean connected = false;
        for (int i = 0; i <= segments; i++) {
            double u = i / (double) segments;
            double taper = Math.pow(Math.sin(Math.PI * u), .71);
            double phase = s.phase + u * (s.tuft ? 6 : 4.4) - p * 4.3;
            double bend = Math.sin(phase) * .076 + Math.cos(phase * 1.4) * .035;
            double loop = s.tuft ? Math.sin(u * TAU) * .25 * s.curl : 0;
            double a = s.angle + s.length * (u - .5 + loop)
                + (s.tuft ? .026 : .011) * s.curl * Math.cos(phase);
            double band = Math.clamp(s.band + bend + s.curl * (u - .5) * .17, .022, .978);
            double radius = Math.max(.07, front - spread * (band + irregular(a, p) + .14));
            double y = .011 + style.height() * (.34 + .33 * Math.sin(phase + 2 * u));
            double cos = Math.cos(a);
            double sin = Math.sin(a);
            double x = cos * radius;
            double z = sin * radius;
            double width = .5 * spread * s.width * taper * (.47 + .53 * (1 - p));
            width = Math.min(width, spread * Math.min(band, 1 - band));
            double centerAlpha = taper * alpha * (.52 + .48 * Math.sin(phase * .53 + 1.12) * Math.sin(phase * .53 + 1.12));
            if (connected && !(i == 5 && s.phase > 4.6)) {
                int oldColor = rgb(style.color(), style.brightness(), previousAlpha);
                int newColor = rgb(style.color(), style.brightness(), centerAlpha);
                int edge = rgb(style.color(), style.brightness(), 0);
                mesh.vertex(previousX - previousCos * previousWidth, previousY - style.height() * .17,
                    previousZ - previousSin * previousWidth, edge);
                mesh.vertex(x - cos * width, y - style.height() * .17, z - sin * width, edge);
                mesh.vertex(x, y, z, newColor);
                mesh.vertex(previousX, previousY, previousZ, oldColor);

                mesh.vertex(previousX, previousY, previousZ, oldColor);
                mesh.vertex(x, y, z, newColor);
                mesh.vertex(x + cos * width, y + style.height() * .13, z + sin * width, edge);
                mesh.vertex(previousX + previousCos * previousWidth, previousY + style.height() * .13,
                    previousZ + previousSin * previousWidth, edge);
            }
            connected = true;
            previousX = x;
            previousY = y;
            previousZ = z;
            previousCos = cos;
            previousSin = sin;
            previousWidth = width;
            previousAlpha = centerAlpha;
        }
    }
}
