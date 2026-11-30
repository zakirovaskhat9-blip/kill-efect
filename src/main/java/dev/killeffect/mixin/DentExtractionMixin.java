package dev.killeffect.mixin;

import dev.killeffect.visual.CrownDent;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import dev.killeffect.KillEffect;

@Mixin(LivingEntityRenderer.class)
abstract class DentExtractionMixin {
    @Inject(method="extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V", at=@At("TAIL"))
    private void killeffect$extract(LivingEntity entity, LivingEntityRenderState state, float partial, CallbackInfo ci) {
        ((CrownDent.Amount)state).killeffect$setAmount(KillEffect.EFFECTS.dentAmount(entity));
    }
}
