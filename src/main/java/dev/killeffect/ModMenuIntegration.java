package dev.killeffect;

import com.terraformersmc.modmenu.api.ModMenuApi;
import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

public final class ModMenuIntegration implements ModMenuApi {
    @Override public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return SettingsScreen::new;
    }
    private static final class SettingsScreen extends Screen {
        private final Screen parent;
        SettingsScreen(Screen parent) {
            super(Component.literal("Kill Effect"));
            this.parent = parent;
        }
        @Override protected void init() {
            int x = width / 2 - 100;
            int y = height / 2 - 60;
            addRenderableWidget(Button.builder(effectLabel(), b -> {
                var values = KillEffect.Effect.values();
                KillEffect.SETTINGS.killEffect = values[(KillEffect.SETTINGS.killEffect.ordinal()+1)%values.length];
                b.setMessage(effectLabel());
            }).bounds(x,y,200,20).build());
            addRenderableWidget(Button.builder(Component.literal("Random effect: "+KillEffect.SETTINGS.randomKillEffect), b -> {
                KillEffect.SETTINGS.randomKillEffect = !KillEffect.SETTINGS.randomKillEffect;
                b.setMessage(Component.literal("Random effect: "+KillEffect.SETTINGS.randomKillEffect));
            }).bounds(x,y+24,200,20).build());
            addRenderableWidget(Button.builder(Component.literal("Mace: "+KillEffect.SETTINGS.maceEnabled), b -> {
                KillEffect.SETTINGS.maceEnabled = !KillEffect.SETTINGS.maceEnabled;
                b.setMessage(Component.literal("Mace: "+KillEffect.SETTINGS.maceEnabled));
            }).bounds(x,y+48,200,20).build());
            addRenderableWidget(Button.builder(Component.literal("Camera: "+KillEffect.SETTINGS.cameraEnabled), b -> {
                KillEffect.SETTINGS.cameraEnabled = !KillEffect.SETTINGS.cameraEnabled;
                b.setMessage(Component.literal("Camera: "+KillEffect.SETTINGS.cameraEnabled));
            }).bounds(x,y+72,200,20).build());
            addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose()).bounds(x,y+104,200,20).build());
        }
        private Component effectLabel() { return Component.literal("Kill effect: "+KillEffect.SETTINGS.killEffect); }
        @Override public void onClose() { KillEffect.saveSettings(); if (minecraft != null) minecraft.setScreen(parent); }
    }
}
