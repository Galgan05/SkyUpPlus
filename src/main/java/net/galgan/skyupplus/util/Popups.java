package net.galgan.skyupplus.util;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.galgan.skyupplus.config.SUPData;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

public class Popups {

    private static final String MOD_ID = "skyupplus";
    private static final String MODRINTH_ID = "8p0vsRb1";
    private static final String CONTACT = "https://github.com/Galgan05/SkyUpPlus";
    private static final String RULES_URL = "https://skyup.pl/regulamin";

    private static String currentVersion;
    private static volatile String latestVersion;
    private static volatile String latestVersionUrl;

    private static boolean updatePopupShown = false;

    public static void register() {
        currentVersion = FabricLoader.getInstance()
                .getModContainer(MOD_ID)
                .get()
                .getMetadata()
                .getVersion()
                .getFriendlyString();

        Thread thread = new Thread(Popups::checkForUpdate, "SkyUP+ Update Checker");
        thread.setDaemon(true);
        thread.start();

        ClientTickEvents.END_CLIENT_TICK.register(Popups::onTick);
    }

    private static void onTick(Minecraft mc) {
        Screen titleScreen = mc.gui.screen();
        if (!(titleScreen instanceof TitleScreen)) {
            return;
        }

        // The disclaimer always goes first, the update popup only after it's accepted
        if (!SUPData.get().hasAcknowledgedRules) {
            mc.gui.setScreen(new DisclaimerScreen(titleScreen));
        } else if (latestVersion != null && !updatePopupShown) {
            updatePopupShown = true;
            mc.gui.setScreen(createUpdatePopup(mc, titleScreen));
        }
    }

    // --- RULES---

    private static void acceptDisclaimer() {
        SUPData.get().hasAcknowledgedRules = true;
        SUPData.save();
    }

    private static class DisclaimerScreen extends Screen {

        private static final Component MESSAGE = Component.literal("Niniejsza modyfikacja jest nieoficjalnym projektem stworzonym przez niezależnego dewelopera dla społeczności serwera SkyUP.pl. Nie jest ona powiązana, autoryzowana, wspierana ani zatwierdzona przez administratorów SkyUP.pl. Korzystanie z funkcji modyfikacji dozwolone jest wyłącznie zgodnie z aktualnym regulaminem SkyUP.pl: skyup.pl/regulamin.");

        private final Screen parent;

        public DisclaimerScreen(Screen parent) {
            super(Component.literal("UWAGA!").withStyle(ChatFormatting.RED));
            this.parent = parent;
        }

        @Override
        protected void init() {
            int centerX = this.width / 2;
            int buttonWidth = 200;
            int buttonHeight = 20;
            int buttonSpacing = 4;

            StringWidget titleText = new StringWidget(this.title, this.font);
            MultiLineTextWidget messageText = new MultiLineTextWidget(MESSAGE, this.font)
                    .setMaxWidth(300)
                    .setCentered(true);

            // Center everything vertically on the screen
            int totalHeight = titleText.getHeight() + 10
                    + messageText.getHeight() + 20
                    + 3 * buttonHeight + 2 * buttonSpacing;
            int y = (this.height - totalHeight) / 2;

            titleText.setPosition(centerX - titleText.getWidth() / 2, y);
            y += titleText.getHeight() + 10;

            messageText.setPosition(centerX - messageText.getWidth() / 2, y);
            y += messageText.getHeight() + 20;

            Button acceptButton = Button.builder(Component.literal("Akceptuję").withStyle(ChatFormatting.GREEN), button -> onAccept())
                    .bounds(centerX - buttonWidth / 2, y, buttonWidth, buttonHeight)
                    .build();
            y += buttonHeight + buttonSpacing;

            Button rulesButton = Button.builder(Component.literal("Regulamin serwera").withStyle(ChatFormatting.AQUA), button -> openInBrowser(RULES_URL))
                    .bounds(centerX - buttonWidth / 2, y, buttonWidth, buttonHeight)
                    .build();
            y += buttonHeight + buttonSpacing;

            Button quitButton = Button.builder(Component.literal("Wyjdź z gry").withStyle(ChatFormatting.RED), button -> this.minecraft.stop())
                    .bounds(centerX - buttonWidth / 2, y, buttonWidth, buttonHeight)
                    .build();

            addRenderableWidget(titleText);
            addRenderableWidget(messageText);
            addRenderableWidget(acceptButton);
            addRenderableWidget(rulesButton);
            addRenderableWidget(quitButton);
        }

