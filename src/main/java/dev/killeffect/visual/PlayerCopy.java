package dev.killeffect.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

record PlayerCopy(PlayerSkin skin, int layers, float yaw) {
    static PlayerCopy snapshot(AbstractClientPlayer player) {
        int layers = 0;
        for (PlayerModelPart part : PlayerModelPart.values()) {
            if (player.isModelPartShown(part)) layers |= part.getMask();
        }
        return new PlayerCopy(player.getSkin(), layers, player.yBodyRot);
    }

    private boolean shows(PlayerModelPart part) {
        return (layers & part.getMask()) != 0;
    }

    static final class Renderer {
        private final AvatarRenderState poseState = new AvatarRenderState();
        private EntityModelSet currentModels;
        private PlayerModel wide;
        private PlayerModel slim;

        void draw(EffectRender scene, PoseStack pose, PlayerCopy copy, double y, double scale, double tilt,
                  double curl, double t, double alpha) {
            if (copy == null || alpha < .04) return;
            EntityModelSet models = Minecraft.getInstance().getEntityModels();
            if (models != currentModels) {
                currentModels = models;
                wide = new PlayerModel(models.bakeLayer(ModelLayers.PLAYER), false);
                slim = new PlayerModel(models.bakeLayer(ModelLayers.PLAYER_SLIM), true);
            }

            PlayerModel model = copy.skin.model() == PlayerModelType.SLIM ? slim : wide;
            poseState.showHat = copy.shows(PlayerModelPart.HAT);
            poseState.showJacket = copy.shows(PlayerModelPart.JACKET);
            poseState.showLeftSleeve = copy.shows(PlayerModelPart.LEFT_SLEEVE);
            poseState.showRightSleeve = copy.shows(PlayerModelPart.RIGHT_SLEEVE);
            poseState.showLeftPants = copy.shows(PlayerModelPart.LEFT_PANTS_LEG);
            poseState.showRightPants = copy.shows(PlayerModelPart.RIGHT_PANTS_LEG);
            poseState.ageInTicks = (float) (t * 20);
            model.setupAnim(poseState);
            model.head.xRot += (float) (.29 * curl);
            model.leftArm.xRot -= (float) (.17 + .73 * curl + .05 * Math.sin(t * 9));
            model.rightArm.xRot -= (float) (.22 + .66 * curl);
            model.leftArm.zRot -= (float) (.19 + .3 * (1 - curl));
            model.rightArm.zRot += (float) (.19 + .3 * (1 - curl));
            model.leftLeg.xRot -= (float) (.42 * curl + .08 * Math.sin(t * 7));
            model.rightLeg.xRot += (float) (.35 * curl + .07 * Math.sin(t * 7));

            pose.pushPose();
            pose.translate(0, y + .72 * scale, 0);
            pose.mulPose(Axis.YP.rotationDegrees(180 - copy.yaw));
            pose.mulPose(Axis.ZP.rotationDegrees((float) tilt));
            float s = (float) scale;
            pose.scale(-s, -s, s);
            pose.translate(0, -.78, 0);
            var texture = copy.skin.body().texturePath();
            var type = alpha > .995 ? RenderTypes.entityCutoutNoCull(texture, false)
                : RenderTypes.entityTranslucent(texture, false);
            model.renderToBuffer(pose, scene.buffers.getBuffer(type), LightTexture.FULL_BRIGHT,
                OverlayTexture.NO_OVERLAY, EffectRender.rgb(0xFFFFFF, 1, alpha));
            pose.popPose();
        }
    }
}
