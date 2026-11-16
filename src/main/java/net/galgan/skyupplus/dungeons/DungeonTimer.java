package net.galgan.skyupplus.dungeons;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.galgan.skyupplus.config.SUPData;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;

public final class DungeonTimer {

    private static final long SAVE_INTERVAL_MS = 60_000;

    private static long sessionMs;

    private static boolean wasInDungeon;
    private static long lastSecond;
    private static long lastSaveTime;

    private DungeonTimer() {}

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(DungeonTimer::tick);
        ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> save());
    }

    public static long getSessionTime() {
        return sessionMs;
    }

    public static long getTotalTime() {
        return SUPData.get().dungeonTotalTime;
    }

    private static void tick(Minecraft mc) {
        long second = Util.getMillis() / 1000;
        boolean inDungeon = mc.level != null && SignScanner.isInDungeon(mc.level);

        if (inDungeon && !wasInDungeon) {
            sessionMs = 0;
            lastSaveTime = Util.getMillis();
        }

        if (inDungeon && wasInDungeon && second > lastSecond) {
            long passed = (second - lastSecond) * 1000;
            sessionMs += passed;
            SUPData.get().dungeonTotalTime += passed;

            if (Util.getMillis() - lastSaveTime >= SAVE_INTERVAL_MS) {
                save();
            }
        }

        if (!inDungeon && wasInDungeon) {
            save();
        }

        wasInDungeon = inDungeon;
        lastSecond = second;
    }

    private static void save() {
        lastSaveTime = Util.getMillis();
        SUPData.save();
    }
}