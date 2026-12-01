package dev.killeffect.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.killeffect.EffectSettings.Visual;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.*;

import static dev.killeffect.visual.Easing.*;

/** Cut the posed, textured volume into convex pieces once. Simulation advances at 60 Hz. */
final class Shatter {
    private record Vertex(Vec3 pos,float u,float v) {
        Vertex toward(Vertex b,double t) {
            return new Vertex(pos.lerp(b.pos,t),(float)mix(u,b.u,t),(float)mix(v,b.v,t));
        }
    }
    private record Face(List<Vertex> points,boolean interior) {}
    private record Solid(List<Face> faces) {}
    private static final double STEP=1./60;
    private static final Vec3 UP=new Vec3(0,1,0);
    private final Identifier texture;
    private final List<Piece> pieces=new ArrayList<>();
    private final Vec3 anchor;
    private final double size;
    private final ClientLevel world;

    Shatter(PosedBody body,ClientLevel world,Vec3 anchor,double size,long seed,Vec3 hit,int budget) {
        this.texture=body.texture(); this.anchor=anchor; this.world=world; this.size=size;
        var random=new SplittableRandom(seed);
        Map<String,List<Solid>> groups=new LinkedHashMap<>();
        for(var box:body.boxes()) {
            String name=box.path().replaceFirst("/(hat|jacket|left_sleeve|right_sleeve|left_pants|right_pants)$","");
            List<Face> faces=new ArrayList<>();
            for(var face:box.cube().polygons) {
                List<Vertex> polygon=new ArrayList<>(4);
                for(var v:face.vertices()) polygon.add(new Vertex(box.world(new Vec3(v.worldX(),v.worldY(),v.worldZ())),v.u(),v.v()));
                faces.add(new Face(polygon,false));
            }
            groups.computeIfAbsent(name,k->new ArrayList<>()).add(new Solid(faces));
        }
        // Keep every visible cube even for rigs with more bones than the scene budget.
        List<List<Solid>> parts=new ArrayList<>();
        for(var group:groups.values()) {
            if(parts.size()<budget) parts.add(group);
            else parts.get(parts.size()-1).addAll(group);
        }
        while(parts.size()<budget && !parts.isEmpty()) {
            int best=0; double score=0;
            for(int i=0;i<parts.size();i++) {
                AABB b=bounds(parts.get(i));
                double volume=b.getXsize()*b.getYsize()*b.getZsize();
                if(volume>score){best=i;score=volume;}
            }
            if(score<.0035) break;
            var input=parts.get(best);
            var b=bounds(input);
            double x=b.getXsize(), y=b.getYsize(), z=b.getZsize();
            Vec3 axis=new Vec3(x>=y&&x>=z?1:random.nextDouble(-.37,.37),y>=x&&y>=z?1:random.nextDouble(-.37,.37),
                z>=x&&z>=y?1:random.nextDouble(-.37,.37)).normalize();
            double cut=axis.dot(b.getCenter())+random.nextDouble(-.12,.12)*Math.max(x,Math.max(y,z));
            var a=half(input,axis,cut); var other=half(input,axis.scale(-1),-cut);
            if(a.isEmpty()||other.isEmpty()) break;
            parts.set(best,a); parts.add(other);
        }
        for(var solids:parts) pieces.add(new Piece(solids,hit,random));
    }

    private static AABB bounds(List<Solid> solids) {
        double x=Double.POSITIVE_INFINITY,y=x,z=x,X=-x,Y=-x,Z=-x;
        for(var s:solids) for(var f:s.faces) for(var v:f.points) {
            Vec3 p=v.pos;
            x=Math.min(x,p.x);y=Math.min(y,p.y);z=Math.min(z,p.z);
            X=Math.max(X,p.x);Y=Math.max(Y,p.y);Z=Math.max(Z,p.z);
        }
        return new AABB(x,y,z,X,Y,Z);
    }

