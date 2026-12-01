package dev.killeffect.visual;

import dev.killeffect.EffectSettings.Effect;
import dev.killeffect.EffectSettings.Visual;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import java.util.function.DoubleSupplier;

final class FlybySound extends AbstractTickableSoundInstance {
    private final Vec3 origin;
    private final float rotation;
    private final Visual style;
    private final DoubleSupplier progress;
    FlybySound(Vec3 origin,float rotation,Visual style,DoubleSupplier progress) {
        super(SoundEvents.BEE_LOOP_AGGRESSIVE,SoundSource.PLAYERS,RandomSource.create());
        this.origin=origin;this.rotation=rotation;this.style=style;this.progress=progress;
        looping=true;volume=.47f;
        tick();
    }
    @Override public void tick() {
        double p=progress.getAsDouble();
        if(p<0 || p>=1){stop();return;}
        double u=Flyby.clock(p,style);
        if(u>=Flyby.CONTACT){stop();return;}
        var pos=origin.add(Flyby.track(Effect.DRONE,u).scale(style.size).yRot(rotation));
        x=pos.x;y=pos.y;z=pos.z;pitch=(float)(.73+u*.36);
    }
}
