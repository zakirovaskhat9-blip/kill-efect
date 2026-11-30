package dev.killeffect.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.killeffect.EffectSettings.Visual;
import net.minecraft.world.phys.Vec3;

import static dev.killeffect.visual.Easing.*;
import static dev.killeffect.visual.EffectRender.Layer.*;
import static dev.killeffect.visual.EffectRender.blend;
import static dev.killeffect.visual.EffectRender.rgb;
import static dev.killeffect.visual.Geometry.*;

final class Saucer {
    // Concentric cross section ordered from the underside to the cockpit.
    private static final double[] RADII = {.04, .42, .75, 1.17, 1.63, 1.89, 1.99, 1.91, 1.65, 1.2, .73, .57};
    private static final double[] HEIGHTS = {-.34, -.34, -.30, -.21, -.135, -.06, .014, .101, .20, .31, .34, .36};
    private static final int[] METALS = {
        0x24323F, 0x40515B, 0x202B36, 0x566575, 0x81949E, 0x343F50,
        0x747D90, 0xBAC3CC, 0x8090A0, 0x4A6071, 0x869BA6
    };
    private static final double HOVER_HEIGHT = 5.45;

    private Saucer() {}

    static void draw(EffectRender scene, PoseStack pose, Visual style, long seed, double p, double t,
                     PlayerCopy.Renderer bodies, PlayerCopy copy) {
        double arrival = cue(p, 0, .25, style.speed, style.smoothing);
        double departure = cue(p, .82, 1, style.speed, style.smoothing);
        double y = HOVER_HEIGHT + (1 - arrival) * (1 - arrival) * 9
            + departure * departure * 19 + Math.sin(t * 3.7 * style.speed) * .13;
        double shipAlpha = style.opacity * phase(p, 0, .11, 1) * (1 - phase(p, .91, 1, 1));
        double spin = t * style.speed * 1.4 + departure * 2.2;

        pose.pushPose();
        pose.translate(0, y, 0);
        pose.mulPose(Axis.YP.rotation((float) spin));
        pose.mulPose(Axis.ZP.rotationDegrees((float) (14 * (1 - arrival) - 10 * departure)));
        hull(scene, pose, style, seed, t, shipAlpha);
        pose.popPose();

        double on = cue(p, .20, .36, style.speed, style.smoothing)
            * (1 - cue(p, .74, .84, style.speed, style.smoothing));
        if (on > .004) tractor(scene, pose, style, y - .34, on * style.opacity, t * style.speed);
        if (copy != null && p > .13 && p < .78) {
            double lift = cue(p, .315, .753, style.speed, style.smoothing);
            double bodyAlpha = phase(p, .13, .21, 1) * (1 - phase(p, .708, .768, 1));
            double bodyY = lift * (y - .69) + Math.sin(t * 5.8) * .10 * lift;
            bodies.draw(scene, pose, copy, bodyY, 1 - .37 * phase(lift, .76, 1, 1),
                12 * Math.sin(lift * 7) * lift + 8, .24 + lift * .47, t, style.opacity * bodyAlpha);
        }
    }

