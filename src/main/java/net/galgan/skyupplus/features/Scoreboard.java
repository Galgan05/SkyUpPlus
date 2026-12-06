package net.galgan.skyupplus.features;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.galgan.skyupplus.config.SUPConfig;
import net.galgan.skyupplus.dungeons.DungeonTimer;
import net.galgan.skyupplus.util.Number;
import net.galgan.skyupplus.util.ServerRestrictor;
import net.minecraft.client.Minecraft;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.minecraft.util.Util;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Scoreboard {

    private enum ScoreboardType {NORMAL, DUNGEON, VANILLA}

    public static List<Component> body = new ArrayList<>();

    private static ScoreboardType type = ScoreboardType.VANILLA;

    private static String sc = "-";
    private static String sp = "-";
    private static String st = "-";
    private static String bank = "-";
    private static String level = "-";
    private static String limit = "-";

    private static long resetEnd = 0;
    private static String bonus = "-";
    private static String dngPoints = "-";
    private static String sessionTime = "-";
    private static String totalTime = "-";
    private static final List<Component> armor = new ArrayList<>();
    private static final List<Component> abilities = new ArrayList<>();

    public static long awanturnikEnd = 0;
    public static long topornikEnd = 0;
    public static long komandosEnd = 0;
    public static long knurEnd = 0;

    private static final Set<Character> ABILITY_CHARS = Set.of('','','','','','','','','','','','','','','','');
    private static final Set<Character> ARMOR_CHARS = Set.of('','','','');

    private static final String MONEY_REGEX = "[\\d ,]+(?:\\.\\d+)?";

    private static final DecimalFormat INT_FORMAT;
    private static final DecimalFormat DOUBLE_FORMAT;

    static {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.ROOT);
        symbols.setGroupingSeparator(' ');
        symbols.setDecimalSeparator(',');

        INT_FORMAT = new DecimalFormat("#,##0", symbols);
        DOUBLE_FORMAT = new DecimalFormat("#,##0.00", symbols);
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (!ServerRestrictor.isAllowed()) return;
            if (mc.player == null) return;

            bonus = "-";
            dngPoints = "-";
            armor.clear();
            abilities.clear();
            type = ScoreboardType.VANILLA;

            List<Component> sidebar = readSidebar(mc);

            for (Component line : sidebar) {
                String text = line.getString().replaceAll("§.", "");

                if (text.startsWith("  »") && !text.contains("BONUS")) continue;

                if (isAbilityLine(text)) {
                    abilities.add(line);
                }

                if (isArmorLine(text)) {
                    armor.add(line);
                }

                parseLine(text);
            }

            sessionTime = Number.formatTime((int)(DungeonTimer.getSessionTime() / 1000));
            totalTime = Number.formatTime((int)(DungeonTimer.getTotalTime() / 1000));

            body = switch (type) {
                case NORMAL -> getNormalScoreboard();
                case DUNGEON -> getDungeonScoreboard();
                case VANILLA -> new ArrayList<>(sidebar.subList(0, Math.min(sidebar.size(), 15)));
            };
        });

        ClientReceiveMessageEvents.ALLOW_GAME.register((Component message, boolean overlay) -> {
            String msg = message.getString();

            if (msg.startsWith("Dungeon » Pokonały")) {
                awanturnikEnd = 0;
                topornikEnd = 0;
                komandosEnd = 0;
                knurEnd = 0;
            }

            return true;
        });
    }

    private static void parseLine(String line) {
        if (line.startsWith("Portfel")) {
            type = ScoreboardType.NORMAL;
            sc = parseDoubleField(line, MONEY_REGEX, " SC");
        }
        else if (line.startsWith("»") && line.endsWith(" pkt dng")) {
            type = ScoreboardType.DUNGEON;
            dngPoints = parseIntField(line, "([\\d ]+)\\s*pkt dng", "");
        }
        else if (line.startsWith("»") && line.endsWith(" SC")) {
            sc = parseDoubleField(line, MONEY_REGEX, " SC");
        }
        else if (line.startsWith("Punkty")) {
            sp = parseIntField(line, "([\\d ]+)\\s*SP\\b", " SP");
        }
        else if (line.startsWith("Tokeny")) {
            st = parseIntField(line, "([\\d ]+)\\s*ST\\b", " ST");
        }
        else if (line.startsWith("Bank")) {
            bank = parseDoubleField(line, MONEY_REGEX, " SC");
        }
        else if (line.startsWith("Poziom")) {
            level = parseIntField(line, "Poziom:\\s*(-?[\\d ]+)", "");
        }
        else if (line.startsWith("Limit")) {
            limit = parseLimit(line);
        }
        else if (line.startsWith("Reset")) {
            resetEnd = syncEnd(resetEnd, line);
        }
        else if (line.contains("BONUS")) {
            int timeLeft = parseTimeToSeconds(line);
            bonus = timeLeft > 0 ? Number.formatTimeNoSeconds(timeLeft) : "-";
        }
    }

    public static void onPotionDrunk(String name) {
        long now = nowSeconds();
        switch (name) {
            case "Specjał Awanturnika" -> awanturnikEnd = now + 900;
            case "Wywar Topornika" -> topornikEnd = now + 300;
            case "Wsparcie Komandosa" -> komandosEnd = now + 150;
            case "Mikstura Knura" -> knurEnd = now + 300;
        }
    }

    public static long nowSeconds() {
        return Util.getMillis() / 1000;
    }

    private static long syncEnd(long currentEnd, String line) {
        long newEnd = nowSeconds() + parseTimeToSeconds(line);
        int rounding = line.matches(".*\\d+\\s*s.*") ? 1 : 60;
        return Math.abs(newEnd - currentEnd) > rounding ? newEnd : currentEnd;
    }

    public static int secondsLeft(long end) {
        return (int) Math.max(0, end - nowSeconds());
    }

    private static boolean isAbilityLine(String line) {
        return line.chars().anyMatch(c -> ABILITY_CHARS.contains((char) c));
    }

    private static boolean isArmorLine(String line) {
        return line.chars().anyMatch(c -> ARMOR_CHARS.contains((char) c));
    }

    private static List<Component> getNormalScoreboard() {
        List<Component> bodyText = new ArrayList<>();

        if (!bonus.equals("-") && SUPConfig.get().scoreboard.scoreboardNormal.bonus) {
            bodyText.add(Component.empty()
                    .append(Component.literal("Bonus: ").withStyle(ChatFormatting.GOLD))
                    .append(Component.literal(bonus).withStyle(ChatFormatting.YELLOW)));
        }
        if (SUPConfig.get().scoreboard.scoreboardNormal.balance) {
            bodyText.add(Component.empty()
                    .append(Component.literal("Portfel: ").withStyle(ChatFormatting.RED))
                    .append(Component.literal(sc).withStyle(ChatFormatting.YELLOW)));
        }
        if (SUPConfig.get().scoreboard.scoreboardNormal.points) {
            bodyText.add(Component.empty()
                    .append(Component.literal("Punkty: ").withStyle(ChatFormatting.RED))
                    .append(Component.literal(sp).withStyle(ChatFormatting.YELLOW)));
        }
        if (SUPConfig.get().scoreboard.scoreboardNormal.tokens) {
            bodyText.add(Component.empty()
                    .append(Component.literal("Tokeny: ").withStyle(ChatFormatting.RED))
                    .append(Component.literal(st).withStyle(ChatFormatting.YELLOW)));
        }
        if (SUPConfig.get().scoreboard.scoreboardNormal.bank) {
            bodyText.add(Component.empty()
                    .append(Component.literal("Bank: ").withStyle(ChatFormatting.AQUA))
                    .append(Component.literal(bank).withStyle(ChatFormatting.YELLOW)));
        }
        if (SUPConfig.get().scoreboard.scoreboardNormal.level) {
            bodyText.add(Component.empty()
                    .append(Component.literal("Poziom: ").withStyle(ChatFormatting.AQUA))
                    .append(Component.literal(level).withStyle(ChatFormatting.YELLOW)));
        }
        if (SUPConfig.get().scoreboard.scoreboardNormal.limit) {
            bodyText.add(Component.empty()
                    .append(Component.literal("Limit: ").withStyle(ChatFormatting.GREEN))
                    .append(Component.literal(limit).withStyle(ChatFormatting.YELLOW)));
        }
        if (SUPConfig.get().scoreboard.scoreboardNormal.reset) {
            bodyText.add(Component.empty()
                    .append(Component.literal("Reset: ").withStyle(ChatFormatting.GREEN))
                    .append(Component.literal(resetEnd == 0 ? "-" : Number.formatTime(secondsLeft(resetEnd))).withStyle(ChatFormatting.YELLOW)));
        }
        if (!abilities.isEmpty() && SUPConfig.get().scoreboard.scoreboardNormal.cooldowns) {
            bodyText.addAll(abilities);
        }

        return bodyText;
    }

    private static List<Component> getDungeonScoreboard() {
        List<Component> bodyText = new ArrayList<>();

        if (!bonus.equals("-") && SUPConfig.get().scoreboard.scoreboardDungeon.bonus) {
            bodyText.add(Component.empty()
                    .append(Component.literal("Bonus: ").withStyle(ChatFormatting.GOLD))
                    .append(Component.literal(bonus).withStyle(ChatFormatting.YELLOW)));
        }
        if (SUPConfig.get().scoreboard.scoreboardDungeon.balance) {
            bodyText.add(Component.empty()
                    .append(Component.literal("Portfel: ").withStyle(ChatFormatting.RED))
                    .append(Component.literal(sc).withStyle(ChatFormatting.YELLOW)));
        }
        if (SUPConfig.get().scoreboard.scoreboardDungeon.points) {
            bodyText.add(Component.empty()
                    .append(Component.literal("Punkty DNG: ").withStyle(ChatFormatting.RED))
                    .append(Component.literal(dngPoints).withStyle(ChatFormatting.YELLOW)));
        }
        if (SUPConfig.get().scoreboard.scoreboardDungeon.sessionTimer) {
            bodyText.add(Component.empty()
                    .append(Component.literal("Sesja: ").withStyle(ChatFormatting.AQUA))
                    .append(Component.literal(sessionTime).withStyle(ChatFormatting.YELLOW)));
        }
        if (SUPConfig.get().scoreboard.scoreboardDungeon.sessionTimer) {
            bodyText.add(Component.empty()
                    .append(Component.literal("Total: ").withStyle(ChatFormatting.AQUA))
                    .append(Component.literal(totalTime).withStyle(ChatFormatting.YELLOW)));
        }
        if (!armor.isEmpty() && SUPConfig.get().scoreboard.scoreboardDungeon.armor) {
            bodyText.addAll(armor);
        }
        if (!abilities.isEmpty() && SUPConfig.get().scoreboard.scoreboardDungeon.cooldowns) {
            bodyText.addAll(abilities);
        }
        if (secondsLeft(awanturnikEnd) > 0 && SUPConfig.get().scoreboard.scoreboardDungeon.potions) {
            bodyText.add(Component.empty()
                    .append(Component.literal("Awanturnik: ").withStyle(ChatFormatting.YELLOW))
                    .append(Component.literal(Number.formatTime(secondsLeft(awanturnikEnd))).withStyle(ChatFormatting.YELLOW)));
        }
        if (secondsLeft(topornikEnd) > 0 && SUPConfig.get().scoreboard.scoreboardDungeon.potions) {
            bodyText.add(Component.empty()
                    .append(Component.literal("Topornik: ").withStyle(ChatFormatting.GOLD))
                    .append(Component.literal(Number.formatTime(secondsLeft(topornikEnd))).withStyle(ChatFormatting.YELLOW)));
        }
        if (secondsLeft(komandosEnd) > 0 && SUPConfig.get().scoreboard.scoreboardDungeon.potions) {
            bodyText.add(Component.empty()
                    .append(Component.literal("Komandos: ").withStyle(ChatFormatting.GREEN))
                    .append(Component.literal(Number.formatTime(secondsLeft(komandosEnd))).withStyle(ChatFormatting.YELLOW)));
        }
        if (secondsLeft(knurEnd) > 0 && SUPConfig.get().scoreboard.scoreboardDungeon.potions) {
            bodyText.add(Component.empty()
                    .append(Component.literal("Knur: ").withStyle(ChatFormatting.LIGHT_PURPLE))
                    .append(Component.literal(Number.formatTime(secondsLeft(knurEnd))).withStyle(ChatFormatting.YELLOW)));
        }

        return bodyText;
    }

    private static List<Component> readSidebar(Minecraft mc) {
        if (mc.level == null) return List.of();

        net.minecraft.world.scores.Scoreboard scoreboard = mc.level.getScoreboard();
        Objective sidebar = scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
        if (sidebar == null) return List.of();

        List<PlayerScoreEntry> entries = new ArrayList<>(scoreboard.listPlayerScores(sidebar));
        entries.sort(Comparator
                .comparingInt(PlayerScoreEntry::value).reversed()
                .thenComparing(PlayerScoreEntry::owner));

        List<Component> lines = new ArrayList<>();

        for (PlayerScoreEntry entry : entries) {
            if (entry.isHidden()) continue;

            PlayerTeam team = scoreboard.getPlayersTeam(entry.owner());
            Component line = PlayerTeam.formatNameForTeam(team, entry.ownerName());

            if (line.getString().startsWith(" §a§5")) continue;

            lines.add(line);
        }

        return lines;
    }

    private static String parseDoubleField(String line, String regex, String suffix) {
        Matcher m = Pattern.compile(regex).matcher(line);
        if (m.find()) {
            try {
                String raw = m.group(m.groupCount() > 0 ? 1 : 0).trim().replace(",", ".").replace(" ", "");

                if (SUPConfig.get().scoreboard.shortenNumbers) {
                    return Number.format(Double.parseDouble(raw)) + suffix;
                } else {
                    return DOUBLE_FORMAT.format(Double.parseDouble(raw)) + suffix;
                }
            } catch (NumberFormatException ignored) {}
        }
        return "-";
    }

    private static String parseIntField(String line, String regex, String suffix) {
        Matcher m = Pattern.compile(regex).matcher(line);
        if (m.find()) {
            try {
                String raw = m.group(1).trim().replace(" ", "");
                if (SUPConfig.get().scoreboard.shortenNumbers) {
                    return Number.format(Integer.parseInt(raw)) + suffix;
                } else {
                    return INT_FORMAT.format(Integer.parseInt(raw)) + suffix;
                }
            } catch (NumberFormatException ignored) {}
        }
        return "-";
    }

    private static String parseLimit(String line) {
        Matcher m = Pattern.compile("([\\d, ]+/[\\d ]+)").matcher(line);
        if (!m.find()) return "-";

        String value = m.group(1).trim().replace(",", ".");
        if (SUPConfig.get().scoreboard.shortenNumbers) {
            value = value.replace(" ", "");
        }
        return value;
    }

    private static int parseTimeToSeconds(String line) {
        int total = 0;
        Matcher m = Pattern.compile("(\\d+)\\s*([gms])").matcher(line);
        while (m.find()) {
            int value = Integer.parseInt(m.group(1));
            switch (m.group(2)) {
                case "g" -> total += value * 3600;
                case "m" -> total += value * 60;
                case "s" -> total += value;
            }
        }
        return total;
    }
}