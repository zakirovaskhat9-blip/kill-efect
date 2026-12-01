package dev.killeffect.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.killeffect.EffectSettings;
import dev.killeffect.EffectSettings.Effect;
import dev.killeffect.KillEffect;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

public final class SettingsScreen extends Screen {
    static final int INK = 0xFF101521;
    static final int PANEL = 0xFF151D2C;
    static final int BORDER = 0xFF35445B;
    static final int WHITE = 0xFFF4F8FE;
    static final int MUTED = 0xFFA4B5CC;
    private static final int ROW_HEIGHT = 25;

    private enum Section {
        KILL("kill", 0xFF8FBDFF), MACE("mace", 0xFFC7E1F8),
        CAMERA("camera", 0xFFE1B1FF), REPLAY("replay", 0xFF7AE8CC);

        final String key;
        final int accent;

        Section(String key, int accent) {
            this.key = key;
            this.accent = accent;
        }
    }

    private interface Row { void place(int x, int y, int width); }
    private record Label(Component text, int x, int y, int color) {}

    private final Screen parent;
    private final List<Row> rows = new ArrayList<>();
    private final List<Label> labels = new ArrayList<>();
    private final int[] positions = new int[Section.values().length];
    private Section section = Section.KILL;
    private Effect editing;
    private boolean softCamera;
    private boolean binding;
    private boolean sessionChanges;
    private int x, y, w, bottom, bodyY, shown;
    private int position;

    public SettingsScreen(Screen parent) {
        super(Component.literal("Kill Effect"));
        this.parent = parent;
    }

    static Component tr(String key, Object... arguments) {
        return Component.translatable("killeffect." + key, arguments);
    }

    @Override
    protected void init() {
        if (editing == null) editing = KillEffect.settings.killEffect;
        layout();
    }

    private void layout() {
        clearWidgets();
        labels.clear();
        rows.clear();
        w = Math.min(width - 12, 542);
        x = (width - w) / 2;
        y = height < 280 ? 4 : 14;
        bottom = height - y;
        bodyY = y + 62;
        shown = Math.max(1, (bottom - bodyY - 40) / ROW_HEIGHT);
        buildTabs();
        switch (section) {
            case KILL -> killRows();
            case MACE -> maceRows();
            case CAMERA -> cameraRows();
            case REPLAY -> replayRows();
        }

        int max = Math.max(0, rows.size() - shown);
        position = Math.clamp(positions[section.ordinal()], 0, max);
        positions[section.ordinal()] = position;
        for (int i = 0; i < shown && i + position < rows.size(); i++) {
            rows.get(i + position).place(x + 13, bodyY + 4 + i * ROW_HEIGHT, w - 26);
        }

        int footer = bottom - 27;
        button(tr("reset"), x + 10, footer, 68, () -> minecraft.setScreen(new ConfirmScreen(ok -> {
            if (ok) {
                KillEffect.settings = new EffectSettings();
                editing = KillEffect.settings.killEffect;
                setBinding(KillEffect.saveReplay.getDefaultKey());
                KillEffect.saveSettings(minecraft);
            }
            minecraft.setScreen(this);
        }, tr("reset.title"), tr("reset.message"), tr("reset"), tr("cancel"))), false);
        button(tr("done"), x + w - 78, footer, 68, this::onClose, true);
        if (max > 0 && (section == Section.REPLAY || w >= 308)) {
            button(Component.literal("‹"), x + 89, footer, 25, () -> scroll(-1), false).active = position > 0;
            button(Component.literal("›"), x + 118, footer, 25, () -> scroll(1), false).active = position < max;
        }
        if (section != Section.REPLAY) {
            Button preview = button(tr("preview"), x + w - 158, footer, 76, this::playPreview, false);
            preview.active = minecraft.player != null && minecraft.level != null;
            if (!preview.active) preview.setTooltip(Tooltip.create(tr("preview.in_world")));
        }
    }

    private void buildTabs() {
        int gap = 3;
        int start = x + 10;
        int full = w - 20;
        for (var tab : Section.values()) {
            int left = start + tab.ordinal() * full / 4;
            int right = start + (tab.ordinal() + 1) * full / 4 - gap;
            Button button = button(tr("tab." + tab.key), left, y + 35, right - left, () -> {
                section = tab;
                binding = false;
                layout();
            }, tab == section);
            button.setTooltip(Tooltip.create(tr("tab." + tab.key)));
        }
    }

