package dev.killeffect.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.killeffect.KillEffect;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
    @Inject(method = "bobHurt", at = @At("RETURN"))
    private void killeffect$camera(PoseStack pose, float partialTick, CallbackInfo ci) {
        KillEffect.CAMERA.apply(pose, System.nanoTime());
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void killeffect$replay(DeltaTracker delta, boolean renderLevel, CallbackInfo ci) {
        KillEffect.REPLAY.capture(Minecraft.getInstance());
    }
}
