package dev.killeffect.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.phys.Vec3;
import static dev.killeffect.visual.Easing.*;

/** Split limbs sample contiguous rows of the original 64x64 skin at each elbow and knee. */
final class Marionette {
    private static final Vec3 X = new Vec3(1,0,0), UP = new Vec3(0,1,0), FRONT = new Vec3(0,0,1);
    private final PlayerCopy skin;
    private final VertexConsumer mesh;
    private final PoseStack.Pose matrix;
    private final int color;
    private double floor = 0, ceiling = Double.POSITIVE_INFINITY;

    Marionette(EffectRender scene, PoseStack pose, PlayerCopy skin, double opacity) {
        this.skin = skin;
        var texture = skin.skin().body().texturePath();
        mesh = scene.buffers.getBuffer(opacity >= .995 ? RenderTypes.entityCutoutNoCull(texture,false) : RenderTypes.entityTranslucent(texture,false));
        matrix = pose.last();
        color = EffectRender.rgb(0xFFFFFF, 1, opacity);
    }

    void grapple(double p, double time, double drop) {
        double fight = phase(p,.10,.22,1) * (1-phase(p,.65,.77,1));
        double pry = phase(p,.12,.25,1) * (1-phase(p,.34,.54,1));
        double reach = phase(p,.65,.78,1);
        Vec3 hip = new Vec3(0,.76-drop,0);
        double twist = .24 * Math.sin(time*8) * fight;
        Vec3 side = X.yRot((float)twist);
        Vec3 spine = new Vec3(.13*Math.sin(time*9)*fight,1,.12*Math.cos(time*8)*fight).normalize();
        Vec3 neck = torso(hip,spine,side, -.16*Math.sin(time*12)*fight);
        for (int i : new int[]{-1,1}) {
            boolean left = i == 1;
            Vec3 shoulder = neck.add(side.scale(.36*i)).subtract(spine.scale(.10));
            double beat = time*(left?10.2:7.4)+(left?1:0);
            Vec3 hand = shoulder.add(i*(.12 + fight*(.19+.16*Math.cos(beat))),-.56 + fight*(.40+.45*Math.sin(beat)),.18+.17*fight);
            hand = hand.lerp(hip.add(i*.23,.22,.23),pry*(left?1:.58));
            hand = hand.lerp(shoulder.add(i*.18,.69,.08),reach);
            limb(true,left,shoulder,hand,new Vec3(i*.6,-.3,-.7),side);
            Vec3 joint = hip.add(i*.13,0,0);
            Vec3 foot = joint.add(i*(.05+.18*fight*(1+Math.sin(beat))*.5),
                -.72+.32*fight*(1+Math.cos(beat+.6))*.5,.33*fight*Math.sin(beat));
            limb(false,left,joint,foot,FRONT,side);
        }
    }

    void abduct(double p, double time, double hatchY) {
        ceiling = hatchY + .20;
        double brace = phase(p,.12,.28,1);
        double strain = phase(p,.26,.405,1);
        double release = phase(p,.405,.50,1);
        double lift = phase(p,.48,.765,1);
        double cramped = phase(p,.64,.76,1);
        Vec3 hip = new Vec3(.10*lift*Math.sin(time*6),.76-.26*brace+.25*strain+lift*(hatchY+.45),-.18*strain);
        Vec3 spine = new Vec3(.12*release*Math.sin(time*5),1-.94*brace+.88*release,.98*brace*(1-release)).normalize();
        Vec3 side = X.yRot((float)(.18*release*Math.sin(time*6)));
        Vec3 neck = torso(hip,spine,side,-.18*strain);
        for (int i : new int[]{-1,1}) {
            boolean left = i == 1;
            Vec3 shoulder = neck.add(side.scale(.34*i)).subtract(spine.scale(.10));
            Vec3 anchor = new Vec3(i*.36,.065,.68);
            double slip = phase(p,left?.425:.367,left?.49:.428,1);
            Vec3 loose = shoulder.add(i*(.18+.15*Math.sin(time*8+i))*(1-cramped),-.56,.15+.13*Math.cos(time*6+i));
            Vec3 wrist = shoulder.add(i*.07,-.68,.05).lerp(anchor,brace).lerp(loose,slip);
            limb(true,left,shoulder,wrist,new Vec3(i,.1,-.4),side);
            Vec3 joint = hip.add(i*.13,0,0);
            Vec3 foot = joint.add(i*.07,-.73,0)
                .lerp(joint.add(i*.13,.13+.24*strain,-.64),brace*(1-release))
                .add(i*.09*Math.sin(time*8+i)*release*(1-cramped),release*.14*(1+Math.cos(time*8+i)),release*.27*Math.sin(time*7+i));
            limb(false,left,joint,foot,FRONT,side);
        }
    }

    private Vec3 torso(Vec3 hip, Vec3 spine, Vec3 side, double headTurn) {
        Vec3 neck = hip.add(spine.scale(.73));
        piece(neck,hip,side,8,4,12,0,12,16,16,16,32,skin.shows(PlayerModelPart.JACKET));
        Vec3 crown = neck.add(spine.scale(.50));
        piece(crown,neck,side.yRot((float)headTurn),8,8,8,0,8,0,0,32,0,skin.shows(PlayerModelPart.HAT));
        return neck;
    }

