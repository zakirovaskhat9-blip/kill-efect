package dev.killeffect.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(LivingEntityRenderer.class)
public interface RigTransform {
    @Invoker("setupRotations") void killeffect$rotate(LivingEntityRenderState state, PoseStack stack, float yaw, float scale);
    @Invoker("scale") void killeffect$scale(LivingEntityRenderState state, PoseStack stack);
}
