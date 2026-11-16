package net.galgan.skyupplus.dungeons;

import net.galgan.skyupplus.dungeons.layouts.RoomData.RoomVariant;

import java.util.HashMap;
import java.util.Map;

public final class LearnedRooms {

    private static final Map<String, RoomVariant> LEARNED = new HashMap<>();

    private LearnedRooms() {}

    public static RoomVariant get(String label) {
        return LEARNED.get(label);
    }

    public static void learn(String label, int number, int spawners) {
        RoomVariant known = LEARNED.get(label);

        if (known == null || spawners > known.spawners()) {
            LEARNED.put(label, RoomVariant.defaults(number).spawners(spawners));
        }
    }

    public static void clear() {
        LEARNED.clear();
    }
}