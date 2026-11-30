package net.galgan.skyupplus.mixin;

import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

@Mixin(ChatComponent.class)
public interface ChatComponentAccessor {

    @Accessor("allMessages")
    List<GuiMessage> skyupplus$getAllMessages();

    @Accessor("trimmedMessages")
    List<GuiMessage.Line> skyupplus$getTrimmedMessages();
}