package dev.killeffect;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.EnumMap;
import java.util.concurrent.ThreadLocalRandom;

public final class EffectSettings {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("killeffect-client.json");

    public enum Effect {
        LIGHTNING(1.0, 0x77B9FF, 0xF5FAFF),
        DEVIL_HAND(3.0, 0xE0344B, 0xFF9C86),
        UFO(4.0, 0x5EF4D3, 0xCEFAFF),
        HEAVENLY_BEAM(2.0, 0x275AFF, 0xD4EEFF),
        SHATTER(2.4, 0x92777D, 0xFFF2D4),
        MISSILE(2.0, 0x7394B5, 0xFFCA78),
        DRONE(1.8, 0x949780, 0xF9B567),
        ATOMIC(3.4, 0x607A90, 0xFFDA8C);

        public final double seconds;
        public final int color;
        public final int highlight;

        Effect(double seconds, int color, int highlight) {
            this.seconds = seconds;
            this.color = color;
            this.highlight = highlight;
        }

        public String translationKey() {
            return "killeffect.effect." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final class Visual {
        public boolean enabled = true;
        public boolean inRandom = true;
        public int color;
        public int highlight;
        public double flash = .70;
        public double brightness = 1;
        public double opacity = 1;
        public double size = 1;
        public double seconds;
        public double speed = 1;
        public double smoothing;
        public int delayMs;

        private Visual() {}

        public Visual(Effect effect) {
            color = effect.color;
            highlight = effect.highlight;
            seconds = effect.seconds;
        }

        public Visual copy() {
            Visual v = new Visual();
            v.enabled = enabled;
            v.inRandom = inRandom;
            v.color = color;
            v.highlight = highlight;
            v.flash = flash;
            v.brightness = brightness;
            v.opacity = opacity;
            v.size = size;
            v.seconds = seconds;
            v.speed = speed;
            v.smoothing = smoothing;
            v.delayMs = delayMs;
            return v;
        }

        private void normalize(Effect effect) {
            color &= 0xFFFFFF;
            highlight &= 0xFFFFFF;
            flash = limit(flash,0,1,.70);
            brightness = limit(brightness, 0, 2, 1);
            opacity = limit(opacity, 0, 1, 1);
            size = limit(size, .5, 2.5, 1);
            seconds = limit(seconds, .25, 12, effect.seconds);
            speed = limit(speed, .25, 3, 1);
            delayMs = Math.clamp(delayMs, 0, 60000);
            smoothing = limit(smoothing, 0, 1, 0);
        }
    }

    public record Wind(double radius, double width, double height, double speed, int color, double brightness,
                       double opacity, double detail, double smoothing, int delayMs) {}

    public static final class Mace {
        public boolean enabled = true;
        public double radius = 20;
        public boolean headDent = true;
        public int previewSide;
        public int dentDelayMs;
        public double width = 1.6;
        public double height = 1.0 / 16;
        public double speed = 24;
        public int color = 0xF3FAFF;
        public double brightness = 1;
        public double opacity = .86;
        public double detail = .8;
        public double smoothing;
        public int delayMs;

        public Wind snapshot() {
            return new Wind(radius, width, height, speed, color, brightness, opacity, detail, smoothing, delayMs);
        }

        private void normalize() {
            radius = limit(radius, 2, 40, 20);
            width = limit(width, .125, 4, 1.6);
            previewSide = Math.clamp(previewSide,0,5);
            dentDelayMs = Math.clamp(dentDelayMs, 0, 60000);
            height = limit(height, .015625, .25, .0625);
            speed = limit(speed, 6, 60, 24);
            color &= 0xFFFFFF;
            brightness = limit(brightness, 0, 2, 1);
            opacity = limit(opacity, 0, 1, .86);
            detail = limit(detail, 0, 1, .8);
            delayMs = Math.clamp(delayMs, 0, 60000);
            smoothing = limit(smoothing, 0, 1, 0);
        }
    }

    public static final class Motion {
        public boolean enabled;
        public double intensity = .45;
        public double speed = 1;
        public double seconds = .55;
        public double smoothing;
        public int delayMs;

        private Motion() {}

        public Motion(boolean sway) {
            if (sway) {
                intensity = .35;
                seconds = .8;
            }
        }

        private void normalize() {
            intensity = limit(intensity, 0, 1, .45);
            speed = limit(speed, .25, 3, 1);
            seconds = limit(seconds, .15, 3, .55);
            delayMs = Math.clamp(delayMs, 0, 60000);
            smoothing = limit(smoothing, 0, 1, 0);
        }
    }

    public static final class Camera {
        public Motion shake = new Motion(false);
        public Motion sway = new Motion(true);

        private void normalize() {
            if (shake == null) shake = new Motion(false);
            if (sway == null) sway = new Motion(true);
            shake.normalize();
            sway.normalize();
        }
    }

    public enum Resolution {
        P720(1280, 720), P1080(1920, 1080), P1440(2560, 1440), NATIVE(0, 0);

        public final int width;
        public final int height;

        Resolution(int width, int height) {
            this.width = width;
            this.height = height;
        }
    }

    public enum AudioBackend { PULSE, DSHOW, AVFOUNDATION }

    public static final class Replay {
        public boolean enabled;
        public int seconds = 30;
        public Resolution resolution = Resolution.P1080;
        public int fps = 60;
        public int bitrate = 12;
        public int quality = 22;
        public boolean hardware = true;
        public boolean audio;
        public AudioBackend audioBackend = switch (net.minecraft.util.Util.getPlatform()) {
            case WINDOWS -> AudioBackend.DSHOW;
            case OSX -> AudioBackend.AVFOUNDATION;
            default -> AudioBackend.PULSE;
        };
        public String audioDevice = "";
        public String folder = "replays";
        public String ffmpeg = "ffmpeg";
        public boolean notification = true;

        private void normalize() {
            seconds = Math.clamp(seconds, 30, 1800);
            if (resolution == null) resolution = Resolution.P1080;
            fps = fps == 30 ? 30 : 60;
            bitrate = Math.clamp(bitrate, 2, 80);
            quality = Math.clamp(quality, 14, 32);
            if (audioBackend == null) audioBackend = new Replay().audioBackend;
            audioDevice = audioDevice == null ? "" : audioDevice.strip();
            folder = folder == null || folder.isBlank() ? "replays" : folder.strip();
            ffmpeg = ffmpeg == null || ffmpeg.isBlank() ? "ffmpeg" : ffmpeg.strip();
        }
    }

    public int format = 2;
    public Effect killEffect = Effect.LIGHTNING;
    public boolean randomKillEffect;
    public EnumMap<Effect, Visual> effects = defaults();
    public Mace mace = new Mace();
    public Camera camera = new Camera();
    public Replay replay = new Replay();

    private static EnumMap<Effect, Visual> defaults() {
        EnumMap<Effect, Visual> map = new EnumMap<>(Effect.class);
        for (Effect effect : Effect.values()) map.put(effect, new Visual(effect));
        return map;
    }

    public Effect selectEffect() {
        if (!randomKillEffect) return effects.get(killEffect).enabled ? killEffect : null;
        Effect choice = null;
        int eligible = 0;
        for (Effect effect : Effect.values()) {
            Visual v = effects.get(effect);
            if (v.enabled && v.inRandom && ThreadLocalRandom.current().nextInt(++eligible) == 0) choice = effect;
        }
        return choice;
    }

    public static EffectSettings load() {
        try {
            if (Files.isRegularFile(FILE)) {
                var element = JsonParser.parseString(Files.readString(FILE));
                if (element.isJsonObject()) {
                    JsonObject json = element.getAsJsonObject();
                    JsonObject defaults = GSON.toJsonTree(new EffectSettings()).getAsJsonObject();
                    EffectSettings settings = GSON.fromJson(merge(defaults, json), EffectSettings.class);
                    if (!json.has("effects") && !json.has("mace") && !json.has("replay")) settings.migrate(json);
                    if (!json.has("format")) {
                        Visual beam = settings.effects.get(Effect.HEAVENLY_BEAM);
                        if (beam != null && beam.color == 0xFFCF6C) beam.color = Effect.HEAVENLY_BEAM.color;
                        if (settings.mace != null && settings.mace.width == .5) settings.mace.width = 1.6;
                    }
                    settings.normalize();
                    return settings;
                }
            }
        } catch (IOException | RuntimeException e) {
            KillEffect.LOGGER.warn("Could not load Kill Effect settings", e);
        }
        return new EffectSettings();
    }

    private static JsonObject merge(JsonObject defaults, JsonObject saved) {
        saved.entrySet().forEach(entry -> {
            var existing = defaults.get(entry.getKey());
            var value = entry.getValue();
            if (value.isJsonNull()) return;
            if (existing != null && existing.isJsonObject() && value.isJsonObject()) {
                merge(existing.getAsJsonObject(), value.getAsJsonObject());
            } else {
                defaults.add(entry.getKey(), value);
            }
        });
        return defaults;
    }

    private void migrate(JsonObject json) {
        Visual beam = effects.get(Effect.HEAVENLY_BEAM);
        if (json.has("beamSeconds")) beam.seconds = json.get("beamSeconds").getAsDouble();
        String[] names = {"lightning", "devilHand", "ufo", "beam"};
        for (Effect effect : Effect.values()) {
            if (effect.ordinal() >= names.length) break;
            effects.get(effect).smoothing = legacySmoothing(json, names[effect.ordinal()] + "Smoothing");
        }
        if (json.has("maceEnabled")) mace.enabled = json.get("maceEnabled").getAsBoolean();
        if (json.has("maceRadius")) mace.radius = json.get("maceRadius").getAsDouble();
        if (json.has("maceWidth")) mace.width = json.get("maceWidth").getAsDouble();
        if (json.has("maceHeight")) mace.height = json.get("maceHeight").getAsDouble();
        mace.smoothing = legacySmoothing(json, "maceSmoothing");
        if (json.has("cameraEnabled")) camera.shake.enabled = json.get("cameraEnabled").getAsBoolean();
        camera.shake.smoothing = legacySmoothing(json, "cameraSmoothing");
        if (json.has("replayEnabled")) replay.enabled = json.get("replayEnabled").getAsBoolean();
        if (json.has("replaySeconds")) replay.seconds = json.get("replaySeconds").getAsInt();
    }

    private static double legacySmoothing(JsonObject json, String key) {
        return json.has(key) && json.get(key).getAsBoolean() ? 1 : 0;
    }

    public void normalize() {
        if (killEffect == null) killEffect = Effect.LIGHTNING;
        if (effects == null) effects = defaults();
        for (Effect effect : Effect.values()) {
            effects.computeIfAbsent(effect, Visual::new).normalize(effect);
        }
        if (mace == null) mace = new Mace();
        if (camera == null) camera = new Camera();
        if (replay == null) replay = new Replay();
        mace.normalize();
        camera.normalize();
        replay.normalize();
    }

    public void save() throws IOException {
        normalize();
        Files.createDirectories(FILE.getParent());
        Path temp = Files.createTempFile(FILE.getParent(), "killeffect-", ".tmp");
        try {
            Files.writeString(temp, GSON.toJson(this));
            try {
                Files.move(temp, FILE, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, FILE, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static double limit(double value, double low, double high, double fallback) {
        return Double.isFinite(value) ? Math.clamp(value, low, high) : fallback;
    }
}
