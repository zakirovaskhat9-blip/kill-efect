package dev.killeffect.replay;

import dev.killeffect.KillEffect;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.Locale;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.LockSupport;

final class ReplaySession {
    private static final int FRAME_POOL = 3;
    private static final long MIN_FREE_BYTES = 128L * 1024 * 1024;
    private static final String PREFIX = ".killeffect-buffer-";
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");

    final ReplayCapture.Plan plan;
    private final Minecraft mc;
    private final ScheduledExecutorService control;
    private final AtomicReference<byte[]> latest = new AtomicReference<>();
    private final ArrayBlockingQueue<byte[]> free = new ArrayBlockingQueue<>(FRAME_POOL);
    private final AtomicLong frames = new AtomicLong();
    private final AtomicBoolean saving = new AtomicBoolean();

    private volatile Path spool;
    private volatile Process process;
    private volatile boolean acceptingFrames;
    private volatile boolean stopping;
    private volatile boolean exited;
    private volatile boolean failed;
    private volatile String encoder;
    private volatile boolean audio;
    private Thread worker;
    private ScheduledFuture<?> monitor;
    private int oldest;
    private int complete;
    private long diskCheck;

    ReplaySession(Minecraft mc, ReplayCapture.Plan plan, ScheduledExecutorService control) {
        this.mc = mc;
        this.plan = plan;
        this.control = control;
    }

    void start() {
        monitor = control.scheduleWithFixedDelay(this::maintain, 100, 150, TimeUnit.MILLISECONDS);
        worker = Thread.ofVirtual().name("Kill Effect frame encoder").start(this::record);
    }