    private static void hull(EffectRender scene, PoseStack pose, Visual style, long seed, double t, double alpha) {
        var panels = scene.mesh(pose, alpha > .995 ? SHIP : SHIP_FADE);
        var solid = scene.mesh(pose, alpha > .995 ? SOLID : ALPHA);
        var light = scene.mesh(pose, LIGHT);
        var glow = scene.mesh(pose, GLOW);
        int sectors = 36;
        for (int j = 0; j < METALS.length; j++) {
            for (int i = 0; i < sectors; i++) {
                double a = i * TAU / sectors;
                double b = (i + 1) * TAU / sectors;
                double c = (a + b) * .5;
                double shade = .84 + .16 * Math.cos(c - .7) + .14 * noise(seed, i / 3 + j * 31);
                int color = blend(METALS[j], style.color, j == 4 ? .39 : .12);
                int lit = rgb(color, style.brightness * shade, alpha);
                double gap = j > 5 && i % 3 == 0 ? .013 : 0;
                panels.texQuad(polar(a + gap, RADII[j], HEIGHTS[j]), polar(b, RADII[j], HEIGHTS[j]),
                    polar(b, RADII[j + 1], HEIGHTS[j + 1]), polar(a + gap, RADII[j + 1], HEIGHTS[j + 1]), lit);
            }
        }

        int edge = rgb(blend(0x5D7280, style.highlight, .45), style.brightness, alpha);
        cylinder(solid, 36, .024, .061, 1.971, 1.955, edge, edge);
        double flicker = .88 + .12 * Math.sin(t * 12);
        int emitter = rgb(style.highlight, style.brightness, alpha * .76);
        int lens = rgb(style.color, style.brightness, alpha * .51);
        cylinder(light, 28, -.354, -.332, .45, .44, lens, lens);
        cylinder(light, 28, -.356, -.337, .252, .25, emitter, emitter);
        horizontalSprite(glow, new Vec3(0, -.364, 0), .7, 0, rgb(style.color, style.brightness, alpha * .48));
        horizontalSprite(glow, new Vec3(0, -.368, 0), .33, .23, rgb(style.highlight, style.brightness, alpha * .49));

        for (int i = 0; i < 12; i++) {
            double a = i * TAU / 12;
            double brightness = style.brightness * flicker * (.5 + .5 * Math.pow(.5 + .5 * Math.sin(t * 7 - i * .52), 3));
            int cold = rgb(style.color, brightness, alpha * .86);
            int pale = rgb(style.highlight, brightness, alpha * .77);
            light.quad(polar(a - .069, 1.921, .089), polar(a + .069, 1.921, .089),
                polar(a + .054, 1.856, .134), polar(a - .054, 1.856, .134), cold);
            light.quad(polar(a - .045, 1.955, -.029), polar(a + .045, 1.955, -.029),
                polar(a + .042, 1.983, -.006), polar(a - .042, 1.983, -.006), pale);
            for (int n = 0; n < 3; n++) {
                double rib = a - .072 + n * .072;
                Vec3 from = polar(rib, .79, -.302);
                rod(solid, from, polar(rib, 1.13, -.224), .023, .021, 5, edge);
            }
        }

        // Tinted cockpit with structural framing and a visible light well.
        var glass = scene.mesh(pose, ALPHA);
        int lower = rgb(blend(0x293F54, style.color, .41), style.brightness, alpha * .81);
        int middle = rgb(blend(0x4C758C, style.highlight, .27), style.brightness, alpha * .69);
        int upper = rgb(blend(0x8497B0, style.highlight, .42), style.brightness, alpha * .61);
        cylinder(glass, 28, .334, .61, .70, .60, lower, middle);
        cylinder(glass, 28, .61, .80, .60, .38, middle, upper);
        cylinder(glass, 28, .80, .876, .38, .001, upper, upper);
        for (int i = 0; i < 8; i++) {
            double a = i * TAU / 8;
            Vec3 lowerPoint = polar(a, .705, .335);
            Vec3 middlePoint = polar(a, .61, .616);
            Vec3 upperPoint = polar(a, .385, .802);
            rod(solid, lowerPoint, middlePoint, .027, .021, 5, edge);
            rod(solid, middlePoint, upperPoint, .021, .011, 5, edge);
            rod(light, lowerPoint.add(0, .035, 0), middlePoint, .01, .004, 4,
                rgb(style.color, style.brightness, alpha * .67));
        }
    }

    private static void tractor(EffectRender scene, PoseStack pose, Visual style, double top, double alpha, double time) {
        var mesh = scene.mesh(pose, BEAM);
        var glow = scene.mesh(pose, GLOW);
        var light = scene.mesh(pose, LIGHT);
        double radius = .66 + 1.15 * Math.sqrt(unit(alpha / style.opacity));
        int mist = rgb(style.color, style.brightness, alpha * .19);
        int bright = rgb(style.highlight, style.brightness, alpha * .13);
        double offset = time * 1.67;
        int sectors = 24;
        int bands = 7;
        for (int i = 0; i < sectors; i++) {
            double a = i * TAU / sectors + time * .43;
            double b = (i + 1) * TAU / sectors + time * .43;
            float u0 = (i % 6) / 6f;
            float u1 = u0 + 1 / 6f;
            for (int k = 0; k < bands; k++) {
                double f0 = k / (double) bands;
                double f1 = (k + 1) / (double) bands;
                double r0 = mix(radius, .31, f0);
                double r1 = mix(radius, .31, f1);
                float v0 = (float) (f0 * 2 + offset);
                float v1 = (float) (f1 * 2 + offset);
                mesh.tex(polar(a, r0, Math.max(.04, f0 * top)), u0, v0, mist);
                mesh.tex(polar(b, r0, Math.max(.04, f0 * top)), u1, v0, mist);
                mesh.tex(polar(b, r1, f1 * top), u1, v1, bright);
                mesh.tex(polar(a, r1, f1 * top), u0, v1, bright);
            }
        }

        cylinder(light, 24, .027, top, radius, .35, rgb(style.color, style.brightness, alpha * .068),
            rgb(style.highlight, style.brightness, alpha * .23));
        horizontalSprite(glow, new Vec3(0, .035, 0), radius * 1.08, time * .44,
            rgb(style.color, style.brightness, alpha * .43));
        for (int i = 0; i < 11; i++) {
            double f = (i * .236 + time * .64) % 1;
            Vec3 start = polar(i * 2.39996 + time * .55, mix(radius * .81, .23, f), Math.max(.045, f * top));
            Vec3 end = start.add(-start.x * .044, .19 + .19 * f, -start.z * .044);
            rod(light, start, end, .013, .004, 4,
                rgb(style.highlight, style.brightness, alpha * .45 * Math.sin(f * Math.PI)));
        }
    }
}
