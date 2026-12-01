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
    private java.util.function.LongSupplier clock = System::nanoTime;
    private static final int MAX_EFFECTS = 32;
    private static final double CULL_DISTANCE_SQUARED = 128 * 128;

    private record Kill(EffectSettings.Effect kind, EffectSettings.Visual style, Vec3 center, long start,
                        long seed, PlayerCopy copy, UUID corpse, boolean preview, Shatter shards, float heading) {
        double progress(long now) { return (now - start) / (1e9 * style.seconds); }
    }

    private record Wave(EffectSettings.Wind style, Vec3 center, long start, WindWave geometry, boolean preview) {
        double seconds() { return style.radius() / style.speed(); }
        double progress(long now) { return (now - start) / (1e9 * seconds()); }
    }

    private record Preview(Screen settings, long end) {}

    private record Dent(UUID victim, long start, PlayerCopy copy, Vec3 position, Vec3 point) {
        double progress(long now) { return (now-start)/900_000_000.0; }
    }

    private final List<Dent> dents = new ArrayList<>();

    public void dent(Minecraft mc, LivingEntity entity,Vec3 point) {
        checkWorld(mc);
        if (dents.size() == MAX_EFFECTS) dents.removeFirst();
        dents.add(new Dent(entity.getUUID(), clock.getAsLong() + KillEffect.settings.mace.dentDelayMs*1_000_000L, null, null,point));
    }

    public void applyDent(LivingEntity entity,CrownDent.Amount out) {
        out.killeffect$setAmount(0);
        if (level != entity.level()) return;
        long now=clock.getAsLong();
        for(int i=dents.size()-1;i>=0;i--) {
            Dent d=dents.get(i);
            if(entity.getUUID().equals(d.victim) && d.start<=now) {
                out.killeffect$setAmount((float)CrownDent.amount(d.progress(now)));
                out.killeffect$point(d.point);
                return;
            }
        }
    }

    public float dentAmount(LivingEntity entity) {
        if (level != entity.level() || dents.isEmpty()) return 0;
        long now = clock.getAsLong();
        for (int i=dents.size()-1;i>=0;i--) {
            Dent d=dents.get(i);
            if (entity.getUUID().equals(d.victim) && d.start <= now) return (float) CrownDent.amount(d.progress(now));
        }
        return 0;
    }

    public void previewDent(Minecraft mc, Screen screen) {
        if (!beginPreview(mc)) return;
        long start = clock.getAsLong()+KillEffect.settings.mace.dentDelayMs*1_000_000L;
        if (dents.size()==MAX_EFFECTS) dents.removeFirst();
        dents.add(new Dent(null,start,PlayerCopy.snapshot(mc.player),previewPoint(mc),CrownDent.preview(KillEffect.settings.mace.previewSide)));
        showPreview(mc,screen,start,.9);
    }

    private final List<Kill> kills = new ArrayList<>();
    private final java.util.Set<Kill> sounded = new java.util.HashSet<>();
    private final List<Wave> waves = new ArrayList<>();
    private final PlayerCopy.Renderer bodies = new PlayerCopy.Renderer();
    private EffectRender renderer;
    private ClientLevel level;
    private Preview preview;

    private void checkWorld(Minecraft mc) {
        if (level == mc.level) return;
        level = mc.level;
        kills.clear();
        sounded.clear();
        waves.clear();
        dents.clear();
        preview = null;
    }

    public void kill(Minecraft mc, LivingEntity victim, EffectSettings.Effect kind, Vec3 impact) {
        checkWorld(mc);
        EffectSettings.Visual style = KillEffect.settings.effects.get(kind).copy();
        boolean copyBody = style.opacity > .05 && (kind == EffectSettings.Effect.DEVIL_HAND || kind == EffectSettings.Effect.UFO);
        PlayerCopy copy = copyBody && victim instanceof AbstractClientPlayer p ? PlayerCopy.snapshot(p) : null;
        Vec3 center = victim.position();
        if (kind != EffectSettings.Effect.LIGHTNING && kind != EffectSettings.Effect.SHATTER) {
            Vec3 top = center.add(0,.13,0);
            var hit = mc.level.clip(new ClipContext(top,top.add(0,-12,0),ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,mc.player));
            if (hit.getType() == HitResult.Type.BLOCK) center = hit.getLocation();
        }
        long seed=ThreadLocalRandom.current().nextLong();
        Shatter shards = kind==EffectSettings.Effect.SHATTER ? fracture(mc,victim,center,style,seed,impact,false) : null;
        if(kind==EffectSettings.Effect.SHATTER && shards==null) return;
        addKill(new Kill(kind,style,center,clock.getAsLong()+style.delayMs*1_000_000L,seed,copy,
            copy!=null || shards!=null ? victim.getUUID() : null,false,shards,heading(mc)));
    }

    public void mace(Minecraft mc, Vec3 point) {
        checkWorld(mc);
        addWave(KillEffect.settings.mace.snapshot(), ground(mc, point.add(0, .25, 0), 12), false);
    }

    public boolean hideCorpse(Entity entity) {
        if (level != entity.level() || !(entity instanceof LivingEntity living) || !living.isDeadOrDying()) return false;
        long now = clock.getAsLong();
        for (Kill kill : kills) {
            if (kill.corpse == null || !kill.corpse.equals(entity.getUUID())) continue;
            double p = kill.progress(now);
            double start = kill.shards!=null ? 0 : kill.kind == EffectSettings.Effect.DEVIL_HAND ? .065 : .10;
            if (p >= start && p < 1) return true;
        }
        return false;
    }

    public void previewKill(Minecraft mc, Screen screen, EffectSettings.Effect kind) {
        if (!beginPreview(mc)) return;
        long now = clock.getAsLong();
        EffectSettings.Visual style = KillEffect.settings.effects.get(kind).copy();
        now += style.delayMs * 1_000_000L;
        Vec3 point = previewPoint(mc);
        long seed=ThreadLocalRandom.current().nextLong();
        Shatter shards=kind==EffectSettings.Effect.SHATTER ? fracture(mc,mc.player,point,style,seed,new Vec3(-.25,1.35,-.2),true) : null;
        addKill(new Kill(kind,style,point,now,seed,PlayerCopy.snapshot(mc.player),null,true,shards,heading(mc)));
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
        showPreview(mc, screen, clock.getAsLong() + settings.delayMs * 1_000_000L, settings.seconds);
    }

    private boolean beginPreview(Minecraft mc) {
        checkWorld(mc);
        if (mc.player == null || level == null) return false;
        dents.removeIf(d -> d.copy != null);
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

    private static float heading(Minecraft mc) {
        return mc.player==null ? 0 : (float)Math.toRadians(-mc.player.getYRot());
    }

    private Shatter fracture(Minecraft mc,LivingEntity entity,Vec3 center,EffectSettings.Visual style,long seed,Vec3 hit,boolean preview) {
        var body=PosedBody.capture(mc,entity,preview);
        if(body==null || body.boxes().isEmpty()) return null;
        int inUse=0;
        for(var kill:kills) if(kill.shards!=null) inUse+=kill.shards.count();
        if(inUse>=120) return null;
        return new Shatter(body,level,center,style.size,seed,hit,Math.min(30,120-inUse));
    }

    private void addKill(Kill kill) {
        if (kills.size() == MAX_EFFECTS) kills.removeFirst();
        kills.add(kill);
    }

    private long addWave(EffectSettings.Wind settings, Vec3 center, boolean isPreview) {
        long now = clock.getAsLong() + settings.delayMs() * 1_000_000L;
        if (waves.size() == MAX_EFFECTS) waves.removeFirst();
        waves.add(new Wave(settings, center, now, new WindWave(settings, ThreadLocalRandom.current().nextLong()), isPreview));
        return now;
    }

    public void tick(Minecraft mc) {
        checkWorld(mc);
        long now = clock.getAsLong();
        kills.removeIf(kill -> kill.progress(now) >= 1);
        sounded.retainAll(kills);
        for(var kill:kills) if(kill.kind==EffectSettings.Effect.DRONE && kill.progress(now)>=0
            && Flyby.clock(kill.progress(now),kill.style)<Flyby.CONTACT && sounded.add(kill)) {
            mc.getSoundManager().play(new FlybySound(kill.center,kill.heading,kill.style,
                () -> level==mc.level && kills.contains(kill) ? kill.progress(clock.getAsLong()) : 1));
        }
        waves.removeIf(wave -> wave.progress(now) >= 1);
        dents.removeIf(d -> d.progress(now)>=1);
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
        if (kills.isEmpty() && waves.isEmpty() && dents.isEmpty()) return;
        var camera = context.worldState().cameraRenderState;
        if (camera == null || camera.pos == null || camera.orientation == null) return;
        if (renderer == null) renderer = new EffectRender();
        long now = clock.getAsLong();
        PoseStack pose = context.matrices();
        Vector3f facingRight = camera.orientation.transform(new Vector3f(1, 0, 0));
        Vector3f facingUp = camera.orientation.transform(new Vector3f(0, 1, 0));
        Vec3 right = new Vec3(facingRight.x, facingRight.y, facingRight.z);
        Vec3 up = new Vec3(facingUp.x, facingUp.y, facingUp.z);
        for (Kill kill : kills) {
            double p = kill.progress(now);
            double dist = camera.pos.distanceToSqr(kill.center);
            if (p < 0 || p >= 1 || dist > CULL_DISTANCE_SQUARED || kill.style.opacity <= 0) continue;

            pose.pushPose();
            pose.translate(kill.center.x - camera.pos.x, kill.center.y - camera.pos.y, kill.center.z - camera.pos.z);
            float s = (float) kill.style.size;
            pose.scale(s, s, s);
            double t = p * kill.style.seconds;
            if (kill.copy != null && (kill.kind == EffectSettings.Effect.DEVIL_HAND || kill.kind == EffectSettings.Effect.UFO)) {
                pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees((kill.preview ? 180 : 0) - kill.copy.yaw()));
            }
            switch (kill.kind) {
                case SHATTER -> { if(kill.shards!=null) kill.shards.draw(renderer,pose,kill.style,p); }
                case MISSILE,DRONE,ATOMIC -> {
                    pose.mulPose(com.mojang.math.Axis.YP.rotation(kill.heading));
                    Flyby.draw(renderer,pose,kill.kind,kill.style,kill.seed,p,right.yRot(-kill.heading),up.yRot(-kill.heading));
                }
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
            if (p < 0 || p >= 1 || distance > CULL_DISTANCE_SQUARED || wave.style.opacity() <= 0) continue;
            pose.pushPose();
            pose.translate(wave.center.x - camera.pos.x, wave.center.y - camera.pos.y, wave.center.z - camera.pos.z);
            wave.geometry.draw(renderer, pose, p, distance);
            pose.popPose();
        }
        for (var d : dents) {
            if (d.copy == null || now<d.start || d.progress(now)>=1) continue;
            pose.pushPose();
            pose.translate(d.position.x-camera.pos.x,d.position.y-camera.pos.y,d.position.z-camera.pos.z);
            bodies.drawDent(renderer,pose,d.copy,(float)CrownDent.amount(d.progress(now)),d.point);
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
