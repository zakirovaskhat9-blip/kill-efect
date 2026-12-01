package dev.killeffect.mixin;

import dev.killeffect.visual.CrownDent;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.model.geom.ModelPart;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;

@Mixin(ModelPart.class)
abstract class DentPartMixin implements CrownDent.Amount {
    @Shadow @Final private List<ModelPart.Cube> cubes;
    @Unique private net.minecraft.world.phys.Vec3 killeffect$point=CrownDent.TOP;
    public net.minecraft.world.phys.Vec3 killeffect$point(){return killeffect$point;}
    public void killeffect$point(net.minecraft.world.phys.Vec3 point){killeffect$point=point;}
    @Unique private float killeffect$dent;
    public float killeffect$amount() { return killeffect$dent; }
    public void killeffect$setAmount(float value) { killeffect$dent = value; }

    @Inject(method="compile",at=@At("HEAD"),cancellable=true)
    private void killeffect$shape(PoseStack.Pose pose, VertexConsumer mesh,int light,int overlay,int color,CallbackInfo ci) {
        if (Math.abs(killeffect$dent)<.001f) return;
        for (var cube : cubes) CrownDent.render(cube,pose,mesh,light,overlay,color,killeffect$dent,killeffect$point);
        ci.cancel();
    }
}
