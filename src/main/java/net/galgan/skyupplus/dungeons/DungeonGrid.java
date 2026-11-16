package net.galgan.skyupplus.dungeons;

import net.galgan.skyupplus.dungeons.layouts.RoomData;
import net.galgan.skyupplus.dungeons.layouts.RoomLayouts;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class DungeonGrid {

    // --- CONSTANTS ---
    public static final int CELL_SIZE = 13;
    private static final String START_LABEL = "5x5-start-1";

    // --- RECORDS ---
    public record Cell(int gx, int gz) {}

    public record Door(Cell cell, int dx, int dz) {}

    public record Room(Cell anchor, int width, int length, int rotation, String label, int number,
                       List<Cell> cells, List<Door> doors) {

        public boolean isStart() {
            return label.equals(START_LABEL);
        }

        public RoomData.RoomVariant info() {
            if (isStart()) {
                return RoomData.RoomVariant.defaults(number).spawners(0);
            }

            RoomData.RoomVariant learned = LearnedRooms.get(label);
            if (learned != null) {
                return learned;
            }

            return RoomData.RoomVariant.defaults(number);
        }

        public boolean hasSpawner() {
            return info().hasSpawner();
        }

        public int spawners() {
            return info().spawners();
        }
    }

    private record RoomSize(int width, int length) {}

    // --- FIELDS ---
    private final Map<Cell, Room> grid;
    private final List<Room> rooms;
    private final boolean hasStart;
    private final int offsetX;
    private final int offsetZ;
    private final int originGx;
    private final int originGz;

    private DungeonGrid(Map<Cell, Room> grid, List<Room> rooms, boolean hasStart,
                        int offsetX, int offsetZ, int originGx, int originGz) {
        this.grid = grid;
        this.rooms = rooms;
        this.hasStart = hasStart;
        this.offsetX = offsetX;
        this.offsetZ = offsetZ;
        this.originGx = originGx;
        this.originGz = originGz;
    }

    // --- CACHE ---
    private static DungeonGrid cached;
    private static int cachedVersion = -1;

    public static DungeonGrid current() {
        int version = SignScanner.getVersion();

        if (cached == null || version != cachedVersion) {
            cached = build(SignScanner.getSigns());
            cachedVersion = version;
        }

        return cached;
    }

    // --- COORDINATES ---
    public int cellMinX(int gx) {
        return (gx + originGx) * CELL_SIZE + offsetX;
    }

    public int cellMinZ(int gz) {
        return (gz + originGz) * CELL_SIZE + offsetZ;
    }

    public double toGridX(double worldX) {
        return (worldX - offsetX) / CELL_SIZE - originGx;
    }

    public double toGridZ(double worldZ) {
        return (worldZ - offsetZ) / CELL_SIZE - originGz;
    }

    // --- LOOKUP ---
    public Room roomAtWorld(double worldX, double worldZ) {
        int gx = (int) Math.floor(toGridX(worldX));
        int gz = (int) Math.floor(toGridZ(worldZ));
        return roomAt(gx, gz);
    }

    public Room roomAt(int gx, int gz) {
        return grid.get(new Cell(gx, gz));
    }

    public List<Room> rooms() {
        return rooms;
    }

    public Map<Cell, Room> cells() {
        return grid;
    }

    public boolean hasStart() {
        return hasStart;
    }

    // --- BUILDING ---
    public static DungeonGrid build(Collection<SignScanner.SignEntry> signs) {
        SignScanner.SignEntry reference = findReferenceSign(signs);
        if (reference == null) {
            return new DungeonGrid(Map.of(), List.of(), false, 0, 0, 0, 0);
        }

        Corner referenceCorner = corner(reference.rotation());
        int cornerX = referenceCorner.westEdge ? reference.x() : reference.x() - (CELL_SIZE - 1);
        int cornerZ = referenceCorner.northEdge ? reference.z() : reference.z() - (CELL_SIZE - 1);

        int offsetX = Math.floorMod(cornerX, CELL_SIZE);
        int offsetZ = Math.floorMod(cornerZ, CELL_SIZE);
        int originGx = Math.floorDiv(reference.x() - offsetX, CELL_SIZE);
        int originGz = Math.floorDiv(reference.z() - offsetZ, CELL_SIZE);

        Map<Cell, Room> grid = new HashMap<>();
        List<Room> rooms = new ArrayList<>();

        for (SignScanner.SignEntry sign : signs) {
            Cell anchor = new Cell(
                    Math.floorDiv(sign.x() - offsetX, CELL_SIZE) - originGx,
                    Math.floorDiv(sign.z() - offsetZ, CELL_SIZE) - originGz);

            Room room = buildRoom(sign, anchor);
            if (room == null) {
                continue;
            }

            rooms.add(room);

            for (Cell cell : room.cells()) {
                grid.putIfAbsent(cell, room);
            }
        }

        boolean hasStart = reference.line3().equals(START_LABEL);
        return new DungeonGrid(Collections.unmodifiableMap(grid), Collections.unmodifiableList(rooms), hasStart, offsetX, offsetZ, originGx, originGz);
    }

    private static SignScanner.SignEntry findReferenceSign(Collection<SignScanner.SignEntry> signs) {
        SignScanner.SignEntry reference = null;

        for (SignScanner.SignEntry sign : signs) {
            if (corner(sign.rotation()) == null) {
                continue;
            }

            if (sign.line3().equals(START_LABEL)) {
                return sign;
            }

            if (reference == null) {
                reference = sign;
            }
        }

        return reference;
    }

    private static Room buildRoom(SignScanner.SignEntry sign, Cell anchor) {
        Corner corner = corner(sign.rotation());
        RoomSize size = parseSize(sign.line3());
        if (corner == null || size == null) {
            return null;
        }

        int width = size.width();
        int length = size.length();

        List<Cell> cells = new ArrayList<>();
        for (int w = 0; w < width; w++) {
            for (int l = 0; l < length; l++) {
                cells.add(corner.cellAt(anchor, w, l));
            }
        }

        String letter = parseLetter(sign.line3());

        List<Door> doors = new ArrayList<>();
        for (RoomLayouts.LocalDoor localDoor : RoomLayouts.doors(width, length, letter)) {
            doors.add(corner.turnDoor(anchor, localDoor));
        }

        return new Room(anchor, width, length, sign.rotation(), sign.line3(), parseNumber(sign.line3()),
                List.copyOf(cells), List.copyOf(doors));
    }

    // --- CORNERS ---
    private enum Corner {
        //          west   north   width dir   length dir
        SOUTH_WEST(true,  false,  1,  0,      0, -1),
        NORTH_WEST(true,  true,   0,  1,      1,  0),
        NORTH_EAST(false, true,  -1,  0,      0,  1),
        SOUTH_EAST(false, false,  0, -1,     -1,  0);

        final boolean westEdge;
        final boolean northEdge;
        final int widthDx;
        final int widthDz;
        final int lengthDx;
        final int lengthDz;

        Corner(boolean westEdge, boolean northEdge, int widthDx, int widthDz, int lengthDx, int lengthDz) {
            this.westEdge = westEdge;
            this.northEdge = northEdge;
            this.widthDx = widthDx;
            this.widthDz = widthDz;
            this.lengthDx = lengthDx;
            this.lengthDz = lengthDz;
        }

        Cell cellAt(Cell anchor, int widthTile, int lengthTile) {
            return new Cell(
                    anchor.gx() + widthTile * widthDx + lengthTile * lengthDx,
                    anchor.gz() + widthTile * widthDz + lengthTile * lengthDz);
        }

        Door turnDoor(Cell anchor, RoomLayouts.LocalDoor door) {
            Cell cell = cellAt(anchor, door.widthTile(), door.lengthTile());

            return switch (door.side()) {
                case LEFT -> new Door(cell, -widthDx, -widthDz);
                case RIGHT -> new Door(cell, widthDx, widthDz);
                case BOTTOM -> new Door(cell, -lengthDx, -lengthDz);
                case TOP -> new Door(cell, lengthDx, lengthDz);
            };
        }
    }

    private static Corner corner(int rotation) {
        return switch (rotation) {
            case 0 -> Corner.SOUTH_WEST;
            case 4 -> Corner.NORTH_WEST;
            case 8 -> Corner.NORTH_EAST;
            case 12 -> Corner.SOUTH_EAST;
            default -> null;
        };
    }

    // --- LABEL PARSING ---
    private static RoomSize parseSize(String label) {
        String[] dimensions = label.split("-", 2)[0].split("x");
        if (dimensions.length != 2) {
            return null;
        }

        try {
            int width = Integer.parseInt(dimensions[0].trim());
            int length = Integer.parseInt(dimensions[1].trim());

            if (width <= 0 || length <= 0) {
                return null;
            }
            return new RoomSize(width, length);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String parseLetter(String label) {
        String[] parts = label.split("-");
        if (parts.length < 2) {
            return "";
        }
        return parts[1].trim().toUpperCase();
    }

    private static int parseNumber(String label) {
        String[] parts = label.split("-");
        if (parts.length < 3) {
            return 0;
        }

        try {
            return Integer.parseInt(parts[2].trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}