    private static List<Solid> half(List<Solid> input,Vec3 n,double cut) {
        List<Solid> out=new ArrayList<>();
        for(var s:input) {
            List<Face> faces=new ArrayList<>(); List<Vertex> seam=new ArrayList<>();
            for(var face:s.faces) {
                List<Vertex> kept=new ArrayList<>();
                Vertex prev=face.points.getLast();
                double before=prev.pos.dot(n)-cut;
                for(var v:face.points) {
                    double after=v.pos.dot(n)-cut;
                    if((after>0)!=(before>0)) {
                        Vertex edge=prev.toward(v,before/(before-after));
                        kept.add(edge);
                        if(seam.stream().noneMatch(q->q.pos.distanceToSqr(edge.pos)<1e-10)) seam.add(edge);
                    }
                    if(after<=0) kept.add(v);
                    prev=v;before=after;
                }
                if(kept.size()>=3) faces.add(new Face(kept,face.interior));
            }
            if(seam.size()>=3) {
                Vec3 middle=seam.stream().map(Vertex::pos).reduce(Vec3.ZERO,Vec3::add).scale(1./seam.size());
                Vec3 side=n.cross(Math.abs(n.y)<.8?UP:new Vec3(1,0,0)).normalize(), across=n.cross(side);
                seam.sort(Comparator.comparingDouble(v->Math.atan2(v.pos.subtract(middle).dot(across),v.pos.subtract(middle).dot(side))));
                faces.add(new Face(seam,true));
            }
            if(!faces.isEmpty()) out.add(new Solid(faces));
        }
        return out;
    }

    private final class Piece {
        final List<Solid> solids;
        final Vec3 center,axis;
        final double onset;
        final Vec3[] offsets;
        Vec3 previous,pos,velocity;
        double angle,lastAngle,spin;
        int steps;
        boolean sleeping;

        Piece(List<Solid> solids,Vec3 hit,SplittableRandom random) {
            this.solids=solids;
            var box=bounds(solids);
            center=box.getCenter();
            var vertices=new HashSet<Vec3>();
            for(var solid:solids) for(var face:solid.faces) for(var vertex:face.points) vertices.add(vertex.pos.subtract(center).scale(size));
            offsets=vertices.toArray(Vec3[]::new);
            pos=previous=anchor.add(center.scale(size));
            Vec3 away=center.subtract(hit);
            onset=.16+Math.min(.24,away.length()*.13);
            double mass=Math.cbrt(box.getXsize()*box.getYsize()*box.getZsize());
            double force=Math.clamp(1.05/(mass+.1),1.2,3.8);
            velocity=new Vec3(away.x+random.nextDouble(-.55,.55),.28+random.nextDouble(.64),away.z+random.nextDouble(-.65,.65))
                .normalize().scale(force*size);
            axis=new Vec3(random.nextDouble(-1,1),random.nextDouble(-1,1),random.nextDouble(-1,1)).normalize();
            spin=force*random.nextDouble(2,4);
        }

        // Use the rotated polyhedron's support, including long tips resting on stair treads.
        AABB rotatedBounds(double theta) {
            double co=Math.cos(theta),si=Math.sin(theta);
            double x=Double.POSITIVE_INFINITY,y=x,z=x,X=-x,Y=-x,Z=-x;
            for(var v:offsets) {
                double d=axis.dot(v)*(1-co);
                double px=v.x*co+(axis.y*v.z-axis.z*v.y)*si+axis.x*d;
                double py=v.y*co+(axis.z*v.x-axis.x*v.z)*si+axis.y*d;
                double pz=v.z*co+(axis.x*v.y-axis.y*v.x)*si+axis.z*d;
                x=Math.min(x,px);X=Math.max(X,px);y=Math.min(y,py);Y=Math.max(Y,py);z=Math.min(z,pz);Z=Math.max(Z,pz);
            }
            return new AABB(x,y,z,X,Y,Z).move(pos);
        }

        void advance() {
            previous=pos; lastAngle=angle;
            if(sleeping) return;
            velocity=velocity.add(0,-12*size*STEP,0);
            Vec3 want=velocity.scale(STEP);
            AABB current=rotatedBounds(angle), proposed=rotatedBounds(angle+spin*STEP);
            double footShift=proposed.minY-current.minY;
            var box=proposed.move(0,-footShift,0);
            want=want.add(0,footShift,0);
            Vec3 move=Entity.collideBoundingBox(null,want,box,world,List.of());
            pos=pos.add(move).add(0,-footShift,0);
            boolean grounded=want.y<0 && Math.abs(want.y-move.y)>1e-7;
            double vx=Math.abs(move.x-want.x)>1e-7?-.25*velocity.x:velocity.x;
            double vz=Math.abs(move.z-want.z)>1e-7?-.25*velocity.z:velocity.z;
            velocity=new Vec3(vx*(grounded?.73:.996),grounded?-velocity.y*.28:velocity.y,vz*(grounded?.73:.996));
            angle+=spin*STEP;
            if(grounded) {
                spin*=.72;
                if(velocity.lengthSqr()<.035*size*size) sleeping=true;
            }
        }
    }