        private void onAccept() {
            acceptDisclaimer();
            this.minecraft.gui.setScreen(parent);
        }

        // The player has to pick one of the buttons
        @Override
        public boolean shouldCloseOnEsc() {
            return false;
        }
    }

    // --- UPDATE ---

    private static void checkForUpdate() {
        try {
            String loaders = URLEncoder.encode("[\"fabric\"]", StandardCharsets.UTF_8);
            String url = "https://api.modrinth.com/v2/project/" + MODRINTH_ID + "/version?loaders=" + loaders;

            HttpClient client = HttpClient.newHttpClient();
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header("User-Agent", MOD_ID + "/" + currentVersion + " (" + CONTACT + ")")
                    .timeout(Duration.ofSeconds(10))
                    .build();

            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                return;
            }

            JsonArray versions = JsonParser.parseString(response.body()).getAsJsonArray();
            if (versions.isEmpty()) {
                return;
            }

            JsonObject newest = versions.get(0).getAsJsonObject();
            String newestVersion = newest.get("version_number").getAsString();

            if (isNewer(newestVersion, currentVersion)) {
                latestVersionUrl = "https://modrinth.com/mod/" + MODRINTH_ID + "/version/" + newest.get("id").getAsString();
                latestVersion = newestVersion;
            }
        } catch (Exception e) {}
    }

    private static ConfirmScreen createUpdatePopup(Minecraft mc, Screen titleScreen) {
        return new ConfirmScreen(
                openPage -> {
                    if (openPage) {
                        openInBrowser(latestVersionUrl);
                    }
                    mc.gui.setScreen(titleScreen);
                },
                Component.literal("Dostępna jest nowa wersja SkyUP+").withStyle(ChatFormatting.AQUA),
                Component.literal("Najnowsza wersja to " + latestVersion + " (posiadasz wersję " + currentVersion + ")"),
                Component.literal("Pobierz z Modrinth").withStyle(ChatFormatting.GREEN),
                Component.literal("Później").withStyle(ChatFormatting.RED)
        );
    }

    private static boolean isNewer(String remote, String local) {
        int[] remoteNumbers = getNumbers(remote);
        int[] localNumbers = getNumbers(local);

        for (int i = 0; i < remoteNumbers.length && i < localNumbers.length; i++) {
            if (remoteNumbers[i] > localNumbers[i]) {
                return true;
            }
            if (remoteNumbers[i] < localNumbers[i]) {
                return false;
            }
        }

        return remoteNumbers.length > localNumbers.length;
    }

    private static int[] getNumbers(String version) {
        String onlyNumbers = version.replaceAll("[^0-9]+", " ").trim();
        if (onlyNumbers.isEmpty()) {
            return new int[0];
        }

        String[] parts = onlyNumbers.split(" ");
        int[] numbers = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            numbers[i] = Integer.parseInt(parts[i]);
        }
        return numbers;
    }

    // --- SHARED ---

    private static void openInBrowser(String url) {
        String os = System.getProperty("os.name").toLowerCase();

        try {
            if (os.contains("win")) {
                new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", url).start();
            } else if (os.contains("mac")) {
                new ProcessBuilder("open", url).start();
            } else {
                new ProcessBuilder("xdg-open", url).start();
            }
        } catch (Exception e) {}
    }
}
