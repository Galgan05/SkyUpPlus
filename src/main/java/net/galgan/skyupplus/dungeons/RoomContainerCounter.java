package net.galgan.skyupplus.dungeons;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.galgan.skyupplus.config.SUPConfig;
import net.galgan.skyupplus.util.ServerRestrictor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.DecoratedPotBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class RoomContainerCounter {

    private static final int MIN_Y = 0;
    private static final int MAX_Y = 32;

    private static final int RECOUNT_TICKS = 10;
    private static final int ALL_ROOMS_TICKS = 100;
    private static final int NEARBY_BUFFER = 16;

    public record Counts(int chests, int barrels, int pots) {
        public int total() {
            return chests + barrels + pots;
        }
    }

    private record Box(int minX, int minZ, int maxX, int maxZ) {
        boolean contains(int x, int z) {
            return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
        }
    }

    private static DungeonGrid.Room currentRoom;
    private static Counts currentCounts;
    private static int ticksUntilRecount;
    private static int nextRoomIndex;

    private static final Map<DungeonGrid.Cell, Counts> KNOWN = new HashMap<>();

    private RoomContainerCounter() {}

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(RoomContainerCounter::tick);
    }

    public static DungeonGrid.Room getRoom() {
        return currentRoom;
    }

    public static Counts getCounts() {
        return currentCounts;
    }

    public static Counts getKnown(DungeonGrid.Room room) {
        return KNOWN.get(room.anchor());
    }

    // --- TICK ---
    private static void tick(Minecraft mc) {
        if (!shouldRun(mc)) {
            currentRoom = null;
            currentCounts = null;
            KNOWN.clear();

            if (mc.level == null || !SignScanner.isInDungeon(mc.level)) {
                LearnedRooms.clear();
            }
            return;
        }

        DungeonGrid grid = DungeonGrid.current();
        countSomeRooms(mc, grid);
        updateCurrentRoom(mc, grid);

        ticksUntilRecount--;
        if (ticksUntilRecount > 0) {
            return;
        }

        ticksUntilRecount = RECOUNT_TICKS;
        countNearbyRooms(mc, grid);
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

    // --- COUNTING ROOMS ---
    private static void countSomeRooms(Minecraft mc, DungeonGrid grid) {
        List<DungeonGrid.Room> rooms = grid.rooms();
        if (rooms.isEmpty()) {
            return;
        }

        int roomsPerTick = Math.ceilDiv(rooms.size(), ALL_ROOMS_TICKS);

        for (int i = 0; i < roomsPerTick; i++) {
            if (nextRoomIndex >= rooms.size()) {
                nextRoomIndex = 0;
            }

            DungeonGrid.Room room = rooms.get(nextRoomIndex);
            nextRoomIndex++;

            if (room.isStart()) {
                continue;
            }

            Counts counts = count(mc.level, boxOf(grid, room));
            if (counts.total() > 0) {
                KNOWN.put(room.anchor(), counts);
            }
        }
    }

    private static void updateCurrentRoom(Minecraft mc, DungeonGrid grid) {
        DungeonGrid.Room roomNow = grid.roomAtWorld(mc.player.getX(), mc.player.getZ());
        if (roomNow != null && roomNow.isStart()) {
            roomNow = null;
        }

        if (!Objects.equals(roomNow, currentRoom)) {
            currentRoom = roomNow;
            currentCounts = null;
            ticksUntilRecount = 0;
        }
    }

    private static void countNearbyRooms(Minecraft mc, DungeonGrid grid) {
        double playerX = mc.player.getX();
        double playerZ = mc.player.getZ();

        for (DungeonGrid.Room room : grid.rooms()) {
            if (room.isStart()) {
                continue;
            }

            Box box = boxOf(grid, room);
            if (!isNear(box, playerX, playerZ)) {
                continue;
            }

            Counts counts = count(mc.level, box);

            if (room.equals(currentRoom)) {
                currentCounts = counts;
                LearnedRooms.learn(room.label(), room.number(), countSpawners(box));
            }

            if (allChunksLoaded(mc.level, box)) {
                KNOWN.put(room.anchor(), counts);
            }
        }
    }

    private static int countSpawners(Box box) {
        int spawners = 0;

        for (SpawnerScanner.SpawnerPos spawner : SpawnerScanner.getAll()) {
            if (box.contains(spawner.x(), spawner.z())) {
                spawners++;
            }
        }

        return spawners;
    }

    // --- ROOM AREA ---
    private static Box boxOf(DungeonGrid grid, DungeonGrid.Room room) {
        int minX = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;

        for (DungeonGrid.Cell cell : room.cells()) {
            int cellX = grid.cellMinX(cell.gx());
            int cellZ = grid.cellMinZ(cell.gz());

            minX = Math.min(minX, cellX);
            minZ = Math.min(minZ, cellZ);
            maxX = Math.max(maxX, cellX + DungeonGrid.CELL_SIZE - 1);
            maxZ = Math.max(maxZ, cellZ + DungeonGrid.CELL_SIZE - 1);
        }

        return new Box(minX, minZ, maxX, maxZ);
    }

    private static boolean isNear(Box box, double playerX, double playerZ) {
        return playerX >= box.minX() - NEARBY_BUFFER && playerX <= box.maxX() + 1 + NEARBY_BUFFER
                && playerZ >= box.minZ() - NEARBY_BUFFER && playerZ <= box.maxZ() + 1 + NEARBY_BUFFER;
    }

    private static boolean allChunksLoaded(ClientLevel level, Box box) {
        for (int chunkX = box.minX() >> 4; chunkX <= box.maxX() >> 4; chunkX++) {
            for (int chunkZ = box.minZ() >> 4; chunkZ <= box.maxZ() >> 4; chunkZ++) {
                if (!level.hasChunk(chunkX, chunkZ)) {
                    return false;
                }
            }
        }

        return true;
    }

    // --- CONTAINERS ---
    private static Counts count(ClientLevel level, Box box) {
        int chests = 0;
        int barrels = 0;
        int pots = 0;

        for (int chunkX = box.minX() >> 4; chunkX <= box.maxX() >> 4; chunkX++) {
            for (int chunkZ = box.minZ() >> 4; chunkZ <= box.maxZ() >> 4; chunkZ++) {
                LevelChunk chunk = level.getChunk(chunkX, chunkZ);

                for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
                    BlockPos pos = blockEntity.getBlockPos();

                    if (pos.getY() < MIN_Y || pos.getY() > MAX_Y) {
                        continue;
                    }
                    if (!box.contains(pos.getX(), pos.getZ())) {
                        continue;
                    }

                    switch (blockEntity) {
                        case ChestBlockEntity itemStacks -> chests++;
                        case BarrelBlockEntity itemStacks -> barrels++;
                        case DecoratedPotBlockEntity itemStacks -> pots++;
                        default -> {
                        }
                    }
                }
            }
        }

        return new Counts(chests, barrels, pots);
    }
}