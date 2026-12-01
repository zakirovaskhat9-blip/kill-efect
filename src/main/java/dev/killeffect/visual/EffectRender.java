package dev.killeffect.visual;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.killeffect.KillEffect;
import dev.killeffect.mixin.RenderTypeInvoker;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

import java.util.LinkedHashMap;

final class EffectRender implements AutoCloseable {
    enum Layer {
        SOLID("solid", null, null),
        HAND("hand", "obsidian", null),
        SHIP("ship", "alloy", null),
        HAND_FADE("hand_fade", "obsidian", BlendFunction.TRANSLUCENT),
        SHIP_FADE("ship_fade", "alloy", BlendFunction.TRANSLUCENT),
        ALPHA("alpha", null, BlendFunction.TRANSLUCENT),
        FRACTURE("fracture","fracture",BlendFunction.TRANSLUCENT),
        SMOKE("smoke", "smoke", BlendFunction.TRANSLUCENT),
        PORTAL("portal", "portal", BlendFunction.TRANSLUCENT),
        BEAM("beam", "tractor", BlendFunction.LIGHTNING),
        GLOW("glow", "glow", BlendFunction.LIGHTNING),
        LIGHT("light", null, BlendFunction.LIGHTNING);

        final RenderType type;

        Layer(String name, String texture, BlendFunction blend) {
            boolean textured = texture != null;
            String shader = textured ? "core/position_tex_color" : "core/position_color";
            var builder = RenderPipeline.builder()
                .withLocation(KillEffect.id("pipeline/" + name))
                .withVertexShader(shader).withFragmentShader(shader)
                .withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
                .withUniform("Projection", UniformType.UNIFORM_BUFFER)
                .withVertexFormat(textured ? DefaultVertexFormat.POSITION_TEX_COLOR : DefaultVertexFormat.POSITION_COLOR,
                    VertexFormat.Mode.QUADS)
                .withCull(false)
                .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                .withDepthWrite(blend == null);
            if (textured) builder.withSampler("Sampler0");
            if (blend != null) builder.withBlend(blend).withColorWrite(true, false);
            var setup = RenderSetup.builder(builder.build());
            if (textured) setup.withTexture("Sampler0", KillEffect.id("textures/effect/" + texture + ".png"));
            if (blend == BlendFunction.TRANSLUCENT) setup.sortOnUpload();
            type = RenderTypeInvoker.killeffect$create("killeffect_" + name, setup.createRenderSetup());
        }
    }

    private final LinkedHashMap<RenderType, ByteBufferBuilder> storage = new LinkedHashMap<>();
    private final ByteBufferBuilder entityStorage = new ByteBufferBuilder(16_384);
    final MultiBufferSource.BufferSource buffers;

    EffectRender() {
        for (Layer layer : Layer.values()) {
            storage.put(layer.type, new ByteBufferBuilder(16_384));
        }
        buffers = MultiBufferSource.immediateWithBuffers(storage, entityStorage);
    }

    Mesh mesh(PoseStack pose, Layer layer) {
        return new Mesh(pose, buffers.getBuffer(layer.type));
    }

    void draw() {
        buffers.endBatch();
    }

    @Override
    public void close() {
        storage.values().forEach(ByteBufferBuilder::close);
        entityStorage.close();
    }

    static int rgb(int color, double brightness, double opacity) {
        int r = channel((color >> 16 & 255) * brightness);
        int g = channel((color >> 8 & 255) * brightness);
        int b = channel((color & 255) * brightness);
        return channel(opacity * 255) << 24 | r << 16 | g << 8 | b;
    }

    static int blend(int first, int second, double t) {
        int r = channel(Easing.mix(first >> 16 & 255, second >> 16 & 255, t));
        int g = channel(Easing.mix(first >> 8 & 255, second >> 8 & 255, t));
        int b = channel(Easing.mix(first & 255, second & 255, t));
        return r << 16 | g << 8 | b;
    }

    private static int channel(double value) {
        return (int) Math.clamp(value + .5, 0, 255);
    }

    record Mesh(PoseStack stack, VertexConsumer vertices) {
        void vertex(double x, double y, double z, int color) {
            vertices.addVertex(stack.last().pose(), (float) x, (float) y, (float) z).setColor(color);
        }

        void vertex(Vec3 point, int color) {
            vertex(point.x, point.y, point.z, color);
        }

        void tex(Vec3 point, float u, float v, int color) {
            vertices.addVertex(stack.last().pose(), (float) point.x, (float) point.y, (float) point.z)
                .setUv(u, v).setColor(color);
        }

        void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color) {
            vertex(a, color);
            vertex(b, color);
            vertex(c, color);
            vertex(d, color);
        }

        void texQuad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color) {
            tex(a, 0, 0, color);
            tex(b, 1, 0, color);
            tex(c, 1, 1, color);
            tex(d, 0, 1, color);
        }
    }
}
