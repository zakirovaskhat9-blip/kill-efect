package dev.killeffect.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.killeffect.EffectSettings.Effect;
import dev.killeffect.EffectSettings.Visual;
import net.minecraft.world.phys.Vec3;
import static dev.killeffect.visual.Geometry.*;
import static dev.killeffect.visual.Easing.*;
import static dev.killeffect.visual.EffectRender.*;

/** Camera-readable miniature flybys. All coordinates describe a shot in the victim's local scene. */
final class Flyby {
    private static final Vec3 ORIGIN=Vec3.ZERO;
    static final double RELEASE=.34, CONTACT=.68;

    static double clock(double p,Visual style) {
        double eased=mix(p,p*p*(3-2*p),style.smoothing*.65);
        return Math.pow(eased,1/Math.sqrt(style.speed));
    }

    static Vec3 track(Effect kind,double p) {
        double u=p/CONTACT, remaining=1-u;
        return switch(kind) {
            case MISSILE -> new Vec3(-9*remaining,remaining*(4.4+5.4*u),2.6*remaining);
            case DRONE -> new Vec3(-8.2*remaining,remaining*(1.15+1.6*Math.sin(Math.PI*u)),
                remaining*(1.5+1.3*Math.sin(Math.PI*u)));
            case ATOMIC -> new Vec3(8.5*(p-CONTACT),3.926*(1-Math.pow((p-RELEASE)/(CONTACT-RELEASE),2)),0);
            default -> ORIGIN;
        };
    }

    private record Paint(EffectRender.Mesh body,EffectRender.Mesh light,int shell,int dark,int trim,int glow) {}
    static void draw(EffectRender scene,PoseStack pose,Effect kind,Visual style,long seed,double progress,Vec3 right,Vec3 up) {
        double p=clock(progress,style);
        if(kind==Effect.ATOMIC) plane(scene,pose,style,p);
        boolean airborne=p<CONTACT && (kind!=Effect.ATOMIC || p>=RELEASE);
        if(airborne) {
            Vec3 at=track(kind,p), dir=track(kind,p+.001).subtract(at).normalize();
            pose.pushPose();
            pose.translate(at.x,at.y+.07,at.z);
            pose.mulPose(new org.joml.Quaternionf().rotationTo(1,0,0,(float)dir.x,(float)dir.y,(float)dir.z));
            float scale=kind==Effect.DRONE?1.64f:kind==Effect.ATOMIC?1.38f:1.55f;
            pose.scale(scale,scale,scale);
            var paint=paint(scene,pose,style,style.opacity);
            switch(kind) {
                case MISSILE -> missile(paint,p);
                case DRONE -> {
                    pose.mulPose(Axis.XP.rotationDegrees((float)(-18-32*Math.sin(p*8))));
                    drone(paint,p);
                }
                case ATOMIC -> bomb(paint);
                default -> {}
            }
            pose.popPose();
        }
        if(kind==Effect.MISSILE && p<.85) {
            var trail=scene.mesh(pose,Layer.SMOKE);
            for(int i=1;i<=29;i++) {
                double at=p-i*.006;
                if(at<0 || at>CONTACT) continue;
                Vec3 pos=track(kind,at);
                double age=p-at, alpha=(1-age/.19)*style.opacity;
                billboard(trail,pos.add(0,age*.45,0),.075+age*1.3,.07+age*.9,right,up,i*.66,
                    rgb(blend(0xB6BAC5,style.highlight,.25),style.brightness,alpha*.65));
            }
        }
        if(p>=CONTACT) impact(scene,pose,kind,style,seed,(p-CONTACT)/(1-CONTACT),right,up);
    }

    private static Paint paint(EffectRender scene,PoseStack pose,Visual style,double opacity) {
        return new Paint(scene.mesh(pose,opacity>=.995?Layer.SOLID:Layer.ALPHA),scene.mesh(pose,Layer.LIGHT),
            rgb(style.color,style.brightness,opacity),rgb(blend(style.color,0x1C2135,.72),style.brightness,opacity),
            rgb(blend(style.color,0xEEF1ED,.65),style.brightness,opacity),rgb(style.highlight,style.brightness,opacity));
    }

