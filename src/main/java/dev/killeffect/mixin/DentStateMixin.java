package dev.killeffect.mixin;

import dev.killeffect.visual.CrownDent;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

@Mixin(LivingEntityRenderState.class)
abstract class DentStateMixin implements CrownDent.Amount {
    @Unique private float killeffect$dent;
    public float killeffect$amount() { return killeffect$dent; }
    public void killeffect$setAmount(float value) { killeffect$dent = value; }
}
