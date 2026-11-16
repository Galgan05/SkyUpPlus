package net.galgan.skyupplus.mixin;

import net.galgan.skyupplus.config.SUPConfig;
import net.galgan.skyupplus.util.ServerRestrictor;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.sounds.SoundEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Set;

@Mixin(ClientPacketListener.class)
public class CancelSound {

    @Unique
    private static final Set<Identifier> ARMOR_SOUNDS = Set.of(
            Identifier.withDefaultNamespace("entity.player.breath"),
            Identifier.withDefaultNamespace("item.wolf_armor.damage"),
            Identifier.withDefaultNamespace("block.candle.extinguish"),
            Identifier.withDefaultNamespace("entity.generic.small_fall")
    );

    @Inject(method = "handleSoundEvent", at = @At("HEAD"), cancellable = true)
    private void cancelSound(ClientboundSoundPacket packet, CallbackInfo ci) {
        if(!ServerRestrictor.isAllowed()) return;

        if(SUPConfig.get().chatAndSound.disableAnnouncements) {
            SoundEvent sound = packet.getSound().value();

            if (sound.location().toString().equals("minecraft:block.note_block.pling") && packet.getSource() == SoundSource.MASTER && Math.abs(packet.getPitch() - 2.0f) < 0.001f) {
                ci.cancel();
            }
        }

        if(SUPConfig.get().chatAndSound.disableSpawnerSound) {
            SoundEvent sound = packet.getSound().value();

            if (sound.location().toString().equals("minecraft:block.trial_spawner.spawn_mob") && packet.getSource() == SoundSource.MASTER) {
                ci.cancel();
            }
        }

        if(SUPConfig.get().chatAndSound.disableArmorSound) {
            SoundEvent sound = packet.getSound().value();

            if (ARMOR_SOUNDS.contains(sound.location()) && packet.getSource() == SoundSource.MASTER) {
                ci.cancel();
            }
        }

    }
}
