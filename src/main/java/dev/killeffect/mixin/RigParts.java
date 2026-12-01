package dev.killeffect.mixin;

import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import java.util.List;
import java.util.Map;

@Mixin(ModelPart.class)
public interface RigParts {
    @Accessor("children") Map<String,ModelPart> killeffect$children();
    @Accessor("cubes") List<ModelPart.Cube> killeffect$cubes();
}
