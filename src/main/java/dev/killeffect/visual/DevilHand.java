package dev.killeffect.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.killeffect.EffectSettings.Visual;
import net.minecraft.world.phys.Vec3;

import static dev.killeffect.visual.Easing.*;
import static dev.killeffect.visual.EffectRender.Layer.*;
import static dev.killeffect.visual.EffectRender.blend;
import static dev.killeffect.visual.EffectRender.rgb;
import static dev.killeffect.visual.Geometry.*;

final class DevilHand {
    // Parent space of the throat, palm and wrist. Both banks are built around this axis.
    private static final double THROAT_Z = -.23;
    private static final Vec3 ELBOW = new Vec3(-.12,-2.16,-.05);
    private static final Vec3 WRIST = new Vec3(-.16,-.31,-.03);
    private DevilHand() {}

    static void draw(EffectRender scene, PoseStack pose, Visual style, long seed, double p, double t,
                     PlayerCopy.Renderer bodies, PlayerCopy copy, Vec3 right, Vec3 up) {
        double opening = phase(p,0,.073,style.smoothing)*(1-phase(p,.89,1,style.smoothing));
        double rise = phase(p,.075,.18,style.smoothing);
        double grip = phase(p,.16,.255,style.smoothing);
        double fall = 2.75 * Math.pow(phase(p,.675,.858,style.smoothing),1.33);
        double time = t * style.speed;
        double clearance=1-.46*phase(p,.18,.27,style.smoothing)+.34*phase(p,.64,.73,style.smoothing);
        fissure(scene,pose,style,seed,opening,clearance,time);
        if (copy != null && p >= .065 && p < .87) {
            new Marionette(scene,pose,copy,style.opacity).grapple(p,time,fall);
        }
        if (p < .075 || p > .88) return;
        pose.pushPose();
        double handY=.98-1.86*(1-rise)-fall;
        pose.translate(0,handY,THROAT_Z);
        double floor=.022-handY;
        var mesh = scene.mesh(pose,style.opacity>=.995?HAND:HAND_FADE);
        var light = scene.mesh(pose,LIGHT);
        int plate = blend(0x503641,style.color,.18), horn = blend(0xA38578,style.highlight,.32);
        int hot = rgb(style.color,style.brightness,style.opacity*(.65+.16*Math.sin(time*12)));
        Vec3 wrist = WRIST, palm = new Vec3(.03,.08,0);
        loft(mesh,floor,ELBOW,wrist,.30,.22,.72,14,plate,style.brightness,style.opacity);
        loft(mesh,floor,wrist,palm,.23,.41,.45,14,plate,style.brightness,style.opacity);
        loft(mesh,floor,palm,palm.add(.06,.24,0),.41,.29,.41,14,plate,style.brightness,style.opacity);
        for(int i=0;i<5;i++) {
            boolean thumb=i==0;
            double side=thumb?-1:1;
            double h=thumb?.01:.31-(i-1)*.113;
            Vec3 root=new Vec3(side*(thumb?.31:.30),h,0);
            Vec3 last=root;
            vein(light,floor,wrist.add(-.03+i*.019,-.1,.11),root.add(0,0,.087),.014,.008,5,hot);
            double curl=phase(grip,i*.034,.84+i*.034,style.smoothing);
            Vec3[] closed={new Vec3(side*.354,h+.032,.216),new Vec3(side*.312,h+.04,.427),
                new Vec3(side*(thumb?.18:.16),h+.06,.49),new Vec3(side*(thumb?.115:.088),h+.046,.451)};
            double radius=thumb?.11:.082-(i-1)*.005;
            for(int j=0;j<4;j++) {
                double f=(j+1)/4.0;
                Vec3 open=root.add(side*(.62*f),(.71-i*.082)*f+.055*Math.sin(time*7+i)*f,.66*f);
                Vec3 tip=open.lerp(closed[j],curl);
                double next=j==3?.002:radius*(j==2?.55:.84);
                loft(mesh,floor,last,tip,radius,next,.88,9,j>=2?horn:plate,style.brightness,style.opacity);
                if(j<2) {
                    Vec3 axis=tip.subtract(last).normalize();
                    loft(mesh,floor,tip.subtract(axis.scale(.036)),tip.add(axis.scale(.032)),next*1.18,next,1,9,
                        blend(plate,horn,.20),style.brightness,style.opacity);
                    vein(light,floor,last.add(0,radius*.75,0),tip.add(0,next*.78,0),.012,.006,4,hot);
                }
                radius=next; last=tip;
            }
        }
        pose.popPose();
    }

