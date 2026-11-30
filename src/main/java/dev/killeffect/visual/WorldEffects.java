package dev.killeffect.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.killeffect.EffectSettings;
import dev.killeffect.KillEffect;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public final class WorldEffects {
    private static final int MAX_EFFECTS = 32;
    private static final double CULL_DISTANCE_SQUARED = 128 * 128;

    private record Kill(EffectSettings.Effect kind, EffectSettings.Visual style, Vec3 center, long start,
                        long seed, PlayerCopy copy, UUID corpse, boolean preview) {
        double progress(long now) { return (now - start) / (1e9 * style.seconds); }
    }

    private record Wave(EffectSettings.Wind style, Vec3 center, long start, WindWave geometry, boolean preview) {
        double seconds() { return style.radius() / style.speed(); }
        double progress(long now) { return (now - start) / (1e9 * seconds()); }
    }

    private record Preview(Screen settings, long end) {}

    private final List<Kill> kills = new ArrayList<>();
    private final List<Wave> waves = new ArrayList<>();
    private final PlayerCopy.Renderer bodies = new PlayerCopy.Renderer();
    private EffectRender renderer;
    private ClientLevel level;
    private Preview preview;

    private void checkWorld(Minecraft mc) {
        if (level == mc.level) return;
        level = mc.level;
        kills.clear();
        waves.clear();
        preview = null;
    }

    public void kill(Minecraft mc, LivingEntity victim, EffectSettings.Effect kind) {
        checkWorld(mc);
        EffectSettings.Visual style = KillEffect.settings.effects.get(kind).copy();
        boolean copyBody = style.opacity > .05 && (kind == EffectSettings.Effect.DEVIL_HAND || kind == EffectSettings.Effect.UFO);
        PlayerCopy copy = copyBody && victim instanceof AbstractClientPlayer p ? PlayerCopy.snapshot(p) : null;
        Vec3 center = kind == EffectSettings.Effect.DEVIL_HAND
            ? ground(mc, victim.position().add(0, .13, 0), 2.5) : victim.position();
        addKill(new Kill(kind, style, center, System.nanoTime(), ThreadLocalRandom.current().nextLong(),
            copy, copy == null ? null : victim.getUUID(), false));
    }

    public void mace(Minecraft mc, Vec3 point) {
        checkWorld(mc);
        addWave(KillEffect.settings.mace.snapshot(), ground(mc, point.add(0, .25, 0), 12), false);
    }

    public boolean hideCorpse(Entity entity) {
        if (level != entity.level() || !(entity instanceof AbstractClientPlayer player) || !player.isDeadOrDying()) return false;
        long now = System.nanoTime();
        for (Kill kill : kills) {
            if (kill.corpse == null || !kill.corpse.equals(entity.getUUID())) continue;
            double p = kill.progress(now);
            double start = kill.kind == EffectSettings.Effect.DEVIL_HAND ? .16 : .13;
            if (p >= start && p < 1) return true;
        }
        return false;
    }

    public void previewKill(Minecraft mc, Screen screen, EffectSettings.Effect kind) {
        if (!beginPreview(mc)) return;
        long now = System.nanoTime();
        EffectSettings.Visual style = KillEffect.settings.effects.get(kind).copy();
        Vec3 point = previewPoint(mc);
        addKill(new Kill(kind, style, point, now, ThreadLocalRandom.current().nextLong(),
            PlayerCopy.snapshot(mc.player), null, true));
        showPreview(mc, screen, now, style.seconds);
    }

    public void previewWave(Minecraft mc, Screen screen) {
        if (!beginPreview(mc)) return;
        var style = KillEffect.settings.mace.snapshot();
        long now = addWave(style, previewPoint(mc), true);
        showPreview(mc, screen, now, style.radius() / style.speed());
    }

    public void previewCamera(Minecraft mc, Screen screen, boolean soft) {
        if (!beginPreview(mc)) return;
        var settings = soft ? KillEffect.settings.camera.sway : KillEffect.settings.camera.shake;
        KillEffect.CAMERA.preview(settings, soft);
        showPreview(mc, screen, System.nanoTime(), settings.seconds);
    }

    private boolean beginPreview(Minecraft mc) {
        checkWorld(mc);
        if (mc.player == null || level == null) return false;
        kills.removeIf(kill -> kill.preview);
        waves.removeIf(wave -> wave.preview);
        return true;
    }

    private void showPreview(Minecraft mc, Screen screen, long now, double seconds) {
        preview = new Preview(screen, now + (long) ((seconds + .2) * 1e9));
        mc.setScreen(null);
        mc.gui.setOverlayMessage(Component.translatable("killeffect.preview.playing"), false);
    }

    private static Vec3 previewPoint(Minecraft mc) {
        var player = mc.player;
        double yaw = Math.toRadians(player.getYRot());
        Vec3 spot = player.position().add(-Math.sin(yaw) * 6.5, 0, Math.cos(yaw) * 6.5);
        return ground(mc, spot.add(0, 1.2, 0), 9);
    }

    private static Vec3 ground(Minecraft mc, Vec3 top, double depth) {
        var hit = mc.level.clip(new ClipContext(top, top.add(0, -depth, 0),
            ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
        return hit.getType() == HitResult.Type.MISS ? top.add(0, -.2, 0) : hit.getLocation();
    }

    private void addKill(Kill kill) {
        if (kills.size() == MAX_EFFECTS) kills.removeFirst();
        kills.add(kill);
    }

    private long addWave(EffectSettings.Wind settings, Vec3 center, boolean isPreview) {
        long now = System.nanoTime();
        if (waves.size() == MAX_EFFECTS) waves.removeFirst();
        waves.add(new Wave(settings, center, now, new WindWave(settings, ThreadLocalRandom.current().nextLong()), isPreview));
        return now;
    }

    public void tick(Minecraft mc) {
        checkWorld(mc);
        long now = System.nanoTime();
        kills.removeIf(kill -> kill.progress(now) >= 1);
        waves.removeIf(wave -> wave.progress(now) >= 1);
        if (preview == null) return;
        if (mc.screen != null) {
            preview = null;
        } else if (now >= preview.end) {
            Screen screen = preview.settings;
            preview = null;
            mc.setScreen(screen);
        }
    }

    public void render(WorldRenderContext context) {
        if (kills.isEmpty() && waves.isEmpty()) return;
        var camera = context.worldState().cameraRenderState;
        if (camera == null || camera.pos == null || camera.orientation == null) return;
        if (renderer == null) renderer = new EffectRender();
        long now = System.nanoTime();
        PoseStack pose = context.matrices();
        Vector3f facingRight = camera.orientation.transform(new Vector3f(1, 0, 0));
        Vector3f facingUp = camera.orientation.transform(new Vector3f(0, 1, 0));
        Vec3 right = new Vec3(facingRight.x, facingRight.y, facingRight.z);
        Vec3 up = new Vec3(facingUp.x, facingUp.y, facingUp.z);
        for (Kill kill : kills) {
            double p = kill.progress(now);
            double dist = camera.pos.distanceToSqr(kill.center);
            if (p >= 1 || dist > CULL_DISTANCE_SQUARED || kill.style.opacity <= 0) continue;

            pose.pushPose();
            pose.translate(kill.center.x - camera.pos.x, kill.center.y - camera.pos.y, kill.center.z - camera.pos.z);
            float s = (float) kill.style.size;
            pose.scale(s, s, s);
            double t = p * kill.style.seconds;
            switch (kill.kind) {
                case LIGHTNING -> LightEffects.lightning(renderer, pose, kill.style, kill.seed, p, t, dist);
                case HEAVENLY_BEAM -> LightEffects.heavenly(renderer, pose, kill.style, p);
                case DEVIL_HAND -> DevilHand.draw(renderer, pose, kill.style, kill.seed, p, t, bodies, kill.copy, right, up);
                case UFO -> Saucer.draw(renderer, pose, kill.style, kill.seed, p, t, bodies, kill.copy);
            }
            pose.popPose();
        }
        for (Wave wave : waves) {
            double p = wave.progress(now);
            double distance = camera.pos.distanceToSqr(wave.center);
            if (p >= 1 || distance > CULL_DISTANCE_SQUARED || wave.style.opacity() <= 0) continue;
            pose.pushPose();
            pose.translate(wave.center.x - camera.pos.x, wave.center.y - camera.pos.y, wave.center.z - camera.pos.z);
            wave.geometry.draw(renderer, pose, p, distance);
            pose.popPose();
        }
        renderer.draw();
    }

    public void close() {
        if (renderer != null) {
            renderer.close();
            renderer = null;
        }
    }
}
