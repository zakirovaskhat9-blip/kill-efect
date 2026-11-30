package dev.killeffect;

import com.terraformersmc.modmenu.api.ModMenuApi;
import dev.killeffect.ui.SettingsScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

@SuppressWarnings("UnstableApiUsage")
public final class ClientSmoke implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        try (var world = context.worldBuilder().create()) {
            testScene(context, world);
        } catch (IOException | ReflectiveOperationException e) {
            throw new AssertionError("Kill Effect client test failed", e);
        }
    }

    private static void testScene(ClientGameTestContext context, TestSingleplayerContext world)
        throws IOException, ReflectiveOperationException {
        var server = world.getServer();
        server.runCommand("forceload add -24 -24 24 24");
        context.waitTicks(20);
        server.runCommand("fill -18 159 -18 18 159 18 minecraft:stone");
        server.runCommand("time set midnight");
        server.runCommand("weather clear");
        server.runCommand("tp @a 0.5 160 0.5 0 11");
        world.getClientWorld().waitForChunksRender();

        context.runOnClient(mc -> {
            var integration = FabricLoader.getInstance().getEntrypoints("modmenu", ModMenuApi.class).stream()
                .filter(entry -> entry instanceof ModMenuIntegration).findFirst().orElseThrow();
            mc.setScreen(integration.getModConfigScreenFactory().create(mc.screen));
        });
        context.waitForScreen(SettingsScreen.class);
        context.takeScreenshot("killeffect-settings");
        context.runOnClient(mc -> {
            mc.setScreen(null);
            mc.options.hideGui = true;
        });
        context.waitTicks(10);
        Path baseline = context.takeScreenshot("killeffect-baseline");

        for (EffectSettings.Effect effect : EffectSettings.Effect.values()) {
            context.runOnClient(mc -> {
                var style = KillEffect.settings.effects.get(effect);
                style.seconds = 4;
                KillEffect.EFFECTS.previewKill(mc, null, effect);
            });
            int wait = switch (effect) {
                case LIGHTNING -> 13;
                case DEVIL_HAND -> 42;
                case UFO -> 43;
                case HEAVENLY_BEAM -> 22;
            };
            context.waitTicks(wait);
            Path image = context.takeScreenshot("killeffect-" + effect.name().toLowerCase(java.util.Locale.ROOT));
            require(pixelDifference(baseline, image) > 75, "No visible framebuffer change for " + effect);
        }
        context.waitTicks(90);

        var waves = dev.killeffect.visual.WorldEffects.class.getDeclaredField("waves");
        var kills = dev.killeffect.visual.WorldEffects.class.getDeclaredField("kills");
        waves.setAccessible(true);
        kills.setAccessible(true);
        context.runOnClient(mc -> {
            KillEffect.settings.killEffect = EffectSettings.Effect.LIGHTNING;
            KillEffect.settings.mace.speed = 7;
            KillEffect.settings.camera.shake.enabled = true;
            KillEffect.settings.camera.sway.enabled = true;
            mc.options.hideGui = false;
        });

        var victim = server.computeOnServer(instance -> {
            var player = instance.getPlayerList().getPlayers().getFirst();
            var pig = EntityType.PIG.create(player.level(), EntitySpawnReason.COMMAND);
            if (pig == null) throw new AssertionError("Could not create test pig");
            pig.setNoAi(true);
            pig.setPos(.5, 160, 7);
            player.level().addFreshEntity(pig);
            return pig.getUUID();
        });
        context.waitTicks(10);
        server.runOnServer(instance -> {
            var player = instance.getPlayerList().getPlayers().getFirst();
            var level = player.level();
            var pig = (net.minecraft.world.entity.LivingEntity) level.getEntity(victim);
            require(pig != null && pig.hurtServer(level, level.damageSources().mace(player), 200),
                "Integrated server did not accept the mace damage");
        });
        context.waitFor(mc -> nonEmpty(waves) && nonEmpty(kills), 60);
        require(context.computeOnClient(mc -> Math.abs(mc.player.getYRot()) < .01), "Camera effect changed aiming yaw");
        context.takeScreenshot("killeffect-mace-and-kill");

        Path output = context.computeOnClient(mc -> {
            Path folder = mc.gameDirectory.toPath().resolve("smoke-replays").toAbsolutePath();
            var r = KillEffect.settings.replay;
            r.enabled = true;
            r.fps = 30;
            r.bitrate = 3;
            r.resolution = EffectSettings.Resolution.P720;
            r.hardware = false;
            r.folder = folder.toString();
            KillEffect.REPLAY.configure(r);
            return folder;
        });
        context.waitFor(mc -> KillEffect.REPLAY.status().getString().startsWith("Recording"), 400);
        context.runOnClient(mc -> KillEffect.EFFECTS.previewKill(mc, null, EffectSettings.Effect.DEVIL_HAND));
        context.waitTicks(50);
        context.runOnClient(mc -> KillEffect.REPLAY.save(mc));
        context.waitFor(mc -> hasReplay(output), 240);
        context.runOnClient(mc -> {
            KillEffect.settings.replay.enabled = false;
            KillEffect.REPLAY.configure(KillEffect.settings.replay);
        });
        KillEffect.LOGGER.info("Client smoke passed: Mod Menu, four visual previews, mace damage and kill, aim, and GPU capture to MP4.");
    }

    private static boolean nonEmpty(java.lang.reflect.Field field) {
        try {
            return !((List<?>) field.get(KillEffect.EFFECTS)).isEmpty();
        } catch (IllegalAccessException e) {
            throw new AssertionError(e);
        }
    }

    private static boolean hasReplay(Path folder) {
        if (!Files.isDirectory(folder)) return false;
        try (var files = Files.list(folder)) {
            return files.anyMatch(path -> path.getFileName().toString().startsWith("Kill Effect ")
                && path.getFileName().toString().endsWith(".mp4"));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static int pixelDifference(Path first, Path second) throws IOException {
        var a = ImageIO.read(first.toFile());
        var b = ImageIO.read(second.toFile());
        require(a != null && b != null && a.getWidth() == b.getWidth() && a.getHeight() == b.getHeight(), "Invalid screenshots");
        int changed = 0;
        for (int y = a.getHeight() / 10; y < a.getHeight() * 8 / 10; y++) {
            for (int x = a.getWidth() / 5; x < a.getWidth() * 4 / 5; x++) {
                int p = a.getRGB(x, y), q = b.getRGB(x, y);
                int difference = Math.abs((p & 255) - (q & 255))
                    + Math.abs((p >> 8 & 255) - (q >> 8 & 255))
                    + Math.abs((p >> 16 & 255) - (q >> 16 & 255));
                if (difference > 55) changed++;
            }
        }
        return changed;
    }

    private static void require(boolean result, String message) {
        if (!result) throw new AssertionError(message);
    }
}
