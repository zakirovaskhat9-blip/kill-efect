package dev.killeffect;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.killeffect.visual.Easing;

public final class CameraMotion {
    private record Pulse(long start, double seconds, double speed, double intensity, double smoothing) {
        Pulse(long start, EffectSettings.Motion settings) {
            this(start + settings.delayMs * 1_000_000L, settings.seconds, settings.speed, settings.intensity, settings.smoothing);
        }

        double progress(long now) {
            return (now - start) / (seconds * 1_000_000_000.0);
        }
    }

    private Pulse shake;
    private Pulse sway;

    public void hit(EffectSettings.Camera camera) {
        long now = System.nanoTime();
        if (camera.shake.enabled) shake = new Pulse(now, camera.shake);
        if (camera.sway.enabled) sway = new Pulse(now, camera.sway);
    }

    public void preview(EffectSettings.Motion settings, boolean soft) {
        clear();
        if (soft) sway = new Pulse(System.nanoTime(), settings);
        else shake = new Pulse(System.nanoTime(), settings);
    }

    public void clear() {
        shake = null;
        sway = null;
    }

    public void apply(PoseStack pose, long now) {
        double roll = 0;
        double dolly = 0;
        if (shake != null) {
            double p = shake.progress(now);
            if (p >= 1) {
                shake = null;
            } else if (p >= 0) {
                double t = p * shake.seconds * shake.speed;
                double envelope = Easing.phase(p, 0, .09, shake.smoothing)
                    * (1 - Easing.phase(p, .12, 1, shake.smoothing));
                double force = shake.intensity * envelope;
                roll += force * (1.8 * Math.sin(t * 48) + .65 * Math.sin(t * 83));
                dolly += force * .055 * Math.sin(t * 42);
            }
        }
        if (sway != null) {
            double p = sway.progress(now);
            if (p >= 1) {
                sway = null;
            } else if (p >= 0) {
                double t = p * sway.seconds * sway.speed;
                double envelope = Easing.phase(p, 0, .28, sway.smoothing)
                    * (1 - Easing.phase(p, .34, 1, sway.smoothing));
                double force = sway.intensity * envelope;
                roll += force * 1.35 * Math.sin(t * 7);
                dolly += force * .11 * Math.sin(t * 4.4);
            }
        }
        if (dolly != 0) pose.translate(0, 0, dolly);
        if (roll != 0) pose.mulPose(Axis.ZP.rotationDegrees((float) roll));
    }
}
