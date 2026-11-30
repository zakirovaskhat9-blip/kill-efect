package dev.killeffect;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.io.IOException;

public final class EffectSettings {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("kill-effect.json");
    public boolean lightning = true;
    public boolean devilHand = true;
    public boolean ufo = true;
    public boolean heavenlyBeam = true;
    public boolean randomKillEffect = true;
    public float beamSeconds = 2;
    public boolean maceWave = true;
    public float maceRadius = 20;
    public float maceWidth = 0.5f;
    public boolean cameraEffects = false;
    public boolean replayEnabled = false;
    public int replaySeconds = 30;
    public static EffectSettings load() throws IOException {
        if (!Files.exists(FILE)) return new EffectSettings();
        EffectSettings settings = GSON.fromJson(Files.readString(FILE), EffectSettings.class);
        return settings == null ? new EffectSettings() : settings;
    }
    public void save() throws IOException {
        Files.createDirectories(FILE.getParent());
        Files.writeString(FILE, GSON.toJson(this));
    }
}
