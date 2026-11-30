package dev.killeffect.visual;

public final class Easing {
    private Easing() {}

    public static double unit(double value) {
        return Math.clamp(value, 0, 1);
    }

    public static double mix(double from, double to, double amount) {
        return from + (to - from) * amount;
    }

    public static double phase(double progress, double start, double end, double smoothing) {
        double t = unit((progress - start) / (end - start));
        double cubic = t * t * (3 - 2 * t);
        return mix(t, cubic, .24 + .76 * smoothing);
    }

    public static double cue(double progress, double start, double end, double speed, double smoothing) {
        double middle = (start + end) * .5;
        double span = (end - start) * .5 / Math.sqrt(speed);
        return phase(progress, Math.max(0, middle - span), Math.min(1, middle + span), smoothing);
    }
}