    private void killRows() {
        EffectSettings settings = KillEffect.settings;
        var v = settings.effects.get(editing);
        rows.add(pair(action(tr("edit_effect", effectName(editing)), () -> {
            editing = next(editing, Effect.values());
            layout();
        }), toggle("enabled", () -> v.enabled, value -> v.enabled = value)));
        rows.add(pair(action(tr("active_effect", effectName(settings.killEffect)), () -> {
            settings.killEffect = next(settings.killEffect, Effect.values());
            layout();
        }), toggle("random", () -> settings.randomKillEffect, value -> settings.randomKillEffect = value)));
        rows.add(pair(toggle("in_random", () -> v.inRandom, value -> v.inRandom = value),
            slider("smoothing", v.smoothing, 0, 1, .01, "%", value -> v.smoothing = value)));
        if (editing == Effect.ATOMIC) rows.add(slider("flash",v.flash,0,1,.01,"%",value -> v.flash=value));
        rows.add(delay(v.delayMs, n -> v.delayMs = n));
        rows.add(pair(color("color", v.color, c -> v.color = c), color("highlight", v.highlight, c -> v.highlight = c)));
        rows.add(pair(slider("brightness", v.brightness, 0, 2, .01, "%", value -> v.brightness = value),
            slider("opacity", v.opacity, 0, 1, .01, "%", value -> v.opacity = value)));
        rows.add(pair(slider("size", v.size, .5, 2.5, .01, "×", value -> v.size = value),
            slider("seconds", v.seconds, .25, 12, .05, "s", value -> v.seconds = value)));
        rows.add(pair(slider("speed", v.speed, .25, 3, .05, "×", value -> v.speed = value),
            action(tr("use_selected"), () -> {
                settings.killEffect = editing;
                layout();
            })));
    }

    private void maceRows() {
        var m = KillEffect.settings.mace;
        rows.add(pair(toggle("enabled", () -> m.enabled, value -> m.enabled = value), color("color", m.color, c -> m.color = c)));
        rows.add(delay(m.delayMs, n -> m.delayMs = n));
        rows.add(pair(toggle("dent", () -> m.headDent, value -> m.headDent = value),
            action(tr("dent.preview"), () -> KillEffect.EFFECTS.previewDent(minecraft, this))));
        rows.add(action(tr("dent.direction",tr("dent.side."+m.previewSide)), () -> {
            m.previewSide=(m.previewSide+1)%6;
            layout();
        }));
        rows.add(delay("dent.delay", m.dentDelayMs, n -> m.dentDelayMs = n));
        rows.add(pair(slider("radius", m.radius, 2, 40, .25, "blocks", value -> m.radius = value),
            slider("width", m.width, .125, 4, .03125, "blocks", value -> m.width = value)));
        rows.add(pair(slider("height", m.height, .015625, .25, .015625, "pixels", value -> m.height = value),
            slider("wind_speed", m.speed, 6, 60, .5, "bps", value -> m.speed = value)));
        rows.add(pair(slider("brightness", m.brightness, 0, 2, .01, "%", value -> m.brightness = value),
            slider("opacity", m.opacity, 0, 1, .01, "%", value -> m.opacity = value)));
        rows.add(pair(slider("detail", m.detail, 0, 1, .01, "%", value -> m.detail = value),
            slider("smoothing", m.smoothing, 0, 1, .01, "%", value -> m.smoothing = value)));
    }

    private Row delay(int millis, IntConsumer update) {
        return delay("delay", millis, update);
    }

    private Row delay(String key, int millis, IntConsumer update) {
        return (x, y, w) -> {
            int field = Math.min(96, w / 2);
            Component label = tr(key);
            labels.add(new Label(label, x + 3, y + 6, MUTED));
            EditBox box = new EditBox(font, x + w - field, y, field, 20, label);
            box.setMaxLength(20);
            box.setValue(Integer.toString(millis));
            box.setTooltip(Tooltip.create(tr("delay.tip")));
            box.setResponder(input -> {
                int parsed = parseDelay(input);
                box.setTextColor(parsed < 0 ? 0xFFFF9BA9 : WHITE);
                if (parsed >= 0) update.accept(parsed);
            });
            addRenderableWidget(box);
        };
    }

    public static int parseDelay(String input) {
        var match = DELAY.matcher(input.strip().toLowerCase(Locale.ROOT));
        if (!match.matches()) return -1;
        double scale = "s".equals(match.group(2)) || "с".equals(match.group(2)) ? 1000 : 1;
        double ms = Double.parseDouble(match.group(1).replace(',', '.')) * scale;
        return ms <= 60000 ? (int) Math.round(ms) : -1;
    }

    private static final java.util.regex.Pattern DELAY =
        java.util.regex.Pattern.compile("([0-9]+(?:[.,][0-9]+)?)\\s*(ms|мс|s|с)?");

