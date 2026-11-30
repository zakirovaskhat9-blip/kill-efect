package dev.killeffect.replay;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

final class Ffmpeg {
    private Ffmpeg() {}

    private static List<String> command(ReplayCapture.Plan plan) {
        return new ArrayList<>(List.of(plan.binary(), "-hide_banner", "-loglevel", "error", "-nostdin"));
    }

    static String selectEncoder(ReplayCapture.Plan plan) throws IOException, InterruptedException {
        List<String> candidates = new ArrayList<>();
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (plan.options().hardware()) {
            if (os.contains("mac")) {
                candidates.add("h264_videotoolbox");
            } else {
                candidates.addAll(List.of("h264_nvenc", "h264_qsv", "h264_amf"));
                if (os.contains("win")) candidates.add("h264_mf");
            }
        }
        candidates.add("libx264");
        for (String encoder : candidates) {
            List<String> args = command(plan);
            args.addAll(List.of("-f", "lavfi", "-i", "color=s=" + plan.width() + "x" + plan.height()
                + ":r=" + plan.options().fps(), "-frames:v", "2"));
            appendVideo(args, plan, encoder);
            args.addAll(List.of("-f", "null", "-"));
            if (works(args, 7)) return encoder;
        }
        return null;
    }

    static boolean audioAvailable(ReplayCapture.Plan plan) throws IOException, InterruptedException {
        if (plan.options().device().isBlank()) return false;
        List<String> args = command(plan);
        appendAudio(args, plan.options());
        args.addAll(List.of("-t", "0.15", "-f", "null", "-"));
        return works(args, 5);
    }

    private static boolean works(List<String> command, int timeout) throws IOException, InterruptedException {
        Process test = new ProcessBuilder(command)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .redirectError(ProcessBuilder.Redirect.DISCARD).start();
        try {
            return test.waitFor(timeout, TimeUnit.SECONDS) && test.exitValue() == 0;
        } finally {
            if (test.isAlive()) test.destroyForcibly();
        }
    }

    static Process encode(ReplayCapture.Plan plan, String encoder, boolean withAudio, Path spool) throws IOException {
        List<String> args = command(plan);
        args.addAll(List.of("-thread_queue_size", "4", "-probesize", "32", "-analyzeduration", "0",
            "-f", "rawvideo", "-pixel_format", "rgba", "-video_size", plan.width() + "x" + plan.height(),
            "-framerate", Integer.toString(plan.options().fps()), "-i", "pipe:0"));

        if (withAudio) appendAudio(args, plan.options());
        args.addAll(List.of("-map", "0:v:0"));
        appendVideo(args, plan, encoder);
        args.addAll(List.of("-force_key_frames", "expr:gte(t,n_forced*1)"));
        if (withAudio) {
            args.addAll(List.of("-map", "1:a:0", "-af", "aresample=async=1000:first_pts=0",
                "-c:a", "aac", "-b:a", "160k", "-ar", "48000", "-ac", "2"));
        } else {
            args.add("-an");
        }
        args.addAll(List.of("-f", "segment", "-segment_time", "1", "-segment_time_delta",
            Double.toString(.5 / plan.options().fps()), "-segment_format", "mpegts",
            "-segment_format_options", "mpegts_flags=+resend_headers",
            "-reset_timestamps", "1", "capture-%08d.ts"));

        return new ProcessBuilder(args).directory(spool.toFile())
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .redirectError(spool.resolve("encode.log").toFile()).start();
    }

    private static void appendVideo(List<String> args, ReplayCapture.Plan plan, String encoder) {
        var o = plan.options();
        String rate = o.bitrate() + "M";
        args.addAll(List.of("-c:v", encoder, "-pix_fmt", "yuv420p", "-g", Integer.toString(o.fps()),
            "-bf", "0", "-b:v", rate, "-maxrate", rate, "-bufsize", (o.bitrate() * 2) + "M"));
        String quality = Integer.toString(o.quality());
        switch (encoder) {
            case "libx264" -> args.addAll(List.of("-preset", "veryfast", "-tune", "zerolatency",
                "-crf", quality, "-sc_threshold", "0"));
            case "h264_nvenc" -> args.addAll(List.of("-preset", "p4", "-tune", "ll", "-rc", "vbr", "-cq", quality));
            case "h264_qsv" -> args.addAll(List.of("-preset", "veryfast", "-global_quality", quality));
            case "h264_amf" -> args.addAll(List.of("-usage", "lowlatency", "-quality", "balanced",
                "-qvbr_quality_level", quality, "-rc", "qvbr"));
            case "h264_videotoolbox" -> args.addAll(List.of("-realtime", "1", "-allow_sw", "0",
                "-q:v", Integer.toString(112 - o.quality() * 2)));
            case "h264_mf" -> args.addAll(List.of("-hw_encoding", "1", "-quality",
                Integer.toString(112 - o.quality() * 2)));
            default -> throw new IllegalArgumentException(encoder);
        }
    }

    private static void appendAudio(List<String> args, ReplayCapture.Options options) {
        String device = options.device();
        args.addAll(List.of("-thread_queue_size", "128", "-f", options.backend().name().toLowerCase(Locale.ROOT)));
        args.addAll(List.of("-i", switch (options.backend()) {
            case PULSE -> device;
            case DSHOW -> "audio=" + device;
            case AVFOUNDATION -> ":" + device;
        }));
    }

    static Process export(ReplayCapture.Plan plan, Path manifest, Path partial, double seconds) throws IOException {
        List<String> args = command(plan);
        args.addAll(List.of("-y", "-f", "concat", "-safe", "1", "-i", manifest.toString(),
            "-t", String.format(Locale.ROOT, "%.6f", seconds), "-map", "0:v:0", "-map", "0:a:0?",
            "-c", "copy", "-avoid_negative_ts", "make_zero", "-movflags", "+faststart", partial.toString()));
        return new ProcessBuilder(args)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .redirectError(manifest.resolveSibling("export.log").toFile()).start();
    }
}