    private static Vec3 v(double x,double y,double z){return new Vec3(x,y,z);}
    private static void barrel(Paint m,double x0,double x1,double r0,double r1,int color) {
        rod(m.body,v(x0,0,0),v(x1,0,0),r0,r1,12,color);
    }

    // Extruded wing panels retain their silhouette both edge-on and in a bank.
    private static void panel(EffectRender.Mesh mesh,Vec3 a,Vec3 b,Vec3 c,double thickness,int top,int edge) {
        Vec3 shift=v(0,-thickness,0),d=a.add(shift),e=b.add(shift),f=c.add(shift);
        mesh.quad(a,b,c,c,top);mesh.quad(f,e,d,d,edge);
        mesh.quad(a,d,e,b,edge);mesh.quad(b,e,f,c,edge);mesh.quad(c,f,d,a,edge);
    }

    private static void missile(Paint m,double p) {
        barrel(m,-.80,-.66,.105,.17,m.dark);barrel(m,-.66,.41,.17,.17,m.shell);
        barrel(m,.41,.63,.17,.12,m.trim);barrel(m,.63,.92,.12,.008,m.dark);
        barrel(m,-.42,-.34,.174,.174,m.trim);barrel(m,.17,.225,.173,.173,m.dark);
        for(int i=0;i<4;i++) {
            double a=i*Math.PI/2+.24;
            Vec3 dir=v(0,Math.sin(a),Math.cos(a));
            Vec3 base=v(-.71,0,0).add(dir.scale(.14)), tip=v(-.72,0,0).add(dir.scale(.39));
            panel(m.body,base,tip,v(-.32,0,0).add(dir.scale(.15)),.035,m.trim,m.dark);
        }
        rod(m.light,v(-.79,0,0),v(-1.28-.12*Math.sin(p*140),0,0),.10,.002,9,m.glow);
    }

    private static void drone(Paint m,double p) {
        barrel(m,-.64,.39,.13,.18,m.shell);barrel(m,.39,.84,.18,.015,m.trim);
        for(int sign:new int[]{-1,1}) {
            Vec3 tip=v(-.68,.105,sign*1.14);
            panel(m.body,v(.72,.04,sign*.08),tip,v(-.55,.02,sign*.10),.07,m.shell,m.dark);
            panel(m.body,v(.19,.065,sign*.39),tip.add(0,.01,0),v(-.47,.08,sign*.88),.012,m.trim,m.dark);
            panel(m.body,tip,v(-.80,.34,sign*1.13),v(-.45,.09,sign*1.02),.025,m.dark,m.trim);
        }
        barrel(m,-.83,-.63,.068,.12,m.dark);
        for(int i=0;i<3;i++) {
            double a=p*115+i*TAU/3;
            Vec3 root=v(-.84,0,0), end=v(-.84,.30*Math.cos(a),.30*Math.sin(a));
            rod(m.body,root,end,.052,.025,5,m.trim);
        }
    }

    private static void plane(EffectRender scene,PoseStack pose,Visual style,double p) {
        double x=8.5*(p-CONTACT);
        if(p<RELEASE) x-=4*Math.pow(1-p/RELEASE,2);
        else x+=20*Math.pow((p-RELEASE)/(1-RELEASE),2);
        double y=4.70+Math.max(0,p-.57)*4.0;
        pose.pushPose();pose.translate(x,y,.00);
        pose.scale(1.38f,1.38f,1.38f);
        var m=paint(scene,pose,style,style.opacity*(1-phase(p,.94,1,1)));
        barrel(m,-1.7,-.85,.06,.24,m.dark);
        // Two lower side rails leave an actual opening above the load.
        rod(m.body,v(-.85,.09,0),v(.88,.09,0),.19,.25,12,m.shell);
        barrel(m,.78,1.35,.24,.20,m.shell);barrel(m,1.35,1.84,.20,.012,m.trim);
        rod(m.body,v(.73,.22,0),v(1.33,.18,0),.14,.056,10,m.dark);
        double doors=phase(p,.14,.31,.85)*(1-phase(p,.43,.54,.85));
        for(int sign:new int[]{-1,1}) {
            panel(m.body,v(.70,.07,sign*.12),v(-.80,.08,sign*2.15),v(-.68,.06,sign*.13),.09,m.shell,m.dark);
            panel(m.body,v(-1.09,.12,sign*.10),v(-1.74,.22,sign*.93),v(-1.56,.10,sign*.07),.05,m.trim,m.dark);
            rod(m.body,v(-.44,-.06,sign*.91),v(.10,-.06,sign*.91),.115,.09,9,m.dark);
            Vec3 a=v(-.85,-.06,sign*.225), b=v(.76,-.06,sign*.225);
            Vec3 swing=v(0,-.17*Math.sin(doors*1.52),-sign*.22*Math.cos(doors*1.52));
            m.body.quad(a,b,b.add(swing),a.add(swing),m.dark);
            rod(m.body,a,b,.027,.027,6,m.trim);
        }
        panel(m.body,v(-1.59,.07,0),v(-1.7,.73,0),v(-.92,.17,0),.03,m.trim,m.dark);
        if(p<RELEASE) {
            pose.pushPose();
            pose.translate(0,-.15-.36*phase(p,.25,RELEASE,.7),0);
            bomb(m);
            pose.popPose();
        }
        pose.popPose();
    }