    private void cameraRows() {
        var c = softCamera ? KillEffect.settings.camera.sway : KillEffect.settings.camera.shake;
        rows.add(pair(action(tr(softCamera ? "camera.sway" : "camera.shake"), () -> {
            softCamera = !softCamera;
            layout();
        }), toggle("enabled", () -> c.enabled, value -> c.enabled = value)));
        rows.add(delay(c.delayMs, n -> c.delayMs = n));
        rows.add(pair(slider("intensity", c.intensity, 0, 1, .01, "%", value -> c.intensity = value),
            slider("speed", c.speed, .25, 3, .05, "×", value -> c.speed = value)));
        rows.add(pair(slider("seconds", c.seconds, .15, 3, .05, "s", value -> c.seconds = value),
            slider("smoothing", c.smoothing, 0, 1, .01, "%", value -> c.smoothing = value)));
    }

    private void replayRows() {
        var r = KillEffect.settings.replay;
        rows.add(pair(toggle("enabled", () -> r.enabled, value -> { r.enabled = value; sessionChanges = true; }),
            toggle("replay.hardware", () -> r.hardware, value -> { r.hardware = value; sessionChanges = true; })));
        rows.add(pair(action(tr("replay.resolution", tr("replay." + r.resolution.name().toLowerCase(Locale.ROOT))), () -> {
            r.resolution = next(r.resolution, EffectSettings.Resolution.values());
            sessionChanges = true;
            layout();
        }), action(tr("replay.fps", r.fps), () -> {
            r.fps = r.fps == 30 ? 60 : 30;
            sessionChanges = true;
            layout();
        })));
        rows.add(pair(integer("replay.length", r.seconds, 30, 1800, value -> r.seconds = value),
            integer("replay.bitrate", r.bitrate, 2, 80, value -> r.bitrate = value)));
        rows.add(pair(slider("replay.quality", r.quality, 14, 32, 1, "crf", value -> {
            r.quality = (int) value;
            sessionChanges = true;
        }), toggle("replay.notification", () -> r.notification, value -> {
            r.notification = value;
            sessionChanges = true;
        })));
        rows.add(pair(toggle("replay.audio", () -> r.audio, value -> { r.audio = value; sessionChanges = true; }),
            action(tr("replay.backend", r.audioBackend.name()), () -> {
                r.audioBackend = next(r.audioBackend, EffectSettings.AudioBackend.values());
                sessionChanges = true;
                layout();
            })));
        rows.add(text("replay.device", r.audioDevice, tr("replay.device_hint"), value -> r.audioDevice = value));
        rows.add(text("replay.folder", r.folder, Component.literal("replays"), value -> r.folder = value));
        rows.add(text("replay.ffmpeg", r.ffmpeg, Component.literal("ffmpeg"), value -> r.ffmpeg = value));
        rows.add(pair(action(binding ? tr("replay.bind_wait") : tr("replay.bind", KillEffect.saveReplay.getTranslatedKeyMessage()), () -> {
            binding = true;
            layout();
        }), action(tr("replay.apply"), () -> {
            KillEffect.saveSettings(minecraft);
            sessionChanges = false;
        })));
    }

    private void playPreview() {
        switch (section) {
            case KILL -> KillEffect.EFFECTS.previewKill(minecraft, this, editing);
            case MACE -> KillEffect.EFFECTS.previewWave(minecraft, this);
            case CAMERA -> KillEffect.EFFECTS.previewCamera(minecraft, this, softCamera);
            case REPLAY -> { }
        }
    }