    int count(){return pieces.size();}

    void draw(EffectRender scene,PoseStack pose,Visual style,double progress) {
        double time=mix(progress,phase(progress,0,1,style.smoothing),style.smoothing)*2.65;
        double alpha=style.opacity*(1-phase(progress,.70,1,style.smoothing));
        var skinType=RenderTypes.entityTranslucent(texture,false);
        for(var piece:pieces) {
            double elapsed=Math.max(0,time-piece.onset)*Math.sqrt(style.speed);
            double target=elapsed/STEP;
            int whole=(int)target;
            while(piece.steps<whole){piece.advance();piece.steps++;}
            Vec3 location=piece.previous.lerp(piece.pos,target-whole);
            pose.pushPose();
            Vec3 offset=location.subtract(anchor).scale(1/size);
            pose.translate(offset.x,offset.y,offset.z);
            pose.mulPose(new org.joml.Quaternionf().rotationAxis((float)mix(piece.lastAngle,piece.angle,target-whole),
                (float)piece.axis.x,(float)piece.axis.y,(float)piece.axis.z));
            pose.translate(-piece.center.x,-piece.center.y,-piece.center.z);
            var skin=scene.buffers.getBuffer(skinType);
            var seams=scene.mesh(pose,EffectRender.Layer.ALPHA);
            var core=scene.mesh(pose,EffectRender.Layer.FRACTURE);
            for(var solid:piece.solids) for(var face:solid.faces) {
                var a=face.points.getFirst();
                Vec3 normal=face.points.get(1).pos.subtract(a.pos).cross(face.points.getLast().pos.subtract(a.pos)).normalize();
                int inside=EffectRender.rgb(style.color,style.brightness*(.57+.32*Math.abs(normal.y)),alpha);
                int outside=EffectRender.rgb(0xFFFFFF,style.brightness,alpha);
                for(int i=1;i+1<face.points.size();i++) {
                    var b=face.points.get(i);var c=face.points.get(i+1);
                    if(face.interior) {
                        cutVertex(core,a.pos,piece.center,normal,inside);cutVertex(core,b.pos,piece.center,normal,inside);
                        cutVertex(core,c.pos,piece.center,normal,inside);cutVertex(core,c.pos,piece.center,normal,inside);
                    }
                    else {
                        vertex(skin,pose,a,normal,outside);vertex(skin,pose,b,normal,outside);
                        vertex(skin,pose,c,normal,outside);vertex(skin,pose,c,normal,outside);
                    }
                }
                if(face.interior && time>.012 && time<piece.onset+.06) {
                    int edges=(int)Math.ceil(face.points.size()*phase(time,0,piece.onset,.5));
                    for(int i=0;i<edges;i++) Geometry.rod(seams,face.points.get(i).pos,face.points.get((i+1)%face.points.size()).pos,
                        .005,.003,3,EffectRender.rgb(style.highlight,style.brightness,alpha*.8));
                }
            }
            pose.popPose();
        }
    }

    private static void cutVertex(EffectRender.Mesh mesh,Vec3 p,Vec3 center,Vec3 normal,int color) {
        double x=p.x-center.x,y=p.y-center.y,z=p.z-center.z;
        boolean horizontal=Math.abs(normal.y)>.64;
        mesh.tex(p,(float)(.5+(horizontal?x:(Math.abs(normal.x)>.65?z:x))*.88),(float)(.5+(horizontal?z:y)*.88),color);
    }

    private static void vertex(com.mojang.blaze3d.vertex.VertexConsumer mesh,PoseStack pose,Vertex v,Vec3 n,int color) {
        mesh.addVertex(pose.last(),(float)v.pos.x,(float)v.pos.y,(float)v.pos.z).setColor(color).setUv(v.u,v.v)
            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose.last(),(float)n.x,(float)n.y,(float)n.z);
    }
}
