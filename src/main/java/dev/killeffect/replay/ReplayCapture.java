package dev.killeffect.replay;

import dev.killeffect.EffectSettings;
import dev.killeffect.KillEffect;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;

public final class ReplayCapture implements AutoCloseable {
    record Options(boolean enabled, int seconds, EffectSettings.Resolution resolution, int fps, int bitrate,
                   int quality, boolean hardware, boolean audio, EffectSettings.AudioBackend backend,
                   String device, String folder, String ffmpeg, boolean notification) {
        Options(EffectSettings.Replay r) {
            this(r.enabled, r.seconds, r.resolution, r.fps, r.bitrate, r.quality, r.hardware, r.audio,
                r.audioBackend, r.audioDevice, r.folder, r.ffmpeg, r.notification);
        }
    }

    record Plan(Options options, Path folder, String binary, int width, int height) {
        int frameBytes() { return Math.multiplyExact(Math.multiplyExact(width, height), 4); }
    }

    private final ScheduledExecutorService control = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "Kill Effect replay buffer");
        t.setDaemon(true);
        return t;
    });
    private Options options;
    private ReplaySession session;
    private GpuReadback reader;
    private Object world;
    private long nextCapture;
    private boolean invalidPath;

    public void configure(EffectSettings.Replay settings) {
        Options newOptions = new Options(settings);
        if (newOptions.equals(options)) return;
        options = newOptions;
        invalidPath = false;
        stopSession();
    }

    public void tick(Minecraft mc) {
        if (world != mc.level) {
            world = mc.level;
            invalidPath = false;
            stopSession();
        }
        if (options == null || !options.enabled || mc.level == null || mc.player == null || invalidPath) return;

        var target = mc.getMainRenderTarget();
        if (target.width < 2 || target.height < 2) return;
        int width = options.resolution == EffectSettings.Resolution.NATIVE ? target.width & ~1 : options.resolution.width;
        int height = options.resolution == EffectSettings.Resolution.NATIVE ? target.height & ~1 : options.resolution.height;
        if (session != null && (session.plan.width() != width || session.plan.height() != height)) stopSession();
        if (session != null) return;

        try {
            Path root = mc.gameDirectory.toPath().toAbsolutePath();
            Path folder = root.resolve(options.folder).normalize();
            Path binaryPath = Path.of(options.ffmpeg);
            String binary = binaryPath.getParent() == null ? options.ffmpeg : root.resolve(binaryPath).normalize().toString();
            if ((long) width * height > 16_777_216) {
                invalidPath = true;
                notice(mc, "killeffect.replay.too_large");
                return;
            }
            session = new ReplaySession(mc, new Plan(options, folder, binary, width, height), control);
            session.start();
        } catch (InvalidPathException e) {
            invalidPath = true;
            notice(mc, "killeffect.replay.path_invalid");
        }
    }

    public void capture(Minecraft mc) {
        ReplaySession current = session;
        if (current == null || !current.canRead() || mc.level == null) {
            releaseReader();
            return;
        }
        long now = System.nanoTime();
        if (now < nextCapture) return;
        long interval = 1_000_000_000L / current.plan.options().fps();
        nextCapture = now - nextCapture > interval ? now + interval : nextCapture + interval;

        try {
            if (reader == null) reader = new GpuReadback(current.plan.width(), current.plan.height());
            reader.request(mc.getMainRenderTarget(), current);
        } catch (RuntimeException | LinkageError e) {
            current.captureError(e);
            releaseReader();
        }
    }

    public void save(Minecraft mc) {
        if (session != null) session.requestSave();
        else if (options != null && options.enabled) notice(mc, "killeffect.replay.buffering");
    }

    public Component status() {
        if (options == null || !options.enabled) return Component.translatable("killeffect.off");
        if (invalidPath) return Component.translatable("killeffect.replay.unavailable");
        if (session == null) return Component.translatable("killeffect.replay.waiting");
        return session.status();
    }

    private void stopSession() {
        if (session != null) {
            session.stop();
            session = null;
        }
        nextCapture = 0;
        releaseReader();
    }

    private void releaseReader() {
        if (reader != null) {
            reader.close();
            reader = null;
        }
    }

    static void notice(Minecraft mc, String translation, Object... parameters) {
        mc.execute(() -> mc.gui.setOverlayMessage(Component.translatable(translation, parameters), false));
    }

    @Override
    public void close() {
        stopSession();
        control.shutdown();
    }
}
