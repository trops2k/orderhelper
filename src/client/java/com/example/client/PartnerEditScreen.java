package com.example.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class PartnerEditScreen extends Screen {
    private final Screen parent;
    private final OrderHelperClient.Partner partner;
    private EditBox nameBox;
    private EditBox spawnerBox;
    private EditBox percentBox;
    private EditBox mgmtPercentBox;
    private EditBox discordIdBox;
    private EditBox webhookBox;
    private boolean shareMgmtFee;
    private boolean getsMgmtShare;

    public PartnerEditScreen(Screen parent, OrderHelperClient.Partner partner) {
        super(Component.literal("Partner bearbeiten: " + partner.name));
        this.parent = parent;
        this.partner = partner;
        this.shareMgmtFee = partner.shareMgmtFee;
        this.getsMgmtShare = partner.getsMgmtShare;
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        int y = 24;

        this.nameBox = new EditBox(this.font, cx - 120, y, 240, 17, Component.literal("Name"));
        this.nameBox.setMaxLength(24);
        this.nameBox.setValue(this.partner.name);
        this.addRenderableWidget(this.nameBox);
        y += 26;

        this.spawnerBox = new EditBox(this.font, cx - 120, y, 115, 17, Component.literal("Spawner"));
        this.spawnerBox.setMaxLength(6);
        this.spawnerBox.setValue(String.valueOf(this.partner.spawners));
        this.addRenderableWidget(this.spawnerBox);

        this.percentBox = new EditBox(this.font, cx + 5, y, 115, 17, Component.literal("Klient %"));
        this.percentBox.setMaxLength(5);
        this.percentBox.setValue(String.valueOf((int) this.partner.percent));
        this.addRenderableWidget(this.percentBox);
        y += 23;

        this.addRenderableWidget(Button.builder(
            Component.literal("Verw.-Gebühr teilen: " + (this.shareMgmtFee ? "§aJA" : "§cNEIN (Nur Ich)")),
            btn -> {
                this.shareMgmtFee = !this.shareMgmtFee;
                btn.setMessage(Component.literal("Verw.-Gebühr teilen: " + (this.shareMgmtFee ? "§aJA" : "§cNEIN (Nur Ich)")));
            }
        ).bounds(cx - 120, y, 240, 19).build());
        y += 22;

        this.addRenderableWidget(Button.builder(
            Component.literal("Bekommt Verw.-Anteil: " + (this.getsMgmtShare ? "§bJA" : "§7NEIN")),
            btn -> {
                this.getsMgmtShare = !this.getsMgmtShare;
                btn.setMessage(Component.literal("Bekommt Verw.-Anteil: " + (this.getsMgmtShare ? "§bJA" : "§7NEIN")));
            }
        ).bounds(cx - 120, y, 165, 19).build());

        this.mgmtPercentBox = new EditBox(this.font, cx + 50, y + 1, 70, 17, Component.literal("Verw %"));
        this.mgmtPercentBox.setMaxLength(5);
        this.mgmtPercentBox.setValue(this.partner.mgmtSharePercent > 0 ? String.valueOf((int) this.partner.mgmtSharePercent) : "");
        this.mgmtPercentBox.setHint(Component.literal("Anteil %"));
        this.addRenderableWidget(this.mgmtPercentBox);
        y += 28;

        this.discordIdBox = new EditBox(this.font, cx - 120, y, 240, 17, Component.literal("Discord User-ID"));
        this.discordIdBox.setMaxLength(30);
        this.discordIdBox.setValue(this.partner.discordUserId != null ? this.partner.discordUserId : "");
        this.discordIdBox.setHint(Component.literal("z.B. 123456789012345678"));
        this.addRenderableWidget(this.discordIdBox);
        y += 26;

        this.webhookBox = new EditBox(this.font, cx - 120, y, 240, 17, Component.literal("Webhook URL"));
        this.webhookBox.setMaxLength(250);
        this.webhookBox.setValue(this.partner.webhookUrl != null ? this.partner.webhookUrl : "");
        this.webhookBox.setHint(Component.literal("https://discord.com..."));
        this.addRenderableWidget(this.webhookBox);
        y += 24;

        this.addRenderableWidget(Button.builder(Component.literal("Speichern"), btn -> {
            String newName = this.nameBox.getValue().trim();
            if (!newName.isEmpty()) this.partner.name = newName;
            try {
                this.partner.spawners = Math.max(0, Integer.parseInt(this.spawnerBox.getValue().trim()));
            } catch (NumberFormatException ignored) {}
            try {
                this.partner.percent = Math.max(0.0, Math.min(100.0, Double.parseDouble(this.percentBox.getValue().trim().replace(",", "."))));
            } catch (NumberFormatException ignored) {}
            try {
                String mVal = this.mgmtPercentBox.getValue().trim().replace(",", ".");
                this.partner.mgmtSharePercent = mVal.isEmpty() ? 0.0 : Math.max(0.0, Math.min(100.0, Double.parseDouble(mVal)));
            } catch (NumberFormatException ignored) {
                this.partner.mgmtSharePercent = 0.0;
            }
            this.partner.shareMgmtFee = this.shareMgmtFee;
            this.partner.getsMgmtShare = this.getsMgmtShare;
            this.partner.discordUserId = this.discordIdBox.getValue().trim();
            this.partner.webhookUrl = this.webhookBox.getValue().trim();
            OrderHelperClient.saveConfig();
            if (this.minecraft != null) this.minecraft.setScreen(this.parent);
        }).bounds(cx - 120, y, 115, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Abbrechen"), btn -> {
            if (this.minecraft != null) this.minecraft.setScreen(this.parent);
        }).bounds(cx + 5, y, 115, 20).build());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        int cx = this.width / 2;
        g.drawCenteredString(this.font, this.title, cx, 6, 0xFFFFFFFF);
        g.drawString(this.font, "Spielername:", cx - 120, 14, 0xFFCCCCCC);
        g.drawString(this.font, "Spawner:", cx - 120, 40, 0xFFCCCCCC);
        g.drawString(this.font, "Klient %:", cx + 5, 40, 0xFFCCCCCC);
        g.drawString(this.font, "Discord User-ID:", cx - 120, 109, 0xFFCCCCCC);
        g.drawString(this.font, "Discord Webhook-URL:", cx - 120, 135, 0xFFCCCCCC);
    }
}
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
                    OrderHelperClient.CFG.partners.add(new OrderHelperClient.Partner(name, spawners, pct));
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

            String btnLabel = onCooldown ? "Warte..." : (roundedPay > 0 ? "Auszahlen" : "Bezahlt");
            Button payBtn = Button.builder(Component.literal(btnLabel), btn -> {
                if (roundedPay > 0 && !OrderHelperClient.isPayBusy()) {
                    p.lastPaidAmount = roundedPay;
                    p.paidOut += roundedPay;
                    OrderHelperClient.CFG.allTimeClientPaid += roundedPay;
                    OrderHelperClient.recordPayout(p.name, roundedPay, p.getsMgmtShare ? "Klient + Verw." : "Klient");
                    OrderHelperClient.saveConfig();
                    OrderHelperClient.queueAutoPay(p, roundedPay);
                    this.init();
                }
            }).bounds(cx + 80, listY + 2, 56, 20).build();
            payBtn.active = (roundedPay > 0 && !onCooldown);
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
            }).bounds(cx - 220, bottomY, 54, 20).build());

            this.addRenderableWidget(Button.builder(Component.literal("Stats"), btn -> {
                if (this.minecraft != null) this.minecraft.setScreen(new StatsScreen(this));
            }).bounds(cx - 163, bottomY, 44, 20).build());

            this.addRenderableWidget(Button.builder(Component.literal("Historie"), btn -> {
                if (this.minecraft != null) this.minecraft.setScreen(new HistoryScreen(this));
            }).bounds(cx - 116, bottomY, 52, 20).build());

            this.addRenderableWidget(Button.builder(Component.literal("Abrechnen"), btn -> {
                OrderHelperClient.exportAndResetDaily("Manuelle Abrechnung");
                this.init();
            }).bounds(cx - 61, bottomY, 74, 20).build());

            Button payAllBtn = Button.builder(Component.literal(onCooldown ? "Zahlt..." : "Alle auszahlen"), btn -> {
                if (!OrderHelperClient.isPayBusy()) {
                    OrderHelperClient.payAllOpenPartners();
                    this.init();
                }
            }).bounds(cx + 16, bottomY, 128, 20).build();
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
            String roleTag = p.getsMgmtShare ? " §b[Verw]" : (!p.shareMgmtFee ? " §e[Nur Ich]" : "");

            String top = String.format(Locale.GERMANY, "§f§l%s%s%s §7(%d/%d Sp. | %.0f%%/%.0f%%)", p.name, dcTag, roleTag, p.spawners, totalSpawners, p.percent, mgmtPct);
            String bot = mgmtBonus > 0.0
                ? String.format(Locale.GERMANY, "§aOffen: $%,.0f §8(Gezahlt: $%,.0f) §b+Verw.: $%,.0f", openPay, p.paidOut, mgmtBonus)
                : String.format(Locale.GERMANY, "§aOffen: $%,.0f §8(Gezahlt: $%,.0f) §7Verw.-Geb.: $%,.0f", openPay, p.paidOut, mgmtFee);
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

