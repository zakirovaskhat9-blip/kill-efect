package dev.killeffect.replay;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.opengl.GlDevice;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.TextureFormat;
import org.lwjgl.opengl.ARBDirectStateAccess;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL30C;

final class GpuReadback implements AutoCloseable {
    private static final class Slot {
        final GpuBuffer buffer;
        boolean busy;

        Slot(GpuBuffer buffer) {
            this.buffer = buffer;
        }
    }

    private final GlDevice device;
    private final GlTexture scaled;
    private final Slot[] slots = new Slot[2];
    private final int width;
    private final int height;
    private int fittedWidth;
    private int fittedHeight;
    private boolean closed;

    GpuReadback(int width, int height) {
        if (!(RenderSystem.getDevice() instanceof GlDevice gl)) throw new IllegalStateException("OpenGL framebuffer unavailable");
        this.width = width;
        this.height = height;
        device = gl;
        scaled = (GlTexture) device.createTexture("Kill Effect replay", GpuTexture.USAGE_COPY_SRC
            | GpuTexture.USAGE_RENDER_ATTACHMENT, TextureFormat.RGBA8, width, height, 1, 1);
        try {
            for (int i = 0; i < slots.length; i++) {
                slots[i] = new Slot(device.createBuffer(() -> "Kill Effect replay readback",
                    GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST, (long) width * height * 4));
            }
        } catch (RuntimeException | LinkageError e) {
            close();
            throw e;
        }
    }

    void request(RenderTarget source, ReplaySession session) {
        if (!(source.getColorTexture() instanceof GlTexture texture) || source.width < 2 || source.height < 2) return;
        Slot slot = null;
        for (Slot candidate : slots) {
            if (!candidate.busy) {
                slot = candidate;
                break;
            }
        }
        if (slot == null) return;
        CommandEncoder encoder = device.createCommandEncoder();
        double factor = Math.min(width / (double) source.width, height / (double) source.height);
        int dw = Math.min(width, Math.max(1, (int) Math.round(source.width * factor)));
        int dh = Math.min(height, Math.max(1, (int) Math.round(source.height * factor)));
        if (dw != fittedWidth || dh != fittedHeight) {
            encoder.clearColorTexture(scaled, 0xFF000000);
            fittedWidth = dw;
            fittedHeight = dh;
        }

        int from = texture.getFbo(device.directStateAccess(), source.getDepthTexture());
        int to = scaled.getFbo(device.directStateAccess(), null);
        int x = (width - dw) / 2;
        int y = (height - dh) / 2;
        blit(from, to, source.width, source.height, x, y, dw, dh);
        Slot submitted = slot;
        submitted.busy = true;
        encoder.copyTextureToBuffer(scaled, submitted.buffer, 0, () -> {
            try {
                if (!closed && session.canRead()) {
                    byte[] target = session.takeFrame();
                    if (target == null) return;
                    boolean offered = false;
                    try (GpuBuffer.MappedView view = device.createCommandEncoder().mapBuffer(submitted.buffer, true, false)) {
                        view.data().get(target);
                        session.offerFrame(target);
                        offered = true;
                    } finally {
                        if (!offered) session.recycleFrame(target);
                    }
                }
            } catch (RuntimeException | LinkageError e) {
                session.captureError(e);
            } finally {
                submitted.busy = false;
            }
        }, 0);
    }

    private static void blit(int from, int to, int sw, int sh, int x, int y, int dw, int dh) {
        var capabilities = GL.getCapabilities();
        if (capabilities.glBlitNamedFramebuffer != 0) {
            ARBDirectStateAccess.glBlitNamedFramebuffer(from, to, 0, 0, sw, sh, x, y + dh, x + dw, y,
                GL11C.GL_COLOR_BUFFER_BIT, GL11C.GL_LINEAR);
        } else {
            int previousRead = GL11C.glGetInteger(GL30C.GL_READ_FRAMEBUFFER_BINDING);
            int previousDraw = GL11C.glGetInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING);
            try {
                GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, from);
                GlStateManager._glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, to);
                GlStateManager._glBlitFrameBuffer(0, 0, sw, sh, x, y + dh, x + dw, y,
                    GL11C.GL_COLOR_BUFFER_BIT, GL11C.GL_LINEAR);
            } finally {
                GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, previousRead);
                GlStateManager._glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, previousDraw);
            }
        }
    }

    @Override
    public void close() {
        if (closed) return;
        closed = true;
        for (Slot slot : slots) {
            if (slot != null) slot.buffer.close();
        }
        scaled.close();
    }
}
