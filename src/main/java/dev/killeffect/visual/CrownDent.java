package dev.killeffect.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;

public final class CrownDent {
    public static final net.minecraft.world.phys.Vec3 TOP = new net.minecraft.world.phys.Vec3(0,-1,0);
    public static net.minecraft.world.phys.Vec3 preview(int side) {
        return switch(side) {
            case 1 -> new net.minecraft.world.phys.Vec3(1,-.12,0);
            case 2 -> new net.minecraft.world.phys.Vec3(-1,-.12,0);
            case 3 -> new net.minecraft.world.phys.Vec3(0,-.08,-1);
            case 4 -> new net.minecraft.world.phys.Vec3(0,-.08,1);
            case 5 -> new net.minecraft.world.phys.Vec3(.78,-1,-.62);
            default -> TOP;
        };
    }

    public static net.minecraft.world.phys.Vec3 aimedHead(net.minecraft.client.Minecraft mc,
            net.minecraft.world.entity.LivingEntity target,net.minecraft.world.phys.Vec3 from,net.minecraft.world.phys.Vec3 to) {
        return PosedBody.aimedHead(mc,target,from,to);
    }

    public interface Amount {
        net.minecraft.world.phys.Vec3 killeffect$point();
        void killeffect$point(net.minecraft.world.phys.Vec3 point);
        float killeffect$amount();
        void killeffect$setAmount(float value);
    }

    public static double amount(double time) {
        if (time < 0 || time >= 1) return 0;
        if (time < .09) return Easing.phase(time,0,.09,1);
        if (time < .34) return 1;
        double t = (time-.34)/.66;
        return Math.exp(-4.3*t)*Math.cos(9.6*t)*(1-Easing.phase(t,.75,1,1));
    }

    public static void render(ModelPart.Cube cube, PoseStack.Pose pose, VertexConsumer mesh, int light,
                              int overlay, int color, float amount, net.minecraft.world.phys.Vec3 hit) {
        var dir=hit.normalize();
        for (var face : cube.polygons) {
            var v = face.vertices();
            var n = face.normal();
            int columns=8, rows=8;
            for (int y=0;y<rows;y++) for (int x=0;x<columns;x++) {
                for(int k=0;k<4;k++) {
                    float a=(x+((k==1||k==2)?1:0))/(float)columns;
                    float b=(y+(k>=2?1:0))/(float)rows;
                    float px=lerp(v[0].x(),v[1].x(),v[3].x(),a,b);
                    float py=lerp(v[0].y(),v[1].y(),v[3].y(),a,b);
                    float pz=lerp(v[0].z(),v[1].z(),v[3].z(),a,b);
                    float u=lerp(v[0].u(),v[1].u(),v[3].u(),a,b);
                    float texV=lerp(v[0].v(),v[1].v(),v[3].v(),a,b);
                    double rx=Math.max(.5,(cube.maxX-cube.minX)*.5), ry=Math.max(.5,(cube.maxY-cube.minY)*.5);
                    double rz=Math.max(.5,(cube.maxZ-cube.minZ)*.5);
                    double dx=(px-cube.minX)/rx-1-hit.x, dy=(py-cube.minY)/ry-1-hit.y, dz=(pz-cube.minZ)/rz-1-hit.z;
                    double falloff=Math.max(0,1-(dx*dx+dy*dy+dz*dz)/2.8);
                    double depth=.94*amount*falloff*falloff;
                    px-=dir.x*depth*rx; py-=dir.y*depth*ry; pz-=dir.z*depth*rz;
                    double slope=1.35*amount*falloff*(dir.x*n.x()+dir.y*n.y()+dir.z*n.z());
                    float nx=(float)(n.x()-slope*dx),ny=(float)(n.y()-slope*dy),nz=(float)(n.z()-slope*dz);
                    float inv=(float)(1/Math.sqrt(nx*nx+ny*ny+nz*nz));
                    nx*=inv; ny*=inv; nz*=inv;
                    mesh.addVertex(pose,px/16,py/16,pz/16).setColor(color).setUv(u,texV)
                        .setOverlay(overlay).setLight(light).setNormal(pose,nx,ny,nz);
                }
            }
        }
    }

    private static float lerp(float origin,float along,float down,float a,float b) {
        return origin+(along-origin)*a+(down-origin)*b;
    }

    private CrownDent() {}
}
