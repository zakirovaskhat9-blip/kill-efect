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

    boolean shows(PlayerModelPart part) {
        return (layers & part.getMask()) != 0;
    }

    static final class Renderer {
        private final AvatarRenderState poseState = new AvatarRenderState();
        private EntityModelSet currentModels;
        private PlayerModel wide;
        private PlayerModel slim;

        void drawDent(EffectRender scene, PoseStack pose, PlayerCopy copy, float amount, net.minecraft.world.phys.Vec3 point) {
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
            ((CrownDent.Amount)(Object)poseState).killeffect$setAmount(amount);
            ((CrownDent.Amount)(Object)poseState).killeffect$point(point);
            model.setupAnim(poseState);
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(-copy.yaw));
            pose.scale(-1,-1,1);
            pose.translate(0,-1.5,0);
            var type = RenderTypes.entityCutoutNoCull(copy.skin.body().texturePath(), false);
            model.renderToBuffer(pose, scene.buffers.getBuffer(type), LightTexture.FULL_BRIGHT,
                OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
            pose.popPose();
        }
    }
}
