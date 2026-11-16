package net.galgan.skyupplus.dungeons;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class MinibossData {

    private static final String MOD_ID = "skyupplus";

    private static final List<Miniboss> MINIBOSSES = List.of(
            miniboss("hydron.png", "Hydron", "Hydruś", "Hydroniuś", "Hydroninuś", "Hydroniniuś"),
            miniboss("czyken.png", "Czyken", "Chickenuś"),
            miniboss("boni_rotus.png", "Boni", "Bonek", "Rotuś"),
            miniboss("chemonizy.png", "Chemonizy", "Chemuś"),
            miniboss("nautenak.png", "Nautenak", "Akolita")
    );

    public record Miniboss(Identifier icon, List<String> names) {}

    private record NameEntry(String lowerCaseName, Miniboss miniboss) {}

    private static final List<NameEntry> NAMES = new ArrayList<>();

    static {
        for (Miniboss miniboss : MINIBOSSES) {
            for (String name : miniboss.names()) {
                NAMES.add(new NameEntry(name.toLowerCase(Locale.ROOT), miniboss));
            }
        }
    }

    private MinibossData() {}

    private static Miniboss miniboss(String iconFile, String... names) {
        Identifier icon = Identifier.fromNamespaceAndPath(MOD_ID, "textures/gui/miniboss/" + iconFile);
        return new Miniboss(icon, List.of(names));
    }

    public static Miniboss find(String mobName) {
        String lowerCaseMobName = mobName.toLowerCase(Locale.ROOT);

        for (NameEntry entry : NAMES) {
            if (lowerCaseMobName.contains(entry.lowerCaseName())) {
                return entry.miniboss();
            }
        }
        return null;
    }

    public static Identifier getIcon(String mobName) {
        Miniboss miniboss = find(mobName);
        if (miniboss == null) {
            return null;
        }
        return miniboss.icon();
    }
}