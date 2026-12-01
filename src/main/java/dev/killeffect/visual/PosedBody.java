package dev.killeffect.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.killeffect.mixin.RigParts;
import dev.killeffect.mixin.RigTransform;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import java.util.ArrayList;
import java.util.List;

/** A short-lived snapshot of the same animated transforms used for drawing the victim. */
record PosedBody(Identifier texture,List<Box> boxes) {
    record Box(String path, ModelPart.Cube cube, Matrix4f transform) {
        Vec3 world(Vec3 local) { return apply(transform,local); }
    }

    static Vec3 apply(Matrix4f transform,Vec3 v) {
        Vector3f p=transform.transformPosition((float)v.x,(float)v.y,(float)v.z,new Vector3f());
        return new Vec3(p.x,p.y,p.z);
    }

    @SuppressWarnings({"rawtypes","unchecked"})
    static PosedBody capture(Minecraft mc,LivingEntity entity,boolean turn) {
        if (!(mc.getEntityRenderDispatcher().getRenderer(entity) instanceof LivingEntityRenderer renderer)) return null;
        var state=(LivingEntityRenderState)renderer.createRenderState(entity,1f);
        if (state.isInvisibleToPlayer) return null;
        var stack=new PoseStack();
        if(turn) stack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180));
        if(state.hasPose(Pose.SLEEPING) && state.bedOrientation!=null) {
            double offset=state.eyeHeight-.1;
            stack.translate(-state.bedOrientation.getStepX()*offset,0,-state.bedOrientation.getStepZ()*offset);
        }
        stack.scale(state.scale,state.scale,state.scale);
        var rig=(RigTransform)renderer;
        rig.killeffect$rotate(state,stack,state.bodyRot,state.scale);
        stack.scale(-1,-1,1);
        rig.killeffect$scale(state,stack);
        stack.translate(0,-1.501,0);
        var model=renderer.getModel();
        model.setupAnim(state);
        List<Box> boxes=new ArrayList<>();
        visit(model.root(),"",stack,boxes);
        return new PosedBody(renderer.getTextureLocation(state),boxes);
    }

    private static void visit(ModelPart part,String path,PoseStack stack,List<Box> boxes) {
        if (!part.visible || boxes.size()>=96) return;
        stack.pushPose();
        part.translateAndRotate(stack);
        RigParts parts=(RigParts)(Object)part;
        if(!part.skipDraw) for(var cube:parts.killeffect$cubes()) boxes.add(new Box(path,cube,new Matrix4f(stack.last().pose())));
        parts.killeffect$children().forEach((name,child)->visit(child,path+"/"+name,stack,boxes));
        stack.popPose();
    }

    static Vec3 aimedHead(Minecraft mc,LivingEntity entity,Vec3 eye,Vec3 end) {
        var body=capture(mc,entity,false);
        if(body==null) return null;
        Vec3 localEye=eye.subtract(entity.position()), localEnd=end.subtract(entity.position());
        Vec3 impact=null;
        double nearest=Double.POSITIVE_INFINITY;
        for(var box:body.boxes) {
            var c=box.cube;
            if(c.maxX<=c.minX || c.maxY<=c.minY || c.maxZ<=c.minZ || Math.abs(box.transform.determinant())<1e-8) continue;
            var bounds=new AABB(c.minX/16.,c.minY/16.,c.minZ/16.,c.maxX/16.,c.maxY/16.,c.maxZ/16.);
            var inverse=new Matrix4f(box.transform).invert();
            var hit=bounds.clip(apply(inverse,localEye),apply(inverse,localEnd));
            if(hit.isEmpty()) continue;
            var point=hit.get();
            double dist=box.world(point).distanceToSqr(localEye);
            if(dist>=nearest) continue;
            nearest=dist;
            impact=null;
            if(box.path.endsWith("/head") || box.path.endsWith("/head/hat")) {
                var off=point.subtract(bounds.getCenter());
                impact=new Vec3(2*off.x/bounds.getXsize(),2*off.y/bounds.getYsize(),2*off.z/bounds.getZsize());
            }
        }
        return impact;
    }
}
