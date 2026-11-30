package dev.killeffect;

import dev.killeffect.replay.ReplayCapture;
import dev.killeffect.visual.WorldEffects;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionResult;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;

public final class KillEffect implements ClientModInitializer {
    public static final String ID = "killeffect";
    public static final Logger LOGGER = LoggerFactory.getLogger("Kill Effect");

    public static final WorldEffects EFFECTS = new WorldEffects();
    public static final CameraMotion CAMERA = new CameraMotion();
    public static final CombatTracker COMBAT = new CombatTracker();
    public static final ReplayCapture REPLAY = new ReplayCapture();

    public static EffectSettings settings;
    public static KeyMapping saveReplay;

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(ID, path);
    }

    @Override
    public void onInitializeClient() {
        settings = EffectSettings.load();
        REPLAY.configure(settings.replay);
        saveReplay = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.killeffect.replay",
            GLFW.GLFW_KEY_F8, KeyMapping.Category.register(id("controls"))));
        AttackEntityCallback.EVENT.register((player, level, hand, target, hit) -> {
            Minecraft client = Minecraft.getInstance();
            if (level.isClientSide() && player == client.player && !player.isSpectator()) {
                COMBAT.localAttack(client, target);
            }
            return InteractionResult.PASS;
        });
        WorldRenderEvents.END_MAIN.register(EFFECTS::render);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            COMBAT.tick(client);
            EFFECTS.tick(client);
            REPLAY.tick(client);
            while (saveReplay.consumeClick()) {
                if (settings.replay.enabled && client.level != null) REPLAY.save(client);
            }
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            REPLAY.close();
            EFFECTS.close();
        });
    }

    public static void saveSettings(Minecraft client) {
        try {
            settings.save();
            REPLAY.configure(settings.replay);
        } catch (IOException e) {
            LOGGER.error("Could not save Kill Effect settings", e);
            client.gui.setOverlayMessage(Component.translatable("killeffect.config.error"), false);
        }
    }
}
