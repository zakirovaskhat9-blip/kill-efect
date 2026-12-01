package dev.killeffect;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class CombatTracker {
    private static final long DAMAGE_WINDOW = 1_500_000_000L;
    private static final long ATTACK_WINDOW = 650_000_000L;

    private record Mark(UUID uuid, long when) {}
    private record Attack(Mark mark, boolean mace, net.minecraft.world.phys.Vec3 head, net.minecraft.world.phys.Vec3 point) {}

    private final Map<Integer,net.minecraft.world.phys.Vec3> impact = new HashMap<>();
    private final Map<Integer, Mark> localDamage = new HashMap<>();
    private final Map<Integer, Attack> localAttacks = new HashMap<>();
    private final Map<Integer, Mark> deaths = new HashMap<>();
    private ClientLevel level;

    private void checkWorld(Minecraft mc) {
        if (mc.level == level) return;
        level = mc.level;
        localDamage.clear();
        impact.clear();
        localAttacks.clear();
        deaths.clear();
        KillEffect.CAMERA.clear();
    }

    public void localAttack(Minecraft mc, Entity target) {
        checkWorld(mc);
        if (target instanceof LivingEntity living && living.isAlive() && mc.player != null) {
            boolean mace = mc.player.getMainHandItem().is(Items.MACE);
            var eye = mc.player.getEyePosition();
            var head = mace ? dev.killeffect.visual.CrownDent.aimedHead(mc,living,eye,
                eye.add(mc.player.getViewVector(1).scale(mc.player.entityInteractionRange()+.01))) : null;
            localAttacks.put(target.getId(), new Attack(new Mark(target.getUUID(), System.nanoTime()),
                mace, head, target.getBoundingBox().clip(eye,eye.add(mc.player.getViewVector(1).scale(mc.player.entityInteractionRange()+.01)))
                    .map(p -> p.subtract(target.position())).orElse(null)));
        }
    }

    public void damage(Minecraft mc, ClientboundDamageEventPacket packet) {
        checkWorld(mc);
        if (level == null || mc.player == null || !(level.getEntity(packet.entityId()) instanceof LivingEntity victim)) return;

        DamageSource source = packet.getSource(level);
        boolean smash = source.is(DamageTypes.MACE_SMASH);
        if (victim == mc.player) {
            if (smash) KillEffect.CAMERA.hit(KillEffect.settings.camera);
            return;
        }

        long now = System.nanoTime();
        Attack attack = localAttacks.remove(victim.getId());
        boolean local = packet.sourceCauseId() == mc.player.getId() || source.getEntity() == mc.player;
        if (!local && packet.sourceCauseId() < 0 && packet.sourceDirectId() < 0 && attack != null
            && matches(attack.mark, victim, now, ATTACK_WINDOW)) {
            local = smash ? attack.mace : source.is(DamageTypes.PLAYER_ATTACK);
        }

        if (!local) {
            localDamage.remove(victim.getId());
            return;
        }

        if (attack != null && attack.mace && attack.head != null && matches(attack.mark, victim, now, ATTACK_WINDOW)
            && (smash || source.is(DamageTypes.PLAYER_ATTACK)) && KillEffect.settings.mace.headDent) {
            KillEffect.EFFECTS.dent(mc, victim,attack.head);
        }
        var from=source.getSourcePosition();
        var point=attack!=null && matches(attack.mark,victim,now,ATTACK_WINDOW) ? attack.point : null;
        if(point==null && from!=null) point=victim.getBoundingBox().clip(from,victim.getBoundingBox().getCenter())
            .map(p -> p.subtract(victim.position())).orElse(null);
        impact.put(victim.getId(),point==null ? new net.minecraft.world.phys.Vec3(0,victim.getBbHeight()*.6,0) : point);
        localDamage.put(victim.getId(), new Mark(victim.getUUID(), now));
        if (smash) {
            KillEffect.CAMERA.hit(KillEffect.settings.camera);
            if (KillEffect.settings.mace.enabled) KillEffect.EFFECTS.mace(mc, victim.position());
        }
    }

    public void entityEvent(Minecraft mc, ClientboundEntityEventPacket packet) {
        checkWorld(mc);
        if (level == null) return;
        if (packet.getEventId() == EntityEvent.PROTECTED_FROM_DEATH) {
            Entity saved = packet.getEntity(level);
            if (saved != null) localDamage.remove(saved.getId());
        } else if (packet.getEventId() == EntityEvent.DEATH && packet.getEntity(level) instanceof LivingEntity victim) {
            death(mc, victim, System.nanoTime());
        }
    }

    private void death(Minecraft mc, LivingEntity victim, long now) {
        Mark hit = localDamage.remove(victim.getId());
        if (!matches(hit, victim, now, DAMAGE_WINDOW) || matches(deaths.get(victim.getId()), victim, now, DAMAGE_WINDOW)) return;
        deaths.put(victim.getId(), new Mark(victim.getUUID(), now));
        EffectSettings.Effect choice = KillEffect.settings.selectEffect();
        if (choice != null) KillEffect.EFFECTS.kill(mc, victim, choice,impact.get(victim.getId()));
    }

    public void tick(Minecraft mc) {
        checkWorld(mc);
        if (level == null || mc.player == null) return;
        long now = System.nanoTime();
        var marks = localDamage.entrySet().iterator();
        while (marks.hasNext()) {
            var entry = marks.next();
            if (!(level.getEntity(entry.getKey()) instanceof LivingEntity living)
                || !matches(entry.getValue(), living, now, DAMAGE_WINDOW)) {
                marks.remove();
            } else if (living.isDeadOrDying()) {
                marks.remove();
                if (!matches(deaths.get(living.getId()), living, now, DAMAGE_WINDOW)) {
                    deaths.put(living.getId(), new Mark(living.getUUID(), now));
                    EffectSettings.Effect choice = KillEffect.settings.selectEffect();
                    if (choice != null) KillEffect.EFFECTS.kill(mc, living, choice,impact.get(living.getId()));
                }
            }
        }
        impact.keySet().retainAll(localDamage.keySet());
        localAttacks.values().removeIf(attack -> now - attack.mark.when > ATTACK_WINDOW);
        deaths.values().removeIf(mark -> now - mark.when > DAMAGE_WINDOW);
    }

    private static boolean matches(Mark mark, Entity entity, long now, long window) {
        return mark != null && now - mark.when <= window && entity.getUUID().equals(mark.uuid);
    }
}
