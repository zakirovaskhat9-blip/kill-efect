package dev.killeffect.mixin;

import dev.killeffect.KillEffect;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class ClientPacketListenerMixin {
    @Inject(method = "handleDamageEvent", at = @At("TAIL"))
    private void killeffect$damage(ClientboundDamageEventPacket packet, CallbackInfo ci) {
        KillEffect.COMBAT.damage(Minecraft.getInstance(), packet);
    }

    @Inject(method = "handleEntityEvent", at = @At("TAIL"))
    private void killeffect$entityEvent(ClientboundEntityEventPacket packet, CallbackInfo ci) {
        KillEffect.COMBAT.entityEvent(Minecraft.getInstance(), packet);
    }
}
