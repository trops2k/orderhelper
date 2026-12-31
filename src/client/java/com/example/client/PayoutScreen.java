package com.example.client;

import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class PayoutScreen extends Screen {
    private final Screen parent;
    private EditBox totalSpawnerBox;
    private EditBox nameBox;
    private EditBox spawnerBox;
    private EditBox percentBox;
    private int scrollOffset = 0;
    private boolean lastCooldownActive = false;

    public PayoutScreen(Screen parent) {
        super(Component.literal("Spawner-Verwaltung & Auszahlung"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        this.clearWidgets();
        int cx = this.width / 2;

        this.totalSpawnerBox = new EditBox(this.font, cx - 75, 22, 70, 18, Component.literal("Gesamt"));
        this.totalSpawnerBox.setMaxLength(6);
        this.totalSpawnerBox.setValue(String.valueOf(OrderHelperClient.CFG.totalNetworkSpawners));
        this.totalSpawnerBox.setHint(Component.literal("Gesamt-Sp."));
        this.addRenderableWidget(this.totalSpawnerBox);

        this.addRenderableWidget(Button.builder(Component.literal("Gesamt speichern"), btn -> {
            try {
                OrderHelperClient.CFG.totalNetworkSpawners = Math.max(1, Integer.parseInt(this.totalSpawnerBox.getValue().trim()));
                OrderHelperClient.saveConfig();
                this.init();
            } catch (NumberFormatException ignored) {}
        }).bounds(cx, 21, 115, 20).build());

        this.nameBox = new EditBox(this.font, cx - 220, 45, 145, 18, Component.literal("Name"));
        this.nameBox.setMaxLength(24);
        this.nameBox.setHint(Component.literal("Spielername"));
        this.addRenderableWidget(this.nameBox);

        this.spawnerBox = new EditBox(this.font, cx - 70, 45, 75, 18, Component.literal("Spawner"));
        this.spawnerBox.setMaxLength(6);
        this.spawnerBox.setHint(Component.literal("Spawner"));
        this.addRenderableWidget(this.spawnerBox);

        this.percentBox = new EditBox(this.font, cx + 10, 45, 75, 18, Component.literal("Klient %"));
        this.percentBox.setMaxLength(5);
        this.percentBox.setHint(Component.literal("Klient %"));
        this.addRenderableWidget(this.percentBox);

        this.addRenderableWidget(Button.builder(Component.literal("+ Hinzufügen"), btn -> {
            String name = this.nameBox.getValue().trim();
            if (!name.isEmpty()) {
                try {
                    int spawners = Math.max(0, Integer.parseInt(this.spawnerBox.getValue().trim()));
                    double pct = Math.max(0.0, Math.min(100.0, Double.parseDouble(this.percentBox.getValue().trim().replace(",", "."))));
                    OrderHelperClient.Partner np = new OrderHelperClient.Partner(name, spawners, pct);
                    np.pendingUntilReset = (OrderHelperClient.CFG.dailyEarned > 0.0);
                    OrderHelperClient.CFG.partners.add(np);
                    OrderHelperClient.saveConfig();
                    this.init();
                } catch (NumberFormatException ignored) {}
            }
        }).bounds(cx + 90, 44, 130, 20).build());
        boolean onCooldown = OrderHelperClient.isPayBusy();
        this.lastCooldownActive = onCooldown;

        int listY = 85;
        int maxVisible = Math.max(1, (this.height - 150) / 28);
        int start = Math.min(this.scrollOffset, Math.max(0, OrderHelperClient.CFG.partners.size() - 1));
        int end = Math.min(OrderHelperClient.CFG.partners.size(), start + maxVisible);

        for (int i = start; i < end; i++) {
            final int idx = i;
            OrderHelperClient.Partner p = OrderHelperClient.CFG.partners.get(idx);
            double totalEntitlement = OrderHelperClient.getPartnerTotalEntitlement(p);
            double openPay = Math.max(0.0, totalEntitlement - p.paidOut);
            long roundedPay = Math.round(openPay);

            String btnLabel = p.pendingUntilReset ? "Wartet" : (onCooldown ? "Warte..." : (roundedPay > 0 ? "Auszahlen" : "Bezahlt"));
            Button payBtn = Button.builder(Component.literal(btnLabel), btn -> {
                if (!p.pendingUntilReset && roundedPay > 0 && !OrderHelperClient.isPayBusy()) {
                    p.lastPaidAmount = roundedPay;
                    p.paidOut += roundedPay;
                    OrderHelperClient.CFG.allTimeClientPaid += roundedPay;
                    OrderHelperClient.recordPayout(p.name, roundedPay, p.getsMgmtShare ? "Klient + Verw." : "Klient");
                    OrderHelperClient.saveConfig();
                    OrderHelperClient.queueAutoPay(p, roundedPay);
                    this.init();
                }
            }).bounds(cx + 80, listY + 2, 56, 20).build();
            payBtn.active = (!p.pendingUntilReset && roundedPay > 0 && !onCooldown);
            this.addRenderableWidget(payBtn);

            Button undoBtn = Button.builder(Component.literal("↶"), btn -> {
                if (p.paidOut > 0.0) {
                    double revert = p.lastPaidAmount > 0.0 ? Math.min(p.paidOut, p.lastPaidAmount) : p.paidOut;
                    p.paidOut = Math.max(0.0, p.paidOut - revert);
                    OrderHelperClient.CFG.allTimeClientPaid = Math.max(0.0, OrderHelperClient.CFG.allTimeClientPaid - revert);
                    p.lastPaidAmount = 0.0;
                    OrderHelperClient.saveConfig();
                    this.init();
                }
            }).bounds(cx + 139, listY + 2, 22, 20).build();
            undoBtn.active = (p.paidOut > 0.0);
            this.addRenderableWidget(undoBtn);

            this.addRenderableWidget(Button.builder(Component.literal("Edit"), btn -> {
                if (this.minecraft != null) {
                    this.minecraft.setScreen(new PartnerEditScreen(this, p));
                }
            }).bounds(cx + 164, listY + 2, 30, 20).build());

            this.addRenderableWidget(Button.builder(Component.literal("X"), btn -> {
                if (idx >= 0 && idx < OrderHelperClient.CFG.partners.size()) {
                    OrderHelperClient.CFG.partners.remove(idx);
                    OrderHelperClient.saveConfig();
                    this.init();
                }
            }).bounds(cx + 196, listY + 2, 24, 20).build());

            listY += 28;
        }
        int bottomY = this.height - 28;
        boolean hasScroll = OrderHelperClient.CFG.partners.size() > maxVisible;
        if (hasScroll) {
            this.addRenderableWidget(Button.builder(Component.literal("<- Zurück"), btn -> {
                if (this.minecraft != null) this.minecraft.setScreen(this.parent);
            }).bounds(cx - 220, bottomY, 62, 20).build());

            this.addRenderableWidget(Button.builder(Component.literal("Stats"), btn -> {
                if (this.minecraft != null) this.minecraft.setScreen(new StatsScreen(this));
            }).bounds(cx - 155, bottomY, 44, 20).build());

            this.addRenderableWidget(Button.builder(Component.literal("Historie"), btn -> {
                if (this.minecraft != null) this.minecraft.setScreen(new HistoryScreen(this));
            }).bounds(cx - 108, bottomY, 52, 20).build());

            this.addRenderableWidget(Button.builder(Component.literal("Abrechnen"), btn -> {
                OrderHelperClient.exportAndResetDaily("Manuelle Abrechnung");
                this.init();
            }).bounds(cx - 53, bottomY, 72, 20).build());

            Button payAllBtn = Button.builder(Component.literal(onCooldown ? "Zahlt..." : "Alle auszahlen"), btn -> {
                if (!OrderHelperClient.isPayBusy()) {
                    OrderHelperClient.payAllOpenPartners();
                    this.init();
                }
            }).bounds(cx + 22, bottomY, 122, 20).build();
            payAllBtn.active = !onCooldown;
            this.addRenderableWidget(payAllBtn);

            this.addRenderableWidget(Button.builder(Component.literal("▲"), btn -> {
                if (this.scrollOffset > 0) { this.scrollOffset--; this.init(); }
            }).bounds(cx + 148, bottomY, 34, 20).build());

            this.addRenderableWidget(Button.builder(Component.literal("▼"), btn -> {
                if (this.scrollOffset + maxVisible < OrderHelperClient.CFG.partners.size()) { this.scrollOffset++; this.init(); }
            }).bounds(cx + 186, bottomY, 34, 20).build());
        } else {
            this.addRenderableWidget(Button.builder(Component.literal("<- Zurück"), btn -> {
                if (this.minecraft != null) this.minecraft.setScreen(this.parent);
            }).bounds(cx - 220, bottomY, 64, 20).build());

            this.addRenderableWidget(Button.builder(Component.literal("Stats"), btn -> {
                if (this.minecraft != null) this.minecraft.setScreen(new StatsScreen(this));
            }).bounds(cx - 152, bottomY, 52, 20).build());

            this.addRenderableWidget(Button.builder(Component.literal("Historie"), btn -> {
                if (this.minecraft != null) this.minecraft.setScreen(new HistoryScreen(this));
            }).bounds(cx - 96, bottomY, 60, 20).build());

            this.addRenderableWidget(Button.builder(Component.literal("Abrechnen"), btn -> {
                OrderHelperClient.exportAndResetDaily("Manuelle Abrechnung");
                this.init();
            }).bounds(cx - 32, bottomY, 92, 20).build());

            Button payAllBtn = Button.builder(Component.literal(onCooldown ? "Zahlt aus..." : "Alle auszahlen"), btn -> {
                if (!OrderHelperClient.isPayBusy()) {
                    OrderHelperClient.payAllOpenPartners();
                    this.init();
                }
            }).bounds(cx + 64, bottomY, 156, 20).build();
            payAllBtn.active = !onCooldown;
            this.addRenderableWidget(payAllBtn);
        }
    }

    @Override
    public void tick() {
        super.tick();
        boolean nowBusy = OrderHelperClient.isPayBusy();
        if (nowBusy != this.lastCooldownActive) {
            this.init();
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        int cx = this.width / 2;
        g.drawCenteredString(this.font, this.title, cx, 7, 0xFFFFFFFF);
        g.drawString(this.font, "Gesamt-Spawner:", cx - 220, 27, 0xFFCCCCCC);

        int totalSpawners = OrderHelperClient.getEffectiveTotalSpawners();
        int partnerSum = OrderHelperClient.getPartnerSpawnerSum();
        int ownSpawners = Math.max(0, totalSpawners - partnerSum);
        double dayMoney = OrderHelperClient.CFG.dailyEarned;

        long elapsedMs = Math.max(0L, System.currentTimeMillis() - OrderHelperClient.CFG.dayStartMs);
        long elH = elapsedMs / 3_600_000L;
        long elM = (elapsedMs % 3_600_000L) / 60_000L;

        String info = String.format(Locale.GERMANY, "Kasse: $%,.0f | Eigene Sp.: %d/%d | Seit Reset: %dh %dm", dayMoney, ownSpawners, totalSpawners, elH, elM);
        g.drawCenteredString(this.font, info, cx, 68, 0xFFFFFF55);

        double totalPayoutAll = 0.0;
        double totalOpenPayouts = 0.0;
        double totalPaidPayouts = 0.0;
        double totalMgmtGenerated = 0.0;

        for (OrderHelperClient.Partner p : OrderHelperClient.CFG.partners) {
            double ent = OrderHelperClient.getPartnerTotalEntitlement(p);
            totalPayoutAll += ent;
            totalOpenPayouts += Math.max(0.0, ent - p.paidOut);
            totalPaidPayouts += p.paidOut;
            totalMgmtGenerated += OrderHelperClient.getPartnerMgmtFeeGenerated(p);
        }

        int listY = 85;
        int maxVisible = Math.max(1, (this.height - 150) / 28);
        int start = Math.min(this.scrollOffset, Math.max(0, OrderHelperClient.CFG.partners.size() - 1));
        int end = Math.min(OrderHelperClient.CFG.partners.size(), start + maxVisible);

        for (int i = start; i < end; i++) {
            OrderHelperClient.Partner p = OrderHelperClient.CFG.partners.get(i);
            double cPay = OrderHelperClient.getPartnerClientShare(p);
            double mgmtBonus = OrderHelperClient.getPartnerMgmtBonus(p);
            double totalEnt = cPay + mgmtBonus;
            double openPay = Math.max(0.0, totalEnt - p.paidOut);
            double mgmtFee = OrderHelperClient.getPartnerMgmtFeeGenerated(p);
            double mgmtPct = 100.0 - p.percent;

            String dcTag = (p.webhookUrl != null && !p.webhookUrl.isBlank()) ? " §9[DC]" : "";
            String roleTag = p.pendingUntilReset
                ? " §6[Ab Reset]"
                : (p.getsMgmtShare ? " §b[Verw]" : ((!p.shareMgmtFee && p.percent < 100.0) ? " §e[Nur Ich]" : ""));

            String top = String.format(Locale.GERMANY, "§f§l%s%s%s §7(%d/%d Sp. | %.0f%%/%.0f%%)", p.name, dcTag, roleTag, p.spawners, totalSpawners, p.percent, mgmtPct);
            String bot = p.pendingUntilReset
                ? "§6Wartet auf nächsten Reset (wird aktuell nicht mitgezählt)"
                : (mgmtBonus > 0.0
                    ? String.format(Locale.GERMANY, "§aOffen: $%,.0f §8(Gezahlt: $%,.0f) §b+Verw.: $%,.0f", openPay, p.paidOut, mgmtBonus)
                    : String.format(Locale.GERMANY, "§aOffen: $%,.0f §8(Gezahlt: $%,.0f) §7Verw.-Geb.: $%,.0f", openPay, p.paidOut, mgmtFee));
            g.drawString(this.font, top, cx - 220, listY, 0xFFFFFFFF);
            g.drawString(this.font, bot, cx - 220, listY + 11, 0xFFFFFFFF);
            listY += 28;
        }

        double totalYourProfit = Math.max(0.0, dayMoney - totalPayoutAll);

        String clientLine = String.format(Locale.GERMANY, "§7Auszahlungen Gesamt: §a§l$%,.0f §8(Offen: §a$%,.0f §8| Gezahlt: $%,.0f)", totalPayoutAll, totalOpenPayouts, totalPaidPayouts);
        String ownLine = String.format(Locale.GERMANY, "§7Dein Gewinn Gesamt: §e§l$%,.0f §8(Gesamt-Verw.-Gebühren: §b$%,.0f§8)", totalYourProfit, totalMgmtGenerated);

        g.drawCenteredString(this.font, clientLine, cx, this.height - 54, 0xFFFFFFFF);
        g.drawCenteredString(this.font, ownLine, cx, this.height - 42, 0xFFFFFFFF);

        if (OrderHelperClient.payToastTicks > 0) {
            int tw = 195;
            int tx1 = this.width - tw - 6;
            int tx2 = this.width - 6;
            g.fill(tx1, 6, tx2, 36, 0xCC0D2B14);
            g.fill(tx1, 6, tx1 + 3, 36, 0xFF33FF66);
            g.drawString(this.font, "§a§l✔ Auszahlung gesendet!", tx1 + 8, 11, 0xFFFFFFFF);
            g.drawString(this.font, "§f" + OrderHelperClient.payToastText, tx1 + 8, 23, 0xFFFFFFFF);
        }
    }
}
