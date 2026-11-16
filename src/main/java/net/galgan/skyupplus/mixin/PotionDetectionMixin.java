package net.galgan.skyupplus.mixin;

import net.galgan.skyupplus.features.Scoreboard;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public abstract class PotionDetectionMixin {

    @Inject(method = "completeUsingItem", at = @At("HEAD"))
    private void skyupplus$onFinishedUsing(CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self != Minecraft.getInstance().player) return;

        ItemStack used = self.getUseItem();
        if (!used.isEmpty()) {
            Scoreboard.onPotionDrunk(used.getHoverName().getString());
        }
    }
}