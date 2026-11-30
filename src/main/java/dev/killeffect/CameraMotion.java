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

    private record Motion(Pulse pulse, boolean soft) {}
    private final java.util.ArrayList<Motion> motions = new java.util.ArrayList<>();

    private void enqueue(long now, EffectSettings.Motion settings, boolean soft) {
        if (motions.size() == 32) motions.removeFirst();
        motions.add(new Motion(new Pulse(now,settings),soft));
    }

    public void hit(EffectSettings.Camera camera) {
        long now = System.nanoTime();
        if (camera.shake.enabled) enqueue(now,camera.shake,false);
        if (camera.sway.enabled) enqueue(now,camera.sway,true);
    }

    public void preview(EffectSettings.Motion settings, boolean soft) {
        clear();
        enqueue(System.nanoTime(),settings,soft);
    }

    public void clear() { motions.clear(); }

    public void apply(PoseStack pose, long now) {
        double roll = 0, dolly = 0;
        for (int i=motions.size()-1;i>=0;i--) {
            var motion = motions.get(i);
            var pulse = motion.pulse;
            double p = pulse.progress(now);
            if (p>=1) { motions.remove(i); continue; }
            if (p<0) continue;
            double t=p*pulse.seconds*pulse.speed;
            double attack = motion.soft ? .28 : .09, decay = motion.soft ? .34 : .12;
            double force=pulse.intensity*Easing.phase(p,0,attack,pulse.smoothing)
                *(1-Easing.phase(p,decay,1,pulse.smoothing));
            if (motion.soft) {
                roll+=force*1.35*Math.sin(t*7);
                dolly+=force*.11*Math.sin(t*4.4);
            } else {
                roll+=force*(1.8*Math.sin(t*48)+.65*Math.sin(t*83));
                dolly+=force*.055*Math.sin(t*42);
            }
        }
        if (dolly!=0) pose.translate(0,0,Math.clamp(dolly,-.18,.18));
        if (roll!=0) pose.mulPose(Axis.ZP.rotationDegrees((float)Math.clamp(roll,-4,4)));
    }
}