    private static void bomb(Paint m) {
        barrel(m,-.48,-.29,.055,.18,m.dark);barrel(m,-.29,.17,.18,.235,m.shell);
        barrel(m,.17,.37,.235,.17,m.trim);barrel(m,.37,.51,.17,.014,m.shell);
        barrel(m,-.15,-.08,.208,.213,m.dark);
        for(int i=0;i<4;i++) {
            double a=i*Math.PI/2+.35;
            Vec3 off=v(0,Math.cos(a),Math.sin(a));
            panel(m.body,v(-.20,0,0).add(off.scale(.11)),v(-.53,0,0).add(off.scale(.21)),
                v(-.49,0,0).add(off.scale(.046)),.024,m.trim,m.dark);
        }
    }

    private static void impact(EffectRender scene,PoseStack pose,Effect kind,Visual s,long seed,double age,Vec3 right,Vec3 up) {
        boolean cloud=kind==Effect.ATOMIC, directional=kind==Effect.DRONE;
        var haze=scene.mesh(pose,Layer.SMOKE);
        var light=scene.mesh(pose,Layer.GLOW);
        double size=cloud?2.45:directional?.82:1.28;
        double flash=(1-phase(age,0,.24,.8))*(cloud?s.flash:1)*s.opacity;
        if(flash>.002) {
            billboard(light,v(0,.27,0),size*(.6+age*3),size*(.5+age*2),right,up,0,rgb(s.highlight,s.brightness,flash));
            horizontalSprite(light,v(0,.032,0),size*(.7+age*7),0,rgb(s.highlight,s.brightness,flash*.7));
        }
        double spread=Math.sqrt(age)*size, fade=(1-phase(age,.50,1,1))*s.opacity;
        for(int i=0;i<(cloud?36:20);i++) {
            double a=i*2.39996, wobble=noise(seed,i), radius=spread*(1.1+wobble*.72);
            Vec3 pos=polar(a,radius,.14+(1-wobble)*age*.36).add(directional?age*2:0,0,0);
            double puff=(.12+age*.38)*size;
            billboard(haze,pos,puff,puff*.56,right,up,a+age,rgb(0xB6A89D,s.brightness,fade*(.52+.29*wobble)));
        }
        for(int i=0;i<(cloud?45:13);i++) {
            double h=noise(seed,100+i), a=i*2.39996;
            boolean cap=cloud&&i>=16;
            double build=phase(age,.055,.65,.82);
            double radius=cap?Math.sqrt(h)*size*(.25+.81*build):(.10+h*.25)*size;
            double top=size*(.24+1.91*build);
            double height=cap?top+(1-h)*.52*build:(.12+h*(cloud?top:age*2.6));
            Vec3 pos=polar(a+age*.25,radius*Math.sqrt(age),height).add(directional?age*.75:0,0,0);
            double puff=(.20+.50*Math.sqrt(age))*(cap?1.85:cloud?1.19:1);
            billboard(haze,pos,puff,puff*(cap?.79:1.18),right,up,a+age*.6,
                rgb(blend(0x514853,s.highlight,(1-age)*(.46+.32*h)),s.brightness,fade*phase(age,0,.16,.7)*.89));
        }
    }
}