    private void scroll(int rows) {
        int next = Math.clamp(position + rows, 0, Math.max(0, this.rows.size() - shown));
        if (next != position) {
            positions[section.ordinal()] = next;
            layout();
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (mouseX >= x && mouseX < x + w && mouseY > bodyY && mouseY < bottom && vertical != 0) {
            scroll(vertical > 0 ? -1 : 1);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (binding) {
            if (event.key() != GLFW.GLFW_KEY_ESCAPE) {
                setBinding(event.key() == GLFW.GLFW_KEY_BACKSPACE ? InputConstants.UNKNOWN : InputConstants.getKey(event));
            }
            binding = false;
            layout();
            return true;
        }
        if (event.key() == GLFW.GLFW_KEY_PAGE_UP || event.key() == GLFW.GLFW_KEY_PAGE_DOWN) {
            scroll(event.key() == GLFW.GLFW_KEY_PAGE_UP ? -shown : shown);
            return true;
        }
        return super.keyPressed(event);
    }

    private void setBinding(InputConstants.Key key) {
        KillEffect.saveReplay.setKey(key);
        KeyMapping.resetMapping();
        minecraft.options.save();
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void onClose() {
        KillEffect.saveSettings(minecraft);
        minecraft.setScreen(parent);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fillGradient(0, 0, width, height, 0xEE0D1424, 0xF511101E);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(x, y, x + w, bottom, BORDER);
        graphics.fill(x + 1, y + 1, x + w - 1, bottom - 1, PANEL);
        graphics.fill(x + 1, y + 1, x + w - 1, y + 31, INK);
        graphics.fill(x + 10, y + 12, x + 13, y + 24, section.accent);
        graphics.drawString(font, title, x + 20, y + 14, WHITE, false);
        Component status = section == Section.REPLAY
            ? (sessionChanges ? tr("replay.pending") : KillEffect.REPLAY.status())
            : tr("tab." + section.key);
        String right = font.plainSubstrByWidth(status.getString(), Math.max(35, w - 110));
        graphics.drawString(font, right, x + w - 12 - font.width(right), y + 14, MUTED, false);

        graphics.fill(x + 9, bodyY, x + w - 9, bottom - 35, INK);
        if (rows.size() > shown) {
            int track = bottom - 41 - bodyY;
            int size = Math.max(8, track * shown / rows.size());
            int offset = (track - size) * position / (rows.size() - shown);
            graphics.fill(x + w - 9, bodyY + 3 + offset, x + w - 7, bodyY + 3 + offset + size, section.accent);
        }
        for (var label : labels) {
            graphics.drawString(font, label.text, label.x, label.y, label.color, false);
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private static <E extends Enum<E>> E next(E value, E[] values) {
        return values[(value.ordinal() + 1) % values.length];
    }

    private static Component effectName(Effect effect) {
        return Component.translatable(effect.translationKey());
    }

    private Row pair(Row one, Row two) {
        return (x, y, width) -> {
            int first = (width - 6) / 2;
            one.place(x, y, first);
            two.place(x + first + 6, y, width - first - 6);
        };
    }

    private Row toggle(String key, BooleanSupplier getter, Consumer<Boolean> setter) {
        Supplier<Component> label = () -> tr("option", tr(key), tr(getter.getAsBoolean() ? "on" : "off"));
        return (x, y, w) -> {
            Button button = button(label.get(), x, y, w, () -> {
                setter.accept(!getter.getAsBoolean());
                layout();
            }, getter.getAsBoolean());
            button.setTooltip(Tooltip.create(tr(key)));
        };
    }

    private Row action(Component text, Runnable action) {
        return (x, y, w) -> {
            Button button = button(text, x, y, w, action, false);
            button.setTooltip(Tooltip.create(text));
        };
    }

    private Row color(String key, int rgb, IntConsumer setter) {
        return (x, y, w) -> {
            Component text = tr("option", tr(key), String.format(Locale.ROOT, "#%06X", rgb));
            Button b = addRenderableWidget(new PanelButton(x, y, w, text,
                () -> minecraft.setScreen(new ColorScreen(this, tr(key), rgb, setter, section.accent)), false, section.accent) {
                @Override
                protected void renderContents(GuiGraphics g, int mx, int my, float delta) {
                    super.renderContents(g, mx, my, delta);
                    if (getWidth() > 112) g.fill(getX() + 4, getY() + 7, getX() + 10, getY() + 13, 0xFF000000 | rgb);
                }
            });
            b.setTooltip(Tooltip.create(tr(key)));
        };
    }

    private Row slider(String key, double value, double min, double max, double step, String unit, DoubleConsumer setter) {
        return (x, y, w) -> {
            Component label = tr(key);
            var slider = new NumberSlider(x, y, w, label, value, min, max, step, unit, setter, section.accent);
            slider.setTooltip(Tooltip.create(tr(key)));
            addRenderableWidget(slider);
        };
    }

    private Row integer(String key, int value, int min, int max, IntConsumer setter) {
        return (x, y, w) -> {
            int fieldSize = 43;
            Component label = tr(key);
            labels.add(new Label(Component.literal(font.plainSubstrByWidth(label.getString(), w - fieldSize - 8)), x + 3, y + 6, MUTED));
            EditBox box = new EditBox(font, x + w - fieldSize, y, fieldSize, 20, label);
            box.setMaxLength(4);
            box.setFilter(s -> s.matches("[0-9]{0,4}"));
            box.setValue(Integer.toString(value));
            box.setTooltip(Tooltip.create(tr("range", label, min, max)));
            box.setResponder(s -> {
                if (s.isEmpty()) return;
                int parsed = Integer.parseInt(s);
                boolean valid = parsed >= min && parsed <= max;
                box.setTextColor(valid ? WHITE : 0xFFFF9BA9);
                if (valid) {
                    setter.accept(parsed);
                    sessionChanges = true;
                }
            });
            addRenderableWidget(box);
        };
    }

    private Row text(String key, String value, Component hint, Consumer<String> setter) {
        return (x, y, w) -> {
            Component label = tr(key);
            int labelWidth = Math.min(w / 3, Math.max(76, font.width(label) + 9));
            labels.add(new Label(Component.literal(font.plainSubstrByWidth(label.getString(), labelWidth - 6)), x + 3, y + 6, MUTED));
            EditBox box = new EditBox(font, x + labelWidth, y, w - labelWidth, 20, label);
            box.setMaxLength(512);
            box.setValue(value);
            box.setHint(hint);
            box.setTooltip(Tooltip.create(tr(key + "_tip")));
            box.setResponder(s -> {
                setter.accept(s);
                sessionChanges = true;
            });
            addRenderableWidget(box);
        };
    }

    private Button button(Component text, int x, int y, int w, Runnable action, boolean selected) {
        return addRenderableWidget(new PanelButton(x, y, w, text, action, selected, section.accent));
    }

    static class PanelButton extends Button {
        private final boolean selected;
        private final int accent;

        PanelButton(int x, int y, int width, Component message, Runnable action, boolean selected, int accent) {
            super(x, y, width, 20, message, b -> action.run(), DEFAULT_NARRATION);
            this.selected = selected;
            this.accent = accent;
        }

        @Override
        protected void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            int x = getX(), y = getY(), w = getWidth();
            int border = isFocused() ? WHITE : selected || isHovered() ? accent : BORDER;
            int fill = selected ? 0xFF25384D : isHovered() && active ? 0xFF293449 : 0xFF1B2537;
            graphics.fill(x, y, x + w, y + 20, active ? border : 0xFF293143);
            graphics.fill(x + 1, y + 1, x + w - 1, y + 19, fill);
            var font = net.minecraft.client.Minecraft.getInstance().font;
            String text = font.plainSubstrByWidth(getMessage().getString(), w - 7);
            graphics.drawString(font, text, x + (w - font.width(text)) / 2, y + 6, active ? WHITE : MUTED, false);
        }
    }

    static final class NumberSlider extends AbstractSliderButton {
        private final Component label;
        private final double min, max, step;
        private final String unit;
        private final DoubleConsumer setter;
        private final int accent;

        NumberSlider(int x, int y, int w, Component label, double current, double min, double max, double step,
                     String unit, DoubleConsumer setter, int accent) {
            super(x, y, w, 20, label, Math.clamp((current - min) / (max - min), 0, 1));
            this.label = label;
            this.min = min;
            this.max = max;
            this.step = step;
            this.unit = unit;
            this.setter = setter;
            this.accent = accent;
            updateMessage();
        }

        private double number() {
            return Math.clamp(min + Math.round(value * (max - min) / step) * step, min, max);
        }

        @Override
        protected void updateMessage() {
            double n = number();
            Object formatted = switch (unit) {
                case "%" -> Math.round(n * 100) + "%";
                case "pixels" -> tr("unit.pixels", Math.round(n * 16));
                case "s", "blocks", "bps" -> tr("unit." + unit, decimal(n));
                case "×" -> decimal(n) + "×";
                default -> decimal(n);
            };
            setMessage(tr("option", label, formatted));
        }

        @Override
        protected void applyValue() { setter.accept(number()); }

        @Override
        public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            int x = getX(), y = getY(), width = getWidth();
            g.fill(x, y, x + width, y + 20, isFocused() ? WHITE : isHovered() ? accent : BORDER);
            g.fill(x + 1, y + 1, x + width - 1, y + 19, 0xFF1B2537);
            g.fill(x + 3, y + 16, x + width - 3, y + 18, 0xFF39465C);
            int pointer = x + 3 + (int) ((width - 7) * value);
            g.fill(x + 3, y + 16, pointer + 1, y + 18, accent);
            g.fill(pointer - 1, y + 14, pointer + 2, y + 19, WHITE);
            var font = net.minecraft.client.Minecraft.getInstance().font;
            String text = font.plainSubstrByWidth(getMessage().getString(), width - 9);
            g.drawString(font, text, x + 4, y + 4, WHITE, false);
        }

        private static String decimal(double number) {
            return String.format(Locale.ROOT, "%.2f", number).replaceFirst("\\.?0+$", "");
        }
    }
}
