package dev.killeffect.replay;

import dev.killeffect.EffectSettings;
import dev.killeffect.visual.Easing;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.concurrent.TimeUnit;

public final class ReplaySmoke {
    public static void main(String[] args) throws Exception {
        verifyCurves();
        Path temp = Files.createTempDirectory("kill-effect-replay-test-");
        try {
            verifyExport(temp);
        } finally {
            try (var paths = Files.walk(temp)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
    }

    private static void verifyCurves() {
        for (double smoothing : new double[] {0, .5, 1}) {
            double previous = -1;
            for (int i = 0; i <= 200; i++) {
                double p = Easing.phase(i / 200.0, .1, .9, smoothing);
                require(p >= previous && p >= 0 && p <= 1, "Smoothing must be continuous and monotonic");
                previous = p;
            }
            require(previous == 1 && Easing.phase(0, .1, .9, smoothing) == 0, "Smoothing must preserve endpoints");
        }
        System.out.println("Animation curves preserve start, end and monotonic progress.");
    }

    private static void verifyExport(Path temp) throws Exception {
        var options = new ReplayCapture.Options(true, 30, EffectSettings.Resolution.P720, 30, 2, 22,
            false, false, EffectSettings.AudioBackend.PULSE, "", "", "ffmpeg", false);
        var plan = new ReplayCapture.Plan(options, temp, "ffmpeg", 320, 180);
        String encoder = Ffmpeg.selectEncoder(plan);
        require("libx264".equals(encoder), "Software H.264 encoder did not initialize");

        Process encode = Ffmpeg.encode(plan, encoder, false, temp);
        try {
            byte[] pixels = new byte[plan.frameBytes()];
            for (int i = 0; i < pixels.length; i += 4) {
                pixels[i] = (byte) (i / 4 % 320);
                pixels[i + 1] = (byte) (i / 1280);
                pixels[i + 3] = (byte) 255;
            }
            try (var stream = encode.getOutputStream()) {
                for (int frame = 0; frame < 123; frame++) {
                    pixels[2] = (byte) (2 * frame);
                    stream.write(pixels);
                }
            }
            require(encode.waitFor(20, TimeUnit.SECONDS) && encode.exitValue() == 0,
                "Segment encoder failed: " + Files.readString(temp.resolve("encode.log")));
        } finally {
            if (encode.isAlive()) encode.destroyForcibly();
        }

        for (int i = 0; i < 5; i++) {
            require(Files.size(temp.resolve("capture-%08d.ts".formatted(i))) > 0, "A video segment is missing");
        }
        Path list = temp.resolve("clip.ffconcat");
        Files.writeString(list, "ffconcat version 1.0\nfile capture-00000001.ts\nduration 1.000000\n"
            + "file capture-00000002.ts\nduration 1.000000\n"
            + "file capture-00000003.ts\nduration 1.000000\n");
        Path clip = temp.resolve("clip.mp4");
        Process mux = Ffmpeg.export(plan, list, clip, 2.43);
        try {
            require(mux.waitFor(20, TimeUnit.SECONDS) && mux.exitValue() == 0 && Files.size(clip) > 1024,
                "MP4 export failed: " + Files.readString(temp.resolve("export.log")));
        } finally {
            if (mux.isAlive()) mux.destroyForcibly();
        }

        Process probe = new ProcessBuilder("ffprobe", "-v", "error", "-show_entries", "format=duration",
            "-of", "default=noprint_wrappers=1:nokey=1", clip.toString()).redirectErrorStream(true).start();
        String output = new String(probe.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        require(probe.waitFor(10, TimeUnit.SECONDS) && probe.exitValue() == 0, "MP4 duration could not be read");
        double seconds = Double.parseDouble(output.strip());
        require(Math.abs(seconds - 2.43) < .08, "Unexpected MP4 duration: " + seconds);

        Process decode = new ProcessBuilder("ffmpeg", "-v", "error", "-xerror", "-i", clip.toString(),
            "-f", "null", "-").inheritIO().start();
        try {
            require(decode.waitFor(20, TimeUnit.SECONDS) && decode.exitValue() == 0, "MP4 playback decoding failed");
        } finally {
            if (decode.isAlive()) decode.destroyForcibly();
        }
        System.out.println("Encoded five H.264 segments, exported the requested MP4 range and decoded it successfully.");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
