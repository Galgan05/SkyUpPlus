package net.galgan.skyupplus.dungeons;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.galgan.skyupplus.config.HudPosition;
import net.galgan.skyupplus.config.SUPConfig;
import net.galgan.skyupplus.util.HudEditor;
import net.galgan.skyupplus.util.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Pattern;

public final class DungeonMapHud {

    private static final String MOD_ID = "skyupplus";

    // --- MAP ---
    private static final int PREVIEW_SIZE = 160;
    private static final int CELL_PX = 13;
    private static final int BACKGROUND = 0x80000000;
    private static final int MAP_FRAME_COLOR = 0xFF555555;

    // --- ROOM COLORS ---
    private static final int ROOM_ACTIVE = 0xFFFF5555;
    private static final int ROOM_PARTIAL = 0xFFFFAA00;
    private static final int ROOM_CLEARED = 0xFF555555;
    private static final int ROOM_SAFE = 0xFF55FF55;
    private static final int ROOM_START = 0xFF00AA00;
    private static final int ROOM_MINIBOSS = 0xFFAA0000;
    private static final float OUTLINE_DARKEN = 0.7f;

    // --- DOORS ---
    private static final int DOOR_COLOR = 0xFFFFFF55;
    private static final int DOOR_BLOCKS = 3;
    private static final int DOOR_DEPTH = 2;

    // --- ROOM ICONS ---
    private static final int ICON_TEXTURE_SIZE = 16;
    private static final int ICON_MAX_SIZE = 16;
    private static final int ICON_PADDING = 1;
    private static final int ICON_GAP = 1;
    private static final int[] ICON_SIZES = {8, 4};
    private static final Identifier START_ICON = Identifier.withDefaultNamespace("textures/item/campfire.png");
    private static final String[] SHERDS = {
            "angler", "archer", "arms_up", "blade", "brewer", "burn", "danger", "explorer",
            "flow", "friend", "guster", "heart", "heartbreak", "howl", "miner", "mourner",
            "plenty", "prize", "scrape", "sheaf", "shelter", "skull", "snort"
    };

    // --- CONTAINER LIST ---
    private static final int ITEM_SIZE = 16;
    private static final int CONTAINER_TEXT_COLOR = 0xFFFFFFFF;
    private static final int CONTAINER_LIST_MARGIN = 3;
    private static final int CONTAINER_ICON_TEXT_GAP = 1;
    private static final int CONTAINER_ENTRY_GAP = 1;

    // --- SHADOWS ---
    private static final int SHADOW_OFFSET = 1;
    private static final int SHADOW_COLOR = 0x80000000;

    // --- FOOTSTEPS ---
    private static final int FOOTSTEP_INTERVAL_TICKS = 10;
    private static final int FOOTSTEP_LIFETIME_TICKS = 40;
    private static final int FOOTSTEP_START_ALPHA = 0x80;
    private static final double FOOTSTEP_MIN_DISTANCE = 0.5;
    private static final int FOOTSTEP_RGB = 0xFFFFFF;
    private static final int FOOTSTEP_SIZE = 2;

    // --- PLAYER ---
    private static final int HEAD_SIZE = 6;
    private static final Pattern REAL_NAME = Pattern.compile("[A-Za-z0-9_]{1,16}");

    // --- RECORDS ---
    private record Footstep(UUID player, double x, double z, int tick) {}

    private record Rect(int x1, int y1, int x2, int y2) {
        int width() {
            return x2 - x1;
        }

        int height() {
            return y2 - y1;
        }
    }

    private record Size(int width, int height) {}

    private record GridBounds(int minGx, int minGz, int columns, int rows) {}

    private record ContainerEntry(ItemStack icon, String text) {}

