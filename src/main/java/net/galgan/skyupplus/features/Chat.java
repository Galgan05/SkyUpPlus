package net.galgan.skyupplus.features;

import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.galgan.skyupplus.config.SUPConfig;
import net.galgan.skyupplus.mixin.ChatComponentAccessor;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Chat {

    public static void register() {
        ClientReceiveMessageEvents.ALLOW_GAME.register((Component message, boolean overlay) -> {
            String msg = message.getString();

            if (SUPConfig.get().chatAndSound.disableAnnouncements && ANNOUNCEMENTS.contains(msg)) {
                return false;
            }

            if (SUPConfig.get().chatAndSound.disableCrouchingInfo && CROUCHING.contains(msg)) {
                return false;
            }

            if (SUPConfig.get().chatAndSound.disableAFKInfo && AFK.contains(msg)) {
                return false;
            }

            if (SUPConfig.get().chatAndSound.shortenAuctions) {
                if (AUCTIONS.contains(msg)) {
                    return false;
                }
                removeOldLines(message);
            }

            if(SUPConfig.get().chatAndSound.disableForeignElementium && msg.startsWith("SkyCase » ") && msg.contains("otworzył Elementium i wygrał")) {
                Minecraft mc = Minecraft.getInstance();
                LocalPlayer player = mc.player;

                if (player == null) {
                    return true;
                }

                return msg.startsWith("SkyCase » " + player.getName().getString());
            }

            return true;
        });
    }

    // --- AUCTIONS ---
    private static final Pattern AUCTION_START = Pattern.compile("^Aukcje » \\S+ wystawił .+");
    private static final Pattern BID = Pattern.compile("^Aukcje » (\\S+) zalicytował .+");
    private static final Pattern OWN_BID = Pattern.compile("^Aukcje » Zalicytowałeś .+");
    private static final Pattern REFUND = Pattern.compile("^Aukcje » .+ zostało zwrócone na Twoje konto\\.$");
    private static final Pattern TIME_LEFT = Pattern.compile("^Aukcje » Pozostało .+ do końca aukcji\\.$");
    private static final Pattern MINIMUM_RAISE = Pattern.compile("^Aukcje » Minimalne przebicie wzrosło do .+");
    private static final Pattern FORMATTING_CODE = Pattern.compile("§.");


    private static void removeOldLines(Component message) {
        String group = auctionGroup(plainText(message));
        if (group == null) {
            return;
        }

        ChatComponentAccessor chat = (ChatComponentAccessor) Minecraft.getInstance().gui.hud.getChat();
        List<GuiMessage> messages = chat.skyupplus$getAllMessages();
        List<Integer> toRemove = new ArrayList<>();

        for (int i = 0; i < messages.size(); i++) {
            String text = plainText(messages.get(i).content());

            if (AUCTION_START.matcher(text).matches()) {
                break;
            }
            if (group.equals(auctionGroup(text))) {
                toRemove.add(i);
            }
        }

        if (toRemove.isEmpty()) {
            return;
        }

        removeDisplayedLines(chat.skyupplus$getTrimmedMessages(), toRemove);

        for (int i = toRemove.size() - 1; i >= 0; i--) {
            messages.remove((int) toRemove.get(i));
        }
    }

    private static void removeDisplayedLines(List<GuiMessage.Line> lines, List<Integer> messageIndexes) {
        int lastIndex = messageIndexes.getLast();
        int messageIndex = -1;
        Iterator<GuiMessage.Line> iterator = lines.iterator();

        while (iterator.hasNext()) {
            GuiMessage.Line line = iterator.next();

            if (line.endOfEntry()) {
                messageIndex++;
                if (messageIndex > lastIndex) {
                    break;
                }
            }
            if (messageIndexes.contains(messageIndex)) {
                iterator.remove();
            }
        }
    }

    private static String auctionGroup(String text) {
        Matcher bid = BID.matcher(text);
        if (bid.matches()) {
            return "bid " + bid.group(1);
        }
        if (OWN_BID.matcher(text).matches()) {
            return "own bid";
        }
        if (REFUND.matcher(text).matches()) {
            return "refund";
        }
        if (TIME_LEFT.matcher(text).matches()) {
            return "time left";
        }
        if (MINIMUM_RAISE.matcher(text).matches()) {
            return "minimum raise";
        }
        return null;
    }

    private static String plainText(Component component) {
        return FORMATTING_CODE.matcher(component.getString()).replaceAll("");
    }

    private static final Set<String> AUCTIONS = Set.of(
            "Aby zalicytować wpisz /licytuj [kwota/max].",
            "Aby wyłączyć spam wpisz /a spam.",
            "Aby ukryć tą aukcję wpisz /a ukryj."
    );

    private static final Set<String> AFK = Set.of(
            "AFK » Jesteś teraz AFK!",
            "AFK » Nie jesteś już AFK!"
    );

    private static final Set<String> CROUCHING = Set.of(
            "Zegarek » Kucnij, by zebrać zegarek!",
            "Magazyn » Kucnij, aby zebrać magazyn!",
            "Piece » Musisz kucnąć, by podnieść piec.",
            "SkyUP » Kucnij, aby wydobyć ametyst!"
    );

    private static final Set<String> ANNOUNCEMENTS = Set.of(
            "                 +-----------------------+",
            "                                » SkyUP «",
            "                                       ",
            "                      Pomóż nam rozwijać serwer!",
            "              Doładuj Tokeny i wydaj je pod /token!",
            "                              skyup.pl/sklep",
            "           Macro, skrypty i cheaty są surowo zakazane",
            "                  i karane nawet usunięciem wyspy!",
            "             Tokeny mozesz wydac w TokenShopie pod",
            "                                   /token!",
            "                      Bądź na bieżąco i zdobywaj",
            "                       SkyPunkty na Discordzie!",
            "                                dc.skyup.pl",
            "                     Głosuj i zgarniaj SkyPunkty!",
            "                                  /glosuj",
            "                    Zbuduj ładną wyspę i zdobądź",
            "                    nagrody w Galerii architektów!",
            "                          skyup.pl/wiki/galeria",
            "              Rekrutacja na Helpera i Budowniczego!",
            "                               /rekrutacja",
            "                  Szczegółowy regulamin serwera?",
            "                                /regulamin",
            "                              Masz problem?",
            "                               /zgloszenia!",
            "                                  UWAGA!",
            "                  Kradzieże i oszustwa są zakazane!",
            "               Potrzebujesz informacji o komendach,",
            "                            bądź rozgrywce?",
            "                    Skorzystaj z komendy /pomoc",
            "                  Sprawdź panel gracza na stronie!",
            "                              skyup.pl/panel",
            "                    Nie wiesz jak coś wytworzyć?!",
            "                            Sprawdź /recipe!",
            "                     Szukasz informacji o grze?",
            "                           Sprawdź naszą wiki!",
            "                               skyup.pl/wiki",
            "              Sprawdź listę dozwolonych dodatków na",
            "                           skyup.pl/regulamin!",
            "                   Szczegółowy regulamin serwera:",
            "                            skyup.pl/regulamin",
            "                        Potrzebujesz pomocy?"
    );
}