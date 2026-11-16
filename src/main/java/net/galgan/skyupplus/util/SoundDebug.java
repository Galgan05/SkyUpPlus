package net.galgan.skyupplus.util;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;

import java.util.HashSet;
import java.util.Set;

public final class SoundDebug {

    // --- STATE ---
    private static SoundEventListener listener;
    private static final Set<String> SEEN = new HashSet<>();

    private SoundDebug() {}

    // --- SETUP ---
    public static void register() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> dispatcher.register(
                ClientCommands.literal("sounddebug").executes(context -> {
                    toggle(context.getSource());
                    return 1;
                })));
    }

    // --- LISTENING ---
    // The listener is added here instead of in register(), because the sound manager doesn't exist yet
    // when the mod starts
    private static void toggle(FabricClientCommandSource source) {
        SoundManager soundManager = Minecraft.getInstance().getSoundManager();

        if (listener != null) {
            soundManager.removeListener(listener);
            listener = null;
            source.sendFeedback(Component.literal("Sound debug: off"));
            return;
        }

        SEEN.clear();
        listener = (sound, events, range) -> {
            String name = sound.getIdentifier().toString();

            // Each sound only once, so mobs don't flood the chat
            if (!SEEN.add(name)) {
                return;
            }

            Component caption = events.getSubtitle();
            String captionText = caption == null ? "no caption" : "caption: " + caption.getString();
            source.sendFeedback(Component.literal(name + " (" + sound.getSource().getName() + ", " + captionText + ")"));
        };

        soundManager.addListener(listener);
        source.sendFeedback(Component.literal("Sound debug: on"));
    }
}