    private void limb(boolean arm, boolean left, Vec3 root, Vec3 target, Vec3 pole, Vec3 side) {
        double length = .375;
        Vec3 delta = target.subtract(root);
        double distance = Math.clamp(delta.length(),.035,length*2-.0001);
        Vec3 axis = delta.lengthSqr() < .000001 ? UP.scale(-1) : delta.normalize();
        Vec3 bend = pole.subtract(axis.scale(axis.dot(pole))).normalize();
        Vec3 joint = root.add(axis.scale(distance*.5)).add(bend.scale(Math.sqrt(length*length-distance*distance*.25)));
        Vec3 end = root.add(axis.scale(distance));
        int u = arm ? (left?32:40) : (left?16:0);
        int v = left?48:16;
        int ou = left?(arm?48:0):u, ov = left?48:32;
        int width = arm && skin.skin().model()==PlayerModelType.SLIM ? 3 : 4;
        var layer = arm ? (left?PlayerModelPart.LEFT_SLEEVE:PlayerModelPart.RIGHT_SLEEVE)
            : (left?PlayerModelPart.LEFT_PANTS_LEG:PlayerModelPart.RIGHT_PANTS_LEG);
        piece(root,joint,side,width,4,12,0,6,u,v,ou,ov,skin.shows(layer));
        piece(joint,end,side,width,4,12,6,12,u,v,ou,ov,skin.shows(layer));
    }

    private void piece(Vec3 top, Vec3 bottom, Vec3 hint, int w, int d, int h, int from, int to,
                       int u, int v, int ou, int ov, boolean overlay) {
        Vec3 up = top.subtract(bottom).normalize();
        Vec3 side = hint.subtract(up.scale(up.dot(hint)));
        if (side.lengthSqr() < .001) side = up.cross(FRONT);
        side = side.normalize();
        Vec3 forward = side.cross(up).normalize();
        box(top,bottom,side,forward,w,d,h,from,to,u,v,0);
        if (overlay) box(top,bottom,side,forward,w,d,h,from,to,ou,ov,h==8?.028:.014);
    }

    private void box(Vec3 top, Vec3 bottom, Vec3 side, Vec3 forward, int w, int d, int h,
                     int from, int to, int u, int v, double inflate) {
        Vec3 x = side.scale(w/32.0+inflate), z = forward.scale(d/32.0+inflate);
        Vec3 extra = top.subtract(bottom).normalize().scale(inflate);
        top = top.add(extra); bottom = bottom.subtract(extra);
        Vec3 a = top.add(x).add(z), b = top.subtract(x).add(z), c = top.subtract(x).subtract(z), e = top.add(x).subtract(z);
        Vec3 f = bottom.add(x).add(z), g = bottom.subtract(x).add(z), j = bottom.subtract(x).subtract(z), k = bottom.add(x).subtract(z);
        int y0 = v+d+from, y1 = v+d+to;
        face(a,b,g,f,u+d,y0,u+d+w,y1);
        face(b,c,j,g,u+d+w,y0,u+d+w+d,y1);
        face(c,e,k,j,u+d+w+d,y0,u+2*(w+d),y1);
        face(e,a,f,k,u,y0,u+d,y1);
        if(from==0) face(e,c,b,a,u+d,v,u+d+w,v+d);
        if(to==h) face(f,g,j,k,u+d+w,v,u+d+2*w,v+d);
    }

    private void face(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int u0, int v0, int u1, int v1) {
        Vec3 n=b.subtract(a).cross(d.subtract(a)).normalize();
        double min = Math.min(Math.min(a.y,b.y),Math.min(c.y,d.y));
        double max = Math.max(Math.max(a.y,b.y),Math.max(c.y,d.y));
        if (min >= ceiling || max <= floor) return;
        if (min < floor || max > ceiling) {
            double plane = min < floor ? floor : ceiling;
            var points = new Corner[]{new Corner(a,u0,v0),new Corner(b,u1,v0),new Corner(c,u1,v1),new Corner(d,u0,v1)};
            var clipped = new Corner[6];
            int count = 0;
            Corner last = points[3];
            for (Corner next : points) {
                boolean in = plane == floor ? next.p.y >= plane : next.p.y <= plane;
                boolean wasIn = plane == floor ? last.p.y >= plane : last.p.y <= plane;
                if (wasIn != in) clipped[count++] = last.toward(next,(plane-last.p.y)/(next.p.y-last.p.y));
                if (in) clipped[count++] = next;
                last = next;
            }
            for (int i=1;i+1<count;i++) {
                corner(clipped[0],n); corner(clipped[i],n); corner(clipped[i+1],n); corner(clipped[i+1],n);
            }
            return;
        }
        vertex(a,u0,v0,n); vertex(b,u1,v0,n); vertex(c,u1,v1,n); vertex(d,u0,v1,n);
    }

    private record Corner(Vec3 p, double u, double v) {
        Corner toward(Corner other, double f) { return new Corner(p.lerp(other.p,f),mix(u,other.u,f),mix(v,other.v,f)); }
    }

    private void corner(Corner c, Vec3 n) { vertex(c.p,c.u,c.v,n); }

    private void vertex(Vec3 p, double u, double v, Vec3 n) {
        mesh.addVertex(matrix,(float)p.x,(float)p.y,(float)p.z).setColor(color).setUv((float)(u/64),(float)(v/64))
            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
            .setNormal(matrix,(float)n.x,(float)n.y,(float)n.z);
    }
}