    private record RoomStatus(Map<DungeonGrid.Room, Integer> clearedSpawners,
                              Map<DungeonGrid.Room, List<String>> bosses) {

        int clearedIn(DungeonGrid.Room room) {
            return clearedSpawners.getOrDefault(room, 0);
        }

        boolean hasBoss(DungeonGrid.Room room) {
            return bosses.containsKey(room);
        }

        List<String> bossesIn(DungeonGrid.Room room) {
            return bosses.get(room);
        }
    }

    // --- STATE ---
    private static final List<Footstep> FOOTSTEPS = new ArrayList<>();
    private static int tickCount;

    private static ItemStack barrelIcon;
    private static ItemStack chestIcon;
    private static ItemStack potIcon;

    private DungeonMapHud() {}

    public static void register() {
        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT,
                Identifier.fromNamespaceAndPath(MOD_ID, "dungeon_map"),
                DungeonMapHud::extract);

        ClientTickEvents.END_CLIENT_TICK.register(DungeonMapHud::updateFootsteps);
    }

    // --- HUD EDITOR ---
    public static int boxWidth() {
        return (int) Math.ceil(mapSize().width() * scale());
    }

    public static int boxHeight() {
        return (int) Math.ceil(mapSize().height() * scale());
    }

    public static void drawPreview(GuiGraphicsExtractor graphics) {
        if (isMapVisible()) {
            drawMap(graphics, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));
            return;
        }

        HudPosition position = config().dungeonMapPosition;
        int x = position.x(graphics.guiWidth(), boxWidth());
        int y = position.y(graphics.guiHeight(), boxHeight());
        Size size = mapSize();

        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().scale(scale(), scale());
        graphics.fill(0, 0, size.width(), size.height(), BACKGROUND);
        graphics.outline(0, 0, size.width(), size.height(), MAP_FRAME_COLOR);
        graphics.pose().popMatrix();
    }

    // --- SETTINGS & SIZE ---
    private static SUPConfig.DungeonMap config() {
        return SUPConfig.get().dungeons.dungeonMap;
    }

    private static float scale() {
        int mapScale = config().dungeonMapScale;
        float guiScale = (float) Minecraft.getInstance().getWindow().getGuiScale();

        if (mapScale <= 0 || guiScale <= 0) {
            return 1f;
        }
        return mapScale / guiScale;
    }

    private static Size mapSize() {
        Minecraft mc = Minecraft.getInstance();

        if (mc.level != null && SignScanner.isInDungeon(mc.level)) {
            GridBounds bounds = overviewBounds(DungeonGrid.current());
            if (bounds != null) {
                return new Size(bounds.columns() * CELL_PX, bounds.rows() * CELL_PX);
            }
        }

        return new Size(PREVIEW_SIZE, PREVIEW_SIZE);
    }

    private static GridBounds overviewBounds(DungeonGrid grid) {
        if (grid.rooms().isEmpty()) {
            return null;
        }

        int minGx = Integer.MAX_VALUE;
        int minGz = Integer.MAX_VALUE;
        int maxGx = Integer.MIN_VALUE;
        int maxGz = Integer.MIN_VALUE;

        for (DungeonGrid.Cell cell : grid.cells().keySet()) {
            minGx = Math.min(minGx, cell.gx());
            minGz = Math.min(minGz, cell.gz());
            maxGx = Math.max(maxGx, cell.gx());
            maxGz = Math.max(maxGz, cell.gz());
        }

        return new GridBounds(minGx, minGz, maxGx - minGx + 1, maxGz - minGz + 1);
    }

    // --- DRAWING THE MAP ---
    private static boolean isMapVisible() {
        Minecraft mc = Minecraft.getInstance();

        if (!config().dungeonMapToggle) {
            return false;
        }
        if (mc.level == null || mc.player == null || !SignScanner.isInDungeon(mc.level)) {
            return false;
        }

        return !DungeonGrid.current().rooms().isEmpty();
    }

    private static boolean isBeingEdited() {
        return Minecraft.getInstance().gui.screen() instanceof HudEditor editor
                && editor.element() == HudElement.DUNGEON_MAP;
    }

    private static void extract(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        if (isBeingEdited()) {
            return;
        }
        drawMap(graphics, deltaTracker.getGameTimeDeltaPartialTick(false));
    }

    private static void drawMap(GuiGraphicsExtractor graphics, float partialTick) {
        Minecraft mc = Minecraft.getInstance();

        if (!config().dungeonMapToggle) {
            return;
        }
        if (mc.level == null || mc.player == null || !SignScanner.isInDungeon(mc.level)) {
            return;
        }

        DungeonGrid grid = DungeonGrid.current();
        HudPosition position = config().dungeonMapPosition;
        int screenX = position.x(graphics.guiWidth(), boxWidth());
        int screenY = position.y(graphics.guiHeight(), boxHeight());

        double playerX = Mth.lerp(partialTick, mc.player.xo, mc.player.getX());
        double playerZ = Mth.lerp(partialTick, mc.player.zo, mc.player.getZ());
        float yaw = Mth.rotLerp(partialTick, mc.player.yRotO, mc.player.getYRot());

        graphics.pose().pushMatrix();
        graphics.pose().translate(screenX, screenY);
        graphics.pose().scale(scale(), scale());

        drawOverview(graphics, mc, grid, playerX, playerZ, yaw, partialTick);

        graphics.pose().popMatrix();
    }

    private static void drawOverview(GuiGraphicsExtractor graphics, Minecraft mc, DungeonGrid grid,
                                     double playerX, double playerZ, float yaw, float partialTick) {
        GridBounds bounds = overviewBounds(grid);
        if (bounds == null) {
            return;
        }

        int originX = -bounds.minGx() * CELL_PX;
        int originY = -bounds.minGz() * CELL_PX;

        RoomStatus status = collectRoomStatus(grid);

        drawRoomsAndDoors(graphics, grid, status, originX, originY);
        if (config().dungeonMapFootsteps) {
            drawFootsteps(graphics, grid, partialTick, originX, originY);
        }
        drawRoomIcons(graphics, grid, status, originX, originY);

        drawPartyHeads(graphics, mc, grid, partialTick, originX, originY);

        float headX = (float) (originX + grid.toGridX(playerX) * CELL_PX);
        float headY = (float) (originY + grid.toGridZ(playerZ) * CELL_PX);
        drawPlayerHead(graphics, mc.player, headX, headY, yaw);

        drawContainerList(graphics, mc, bounds.columns() * CELL_PX, bounds.rows() * CELL_PX);
    }

    // --- ROOMS & DOORS ---
    private static RoomStatus collectRoomStatus(DungeonGrid grid) {
        Map<DungeonGrid.Room, Integer> clearedSpawners = new HashMap<>();

        for (SpawnerScanner.SpawnerPos spawner : SpawnerScanner.getCleared()) {
            DungeonGrid.Room room = grid.roomAtWorld(spawner.x() + 0.5, spawner.z() + 0.5);
            if (room != null) {
                clearedSpawners.merge(room, 1, Integer::sum);
            }
        }

        Map<DungeonGrid.Room, List<String>> bosses = new HashMap<>();

        for (MinibossScanner.MobPos miniboss : MinibossScanner.getMinibosses()) {
            DungeonGrid.Room room = grid.roomAtWorld(miniboss.x(), miniboss.z());
            if (room != null) {
                bosses.computeIfAbsent(room, r -> new ArrayList<>()).add(miniboss.name());
            }
        }

        return new RoomStatus(clearedSpawners, bosses);
    }

    private static void drawRoomsAndDoors(GuiGraphicsExtractor graphics, DungeonGrid grid, RoomStatus status,
                                          int originX, int originY) {
        for (DungeonGrid.Room room : grid.rooms()) {
            Rect roomRect = roomRect(room, originX, originY);

            fillShadow(graphics, roomRect);
            for (DungeonGrid.Door door : room.doors()) {
                fillShadow(graphics, doorRect(door, originX, originY));
            }
        }

        for (DungeonGrid.Room room : grid.rooms()) {
            Rect roomRect = roomRect(room, originX, originY);

            int color = roomColor(room, status.clearedIn(room), status.hasBoss(room));
            graphics.fill(roomRect.x1(), roomRect.y1(), roomRect.x2(), roomRect.y2(), color);
            graphics.outline(roomRect.x1(), roomRect.y1(), roomRect.width(), roomRect.height(), darker(color));
        }

        for (DungeonGrid.Room room : grid.rooms()) {
            for (DungeonGrid.Door door : room.doors()) {
                Rect doorRect = doorRect(door, originX, originY);
                graphics.fill(doorRect.x1(), doorRect.y1(), doorRect.x2(), doorRect.y2(), DOOR_COLOR);
            }
        }
    }

    private static void drawRoomIcons(GuiGraphicsExtractor graphics, DungeonGrid grid, RoomStatus status,
                                      int originX, int originY) {
        for (DungeonGrid.Room room : grid.rooms()) {
            Rect roomRect = roomRect(room, originX, originY);

            if (room.isStart()) {
                drawIcons(graphics, roomRect, List.of(START_ICON));
                continue;
            }

            List<String> bosses = status.bossesIn(room);
            if (bosses != null) {
                drawBossIcons(graphics, roomRect, bosses);
            } else if (config().containerIcons && shouldDrawIcon(room)) {
                drawIcons(graphics, roomRect, List.of(sherdFor(room)));
            }
        }
    }

    private static int roomColor(DungeonGrid.Room room, int clearedSpawners, boolean hasMiniboss) {
        if (room.isStart()) {
            return ROOM_START;
        }

        int spawners = room.spawners();

        if (spawners == 0) {
            return ROOM_SAFE;
        }
        if (hasMiniboss) {
            return ROOM_MINIBOSS;
        }
        if (clearedSpawners >= spawners) {
            return ROOM_CLEARED;
        }
        if (clearedSpawners > 0) {
            return ROOM_PARTIAL;
        }
        return ROOM_ACTIVE;
    }

    private static Rect roomRect(DungeonGrid.Room room, int originX, int originY) {
        int minGx = Integer.MAX_VALUE;
        int minGz = Integer.MAX_VALUE;
        int maxGx = Integer.MIN_VALUE;
        int maxGz = Integer.MIN_VALUE;

        for (DungeonGrid.Cell cell : room.cells()) {
            minGx = Math.min(minGx, cell.gx());
            minGz = Math.min(minGz, cell.gz());
            maxGx = Math.max(maxGx, cell.gx());
            maxGz = Math.max(maxGz, cell.gz());
        }

        return new Rect(
                originX + minGx * CELL_PX + 1,
                originY + minGz * CELL_PX + 1,
                originX + (maxGx + 1) * CELL_PX - 1,
                originY + (maxGz + 1) * CELL_PX - 1);
    }

    private static Rect doorRect(DungeonGrid.Door door, int originX, int originY) {
        int length = Math.max(1, Math.round(DOOR_BLOCKS * CELL_PX / (float) DungeonGrid.CELL_SIZE));
        int halfLength = length / 2;
        int halfDepth = DOOR_DEPTH / 2;

        int cellLeft = originX + door.cell().gx() * CELL_PX;
        int cellTop = originY + door.cell().gz() * CELL_PX;

        if (door.dx() != 0) {
            int wallX = door.dx() > 0 ? cellLeft + CELL_PX : cellLeft;
            int x1 = wallX - halfDepth;
            int y1 = cellTop + CELL_PX / 2 - halfLength;
            return new Rect(x1, y1, x1 + DOOR_DEPTH, y1 + length);
        }

        int wallY = door.dz() > 0 ? cellTop + CELL_PX : cellTop;
        int y1 = wallY - halfDepth;
        int x1 = cellLeft + CELL_PX / 2 - halfLength;
        return new Rect(x1, y1, x1 + length, y1 + DOOR_DEPTH);
    }

    private static void fillShadow(GuiGraphicsExtractor graphics, Rect rect) {
        graphics.fill(rect.x1() + SHADOW_OFFSET, rect.y1() + SHADOW_OFFSET,
                rect.x2() + SHADOW_OFFSET, rect.y2() + SHADOW_OFFSET, SHADOW_COLOR);
    }

    private static int darker(int argb) {
        int alpha = argb >>> 24;
        int red = (int) (((argb >> 16) & 0xFF) * OUTLINE_DARKEN);
        int green = (int) (((argb >> 8) & 0xFF) * OUTLINE_DARKEN);
        int blue = (int) ((argb & 0xFF) * OUTLINE_DARKEN);
        return (alpha << 24) | (red << 16) | (green << 8) | blue;
    }

    // --- ROOM ICONS ---
    private static void drawBossIcons(GuiGraphicsExtractor graphics, Rect room, List<String> bossNames) {
        Map<String, Identifier> iconsByPath = new TreeMap<>();

        for (String name : bossNames) {
            Identifier icon = MinibossData.getIcon(name);
            if (icon != null) {
                iconsByPath.put(icon.toString(), icon);
            }
        }

        drawIcons(graphics, room, new ArrayList<>(iconsByPath.values()));
    }

    private static void drawIcons(GuiGraphicsExtractor graphics, Rect room, List<Identifier> icons) {
        if (icons.isEmpty()) {
            return;
        }

        int count = icons.size();
        int freeWidth = room.width() - 2 * ICON_PADDING;
        int freeHeight = room.height() - 2 * ICON_PADDING;

        int bestColumns = 1;
        int bestSize = 0;
        int bestSquareness = Integer.MAX_VALUE;

        for (int columns = 1; columns <= count; columns++) {
            int rows = Math.ceilDiv(count, columns);
            int fitsWidth = (freeWidth - (columns - 1) * ICON_GAP) / columns;
            int fitsHeight = (freeHeight - (rows - 1) * ICON_GAP) / rows;
            int size = iconSize(Math.min(Math.min(fitsWidth, fitsHeight), ICON_MAX_SIZE));
            int squareness = Math.abs(columns - rows);

            if (size > bestSize || (size == bestSize && squareness < bestSquareness)) {
                bestSize = size;
                bestColumns = columns;
                bestSquareness = squareness;
            }
        }

        if (bestSize == 0) {
            return;
        }

        int size = bestSize;
        int columns = bestColumns;
        int rows = Math.ceilDiv(count, columns);
        int firstRowCount = count - (rows - 1) * columns;
        int step = size + ICON_GAP;
        int startY = room.y1() + (room.height() - (rows * step - ICON_GAP)) / 2;

        int index = 0;
        for (int row = 0; row < rows; row++) {
            int iconsInRow = row == 0 ? firstRowCount : columns;
            int startX = room.x1() + (room.width() - (iconsInRow * step - ICON_GAP)) / 2;

            for (int column = 0; column < iconsInRow; column++) {
                drawIcon(graphics, icons.get(index), startX + column * step, startY + row * step, size);
                index++;
            }
        }
    }

    private static int iconSize(int space) {
        for (int size : ICON_SIZES) {
            if (size <= space) {
                return size;
            }
        }
        return space;
    }

    private static void drawIcon(GuiGraphicsExtractor graphics, Identifier icon, int x, int y, int size) {
        graphics.blit(RenderPipelines.GUI_TEXTURED, icon,
                x + SHADOW_OFFSET, y + SHADOW_OFFSET,
                0, 0, size, size,
                ICON_TEXTURE_SIZE, ICON_TEXTURE_SIZE, ICON_TEXTURE_SIZE, ICON_TEXTURE_SIZE,
                SHADOW_COLOR);
        graphics.blit(RenderPipelines.GUI_TEXTURED, icon,
                x, y,
                0, 0, size, size,
                ICON_TEXTURE_SIZE, ICON_TEXTURE_SIZE, ICON_TEXTURE_SIZE, ICON_TEXTURE_SIZE);
    }

    private static boolean shouldDrawIcon(DungeonGrid.Room room) {
        if (room.isStart()) {
            return false;
        }

        RoomContainerCounter.Counts counts = RoomContainerCounter.getKnown(room);
        return counts == null || counts.total() > 0;
    }

    private static Identifier sherdFor(DungeonGrid.Room room) {
        int hash = room.anchor().hashCode() * 0x9E3779B1;
        hash ^= hash >>> 15;

        String name = SHERDS[Math.floorMod(hash, SHERDS.length)];
        return Identifier.withDefaultNamespace("textures/item/" + name + "_pottery_sherd.png");
    }

    // --- CONTAINER LIST ---
    private static void drawContainerList(GuiGraphicsExtractor graphics, Minecraft mc, int mapWidth, int mapHeight) {
        if (!config().containerCounters) {
            return;
        }

        RoomContainerCounter.Counts counts = RoomContainerCounter.getCounts();
        if (counts == null) {
            return;
        }

        if (barrelIcon == null) {
            barrelIcon = new ItemStack(Items.BARREL);
            chestIcon = new ItemStack(Items.CHEST);
            potIcon = new ItemStack(Items.DECORATED_POT);
        }

        List<ContainerEntry> entries = new ArrayList<>();
        addEntry(entries, barrelIcon, counts.barrels());
        addEntry(entries, chestIcon, counts.chests());
        addEntry(entries, potIcon, counts.pots());

        if (entries.isEmpty()) {
            return;
        }

        HudPosition position = config().dungeonMapPosition;
        boolean onRightSide = position.rightSide;

        boolean aboveMap = position.y > 0.5f;

        int listHeight = entries.size() * ITEM_SIZE + (entries.size() - 1) * CONTAINER_ENTRY_GAP;
        int y;
        if (aboveMap) {
            y = -CONTAINER_LIST_MARGIN - listHeight;
        } else {
            y = mapHeight + CONTAINER_LIST_MARGIN;
        }

        for (ContainerEntry entry : entries) {
            int entryWidth = ITEM_SIZE + CONTAINER_ICON_TEXT_GAP + mc.font.width(entry.text());
            int x = onRightSide ? mapWidth - entryWidth : 0;

            graphics.item(entry.icon(), x, y);
            graphics.text(mc.font, entry.text(), x + ITEM_SIZE + CONTAINER_ICON_TEXT_GAP, y + 4, CONTAINER_TEXT_COLOR, true);

            y += ITEM_SIZE + CONTAINER_ENTRY_GAP;
        }
    }

    private static void addEntry(List<ContainerEntry> entries, ItemStack icon, int count) {
        if (count > 0) {
            entries.add(new ContainerEntry(icon, String.valueOf(count)));
        }
    }

    // --- PLAYER HEAD & FOOTSTEPS ---
    private static void drawPartyHeads(GuiGraphicsExtractor graphics, Minecraft mc, DungeonGrid grid,
                                       float partialTick, float originX, float originY) {
        for (AbstractClientPlayer other : mc.level.players()) {
            if (other == mc.player || !isPartyMember(other, grid)) {
                continue;
            }

            double x = Mth.lerp(partialTick, other.xo, other.getX());
            double z = Mth.lerp(partialTick, other.zo, other.getZ());

            float yaw = Mth.rotLerp(partialTick, other.yRotO, other.getYRot());
            float headX = (float) (originX + grid.toGridX(x) * CELL_PX);
            float headY = (float) (originY + grid.toGridZ(z) * CELL_PX);
            drawPlayerHead(graphics, other, headX, headY, yaw);
        }
    }

    private static boolean isRealPlayer(AbstractClientPlayer player) {
        return REAL_NAME.matcher(player.getGameProfile().name()).matches() && player.getCustomName() == null;
    }

    private static boolean isPartyMember(AbstractClientPlayer player, DungeonGrid grid) {
        return isRealPlayer(player) && grid.roomAtWorld(player.getX(), player.getZ()) != null;
    }

    private static void drawPlayerHead(GuiGraphicsExtractor graphics, AbstractClientPlayer player,
                                       float x, float y, float yaw) {
        if (player == null) {
            return;
        }

        float angle = (float) Math.toRadians(yaw - 180.0f);
        int half = HEAD_SIZE / 2;

        graphics.pose().pushMatrix();
        graphics.pose().translate(x + SHADOW_OFFSET, y + SHADOW_OFFSET);
        graphics.pose().rotate(angle);
        graphics.fill(-half, -half, half, half, SHADOW_COLOR);
        graphics.pose().popMatrix();

        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().rotate(angle);
        PlayerFaceExtractor.extractRenderState(graphics, player.getSkin(), -half, -half, HEAD_SIZE);
        graphics.pose().popMatrix();
    }

    private static void updateFootsteps(Minecraft mc) {
        if (mc.level == null || mc.player == null || !SignScanner.isInDungeon(mc.level)) {
            FOOTSTEPS.clear();
            return;
        }

        tickCount++;
        FOOTSTEPS.removeIf(step -> tickCount - step.tick() >= FOOTSTEP_LIFETIME_TICKS);

        if (tickCount % FOOTSTEP_INTERVAL_TICKS != 0) {
            return;
        }

        DungeonGrid grid = DungeonGrid.current();
        for (AbstractClientPlayer player : mc.level.players()) {
            if (player == mc.player || isPartyMember(player, grid)) {
                addFootstep(player);
            }
        }
    }

    private static void addFootstep(AbstractClientPlayer player) {
        double x = player.getX();
        double z = player.getZ();

        Footstep last = lastFootstepOf(player.getUUID());
        if (last != null && isNear(last, x, z)) {
            return;
        }

        FOOTSTEPS.add(new Footstep(player.getUUID(), x, z, tickCount));
    }

    private static Footstep lastFootstepOf(UUID player) {
        for (int i = FOOTSTEPS.size() - 1; i >= 0; i--) {
            if (FOOTSTEPS.get(i).player().equals(player)) {
                return FOOTSTEPS.get(i);
            }
        }
        return null;
    }

    private static boolean isNear(Footstep step, double x, double z) {
        double dx = x - step.x();
        double dz = z - step.z();
        return dx * dx + dz * dz < FOOTSTEP_MIN_DISTANCE * FOOTSTEP_MIN_DISTANCE;
    }

    private static void drawFootsteps(GuiGraphicsExtractor graphics, DungeonGrid grid, float partialTick,
                                      float originX, float originY) {
        for (Footstep step : FOOTSTEPS) {
            float age = tickCount - step.tick() + partialTick;
            float lifeLeft = 1f - age / FOOTSTEP_LIFETIME_TICKS;

            int alpha = Math.round(FOOTSTEP_START_ALPHA * lifeLeft);
            if (alpha <= 0) {
                continue;
            }

            float x = (float) (originX + grid.toGridX(step.x()) * CELL_PX);
            float y = (float) (originY + grid.toGridZ(step.z()) * CELL_PX);

            graphics.pose().pushMatrix();
            graphics.pose().translate(x - FOOTSTEP_SIZE / 2f, y - FOOTSTEP_SIZE / 2f);
            graphics.fill(SHADOW_OFFSET, SHADOW_OFFSET, FOOTSTEP_SIZE + SHADOW_OFFSET, FOOTSTEP_SIZE + SHADOW_OFFSET, (alpha / 2) << 24);
            graphics.fill(0, 0, FOOTSTEP_SIZE, FOOTSTEP_SIZE, (alpha << 24) | FOOTSTEP_RGB);
            graphics.pose().popMatrix();
        }
    }
}