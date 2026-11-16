package net.galgan.skyupplus.dungeons.layouts;

import java.util.Map;

public final class RoomData {

    public record RoomVariant(int number, int spawners) {

        // Until a room has been counted, we asume it has 1 spawner
        public static RoomVariant defaults(int number) {
            return new RoomVariant(number, 1);
        }

        public RoomVariant spawners(int count) {
            return new RoomVariant(number, count);
        }

        public boolean hasSpawner() {
            return spawners > 0;
        }
    }

    public record RoomType(String letter, String doors) {}

    private RoomData() {}

    public static Map.Entry<String, RoomType> room(String letter, String doors) {
        return Map.entry(letter, new RoomType(letter, doors));
    }
}