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
        var saved = new EffectSettings();
        saved.effects.get(EffectSettings.Effect.UFO).delayMs = 1500;
        saved.mace.delayMs = 460;
        saved.mace.dentDelayMs = 150;
        saved.camera.shake.delayMs = 50;
        saved.camera.sway.delayMs = 1550;
        saved.save();
        var restored = EffectSettings.load();
        require(restored.effects.get(EffectSettings.Effect.UFO).delayMs == 1500
            && restored.mace.delayMs == 460 && restored.mace.dentDelayMs == 150
            && restored.camera.shake.delayMs == 50 && restored.camera.sway.delayMs == 1550, "Saved delay round trip");
        KillEffect.settings.save();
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
                case SHATTER -> 18;
                case ATOMIC, MISSILE, DRONE -> 55;
            };
            context.waitTicks(wait);
            Path image = context.takeScreenshot("killeffect-" + effect.name().toLowerCase(java.util.Locale.ROOT));
            require(pixelDifference(baseline, image) > 75, "No visible framebuffer change for " + effect);
        }
        context.waitTicks(90);
        require(SettingsScreen.parseDelay("1,5 с") == 1500 && SettingsScreen.parseDelay("150 ms") == 150
            && SettingsScreen.parseDelay("1.5 s") == 1500 && SettingsScreen.parseDelay("-3") == -1, "Delay units");
        var clock = dev.killeffect.visual.WorldEffects.class.getDeclaredField("clock");
        clock.setAccessible(true);
        var frozen = new java.util.concurrent.atomic.AtomicLong(System.nanoTime());
        java.util.function.LongSupplier real = (java.util.function.LongSupplier) clock.get(KillEffect.EFFECTS);
        try {
            clock.set(KillEffect.EFFECTS, (java.util.function.LongSupplier) frozen::get);
            for (var effect : List.of(EffectSettings.Effect.DEVIL_HAND, EffectSettings.Effect.UFO)) {
                server.runCommand("tp @a 0.5 160 0.5 0 0");
                context.waitTicks(7);
                context.runOnClient(mc -> {
                    var style = KillEffect.settings.effects.get(effect);
                    style.seconds = 4;
                    style.delayMs = 150;
                    KillEffect.EFFECTS.previewKill(mc,null,effect);
                });
                long start=frozen.get()+150_000_000L;
                double[] phases = effect==EffectSettings.Effect.UFO ? new double[]{.39,.72,.88} : new double[]{.42,.755};
                for (String view : List.of("front","side")) {
                    boolean side=view.equals("side");
                    boolean ufo=effect==EffectSettings.Effect.UFO;
                    server.runCommand(side ? "tp @a 5 160 7 90 "+(ufo?"-14":"8") : "tp @a 0.5 160 2.5 0 "+(ufo?"-14":"8"));
                    context.waitTicks(6);
                    for (double phase : phases) {
                        frozen.set(start+(long)(phase*4e9));
                        context.waitTicks(3);
                        saveView(context,effect.name()+"-"+(int)(phase*100)+"-"+view);
                    }
                }
                frozen.set(start+5_000_000_000L);
                context.waitTicks(2);
            }
            server.runCommand("tp @a 0.5 160 0.5 0 0");
            context.waitTicks(6);
            context.runOnClient(mc -> KillEffect.EFFECTS.previewDent(mc,null));
            frozen.addAndGet(180_000_000);
            server.runCommand("tp @a 0.5 161 4 0 17");
            context.waitTicks(4);
            saveView(context,"dent-crown");
            recordClips(context,world,frozen);
            writeReviewSheet();
            frozen.addAndGet(1_100_000_000L);
            context.waitTicks(2);
        } finally {
            clock.set(KillEffect.EFFECTS,real);
            server.runCommand("tp @a 0.5 160 0.5 0 11");
            context.waitTicks(6);
        }

        var zombie = server.computeOnServer(instance -> {
            var player = instance.getPlayerList().getPlayers().getFirst();
            var z = EntityType.ZOMBIE.create(player.level(), EntitySpawnReason.COMMAND);
            if (z == null) throw new AssertionError("Missing test zombie");
            z.setNoAi(true);
            z.setPos(.5,160,3);
            player.level().addFreshEntity(z);
            return z.getId();
        });
        server.runCommand("item replace entity @a weapon.mainhand with minecraft:mace");
        server.runCommand("tp @a 0.5 160 0.5 0 -4");
        context.waitFor(mc -> mc.player.getMainHandItem().is(net.minecraft.world.item.Items.MACE)
            && mc.level.getEntity(zombie)!=null,60);
        context.waitTicks(3);
        context.runOnClient(mc -> KillEffect.COMBAT.localAttack(mc,mc.level.getEntity(zombie)));
        server.runOnServer(instance -> {
            var player=instance.getPlayerList().getPlayers().getFirst();
            var z=(net.minecraft.world.entity.LivingEntity)player.level().getEntity(zombie);
            require(z.hurtServer(player.level(),player.level().damageSources().playerAttack(player),2),
                "Server rejected the test mace strike");
        });
        context.waitFor(mc -> KillEffect.EFFECTS.dentAmount((net.minecraft.world.entity.LivingEntity)mc.level.getEntity(zombie))>.04,30);
        server.runCommand("kill @e[type=minecraft:zombie]");
        server.runCommand("tp @a 0.5 160 0.5 0 11");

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
        KillEffect.LOGGER.info("Client smoke passed: Mod Menu, eight previews, confirmed damage and kill, local aim, review clips and replay export.");
    }

    private static void recordClips(ClientGameTestContext ctx,TestSingleplayerContext world,
                                    java.util.concurrent.atomic.AtomicLong clock) throws IOException {
        var server=world.getServer();
        server.runCommand("gamerule doDaylightCycle false");
        server.runCommand("time set 1000");
        var dir=Files.createDirectories(reviewDirectory().resolve("clips"));
        for(String shot:List.of("rift-side","rift-overhead","dent-directions","shatter-stairs","missile","drone","atomic")) {
            boolean rotated=shot.equals("rift-overhead"), dent=shot.startsWith("dent"), shards=shot.startsWith("shatter");
            var effect=switch(shot) {
                case "missile" -> EffectSettings.Effect.MISSILE;
                case "drone" -> EffectSettings.Effect.DRONE;
                case "atomic" -> EffectSettings.Effect.ATOMIC;
                case "shatter-stairs" -> EffectSettings.Effect.SHATTER;
                default -> EffectSettings.Effect.DEVIL_HAND;
            };
            boolean flight=effect==EffectSettings.Effect.MISSILE||effect==EffectSettings.Effect.DRONE||effect==EffectSettings.Effect.ATOMIC;
            int fps=flight?60:30;
            double seconds=dent?.9:effect.seconds;
            int frames=(int)Math.round(seconds*fps);
            int takes=dent?4:1;
            var file=dir.resolve(shot+"-"+fps+".mp4");
            var encoder=new ProcessBuilder("ffmpeg","-v","error","-y","-f","image2pipe","-framerate",Integer.toString(fps),
                "-c:v","png","-i","pipe:0","-vf","scale=trunc(iw/2)*2:trunc(ih/2)*2","-c:v","libx264","-preset","veryfast","-threads","2",
                "-pix_fmt","yuv420p","-crf","18","-movflags","+faststart",file.toString()).redirectError(ProcessBuilder.Redirect.INHERIT).start();
            try(var pipe=new java.io.BufferedOutputStream(encoder.getOutputStream())) {
                for(int take=0;take<takes;take++) {
                    server.runCommand("gamemode creative @a");
                    server.runCommand(rotated?"tp @a 7 160 7 90 0":"tp @a 0.5 160 0.5 0 0");
                    if(shards) {
                        server.runCommand("fill -1 160 6 1 160 7 minecraft:stone_brick_stairs[facing=south]");
                        server.runCommand("fill -1 160 8 1 160 9 minecraft:stone_bricks");
                    }
                    ctx.waitTicks(4);
                    final int side=new int[]{0,1,2,5}[take];
                    ctx.runOnClient(mc->{
                        mc.player.yBodyRot=rotated?90:0;
                        if(dent) {
                            KillEffect.settings.mace.dentDelayMs=0;
                            KillEffect.settings.mace.previewSide=side;
                            KillEffect.EFFECTS.previewDent(mc,null);
                        } else {
                            var v=KillEffect.settings.effects.get(effect);
                            v.seconds=effect.seconds;
                            v.size=rotated?1.55:1;
                            v.delayMs=0;
                            KillEffect.EFFECTS.previewKill(mc,null,effect);
                        }
                    });
                    server.runCommand("gamemode spectator @a");
                    String camera=flight?"0.5 160.3 -.85 0 -9":rotated?"0.5 164.5 6.95 0 88":
                        dent?"1.18 160.6 5.26 21 21":shards?"3.8 160.7 3.65 43 14":"3.85 160 7 90 14";
                    server.runCommand("tp @a "+camera);
                    ctx.waitTicks(5);
                    long start=clock.get();
                    for(int i=0;i<frames;i++) {
                        clock.set(start+Math.round(i*1e9/fps));
                        ctx.waitTicks(1);
                        Path sample=ctx.takeScreenshot("cinema-sample");
                        Files.copy(sample,pipe);
                        if((flight && i==Math.round(frames*.85)) || i==Math.round(frames*(flight?.43:dent?.22:shards?.30:.23))
                            || i==Math.round(frames*(flight?.71:dent?.55:shards?.62:.10))) {
                            Files.copy(sample,reviewDirectory().resolve(shot+"-"+take+"-"+i+".png"),
                                java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                        }
                        Files.deleteIfExists(sample);
                    }
                    clock.set(start+Math.round((seconds+.35)*1e9));
                    ctx.waitTicks(2);
                }
            } finally {
                try { if(encoder.waitFor()!=0) throw new IOException("FFmpeg failed for "+shot); }
                catch(InterruptedException e) {Thread.currentThread().interrupt();throw new IOException(e);}
            }
            if(shards) server.runCommand("fill -1 160 6 1 160 9 air");
        }
        server.runCommand("gamemode survival @a");
        server.runCommand("time set midnight");
    }

    private static Path reviewDirectory() throws IOException {
        String workspace = System.getenv("GITHUB_WORKSPACE");
        Path folder = workspace == null ? Path.of(System.getProperty("killeffect.review","review"))
            : Path.of(workspace,"build","review");
        return Files.createDirectories(folder);
    }

    private static void saveView(ClientGameTestContext context, String name) throws IOException {
        Path original=context.takeScreenshot("killeffect-view-"+name);
        Files.copy(original,reviewDirectory().resolve(name+".png"),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    private static void writeReviewSheet() throws IOException {
        var dir=reviewDirectory();
        try(var files=Files.list(dir)) {
            var frames=files.filter(p->p.toString().endsWith(".png")).sorted().toList();
            var sheet=new java.awt.image.BufferedImage(720,224*((frames.size()+1)/2),java.awt.image.BufferedImage.TYPE_INT_RGB);
            var g=sheet.createGraphics();
            g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            for(int i=0;i<frames.size();i++) {
                var frame=ImageIO.read(frames.get(i).toFile());
                int x=(i%2)*360,y=(i/2)*224,w=frame.getWidth(),h=frame.getHeight();
                g.drawImage(frame,x,y,x+360,y+200,w/10,h/12,w*9/10,h*11/12,null);
                g.setColor(java.awt.Color.WHITE);
                g.drawString(frames.get(i).getFileName().toString(),x+6,y+216);
            }
            g.dispose();
            ImageIO.write(sheet,"jpg",dir.resolve("views.jpg").toFile());
        }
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
