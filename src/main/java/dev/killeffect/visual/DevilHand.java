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

final class DevilHand {
    private static final Vec3[] KNUCKLES = {
        new Vec3(-.67, -.15, .06), new Vec3(-.44, .39, .01), new Vec3(-.12, .47, .01),
        new Vec3(.21, .43, .01), new Vec3(.5, .32, .01)
    };
    private static final double[][] BONES = {
        {.57, .43, .26}, {.66, .46, .31}, {.79, .51, .35}, {.73, .46, .29}, {.57, .37, .23}
    };
    private static final double[] SPLAY = {-1.02, -.28, -.06, .13, .32};

    private DevilHand() {}

    static void draw(EffectRender scene, PoseStack pose, Visual style, long seed, double p, double t,
                     PlayerCopy.Renderer bodies, PlayerCopy copy, Vec3 right, Vec3 up) {
        double opening = cue(p, 0, .22, style.speed, style.smoothing)
            * (1 - cue(p, .80, 1, style.speed, style.smoothing));
        portal(scene, pose, style, p, t, opening, seed);

        double rise = cue(p, .075, .26, style.speed, style.smoothing);
        double grip = cue(p, .25, .45, style.speed, style.smoothing);
        double lift = cue(p, .39, .65, style.speed, style.smoothing);
        double crush = cue(p, .60, .73, style.speed, style.smoothing);
        double descend = cue(p, .735, .98, style.speed, style.smoothing);
        double y = mix(-1.6, .64, rise) + lift * 1.96 - descend * 4.08;
        double close = grip * .83 + crush * .17 - descend * .12;
        double skinOpacity = style.opacity * (1 - phase(p, .92, 1, 1));

        if (copy != null && p >= .16 && p < .79) {
            double visible = phase(p, .16, .23, 1) * (1 - cue(p, .63, .78, style.speed, style.smoothing));
            double bodyY = lift * 1.96 + .08 * grip;
            bodies.draw(scene, pose, copy, bodyY, 1 - .27 * crush, 9 + grip * 10 + 17 * crush, close, t,
                style.opacity * visible);
        }
        smoke(scene, pose, style, seed, p, t, lift, right, up);
        if (p < .065 || p > .98) return;

        pose.pushPose();
        pose.translate(0, y, -.49);
        pose.mulPose(Axis.ZP.rotationDegrees((float) (-12 + rise * 10 + descend * 19 + 3 * Math.sin(t * 4) * (1 - close))));
        pose.mulPose(Axis.YP.rotationDegrees((float) (-12 + grip * 18)));
        var obsidian = scene.mesh(pose, skinOpacity > .995 ? HAND : HAND_FADE);
        var light = scene.mesh(pose, LIGHT);
        int leather = blend(0x291E2C, style.color, .15);
        int plate = blend(0x524050, style.color, .27);
        int horn = blend(0x756270, style.highlight, .23);
        double flame = (.81 + .19 * Math.sin(t * 15 + seed % 13));
        int hot = rgb(style.color, style.brightness, skinOpacity * flame * .72);
        int glow = rgb(style.highlight, style.brightness, skinOpacity * flame * .53);

        Vec3 wrist = new Vec3(-.15, -.67, -.07);
        loft(obsidian, new Vec3(-.27, -2.85, -.13), new Vec3(-.23, -1.21, -.17), .35, .38, .51, 12,
            leather, style.brightness, skinOpacity);
        loft(obsidian, new Vec3(-.23, -1.21, -.17), wrist, .39, .44, .60, 12, plate, style.brightness, skinOpacity);
        loft(obsidian, wrist, new Vec3(-.03, .13, 0), .54, .66, .55, 12, leather, style.brightness, skinOpacity);
        loft(obsidian, new Vec3(-.03, .13, 0), new Vec3(.015, .46, .01), .71, .53, .43, 12,
            plate, style.brightness, skinOpacity);

        for (int i = 0; i < KNUCKLES.length; i++) {
            Vec3 joint = KNUCKLES[i];
            int veinKey = 80 + i * 6;
            Vec3 pulsePoint = new Vec3(-.22 + noise(seed, veinKey) * .48, -.37 + noise(seed, veinKey + 1) * .22, .286);
            Vec3 veinStart = new Vec3(-.4 + i * .123, -1.8 + i * .11, .15 + i * .012);
            Vec3 veinTip = joint.add(0, -.08, .184);
            rod(light, veinStart, pulsePoint, .018, .025, 4, hot);
            rod(light, pulsePoint, veinTip, .023, .011, 4, hot);
            rod(light, pulsePoint.add(-.021, -.034, .014), veinTip.add(.004, 0, .014), .007, .004, 4, glow);
            finger(obsidian, light, joint, i, close, t, plate, horn, hot, style.brightness, skinOpacity);
        }
        pose.popPose();
    }

