package dev.killeffect.mixin;

import dev.killeffect.visual.CrownDent;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;

@Mixin(Model.class)
abstract class DentModelMixin {
    @Shadow @Final protected ModelPart root;
    @Unique private ModelPart killeffect$head, killeffect$hat;
    @Unique private boolean killeffect$searched;

    @Inject(method="setupAnim",at=@At("TAIL"))
    private void killeffect$apply(Object state, CallbackInfo ci) {
        if (!(state instanceof CrownDent.Amount amount)) return;
        if (!killeffect$searched) {
            killeffect$searched = true;
            for (var part : root.getAllParts()) if (part.hasChild("head")) {
                killeffect$head = part.getChild("head");
                if (killeffect$head.hasChild("hat")) killeffect$hat = killeffect$head.getChild("hat");
                break;
            }
        }
        killeffect$transfer(killeffect$head,amount);
        killeffect$transfer(killeffect$hat,amount);
    }

    @Unique private void killeffect$transfer(ModelPart part,CrownDent.Amount source) {
        if(part==null) return;
        var dest=(CrownDent.Amount)(Object)part;
        dest.killeffect$setAmount(source.killeffect$amount());
        dest.killeffect$point(source.killeffect$point());
    }
}