    private static void fissure(EffectRender scene,PoseStack pose,Visual style,long seed,double open,double clearance,double t) {
        if(open < .002) return;
        var dark=scene.mesh(pose,ALPHA);
        var light=scene.mesh(pose,LIGHT);
        var rim=scene.mesh(pose,style.opacity>=.995?SOLID:ALPHA);
        for(int i=0;i<28;i++) {
            double x=(i/14.0-1)*2.22, nx=((i+1)/14.0-1)*2.22;
            double z=riftAxis(x), nz=riftAxis(nx);
            double w=open*clearance*bankWidth(x,noise(seed,i));
            double nw=open*clearance*bankWidth(nx,noise(seed,i+1));
            int red=rgb(style.color,style.brightness,open*style.opacity*(.60+.12*Math.sin(t*8+x)));
            for(int sign : new int[]{-1,1}) {
                Vec3 a=new Vec3(x,.021,z), b=new Vec3(nx,.021,nz);
                Vec3 c=b.add(0,0,sign*nw), d=a.add(0,0,sign*w);
                dark.quad(a,b,c,d,rgb(0x170814,.7,open*style.opacity));
                light.vertex(a,red);light.vertex(b,red);light.vertex(c,0);light.vertex(d,0);
                Vec3 innerC=b.add(0,.001,sign*nw*.71), innerD=a.add(0,.001,sign*w*.71);
                int rock=rgb(blend(0x301922,0x714451,noise(seed,91+i)),style.brightness*.72,style.opacity*open);
                dark.quad(c,d,innerD,innerC,rock);
                if((i%5==1 && sign==1)||(i%5==3 && sign==-1)) {
                    Vec3 spur=c.add(.21,.006,sign*(.19+.23*noise(seed,i))*open);
                    Vec3 end=spur.add(.31,.002,sign*.15*open);
                    dark.quad(c.add(-.09,.004,0),spur,end,c.add(.07,.004,0),rock);
                    rod(light,spur,end,.011*open,.001,4,red);
                }
                Vec3 outerC=c.add(0,.034*open,sign*.044*open);
                Vec3 outerD=d.add(0,.034*open,sign*.044*open);
                rim.quad(c,d,outerD,outerC,rgb(0x482536,style.brightness,style.opacity*open));
                rod(light,c,d,.014*open,.013*open,4,red);
            }
        }
    }

    private static double riftAxis(double x) {
        return THROAT_Z + .039*Math.sin(x*7) + phase(Math.abs(x),.89,2.2,1)*.20*Math.sin(x*5);
    }

    private static double bankWidth(double x,double noise) {
        double taper=1-phase(Math.abs(x),.61,2.22,.7);
        return (1.01+.14*noise)*taper*taper;
    }

    private static void vein(EffectRender.Mesh mesh,double floor,Vec3 a,Vec3 b,double r0,double r1,int sides,int color) {
        double limit=floor+Math.max(r0,r1);
        if(a.y<limit && b.y<limit) return;
        if(a.y<limit) a=a.lerp(b,(limit-a.y)/(b.y-a.y));
        if(b.y<limit) b=b.lerp(a,(limit-b.y)/(a.y-b.y));
        rod(mesh,a,b,r0,r1,sides,color);
    }

    private record SkinVertex(Vec3 p,float u,float v) {
        SkinVertex at(SkinVertex other,double floor) {
            double f=(floor-p.y)/(other.p.y-p.y);
            return new SkinVertex(p.lerp(other.p,f),(float)mix(u,other.u,f),(float)mix(v,other.v,f));
        }
        void emit(EffectRender.Mesh mesh,int color){ mesh.tex(p,u,v,color); }
    }

    private static void loft(EffectRender.Mesh mesh, double floor, Vec3 from, Vec3 to, double r0, double r1, double depth,
                             int sides, int color, double brightness, double opacity) {
        Vec3 direction = to.subtract(from).normalize();
        Vec3 across = new Vec3(1, 0, 0).subtract(direction.scale(direction.x)).normalize();
        Vec3 front = across.cross(direction);
        for (int i = 0; i < sides; i++) {
            double a = TAU * i / sides;
            double b = TAU * (i + 1) / sides;
            Vec3 aOff = across.scale(Math.cos(a)).add(front.scale(Math.sin(a) * depth));
            Vec3 bOff = across.scale(Math.cos(b)).add(front.scale(Math.sin(b) * depth));
            double shade = .58 + .40 * Math.max(0, .64 * aOff.z - .4 * aOff.x + .2 * aOff.y);
            if ((i & 1) == 0) shade *= 1.13;
            int lit = rgb(color, brightness * shade, opacity);
            Vec3 a0=from.add(aOff.scale(r0)),b0=from.add(bOff.scale(r0));
            Vec3 a1=to.add(aOff.scale(r1)),b1=to.add(bOff.scale(r1));
            if(Math.max(Math.max(a0.y,b0.y),Math.max(a1.y,b1.y))<floor) continue;
            float u0=i/(float)sides,u1=(i+1f)/sides;
            if(Math.min(Math.min(a0.y,b0.y),Math.min(a1.y,b1.y))>=floor) {
                mesh.tex(a0,u0,1,lit);mesh.tex(b0,u1,1,lit);mesh.tex(b1,u1,0,lit);mesh.tex(a1,u0,0,lit);
                continue;
            }
            SkinVertex[] face={new SkinVertex(a0,u0,1),new SkinVertex(b0,u1,1),new SkinVertex(b1,u1,0),new SkinVertex(a1,u0,0)};
            SkinVertex[] cut=new SkinVertex[6];
            int count=0;
            SkinVertex last=face[3];
            for(SkinVertex next:face) {
                if((last.p.y>=floor)!=(next.p.y>=floor)) cut[count++]=last.at(next,floor);
                if(next.p.y>=floor) cut[count++]=next;
                last=next;
            }
            for(int j=1;j+1<count;j++) {
                cut[0].emit(mesh,lit);cut[j].emit(mesh,lit);cut[j+1].emit(mesh,lit);cut[j+1].emit(mesh,lit);
            }
        }
    }

}