    private static void finger(EffectRender.Mesh mesh, EffectRender.Mesh light, Vec3 root, int index, double grip,
                               double t, int plate, int horn, int vein, double brightness, double opacity) {
        boolean thumb = index == 0;
        double bend = .17 + grip * (thumb ? 1.46 : 1.19);
        double spread = SPLAY[index] * (1 - .65 * grip);
        double radius = thumb ? .177 : .148 - (index == 4 ? .028 : 0);
        Vec3 from = root;
        for (int joint = 0; joint < 3; joint++) {
            double curling = bend * (.53 + joint * .53) - .13 + Math.sin(t * 6 + index * 1.5) * .032 * (1 - grip);
            double side = spread + (thumb ? grip * .21 * joint : -.14 * spread * joint);
            double length = BONES[index][joint];
            Vec3 vector = new Vec3(Math.sin(side) * Math.cos(curling), Math.cos(side) * Math.cos(curling),
                Math.sin(curling)).scale(length);
            Vec3 to = from.add(vector);
            double startRadius = radius * (1 - .18 * joint);
            loft(mesh, from.subtract(vector.scale(.13)), to.add(vector.scale(.03)), startRadius, startRadius * .79,
                .83, 8, plate, brightness, opacity);
            if (joint < 2) {
                Vec3 direction = vector.normalize();
                loft(mesh, to.subtract(direction.scale(.085)), to.add(direction.scale(.095)), startRadius * 1.02,
                    startRadius * .96, .91, 8, blend(plate, horn, .19), brightness, opacity);
            }
            double surface = startRadius * .83;
            rod(light, from.add(0, 0, surface), to.add(0, 0, surface * .79), .013, .006, 4, vein);
            from = to;
        }

        double length = thumb ? .35 : .41;
        Vec3 clawKnuckle = from.add(Math.sin(spread) * .07, .1 - grip * .22, length * (.36 + grip * .15));
        Vec3 tip = clawKnuckle.add(-Math.sin(spread) * .05, .11 - grip * .28, length * .43);
        loft(mesh, from.add(0, -.028, -.031), clawKnuckle, radius * .67, radius * .37, .74, 7,
            horn, brightness, opacity);
        loft(mesh, clawKnuckle, tip, radius * .37, .003, .62, 7, blend(horn, 0xE2B0A9, .35), brightness, opacity);
    }

    private static void loft(EffectRender.Mesh mesh, Vec3 from, Vec3 to, double r0, double r1, double depth,
                             int sides, int color, double brightness, double opacity) {
        Vec3 direction = to.subtract(from).normalize();
        Vec3 across = new Vec3(1, 0, 0).subtract(direction.scale(direction.x)).normalize();
        Vec3 front = across.cross(direction);
        for (int i = 0; i < sides; i++) {
            double a = TAU * i / sides;
            double b = TAU * (i + 1) / sides;
            Vec3 aOff = across.scale(Math.cos(a)).add(front.scale(Math.sin(a) * depth));
            Vec3 bOff = across.scale(Math.cos(b)).add(front.scale(Math.sin(b) * depth));
            double shade = .58 + .40 * Math.max(0, .64 * aOff.z - .4 * aOff.x + .2 * aOff.y);
            if ((i & 1) == 0) shade *= 1.13;
            int lit = rgb(color, brightness * shade, opacity);
            mesh.tex(from.add(aOff.scale(r0)), i / (float) sides, 1, lit);
            mesh.tex(from.add(bOff.scale(r0)), (i + 1f) / sides, 1, lit);
            mesh.tex(to.add(bOff.scale(r1)), (i + 1f) / sides, 0, lit);
            mesh.tex(to.add(aOff.scale(r1)), i / (float) sides, 0, lit);
        }
    }

    private static void portal(EffectRender scene, PoseStack pose, Visual style, double p, double t,
                               double opening, long seed) {
        if (opening < .015) return;
        double radius = 1.76 * opening;
        var portal = scene.mesh(pose, PORTAL);
        horizontalSprite(portal, new Vec3(0, .026, 0), radius * 1.19, -t * .41,
            rgb(blend(0x38222F, style.color, .36), style.brightness, style.opacity * opening));
        var rays = scene.mesh(pose, LIGHT);
        var glow = scene.mesh(pose, GLOW);
        horizontalSprite(glow, new Vec3(0, .034, 0), radius * 1.3, 0,
            rgb(style.color, style.brightness, .27 * style.opacity * opening));
        for (int i = 0; i < 13; i++) {
            double a = i * TAU / 13 + t * .15;
            double rough = noise(seed, i + 100);
            Vec3 from = polar(a, radius * (.51 + rough * .19), .039);
            Vec3 bent = polar(a + .052, radius * .83, .04);
            Vec3 to = polar(a + .115 - rough * .038, radius * (.98 + .32 * rough), .039);
            double strength = .5 + .5 * Math.sin(t * 9 + i * 2.1);
            int red = rgb(style.color, style.brightness, opening * style.opacity * (.2 + strength * .48));
            rod(rays, from, bent, .014, .019, 4, red);
            rod(rays, bent, to, .019, .001, 4, red);
        }
    }

    private static void smoke(EffectRender scene, PoseStack pose, Visual style, long seed, double p, double t,
                              double lift, Vec3 right, Vec3 up) {
        if (p < .62 || p >= .94) return;
        var mesh = scene.mesh(pose, SMOKE);
        for (int i = 0; i < 22; i++) {
            double start = .62 + noise(seed, i + 430) * .10;
            if (p < start) continue;
            double age = unit((p - start) / (.94 - start));
            double a = i * 2.39996 + age * .9;
            double r = (age * .89 + .06) * (.46 + noise(seed, i + 470));
            Vec3 point = polar(a, r, lift * 1.64 + .54 + age * 1.22 + noise(seed, i + 510) * .43);
            double intensity = phase(age, 0, .19, 1) * (1 - phase(age, .28, 1, 1)) * style.opacity;
            int color = blend(0x241C2B, style.color, noise(seed, i + 620) * .32);
            billboard(mesh, point, .21 + age * .46, .24 + age * .48, right, up, t * .64 + i,
                rgb(color, style.brightness, .72 * intensity));
        }
    }
}
