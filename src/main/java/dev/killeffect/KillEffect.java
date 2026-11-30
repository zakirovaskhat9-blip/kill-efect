package dev.killeffect;
import net.fabricmc.api.ClientModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
public final class KillEffect implements ClientModInitializer {
    private static final Logger LOGGER = LoggerFactory.getLogger("Kill Effect");
    public enum Effect { LIGHTNING, DEVIL_HAND, UFO, HEAVENLY_BEAM }
    public static final class Settings {
        public Effect killEffect = Effect.LIGHTNING;
        public boolean randomKillEffect = false;
        public boolean maceEnabled = true;
        public boolean cameraEnabled = false;
        public double beamSeconds = 2.0;
        public double maceRadius = 20.0;
        public double maceWidth = 0.5;
        public double maceHeight = 1.0 / 16.0;
        public boolean lightningSmoothing, devilHandSmoothing, ufoSmoothing, beamSmoothing, maceSmoothing, cameraSmoothing;
        public boolean replayEnabled = false;
        public int replaySeconds = 30;
    }
    private static final com.google.gson.Gson GSON = new com.google.gson.GsonBuilder().setPrettyPrinting().create();
    private static final java.nio.file.Path CONFIG = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("killeffect-client.json");
    public static Settings SETTINGS = loadSettings();
    private static Settings loadSettings() {
        try {
            if (java.nio.file.Files.exists(CONFIG)) {
                Settings s = GSON.fromJson(java.nio.file.Files.readString(CONFIG), Settings.class);
                if (s != null) {
                    if (s.killEffect == null) s.killEffect = Effect.LIGHTNING;
                    s.replaySeconds = Math.max(30, Math.min(1800, s.replaySeconds));
                    return s;
                }
            }
        } catch (Exception e) { LOGGER.warn("Cannot load Kill Effect settings", e); }
        return new Settings();
    }
    public static void saveSettings() {
        try {
            java.nio.file.Files.createDirectories(CONFIG.getParent());
            java.nio.file.Path temp = CONFIG.resolveSibling(CONFIG.getFileName() + ".tmp");
            java.nio.file.Files.writeString(temp, GSON.toJson(SETTINGS));
            java.nio.file.Files.move(temp, CONFIG, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) { LOGGER.error("Cannot save Kill Effect settings", e); }
    }
    @Override public void onInitializeClient() {
        LOGGER.info("Kill Effect client scaffold initialized");
    }
}
