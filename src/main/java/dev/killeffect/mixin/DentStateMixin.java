package dev.killeffect.mixin;

import dev.killeffect.visual.CrownDent;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

@Mixin(LivingEntityRenderState.class)
abstract class DentStateMixin implements CrownDent.Amount {
    @Unique private net.minecraft.world.phys.Vec3 killeffect$point=CrownDent.TOP;
    public net.minecraft.world.phys.Vec3 killeffect$point(){return killeffect$point;}
    public void killeffect$point(net.minecraft.world.phys.Vec3 point){killeffect$point=point;}
    @Unique private float killeffect$dent;
    public float killeffect$amount() { return killeffect$dent; }
    public void killeffect$setAmount(float value) { killeffect$dent = value; }
}
