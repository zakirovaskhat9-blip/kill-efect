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
    }
    public static final Settings SETTINGS = new Settings();
    @Override public void onInitializeClient() {
        LOGGER.info("Kill Effect client scaffold initialized");
    }
}
