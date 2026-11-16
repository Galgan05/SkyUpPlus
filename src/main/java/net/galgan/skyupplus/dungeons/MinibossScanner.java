package net.galgan.skyupplus.dungeons;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.galgan.skyupplus.config.SUPConfig;
import net.galgan.skyupplus.util.ServerRestrictor;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class MinibossScanner {

    private static final int MAX_CHECK_RANGE = 88;
    private static final int CHECK_MARGIN = 8;
    private static final int MISSING_TICKS_TO_FORGET = 40;

    public record MobPos(double x, double z, String name) {}

    private static final Map<UUID, MobPos> MINIBOSSES = new LinkedHashMap<>();
    private static final Map<UUID, Integer> MISSING_TICKS = new HashMap<>();

    private MinibossScanner() {}

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(MinibossScanner::tick);
    }

    public static Collection<MobPos> getMinibosses() {
        return Collections.unmodifiableCollection(MINIBOSSES.values());
    }

    private static void tick(Minecraft mc) {
        if (!shouldRun(mc)) {
            MINIBOSSES.clear();
            MISSING_TICKS.clear();
            return;
        }

        Set<UUID> seenNow = new HashSet<>();

        for (Entity entity : mc.level.entitiesForRendering()) {
            Component customName = entity.getCustomName();
            if (customName == null) {
                continue;
            }

            String bossName = customName.getString();
            if (MinibossData.find(bossName) == null) {
                continue;
            }

            if (entity instanceof LivingEntity living && living.isDeadOrDying()) {
                MINIBOSSES.remove(entity.getUUID());
                MISSING_TICKS.remove(entity.getUUID());
                continue;
            }

            seenNow.add(entity.getUUID());
            MINIBOSSES.put(entity.getUUID(), new MobPos(entity.getX(), entity.getZ(), bossName));
        }

        forgetMissing(mc, seenNow);
    }

    private static void forgetMissing(Minecraft mc, Set<UUID> seenNow) {
        double playerX = mc.player.getX();
        double playerZ = mc.player.getZ();
        int range = checkRange(mc);

        Iterator<Map.Entry<UUID, MobPos>> iterator = MINIBOSSES.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, MobPos> entry = iterator.next();
            UUID id = entry.getKey();

            if (seenNow.contains(id) || !isInRange(entry.getValue(), playerX, playerZ, range)) {
                MISSING_TICKS.remove(id);
                continue;
            }

            int missing = MISSING_TICKS.merge(id, 1, Integer::sum);
            if (missing >= MISSING_TICKS_TO_FORGET) {
                iterator.remove();
                MISSING_TICKS.remove(id);
            }
        }
    }

    private static int checkRange(Minecraft mc) {
        int renderDistanceBlocks = mc.options.getEffectiveRenderDistance() * 16;
        return Math.min(MAX_CHECK_RANGE, renderDistanceBlocks - CHECK_MARGIN);
    }

    private static boolean isInRange(MobPos miniboss, double playerX, double playerZ, int range) {
        double dx = Math.abs(miniboss.x() - playerX);
        double dz = Math.abs(miniboss.z() - playerZ);
        return Math.max(dx, dz) <= range;
    }

    private static boolean shouldRun(Minecraft mc) {
        if (mc.level == null || mc.player == null) {
            return false;
        }
        if (!SignScanner.isInDungeon(mc.level)) {
            return false;
        }
        if (!ServerRestrictor.isAllowed()) {
            return false;
        }
        return SUPConfig.get().dungeons.dungeonMap.dungeonMapToggle;
    }
}