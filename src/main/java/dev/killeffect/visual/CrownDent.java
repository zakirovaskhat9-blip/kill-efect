package dev.killeffect.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;

public final class CrownDent {
    public interface Amount {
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
                              int overlay, int color, float amount) {
        for (var face : cube.polygons) {
            var v = face.vertices();
            var n = face.normal();
            int columns = n.y() > .5 ? 1 : 6, rows = n.y() <= .5 ? 6 : 1;
            for (int y=0;y<rows;y++) for (int x=0;x<columns;x++) {
                for(int k=0;k<4;k++) {
                    float a=(x+((k==1||k==2)?1:0))/(float)columns;
                    float b=(y+(k>=2?1:0))/(float)rows;
                    float px=lerp(v[0].x(),v[1].x(),v[3].x(),a,b);
                    float py=lerp(v[0].y(),v[1].y(),v[3].y(),a,b);
                    float pz=lerp(v[0].z(),v[1].z(),v[3].z(),a,b);
                    float u=lerp(v[0].u(),v[1].u(),v[3].u(),a,b);
                    float texV=lerp(v[0].v(),v[1].v(),v[3].v(),a,b);
                    double crown = Math.clamp((cube.maxY-py)/Math.max(1,cube.maxY-cube.minY),0,1);
                    double fx=(px-(cube.minX+cube.maxX)*.5)/Math.max(1,(cube.maxX-cube.minX)*.5);
                    double fz=(pz-(cube.minZ+cube.maxZ)*.5)/Math.max(1,(cube.maxZ-cube.minZ)*.5);
                    double bowl=Math.exp(-1.9*fx*fx-1.25*fz*fz);
                    double depth=(cube.maxY-cube.minY)*.46*bowl*crown*crown*amount;
                    py += (float)depth;
                    float nx=n.x(), ny=n.y(), nz=n.z();
                    if (ny < -.5f) {
                        nx=(float)(-7.6*fx*depth/Math.max(1,cube.maxX-cube.minX));
                        nz=(float)(-5.0*fz*depth/Math.max(1,cube.maxZ-cube.minZ));
                        float inv=(float)(1/Math.sqrt(nx*nx+1+nz*nz));
                        nx*=inv; ny=-inv; nz*=inv;
                    }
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
