package com.example.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.blaze3d.platform.InputConstants;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public final class OrderHelperClient implements ClientModInitializer {
    static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    static final Path FOLDER_PATH = resolveDesktopFolder();
    static final Path CFG_PATH = FOLDER_PATH.resolve("config.json");
    static final Path REPORT_PATH = FOLDER_PATH.resolve("Tagesabrechnung.txt");
    static Config CFG = new Config();
    static final Bot BOT = new Bot();
    private KeyMapping menuKey;
    private KeyMapping toggleKey;
    private boolean prevP = false;
    private boolean prevU = false;

    static final Deque<PayTask> PAY_QUEUE = new ArrayDeque<>();
    static PayTask currentPayTask = null;
    static int payStepTimer = 0;
    static int payCooldownTicks = 0;
    static String payToastText = "";
    static int payToastTicks = 0;

    static final class PayTask {
        final Partner partner;
        final long amount;
        PayTask(Partner partner, long amount) {
            this.partner = partner;
            this.amount = amount;
        }
    }

    static Path resolveDesktopFolder() {
        Path home = Paths.get(System.getProperty("user.home"));
        Path oneDriveDesktop = home.resolve("OneDrive").resolve("Desktop");
        Path desktop = Files.isDirectory(oneDriveDesktop) ? oneDriveDesktop : home.resolve("Desktop");
        return desktop.resolve("OrderHelper_Payouts");
    }

    @Override
    public void onInitializeClient() {
        loadConfig();
        this.menuKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.orderhelper.menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_O, KeyMapping.Category.MISC
        ));
        this.toggleKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.orderhelper.toggle", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_P, KeyMapping.Category.MISC
        ));

        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) BOT.onChat(Minecraft.getInstance(), message.getString());
        });
        ClientReceiveMessageEvents.CHAT.register((message, signedMessage, sender, params, receptionTimestamp) -> {
            BOT.onChat(Minecraft.getInstance(), message.getString());
        });

        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("orderhelper", "hud"), (graphics, tickCounter) -> {
            BOT.renderHud(Minecraft.getInstance(), graphics);
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (this.menuKey.consumeClick()) {
                client.setScreen(new ConfigScreen(client.screen));
            }
            while (this.toggleKey.consumeClick()) {}

            if (payToastTicks > 0) payToastTicks--;
            if (payCooldownTicks > 0) payCooldownTicks--;

            if (currentPayTask == null && !PAY_QUEUE.isEmpty() && payCooldownTicks <= 0) {
                currentPayTask = PAY_QUEUE.pollFirst();
                payStepTimer = 18;
                payCooldownTicks = 70;
                payToastText = currentPayTask.partner.name + ": " + String.format(Locale.GERMANY, "$%,d", currentPayTask.amount);
                payToastTicks = 100;
                sendPartnerWebhook(currentPayTask.partner, currentPayTask.amount);
            }

            if (currentPayTask != null && client.player != null && client.player.connection != null) {
                if (payStepTimer == 18) {
                    client.player.connection.sendCommand("pay " + currentPayTask.partner.name + " " + currentPayTask.amount);
                    if (currentPayTask.amount < 250_000L) {
                        currentPayTask = null;
                    }
                } else if (payStepTimer <= 0) {
                    client.player.connection.sendCommand("pay " + currentPayTask.partner.name + " " + currentPayTask.amount + " confirm");
                    currentPayTask = null;
                }
                payStepTimer--;
            }

            if (client.getWindow() != null && !(client.screen instanceof ConfigScreen) && !(client.screen instanceof PayoutScreen) && !(client.screen instanceof PartnerEditScreen) && !(client.screen instanceof StatsScreen) && !(client.screen instanceof HistoryScreen) && !(client.screen instanceof ChatScreen)) {
                boolean downP = InputConstants.isKeyDown(client.getWindow(), GLFW.GLFW_KEY_P);
                boolean downU = InputConstants.isKeyDown(client.getWindow(), GLFW.GLFW_KEY_U);
                if (downP && !this.prevP) {
                    if (BOT.alarmTicks > 0) BOT.alarmTicks = 0;
                    else if (BOT.running || client.screen == null) BOT.toggle(client, true);
                }
                if (downU && !this.prevU) {
                    if (BOT.alarmTicks > 0) BOT.alarmTicks = 0;
                    if (BOT.running) BOT.toggle(client, true);
                }
                this.prevP = downP;
                this.prevU = downU;
            }
            BOT.tick(client);
        });
    }
    static void loadConfig() {
        try {
            if (Files.exists(CFG_PATH)) {
                Config loaded = GSON.fromJson(Files.readString(CFG_PATH), Config.class);
                if (loaded != null) {
                    if (loaded.partners == null) loaded.partners = new ArrayList<>();
                    if (loaded.history == null) loaded.history = new ArrayList<>();
                    if (loaded.dayStartMs <= 0L) loaded.dayStartMs = System.currentTimeMillis();
                    if (loaded.totalNetworkSpawners <= 0) loaded.totalNetworkSpawners = 356;
                    CFG = loaded;
                }
            } else {
                CFG.dayStartMs = System.currentTimeMillis();
                saveConfig();
            }
        } catch (Exception ignored) {}
    }

    static void saveConfig() {
        try {
            Files.createDirectories(FOLDER_PATH);
            Files.writeString(CFG_PATH, GSON.toJson(CFG));
        } catch (Exception ignored) {}
    }

    static void recordPayout(String player, long amount, String type) {
        if (amount <= 0L) return;
        String time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd.MM. HH:mm"));
        CFG.history.add(new PayoutEntry(time, player, amount, type));
        if (CFG.history.size() > 300) {
            CFG.history.remove(0);
        }
    }

    static int getPartnerSpawnerSum() {
        int sum = 0;
        for (Partner p : CFG.partners) {
            if (!p.pendingUntilReset) sum += Math.max(0, p.spawners);
        }
        return sum;
    }

    static int getEffectiveTotalSpawners() {
        return Math.max(CFG.totalNetworkSpawners, Math.max(1, getPartnerSpawnerSum()));
    }

    static double getPartnerClientShare(Partner p) {
        if (p.pendingUntilReset) return 0.0;
        int totalSp = getEffectiveTotalSpawners();
        double share = totalSp > 0 ? ((double) p.spawners / totalSp) : 0.0;
        return (CFG.dailyEarned * share) * (p.percent / 100.0);
    }

    static double getPartnerMgmtFeeGenerated(Partner p) {
        if (p.pendingUntilReset) return 0.0;
        int totalSp = getEffectiveTotalSpawners();
        double share = totalSp > 0 ? ((double) p.spawners / totalSp) : 0.0;
        double gross = CFG.dailyEarned * share;
        return Math.max(0.0, gross - (gross * (p.percent / 100.0)));
    }

    static double getSharedMgmtPool() {
        double pool = 0.0;
        for (Partner p : CFG.partners) {
            if (!p.pendingUntilReset && p.shareMgmtFee) {
                pool += getPartnerMgmtFeeGenerated(p);
            }
        }
        return pool;
    }

    static double getPartnerMgmtBonus(Partner target) {
        if (target.pendingUntilReset || !target.getsMgmtShare) return 0.0;
        double pool = getSharedMgmtPool();
        if (pool <= 0.0) return 0.0;

        if (target.mgmtSharePercent > 0.0) {
            return pool * (Math.min(100.0, target.mgmtSharePercent) / 100.0);
        }

        double explicitSum = 0.0;
        int unconfiguredCount = 0;
        for (Partner p : CFG.partners) {
            if (!p.pendingUntilReset && p.getsMgmtShare) {
                if (p.mgmtSharePercent > 0.0) explicitSum += p.mgmtSharePercent;
                else unconfiguredCount++;
            }
        }
        double remainingPct = Math.max(0.0, 100.0 - explicitSum);
        int totalParts = unconfiguredCount + 1;
        return unconfiguredCount > 0 ? pool * ((remainingPct / totalParts) / 100.0) : 0.0;
    }

    static double getPartnerTotalEntitlement(Partner p) {
        return getPartnerClientShare(p) + getPartnerMgmtBonus(p);
    }

    static boolean isPayBusy() {
        return payCooldownTicks > 0 || currentPayTask != null || !PAY_QUEUE.isEmpty();
    }

    static void queueAutoPay(Partner partner, long amount) {
        if (amount <= 0L) return;
        PAY_QUEUE.addLast(new PayTask(partner, amount));
    }

    static void payAllOpenPartners() {
        boolean added = false;
        for (Partner p : CFG.partners) {
            double totalEnt = getPartnerTotalEntitlement(p);
            long openPay = Math.round(Math.max(0.0, totalEnt - p.paidOut));
            if (openPay > 0L) {
                p.lastPaidAmount = openPay;
                p.paidOut += openPay;
                CFG.allTimeClientPaid += openPay;
                recordPayout(p.name, openPay, p.getsMgmtShare ? "Klient + Verw." : "Klient");
                PAY_QUEUE.addLast(new PayTask(p, openPay));
                added = true;
            }
        }
        if (added) {
            saveConfig();
        }
    }
    static void sendPartnerWebhook(Partner p, long amount) {
        if (p.webhookUrl == null || p.webhookUrl.isBlank()) return;
        final String url = p.webhookUrl.trim();
        final String time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd.MM.yyyy - HH:mm"));
        final String amountStr = String.format(Locale.GERMANY, "$%,d", amount);
        final String agreement = String.format(Locale.GERMANY, "%.0f%% Klient / %.0f%% Verwaltung", p.percent, (100.0 - p.percent));
        final String pingPart = (p.discordUserId != null && !p.discordUserId.isBlank())
            ? "\"content\":\"<@" + p.discordUserId.trim() + ">\","
            : "";

        new Thread(() -> {
            try {
                String json = "{" + pingPart + "\"embeds\":[{\"title\":\"Spawner-Auszahlung bestätigt\",\"color\":3066993,\"fields\":["
                    + "{\"name\":\"Klient\",\"value\":\"" + p.name.replace("\"", "") + "\",\"inline\":true},"
                    + "{\"name\":\"Ausgezahlter Betrag\",\"value\":\"**" + amountStr + "**\",\"inline\":true},"
                    + "{\"name\":\"Vereinbarung\",\"value\":\"" + agreement + "\",\"inline\":false},"
                    + "{\"name\":\"Zeitpunkt\",\"value\":\"" + time + " Uhr\",\"inline\":false}"
                    + "]}]}";
                java.net.http.HttpRequest req = java.net.http.HttpRequest.newBuilder()
                    .uri(java.net.URI.create(url))
                    .header("Content-Type", "application/json")
                    .POST(java.net.http.HttpRequest.BodyPublishers.ofString(json, java.nio.charset.StandardCharsets.UTF_8))
                    .build();
                java.net.http.HttpClient.newHttpClient().send(req, java.net.http.HttpResponse.BodyHandlers.discarding());
            } catch (Exception ignored) {}
        }, "OrderHelper-Discord").start();
    }

    static void exportAndResetDaily(String reason) {
        try {
            Files.createDirectories(FOLDER_PATH);
            String time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"));
            int totalSp = getEffectiveTotalSpawners();
            double dayMoney = CFG.dailyEarned;
            StringBuilder sb = new StringBuilder();
            sb.append("====================================================").append(System.lineSeparator());
            sb.append("[").append(time).append("] ").append(reason).append(System.lineSeparator());
            sb.append(String.format(Locale.GERMANY, "Gesamt-Einnahmen: $%,.2f | Gelieferte Items: %,d | Gesamt-Spawner: %,d", dayMoney, CFG.dailyItems, totalSp)).append(System.lineSeparator());

            double totalAllPayouts = 0.0;
            for (Partner p : CFG.partners) {
                if (p.pendingUntilReset) continue;
                double cPay = getPartnerClientShare(p);
                double bonus = getPartnerMgmtBonus(p);
                double totalEnt = cPay + bonus;
                totalAllPayouts += totalEnt;
                sb.append(String.format(Locale.GERMANY, " - %s (%d/%d Sp. | Klient %.0f%%): Klient = $%,.2f | Verw.-Bonus = $%,.2f | Gesamt = $%,.2f | Befehl: /pay %s %d",
                    p.name, p.spawners, totalSp, p.percent, cPay, bonus, totalEnt, p.name, Math.round(totalEnt))).append(System.lineSeparator());
            }
            double ownTotal = Math.max(0.0, dayMoney - totalAllPayouts);
            sb.append(String.format(Locale.GERMANY, "Summe Auszahlungen: $%,.2f | Dein Gesamt-Gewinn: $%,.2f", totalAllPayouts, ownTotal)).append(System.lineSeparator());
            sb.append("====================================================").append(System.lineSeparator()).append(System.lineSeparator());

            Files.writeString(REPORT_PATH, sb.toString(), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (Exception ignored) {}

        for (Partner p : CFG.partners) {
            p.paidOut = 0.0;
            p.lastPaidAmount = 0.0;
            p.pendingUntilReset = false;
        }
        CFG.dailyEarned = 0.0;
        CFG.dailyItems = 0;
        CFG.dayStartMs = System.currentTimeMillis();
        saveConfig();
    }

    static String plain(ItemStack stack) {
        StringBuilder b = new StringBuilder(stack.getHoverName().getString());
        ItemLore lore = stack.get(DataComponents.LORE);
        if (lore != null) {
            for (Component line : lore.lines()) b.append('\n').append(line.getString());
        }
        return b.toString().toLowerCase(Locale.ROOT);
    }

    static final class PayoutEntry {
        String timestamp;
        String player;
        long amount;
        String type;
        PayoutEntry(String timestamp, String player, long amount, String type) {
            this.timestamp = timestamp;
            this.player = player;
            this.amount = amount;
            this.type = type;
        }
    }

    static final class Partner {
        String name;
        int spawners;
        double percent;
        double paidOut = 0.0;
        double lastPaidAmount = 0.0;
        boolean shareMgmtFee = true;
        boolean getsMgmtShare = false;
        boolean pendingUntilReset = false;
        double mgmtSharePercent = 0.0;
        String discordUserId = "";
        String webhookUrl = "";
        Partner(String name, int spawners, double percent) {
            this.name = name;
            this.spawners = spawners;
            this.percent = percent;
        }
    }

    static final class Config {
        boolean spawnerMode = true;
        boolean playerMode = false;
        boolean emergencyStop = true;
        String player = "";
        String searchTerm = "bone";
        String itemId = "minecraft:bone";
        int spawnerPages = 15;
        int delayTicks = 6;
        int totalNetworkSpawners = 356;
        double dailyEarned = 0.0;
        int dailyItems = 0;
        long allTimeItems = 0L;
        double allTimeEarned = 0.0;
        double allTimeClientPaid = 0.0;
        double allTimeMgmtEarned = 0.0;
        long dayStartMs = System.currentTimeMillis();
        List<Partner> partners = new ArrayList<>();
        List<PayoutEntry> history = new ArrayList<>();
    }

    enum State {
        IDLE, OPEN_ORDER, FIND_ORDER, DELIVERY, CONFIRM, WAIT_RESULT,
        SPAWNER_OPEN, SPAWNER_DROP, SPAWNER_COLLECT, SPAWNER_SELL, SPAWNER_WAIT
    }
    static final class Bot {
        boolean running = false;
        State state = State.IDLE;
        int wait = 0;
        int noItemTicks = 0;
        int spawnerWaitTicks = 0;
        int spawnerDroppedPages = 0;
        int collectTicks = 0;
        boolean spawnerSold = false;
        Vec3 startPos = null;
        int alarmTicks = 0;
        String alarmReason = "";
        long sessionStartMs = 0L;
        int remainingSpawnerBones = -1;
        int deliveredItems = 0;
        double earnedMoney = 0.0;

        void toggle(Minecraft c, boolean closeGui) {
            this.running = !this.running;
            if (this.running) {
                this.alarmTicks = 0;
                this.spawnerDroppedPages = 0;
                this.collectTicks = 0;
                this.sessionStartMs = System.currentTimeMillis();
                this.remainingSpawnerBones = -1;
                this.deliveredItems = 0;
                this.earnedMoney = 0.0;
                if (c.player != null) {
                    this.startPos = c.player.position();
                }
                this.state = CFG.spawnerMode ? State.SPAWNER_OPEN : State.OPEN_ORDER;
                this.wait = 1;
                this.msg(c, "§aOrderHelper aktiviert!");
            } else {
                this.state = State.IDLE;
                if (closeGui && c.player != null) {
                    c.player.closeContainer();
                }
                saveConfig();
                this.msg(c, "§cOrderHelper gestoppt");
            }
        }

        void triggerAlarm(Minecraft c, String reason) {
            if (!this.running) return;
            this.running = false;
            this.state = State.IDLE;
            this.alarmTicks = 1200;
            this.alarmReason = reason;
            saveConfig();
            if (c.player != null) {
                c.player.closeContainer();
            }
        }

        void onChat(Minecraft c, String raw) {
            String lower = raw.toLowerCase(Locale.ROOT);
            if (this.running && CFG.emergencyStop && c.player != null) {
                String self = c.player.getName().getString().toLowerCase(Locale.ROOT);
                if (!self.isEmpty() && lower.contains(self)) {
                    this.triggerAlarm(c, "CHAT-TAG ERKANNT!");
                    return;
                }
            }
            if (!this.running) return;
            if (lower.contains("geliefert:")) {
                try {
                    String after = lower.substring(lower.indexOf("geliefert:") + 10).trim();
                    String numStr = after.split("[^0-9]")[0];
                    if (!numStr.isEmpty()) {
                        int count = Integer.parseInt(numStr);
                        this.deliveredItems += count;
                        CFG.dailyItems += count;
                        CFG.allTimeItems += count;
                    }
                } catch (Exception ignored) {}
            }
            if (lower.contains("auszahlung:") || lower.contains("verkauft für")) {
                String slice = lower.contains("auszahlung:")
                    ? lower.substring(lower.indexOf("auszahlung:") + 11)
                    : lower.substring(lower.indexOf("verkauft für") + 12);
                double gain = this.parseChatMoney(slice);
                if (gain > 0.0) {
                    this.earnedMoney += gain;
                    CFG.dailyEarned += gain;
                    CFG.allTimeEarned += gain;
                    int totalSp = getEffectiveTotalSpawners();
                    for (Partner p : CFG.partners) {
                        if (p.pendingUntilReset) continue;
                        double share = totalSp > 0 ? ((double) p.spawners / totalSp) : 0.0;
                        double gross = gain * share;
                        CFG.allTimeMgmtEarned += (gross - gross * (p.percent / 100.0));
                    }
                    saveConfig();
                }
            }
        }

        double parseChatMoney(String text) {
            String cleaned = text.replace(".", "").replace(",", ".");
            int i = 0;
            while (i < cleaned.length()) {
                if (Character.isDigit(cleaned.charAt(i))) {
                    int start = i;
                    boolean dot = false;
                    while (i < cleaned.length()) {
                        char ch = cleaned.charAt(i);
                        if (Character.isDigit(ch)) i++;
                        else if (ch == '.' && !dot) { dot = true; i++; }
                        else break;
                    }
                    try {
                        double val = Double.parseDouble(cleaned.substring(start, i));
                        while (i < cleaned.length() && cleaned.charAt(i) == ' ') i++;
                        if (i < cleaned.length()) {
                            char suf = cleaned.charAt(i);
                            if (suf == 'k') val *= 1_000.0;
                            else if (suf == 'm') val *= 1_000_000.0;
                            else if (suf == 'b') val *= 1_000_000_000.0;
                        }
                        return val;
                    } catch (Exception ignored) {}
                } else {
                    i++;
                }
            }
            return 0.0;
        }

        void msg(Minecraft c, String text) {
            if (c.player != null) {
                c.player.displayClientMessage(Component.literal(text), true);
            }
        }

        void tick(Minecraft c) {
            if (this.alarmTicks > 0) {
                this.alarmTicks--;
            }
            if (!this.running || c.player == null || c.gameMode == null) return;

            if (CFG.emergencyStop && this.startPos != null) {
                if (c.player.position().distanceToSqr(this.startPos) > 6.25) {
                    this.triggerAlarm(c, "TELEPORT / BEWEGUNG!");
                    return;
                }
            }

            if (this.wait-- > 0) return;

            if (!CFG.spawnerMode && !this.hasTarget(c)) {
                this.noItemTicks++;
                if (this.noItemTicks % 60 == 1) {
                    this.msg(c, "§eWarte auf Ziel-Items im Inventar...");
                }
                return;
            }
            this.noItemTicks = 0;

            AbstractContainerMenu menu = c.player.containerMenu;

            switch (this.state) {
                case OPEN_ORDER -> {
                    this.sendOrder(c);
                    this.state = State.FIND_ORDER;
                    this.pause(15);
                }
                case FIND_ORDER -> {
                    if (!this.isHandled(c)) {
                        this.state = State.OPEN_ORDER;
                        return;
                    }
                    int slot = this.findBestOrder(c, menu);
                    if (slot >= 0) {
                        this.click(c, menu, slot);
                        this.state = State.DELIVERY;
                        this.pause();
                    } else {
                        int next = this.findByText(c, menu, "nächste seite", "naechste seite", "next page");
                        if (next >= 0) {
                            this.click(c, menu, next);
                            this.pause(10);
                        } else {
                            this.state = State.OPEN_ORDER;
                            this.pause(15);
                        }
                    }
                }
                case DELIVERY -> {
                    if (!this.isHandled(c)) {
                        this.pause(10);
                        return;
                    }
                    int all = this.findByText(c, menu, "ganzes inventar liefern", "alles liefern");
                    if (all >= 0) {
                        this.click(c, menu, all);
                        this.state = State.CONFIRM;
                        this.pause();
                    } else {
                        this.state = State.FIND_ORDER;
                        this.pause(10);
                    }
                }
                case CONFIRM -> {
                    if (!this.isHandled(c)) {
                        this.state = State.OPEN_ORDER;
                        return;
                    }
                    int ok = this.findByText(c, menu, "bestätigen", "bestaetigen", "du lieferst:");
                    if (ok >= 0) {
                        this.click(c, menu, ok);
                        this.state = State.WAIT_RESULT;
                        this.pause();
                    } else {
                        this.state = State.DELIVERY;
                        this.pause();
                    }
                }
                case WAIT_RESULT -> {
                    if (!this.hasTarget(c)) {
                        if (CFG.spawnerMode) {
                            c.player.closeContainer();
                            if (this.spawnerSold) {
                                this.spawnerSold = false;
                                this.spawnerWaitTicks = 54000;
                                this.state = State.SPAWNER_WAIT;
                                this.pause(40);
                                return;
                            }
                            this.spawnerDroppedPages = 0;
                            this.state = State.SPAWNER_OPEN;
                            this.pause(15);
                        }
                        return;
                    }
                    if (this.isHandled(c) && this.findByText(c, menu, "bestätigen", "bestaetigen") >= 0) {
                        this.state = State.CONFIRM;
                    } else {
                        this.state = State.DELIVERY;
                    }
                    this.pause();
                }
                case SPAWNER_OPEN -> {
                    if (this.isHandled(c) && this.isSpawnerGui(c, menu)) {
                        this.updateSpawnerPageCount(c, menu);
                        this.state = this.spawnerHasArrows(c, menu) ? State.SPAWNER_SELL : State.SPAWNER_DROP;
                        this.pause();
                        return;
                    }
                    this.rightClickCrosshair(c);
                    this.pause(22);
                }
                case SPAWNER_DROP -> {
                    if (!this.isHandled(c) || !this.isSpawnerGui(c, menu)) {
                        this.state = State.SPAWNER_OPEN;
                        this.pause(8);
                        return;
                    }
                    this.updateSpawnerPageCount(c, menu);
                    if (this.spawnerHasArrows(c, menu)) {
                        this.state = State.SPAWNER_SELL;
                        this.pause();
                        return;
                    }
                    if (this.spawnerDroppedPages >= CFG.spawnerPages) {
                        c.player.closeContainer();
                        this.collectTicks = 0;
                        this.state = State.SPAWNER_COLLECT;
                        this.pause(15);
                        return;
                    }
                    int drop = this.findByText(c, menu, "ganze seite droppen", "ganze seite", "seite droppen", "drop");
                    if (drop >= 0) {
                        this.click(c, menu, drop);
                        this.spawnerDroppedPages++;
                        if (this.remainingSpawnerBones > 0) {
                            this.remainingSpawnerBones = Math.max(0, this.remainingSpawnerBones - 2304);
                        }
                        this.pause();
                    } else {
                        c.player.closeContainer();
                        this.collectTicks = 0;
                        this.state = State.SPAWNER_COLLECT;
                        this.pause(15);
                    }
                }
                case SPAWNER_COLLECT -> {
                    this.collectTicks++;
                    if (this.hasTarget(c) && this.collectTicks >= 3) {
                        this.state = State.OPEN_ORDER;
                        this.pause();
                        return;
                    }
                    if (this.collectTicks >= 12) {
                        if (this.hasTarget(c)) {
                            this.state = State.OPEN_ORDER;
                        } else {
                            this.spawnerDroppedPages = 0;
                            this.state = State.SPAWNER_OPEN;
                        }
                        this.pause();
                        return;
                    }
                    this.pause(8);
                }
                case SPAWNER_SELL -> {
                    if (!this.isHandled(c)) {
                        this.pause(10);
                        return;
                    }
                    int confirm = this.findByText(c, menu, "verkauf bestätigen", "verkauf bestaetigen", "bestätigen", "bestaetigen");
                    if (confirm >= 0) {
                        this.click(c, menu, confirm);
                        c.player.closeContainer();
                        this.spawnerDroppedPages = 0;
                        this.spawnerSold = true;
                        this.collectTicks = 0;
                        this.state = State.SPAWNER_COLLECT;
                        this.pause(20);
                        return;
                    }
                    int sell = this.findByText(c, menu, "alles verkaufen", "verkaufe alle items");
                    if (sell >= 0) {
                        this.click(c, menu, sell);
                        this.pause(10);
                    } else {
                        this.state = State.SPAWNER_OPEN;
                        this.pause(10);
                    }
                }
                case SPAWNER_WAIT -> {
                    if (this.spawnerWaitTicks > 0) {
                        this.spawnerWaitTicks--;
                        this.pause(0);
                    } else {
                        this.state = State.SPAWNER_OPEN;
                        this.pause();
                    }
                }
                default -> {}
            }
        }
        void pause() { this.wait = Math.max(3, CFG.delayTicks); }
        void pause(int ticks) { this.wait = ticks; }
        boolean isHandled(Minecraft c) { return c.screen instanceof AbstractContainerScreen<?>; }

        void rightClickCrosshair(Minecraft c) {
            if (c.player == null || c.gameMode == null) return;
            if (c.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
                c.gameMode.useItemOn(c.player, InteractionHand.MAIN_HAND, hit);
            }
        }

        void sendOrder(Minecraft c) {
            if (c.player == null || c.player.connection == null) return;
            String arg = (CFG.playerMode && !CFG.player.isBlank()) ? CFG.player.trim() : CFG.searchTerm.trim();
            String cmd = arg.isEmpty() ? "order" : "order " + arg;
            c.player.connection.sendCommand(cmd);
        }

        void click(Minecraft c, AbstractContainerMenu menu, int slot) {
            if (c.gameMode != null && c.player != null) {
                c.gameMode.handleInventoryMouseClick(menu.containerId, slot, 0, ClickType.PICKUP, c.player);
            }
        }

        int countTarget(Minecraft c) {
            Identifier id = Identifier.tryParse(CFG.itemId);
            if (id == null || c.player == null) return 0;
            int total = 0;
            for (int i = 0; i < c.player.getInventory().getContainerSize(); i++) {
                ItemStack s = c.player.getInventory().getItem(i);
                if (!s.isEmpty() && BuiltInRegistries.ITEM.getKey(s.getItem()).equals(id)) {
                    total += s.getCount();
                }
            }
            return total;
        }

        boolean hasTarget(Minecraft c) {
            return this.countTarget(c) > 0;
        }

        int findByText(Minecraft c, AbstractContainerMenu menu, String... needles) {
            for (Slot s : menu.slots) {
                if (s.container == c.player.getInventory()) continue;
                if (!s.getItem().isEmpty()) {
                    String x = plain(s.getItem());
                    for (String n : needles) {
                        if (x.contains(n)) return s.index;
                    }
                }
            }
            return -1;
        }

        boolean isSpawnerGui(Minecraft c, AbstractContainerMenu menu) {
            return this.isHandled(c) && menu.slots.size() > 36;
        }

        void updateSpawnerPageCount(Minecraft c, AbstractContainerMenu menu) {
            for (Slot s : menu.slots) {
                if (s.container == c.player.getInventory() || s.getItem().isEmpty()) continue;
                String x = plain(s.getItem());
                if (x.contains("knochen:")) {
                    try {
                        String after = x.substring(x.indexOf("knochen:") + 8).trim();
                        String numStr = after.split("\n")[0].replace(",", "").replace(".", "").replaceAll("[^0-9]", "");
                        if (!numStr.isEmpty()) {
                            this.remainingSpawnerBones = Integer.parseInt(numStr);
                            return;
                        }
                    } catch (Exception ignored) {}
                }
            }
        }

        boolean spawnerHasArrows(Minecraft c, AbstractContainerMenu menu) {
            for (int i = 0; i < 45 && i < menu.slots.size(); i++) {
                Slot s = menu.slots.get(i);
                if (s.container != c.player.getInventory() && !s.getItem().isEmpty() && s.getItem().is(Items.ARROW)) return true;
            }
            return false;
        }

        int findBestOrder(Minecraft c, AbstractContainerMenu menu) {
            Identifier id = Identifier.tryParse(CFG.itemId);
            if (id == null) return -1;
            int best = -1;
            double bestPrice = -1.0;
            for (Slot s : menu.slots) {
                if (s.container == c.player.getInventory()) continue;
                ItemStack st = s.getItem();
                if (!st.isEmpty()) {
                    String x = plain(st);
                    if (BuiltInRegistries.ITEM.getKey(st.getItem()).equals(id)) {
                        double p = this.parsePrice(x);
                        if (p > bestPrice) {
                            bestPrice = p;
                            best = s.index;
                        }
                    }
                }
            }
            return best;
        }
        double parsePrice(String x) {
            double best = 0.0;
            for (String line : x.split("\n")) {
                if (line.contains("ausgezahlt") || line.contains("geliefert") || line.contains("menge") || line.contains("anzahl") || line.contains("übrig") || line.contains("fortschritt")) continue;
                boolean isUnitPrice = line.contains("preis pro stück") || line.contains("preis pro stueck") || line.contains("preis pro");
                if (!isUnitPrice && line.contains("/")) continue;
                if (!isUnitPrice && !line.contains("$") && !line.contains("€") && !line.contains("preis") && !line.contains("geld")) continue;

                String cleaned = line.replace(".", "").replace(",", ".");
                int i = 0;
                while (i < cleaned.length()) {
                    if (Character.isDigit(cleaned.charAt(i))) {
                        int start = i;
                        boolean dot = false;
                        while (i < cleaned.length()) {
                            char ch = cleaned.charAt(i);
                            if (Character.isDigit(ch)) i++;
                            else if (ch == '.' && !dot) { dot = true; i++; }
                            else break;
                        }
                        try {
                            double val = Double.parseDouble(cleaned.substring(start, i));
                            while (i < cleaned.length() && cleaned.charAt(i) == ' ') i++;
                            if (i < cleaned.length()) {
                                char suf = cleaned.charAt(i);
                                if (suf == 'k') val *= 1_000.0;
                                else if (suf == 'm') val *= 1_000_000.0;
                                else if (suf == 'b') val *= 1_000_000_000.0;
                            }
                            if (isUnitPrice) return val;
                            best = Math.max(best, val);
                        } catch (Exception ignored) {}
                    } else {
                        i++;
                    }
                }
            }
            return best;
        }

        void renderHud(Minecraft c, GuiGraphics g) {
            if (c.font == null) return;
            int w = g.guiWidth();
            int h = g.guiHeight();

            if (this.alarmTicks > 0) {
                boolean isRed = ((this.alarmTicks / 4) % 2) == 0;
                int bg = isRed ? 0x66FF0000 : 0x660044FF;
                int bar = isRed ? 0xDD0044FF : 0xDDFF0000;
                g.fill(0, 0, w, h, bg);

                double angle = (1200 - this.alarmTicks) * 0.25;
                int cx = w / 2;
                int cy = h / 2;
                int rx = (int) (Math.cos(angle) * (w * 0.35));
                int ry = (int) (Math.sin(angle) * (h * 0.35));
                g.fill(cx + rx - 45, cy + ry - 12, cx + rx + 45, cy + ry + 12, bar);
                g.fill(cx - rx - 45, cy - ry - 12, cx - rx + 45, cy - ry + 12, bar);

                int sec = (this.alarmTicks + 19) / 20;
                g.drawCenteredString(c.font, "§l" + this.alarmReason, cx, cy - 12, 0xFFFFFFFF);
                g.drawCenteredString(c.font, "§eNot-Aus aktiv (" + sec + "s) - Drücke P oder U zum Beenden", cx, cy + 4, 0xFFFFFF55);
            }

            if (payToastTicks > 0) {
                int tw = 195;
                int tx1 = w - tw - 6;
                int tx2 = w - 6;
                int ty1 = this.running ? 76 : 6;
                int ty2 = ty1 + 30;
                g.fill(tx1, ty1, tx2, ty2, 0xCC0D2B14);
                g.fill(tx1, ty1, tx1 + 3, ty2, 0xFF33FF66);
                g.drawString(c.font, "§a§l✔ Auszahlung gesendet!", tx1 + 8, ty1 + 5, 0xFFFFFFFF);
                g.drawString(c.font, "§f" + payToastText, tx1 + 8, ty1 + 17, 0xFFFFFFFF);
            }

            if (!this.running) return;
            long elapsedSec = Math.max(1L, (System.currentTimeMillis() - this.sessionStartMs) / 1000L);
            int invItems = this.countTarget(c);
            int spawnerBones = Math.max(0, this.remainingSpawnerBones);
            int totalRemainingItems = spawnerBones + invItems;

            String eta = "berechne...";
            if (this.state == State.SPAWNER_WAIT && invItems == 0) {
                eta = "0m 0s (Fertig!)";
            } else if (this.remainingSpawnerBones >= 0 && this.deliveredItems > 0) {
                double secPerItem = (double) elapsedSec / this.deliveredItems;
                long remSec = Math.round(totalRemainingItems * secPerItem);
                String remStr = String.format(java.util.Locale.GERMANY, "%,d", totalRemainingItems);
                eta = "~" + (remSec / 60) + "m " + (remSec % 60) + "s (" + remStr + " übrig)";
            } else if (this.remainingSpawnerBones >= 0) {
                String remStr = String.format(java.util.Locale.GERMANY, "%,d", totalRemainingItems);
                eta = remStr + " Knochen übrig";
            }

            String moneyStr = String.format(java.util.Locale.GERMANY, "$%,.0f", this.earnedMoney);
            int boxW = 225;
            int x1 = w - boxW - 6;
            int x2 = w - 6;
            g.fill(x1, 6, x2, 68, 0x99000000);
            g.drawString(c.font, "§a§lOrderHelper: AN", x1 + 5, 10, 0xFFFFFFFF);
            g.drawString(c.font, "§7Status: §f" + this.state.name() + " (" + this.spawnerDroppedPages + "/" + CFG.spawnerPages + ")", x1 + 5, 22, 0xFFFFFFFF);
            g.drawString(c.font, "§7Restzeit: §e" + eta, x1 + 5, 34, 0xFFFFFFFF);
            g.drawString(c.font, "§7Abgegeben: §b" + String.format(java.util.Locale.GERMANY, "%,d", this.deliveredItems) + " Items", x1 + 5, 46, 0xFFFFFFFF);
            g.drawString(c.font, "§7Verdient: §a" + moneyStr + " §8(" + (elapsedSec / 60) + "m)", x1 + 5, 58, 0xFFFFFFFF);
        }
    }
}