    private void record() {
        try {
            Files.createDirectories(plan.folder());
            clearAbandoned(plan.folder());
            checkDiskSpace(plan.folder());
            spool = Files.createTempDirectory(plan.folder(), PREFIX + ProcessHandle.current().pid() + "-");
            try {
                encoder = Ffmpeg.selectEncoder(plan);
            } catch (IOException e) {
                fail("killeffect.replay.ffmpeg_missing", e);
                return;
            }
            if (encoder == null) {
                fail("killeffect.replay.encoder_missing", null);
                return;
            }
            if (stopping) return;

            if (plan.options().audio()) {
                audio = Ffmpeg.audioAvailable(plan);
                if (!audio && !stopping) ReplayCapture.notice(mc, "killeffect.replay.audio_unavailable");
            }
            if (stopping) return;
            for (int i = 0; i < FRAME_POOL; i++) free.add(new byte[plan.frameBytes()]);

            process = Ffmpeg.encode(plan, encoder, audio, spool);
            acceptingFrames = true;
            try (OutputStream input = process.getOutputStream()) {
                writeFrames(input);
            }

            if (!stopping) fail("killeffect.replay.encoder_failed", null);
            else process.waitFor(900, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception | OutOfMemoryError e) {
            if (!stopping) fail("killeffect.replay.encoder_failed", e);
        } finally {
            acceptingFrames = false;
            Process child = process;
            if (child != null && child.isAlive()) child.toHandle().destroyForcibly();
            latest.set(null);
            free.clear();
            exited = true;
            if (control.isShutdown()) tryCleanup();
        }
    }

    private void writeFrames(OutputStream input) throws IOException {
        long interval = 1_000_000_000L / plan.options().fps();
        long next = System.nanoTime();
        byte[] previous = null;
        while (!stopping && process.isAlive()) {
            long now = System.nanoTime();
            if (now < next) {
                LockSupport.parkNanos(next - now);
                continue;
            }
            byte[] frame = latest.getAndSet(null);
            if (frame != null) {
                if (previous != null) recycleFrame(previous);
                previous = frame;
            }
            if (previous != null) {
                input.write(previous);
                frames.incrementAndGet();
            }
            // Repeat the most recent frame when rendering runs below the selected frame rate.
            next = Math.max(next + interval, now - interval * 2);
        }
    }

    boolean canRead() {
        return acceptingFrames && !stopping && !failed;
    }

    byte[] takeFrame() { return free.poll(); }
    void recycleFrame(byte[] frame) { free.offer(frame); }

    void offerFrame(byte[] frame) {
        byte[] superseded = latest.getAndSet(frame);
        if (superseded != null) recycleFrame(superseded);
    }

    Component status() {
        if (failed) return Component.translatable("killeffect.replay.unavailable");
        if (!canRead() || frames.get() < plan.options().fps()) return Component.translatable("killeffect.replay.buffering");
        return Component.translatable(audio ? "killeffect.replay.recording_audio" : "killeffect.replay.recording", encoder);
    }

    void captureError(Throwable error) {
        fail("killeffect.replay.readback_failed", error);
        stop();
    }

    private void fail(String message, Throwable error) {
        failed = true;
        ReplayCapture.notice(mc, message);
        if (error != null) KillEffect.LOGGER.warn("Replay Capture failed", error);
    }

    void stop() {
        if (stopping) return;
        stopping = true;
        if (worker != null) worker.interrupt();
        try {
            control.schedule(() -> {
                Process child = process;
                if (child != null && child.isAlive()) child.toHandle().destroyForcibly();
            }, 1300, TimeUnit.MILLISECONDS);
        } catch (RejectedExecutionException e) {
            Process child = process;
            if (child != null && child.isAlive()) child.toHandle().destroyForcibly();
        }
    }

    private Path segment(int index) {
        return spool.resolve(String.format(Locale.ROOT, "capture-%08d.ts", index));
    }

    private void scan() {
        while (Files.isRegularFile(segment(complete + 1))) complete++;
    }

    private void maintain() {
        try {
            if (exited && !saving.get()) {
                tryCleanup();
                monitor.cancel(false);
                return;
            }
            if (spool == null) return;
            scan();
            if (!saving.get()) {
                int expired = complete - plan.options().seconds() - 2;
                while (oldest < expired) Files.deleteIfExists(segment(oldest++));
            }
            long now = System.nanoTime();
            if (!stopping && now > diskCheck) {
                diskCheck = now + 10_000_000_000L;
                checkDiskSpace(spool);
            }
        } catch (IOException | RuntimeException e) {
            if (!stopping) {
                fail("killeffect.replay.storage_failed", e);
                stop();
            }
        }
    }

    void requestSave() {
        long captured = frames.get();
        if (failed) {
            ReplayCapture.notice(mc, "killeffect.replay.unavailable");
        } else if (spool == null || captured < plan.options().fps() / 2 || stopping) {
            ReplayCapture.notice(mc, "killeffect.replay.buffering");
        } else if (!saving.compareAndSet(false, true)) {
            ReplayCapture.notice(mc, "killeffect.replay.saving");
        } else {
            ReplayCapture.notice(mc, "killeffect.replay.saving");
            double target = captured / (double) plan.options().fps();
            control.execute(() -> awaitSegment(target, System.nanoTime() + 2_500_000_000L));
        }
    }

    private void awaitSegment(double target, long deadline) {
        scan();
        if (!exited && complete < Math.ceil(target) && System.nanoTime() < deadline && !control.isShutdown()) {
            control.schedule(() -> awaitSegment(target, deadline), 95, TimeUnit.MILLISECONDS);
            return;
        }
        double end = Math.min(target, complete);
        int first = Math.max(oldest, (int) Math.ceil(end - plan.options().seconds()));
        int last = Math.min(complete, (int) Math.ceil(end));
        if (last <= first) {
            saving.set(false);
            ReplayCapture.notice(mc, "killeffect.replay.buffering");
            if (exited && control.isShutdown()) tryCleanup();
            return;
        }
        Thread.ofVirtual().name("Kill Effect MP4 export").start(() -> export(first, last, end - first));
    }

    private void export(int first, int last, double duration) {
        Path partial = null;
        Process mux = null;
        try {
            Path manifest = spool.resolve("clip.ffconcat");
            StringBuilder list = new StringBuilder("ffconcat version 1.0\n");
            for (int i = first; i < last; i++) {
                list.append("file ").append(segment(i).getFileName()).append("\nduration 1.000000\n");
            }
            Files.writeString(manifest, list, StandardCharsets.UTF_8);
            partial = Files.createTempFile(plan.folder(), ".rendering-", ".mp4");
            mux = Ffmpeg.export(plan, manifest, partial, duration);
            if (!mux.waitFor(120, TimeUnit.SECONDS) || mux.exitValue() != 0 || Files.size(partial) < 1024) {
                throw new IOException("FFmpeg could not mux the selected replay");
            }

            String suffix = partial.getFileName().toString().substring(".rendering-".length());
            Path finalPath = plan.folder().resolve("Kill Effect " + STAMP.format(LocalDateTime.now()) + "-" + suffix);
            try {
                Files.move(partial, finalPath, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(partial, finalPath);
            }
            if (plan.options().notification()) ReplayCapture.notice(mc, "killeffect.replay.saved",
                finalPath.getFileName().toString());
            KillEffect.LOGGER.info("Replay saved to {}", finalPath);
        } catch (IOException | InterruptedException | RuntimeException e) {
            ReplayCapture.notice(mc, "killeffect.replay.save_failed");
            KillEffect.LOGGER.warn("Could not export replay", e);
        } finally {
            if (mux != null && mux.isAlive()) mux.toHandle().destroyForcibly();
            if (partial != null) {
                try {
                    Files.deleteIfExists(partial);
                } catch (IOException e) {
                    KillEffect.LOGGER.debug("Could not delete partial replay", e);
                }
            }
            saving.set(false);
            if (exited && control.isShutdown()) tryCleanup();
        }
    }

    private static void checkDiskSpace(Path path) throws IOException {
        if (Files.getFileStore(path).getUsableSpace() < MIN_FREE_BYTES) {
            throw new IOException("Less than 128 MiB free in the replay folder");
        }
    }

    private synchronized void tryCleanup() {
        Path folder = spool;
        if (folder == null || saving.get() || !exited) return;
        try {
            if (failed) {
                Path log = folder.resolve("encode.log");
                if (Files.isRegularFile(log)) {
                    try (var input = Files.newInputStream(log)) {
                        String details = new String(input.readNBytes(4096), StandardCharsets.UTF_8).strip();
                        if (!details.isBlank()) KillEffect.LOGGER.warn("FFmpeg: {}", details);
                    }
                }
            }
            removeSpool(folder);
        } catch (IOException e) {
            KillEffect.LOGGER.debug("Replay buffer cleanup failed", e);
        } finally {
            spool = null;
        }
    }

    private static void clearAbandoned(Path parent) {
        try (var found = Files.newDirectoryStream(parent, PREFIX + "*")) {
            for (Path path : found) {
                String name = path.getFileName().toString().substring(PREFIX.length());
                int split = name.indexOf('-');
                if (split < 1 || !name.substring(split + 1).matches("[0-9]+")) continue;
                try {
                    long pid = Long.parseLong(name.substring(0, split));
                    if (pid > 0 && ProcessHandle.of(pid).filter(ProcessHandle::isAlive).isEmpty()
                        && Files.isDirectory(path, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
                        removeSpool(path);
                    }
                } catch (IllegalArgumentException | IOException ignored) {
                    // A foreign directory or a buffer currently being removed.
                }
            }
        } catch (IOException ignored) {
            // Recording can still proceed in a fresh buffer.
        }
    }

    private static void removeSpool(Path folder) throws IOException {
        try (var entries = Files.list(folder)) {
            for (Path entry : entries.sorted(Comparator.naturalOrder()).toList()) {
                String name = entry.getFileName().toString();
                if (name.matches("capture-[0-9]{8}\\.ts|encode\\.log|export\\.log|clip\\.ffconcat")) {
                    Files.deleteIfExists(entry);
                }
            }
        }
        Files.deleteIfExists(folder);
    }
}
