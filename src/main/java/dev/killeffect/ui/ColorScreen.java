package dev.killeffect.ui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.Locale;
import java.util.function.IntConsumer;

import static dev.killeffect.ui.SettingsScreen.*;

final class ColorScreen extends Screen {
    private static final int[] SWATCHES = {0xFFFFFF, 0x80B8FF, 0x52EEC9, 0xC596FF,
        0xFF6480, 0xFFC26A, 0xDE314D, 0x43516A};
    private final Screen parent;
    private final IntConsumer commit;
    private final int accent;
    private int color;
    private EditBox hex;
    private boolean syncing;
    private int x, y, w;

    ColorScreen(Screen parent, Component title, int color, IntConsumer commit, int accent) {
        super(title);
        this.parent = parent;
        this.color = color;
        this.commit = commit;
        this.accent = accent;
    }

    @Override
    protected void init() {
        w = Math.min(width - 16, 294);
        x = (width - w) / 2;
        y = Math.max(2, (height - 171) / 2);
        hex = new EditBox(font, x + w - 84, y + 27, 72, 20, tr("hex"));
        hex.setMaxLength(7);
        hex.setFilter(s -> s.matches("#?[0-9a-fA-F]{0,6}"));
        hex.setValue(hex(color));
        hex.setResponder(value -> {
            if (syncing) return;
            String digits = value.startsWith("#") ? value.substring(1) : value;
            hex.setTextColor(digits.length() == 6 ? WHITE : 0xFFFFA5AA);
            if (digits.length() == 6) color = Integer.parseInt(digits, 16);
        });
        addRenderableWidget(hex);

        int swatchWidth = (w - 24) / SWATCHES.length;
        for (int i = 0; i < SWATCHES.length; i++) {
            int selected = SWATCHES[i];
            PanelButton swatch = new PanelButton(x + 12 + i * swatchWidth, y + 102, swatchWidth - 3,
                Component.empty(), () -> update(selected), false, accent) {
                @Override
                protected void renderContents(GuiGraphics g, int mx, int my, float delta) {
                    super.renderContents(g, mx, my, delta);
                    g.fill(getX() + 2, getY() + 2, getX() + getWidth() - 2, getY() + 18, 0xFF000000 | selected);
                }
            };
            swatch.setMessage(Component.literal(hex(selected)));
            addRenderableWidget(swatch);
        }
        addRenderableWidget(new PanelButton(x + 12, y + 137, 78, Component.translatable("killeffect.cancel"),
            this::onClose, false, accent));
        addRenderableWidget(new PanelButton(x + w - 90, y + 137, 78, Component.translatable("killeffect.done"), () -> {
            commit.accept(color);
            onClose();
        }, true, accent));
    }

    private void update(int color) {
        this.color = color;
        syncing = true;
        hex.setValue(hex(color));
        hex.setTextColor(WHITE);
        syncing = false;
    }

    private static String hex(int color) { return String.format(Locale.ROOT, "#%06X", color); }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fillGradient(0, 0, width, height, 0xEE0D1424, 0xF511101E);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        g.fill(x, y, x + w, y + 170, BORDER);
        g.fill(x + 1, y + 1, x + w - 1, y + 169, PANEL);
        g.drawString(font, title, x + 12, y + 11, WHITE, false);
        g.fill(x + 12, y + 27, x + w - 91, y + 47, 0xFF000000 | color);
        g.drawString(font, tr("color.presets"), x + 12, y + 88, MUTED, false);
        renderChannels(g);
        super.render(g, mouseX, mouseY, delta);
    }

    private void renderChannels(GuiGraphics g) {
        int start = x + 26;
        int span = w - 39;
        for (int channel = 0; channel < 3; channel++) {
            int shift = (2 - channel) * 8;
            int value = (color >> shift) & 255;
            int line = y + 53 + 10 * channel;
            g.drawString(font, "RGB".substring(channel, channel + 1), x + 12, line - 1, MUTED, false);
            int other = color & ~(255 << shift);
            for (int sample = 0; sample < 32; sample++) {
                int c = other | (sample * 255 / 31) << shift;
                g.fill(start + sample * span / 32, line, start + (sample + 1) * span / 32, line + 6, 0xFF000000 | c);
            }
            int slider = start + span * value / 255;
            g.fill(slider - 1, line - 1, slider + 1, line + 7, WHITE);
        }
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        if (adjustChannel(event.x(), event.y(), event.button())) return true;
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double dx, double dy) {
        if (adjustChannel(event.x(), event.y(), event.button())) return true;
        return super.mouseDragged(event, dx, dy);
    }

    private boolean adjustChannel(double px, double py, int button) {
        int start = x + 26;
        int span = w - 39;
        if (button != 0 || px < start || px > start + span || py < y + 52 || py >= y + 82) return false;
        int shift = (2 - (int) ((py - y - 52) / 10)) * 8;
        int value = (int) Math.round((px - start) * 255 / span);
        update(color & ~(255 << shift) | value << shift);
        return true;
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void onClose() { minecraft.setScreen(parent); }
}
