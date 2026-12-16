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
    private EditBox mgmtNameBox;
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
                    int spawners = Math.max(1, Integer.parseInt(this.spawnerBox.getValue().trim()));
                    double pct = Math.max(0.0, Math.min(100.0, Double.parseDouble(this.percentBox.getValue().trim().replace(",", "."))));
                    OrderHelperClient.CFG.partners.add(new OrderHelperClient.Partner(name, spawners, pct));
                    OrderHelperClient.saveConfig();
                    this.init();
                } catch (NumberFormatException ignored) {}
            }
        }).bounds(cx + 90, 44, 130, 20).build());
        int totalSpawners = OrderHelperClient.getEffectiveTotalSpawners();
        double dayMoney = OrderHelperClient.CFG.dailyEarned;
        boolean onCooldown = OrderHelperClient.isPayBusy();
        this.lastCooldownActive = onCooldown;

        int listY = 85;
        int maxVisible = Math.max(1, (this.height - 175) / 28);
        int start = Math.min(this.scrollOffset, Math.max(0, OrderHelperClient.CFG.partners.size() - 1));
        int end = Math.min(OrderHelperClient.CFG.partners.size(), start + maxVisible);

        for (int i = start; i < end; i++) {
            final int idx = i;
            OrderHelperClient.Partner p = OrderHelperClient.CFG.partners.get(idx);
            double share = totalSpawners > 0 ? ((double) p.spawners / totalSpawners) : 0.0;
            double grossForSpawners = dayMoney * share;
            double totalClientShare = grossForSpawners * (p.percent / 100.0);
            double openPay = Math.max(0.0, totalClientShare - p.paidOut);
            long roundedPay = Math.round(openPay);

            String btnLabel = onCooldown ? "Warte..." : (roundedPay > 0 ? "Auszahlen" : "Bezahlt");
            Button payBtn = Button.builder(Component.literal(btnLabel), btn -> {
                if (roundedPay > 0 && !OrderHelperClient.isPayBusy()) {
                    p.lastPaidAmount = roundedPay;
                    p.paidOut += roundedPay;
                    OrderHelperClient.CFG.allTimeClientPaid += roundedPay;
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

        double totalMgmtFee = 0.0;
        for (OrderHelperClient.Partner p : OrderHelperClient.CFG.partners) {
            double share = totalSpawners > 0 ? ((double) p.spawners / totalSpawners) : 0.0;
            double gross = dayMoney * share;
            totalMgmtFee += (gross - gross * (p.percent / 100.0));
        }
        double openMgmt = Math.max(0.0, totalMgmtFee - OrderHelperClient.CFG.mgmtPaid);
        long roundedMgmtPay = Math.round(openMgmt);

        int mgmtY = this.height - 54;
        this.mgmtNameBox = new EditBox(this.font, cx - 122, mgmtY + 1, 95, 18, Component.literal("Spielername"));
        this.mgmtNameBox.setMaxLength(24);
        this.mgmtNameBox.setValue(OrderHelperClient.CFG.mgmtAccount != null ? OrderHelperClient.CFG.mgmtAccount : "");
        this.mgmtNameBox.setHint(Component.literal("Spielername"));
        this.mgmtNameBox.setResponder(val -> {
            OrderHelperClient.CFG.mgmtAccount = val.trim();
            OrderHelperClient.saveConfig();
        });
        this.addRenderableWidget(this.mgmtNameBox);

        String mgmtBtnLabel = onCooldown ? "Warte..." : (roundedMgmtPay > 0 ? "Auszahlen" : "Bezahlt");
        Button mgmtPayBtn = Button.builder(Component.literal(mgmtBtnLabel), btn -> {
            String target = this.mgmtNameBox.getValue().trim();
            if (!target.isEmpty() && roundedMgmtPay > 0 && !OrderHelperClient.isPayBusy()) {
                OrderHelperClient.CFG.lastMgmtPaidAmount = roundedMgmtPay;
                OrderHelperClient.CFG.mgmtPaid += roundedMgmtPay;
                OrderHelperClient.saveConfig();
                OrderHelperClient.queueAutoPay(new OrderHelperClient.Partner(target, 0, 100.0), roundedMgmtPay);
                this.init();
            }
        }).bounds(cx + 80, mgmtY, 56, 20).build();
        mgmtPayBtn.active = (roundedMgmtPay > 0 && !onCooldown && !this.mgmtNameBox.getValue().trim().isEmpty());
        this.addRenderableWidget(mgmtPayBtn);

        Button mgmtUndoBtn = Button.builder(Component.literal("↶"), btn -> {
            if (OrderHelperClient.CFG.mgmtPaid > 0.0) {
                double rev = OrderHelperClient.CFG.lastMgmtPaidAmount > 0.0
                    ? Math.min(OrderHelperClient.CFG.mgmtPaid, OrderHelperClient.CFG.lastMgmtPaidAmount)
                    : OrderHelperClient.CFG.mgmtPaid;
                OrderHelperClient.CFG.mgmtPaid = Math.max(0.0, OrderHelperClient.CFG.mgmtPaid - rev);
                OrderHelperClient.CFG.lastMgmtPaidAmount = 0.0;
                OrderHelperClient.saveConfig();
                this.init();
            }
        }).bounds(cx + 139, mgmtY, 22, 20).build();
        mgmtUndoBtn.active = (OrderHelperClient.CFG.mgmtPaid > 0.0);
        this.addRenderableWidget(mgmtUndoBtn);

        this.addRenderableWidget(Button.builder(Component.literal("X"), btn -> {
            this.mgmtNameBox.setValue("");
            OrderHelperClient.CFG.mgmtAccount = "";
            OrderHelperClient.saveConfig();
            this.init();
        }).bounds(cx + 196, mgmtY, 24, 20).build());
        int bottomY = this.height - 28;
        boolean hasScroll = OrderHelperClient.CFG.partners.size() > maxVisible;
        if (hasScroll) {
            this.addRenderableWidget(Button.builder(Component.literal("<- Zurück"), btn -> {
                if (this.minecraft != null) this.minecraft.setScreen(this.parent);
            }).bounds(cx - 220, bottomY, 64, 20).build());

            this.addRenderableWidget(Button.builder(Component.literal("Statistiken"), btn -> {
                if (this.minecraft != null) this.minecraft.setScreen(new StatsScreen(this));
            }).bounds(cx - 152, bottomY, 74, 20).build());

            this.addRenderableWidget(Button.builder(Component.literal("Abrechnen & Reset"), btn -> {
                OrderHelperClient.exportAndResetDaily("Manuelle Abrechnung");
                this.init();
            }).bounds(cx - 74, bottomY, 108, 20).build());

            Button payAllBtn = Button.builder(Component.literal(onCooldown ? "Zahlt aus..." : "Alle auszahlen"), btn -> {
                if (!OrderHelperClient.isPayBusy()) {
                    OrderHelperClient.payAllOpenPartners();
                    this.init();
                }
            }).bounds(cx + 38, bottomY, 96, 20).build();
            payAllBtn.active = !onCooldown;
            this.addRenderableWidget(payAllBtn);

            this.addRenderableWidget(Button.builder(Component.literal("▲"), btn -> {
                if (this.scrollOffset > 0) { this.scrollOffset--; this.init(); }
            }).bounds(cx + 138, bottomY, 39, 20).build());

            this.addRenderableWidget(Button.builder(Component.literal("▼"), btn -> {
                if (this.scrollOffset + maxVisible < OrderHelperClient.CFG.partners.size()) { this.scrollOffset++; this.init(); }
            }).bounds(cx + 181, bottomY, 39, 20).build());
        } else {
            this.addRenderableWidget(Button.builder(Component.literal("<- Zurück"), btn -> {
                if (this.minecraft != null) this.minecraft.setScreen(this.parent);
            }).bounds(cx - 215, bottomY, 74, 20).build());

            this.addRenderableWidget(Button.builder(Component.literal("Statistiken"), btn -> {
                if (this.minecraft != null) this.minecraft.setScreen(new StatsScreen(this));
            }).bounds(cx - 135, bottomY, 84, 20).build());

            this.addRenderableWidget(Button.builder(Component.literal("Abrechnen & Reset"), btn -> {
                OrderHelperClient.exportAndResetDaily("Manuelle Abrechnung");
                this.init();
            }).bounds(cx - 45, bottomY, 130, 20).build());

            Button payAllBtn = Button.builder(Component.literal(onCooldown ? "Zahlt aus..." : "Alle auszahlen"), btn -> {
                if (!OrderHelperClient.isPayBusy()) {
                    OrderHelperClient.payAllOpenPartners();
                    this.init();
                }
            }).bounds(cx + 91, bottomY, 124, 20).build();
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

        double totalClientAll = 0.0;
        double totalOpenClientPayouts = 0.0;
        double totalPaidClientPayouts = 0.0;
        double totalMgmtFee = 0.0;

        for (OrderHelperClient.Partner p : OrderHelperClient.CFG.partners) {
            double share = totalSpawners > 0 ? ((double) p.spawners / totalSpawners) : 0.0;
            double gross = dayMoney * share;
            double cPay = gross * (p.percent / 100.0);
            totalClientAll += cPay;
            totalOpenClientPayouts += Math.max(0.0, cPay - p.paidOut);
            totalPaidClientPayouts += p.paidOut;
            totalMgmtFee += (gross - cPay);
        }

        int listY = 85;
        int maxVisible = Math.max(1, (this.height - 175) / 28);
        int start = Math.min(this.scrollOffset, Math.max(0, OrderHelperClient.CFG.partners.size() - 1));
        int end = Math.min(OrderHelperClient.CFG.partners.size(), start + maxVisible);

        for (int i = start; i < end; i++) {
            OrderHelperClient.Partner p = OrderHelperClient.CFG.partners.get(i);
            double share = totalSpawners > 0 ? ((double) p.spawners / totalSpawners) : 0.0;
            double gross = dayMoney * share;
            double cPay = gross * (p.percent / 100.0);
            double openPay = Math.max(0.0, cPay - p.paidOut);
            double mgmt = gross - cPay;
            double mgmtPct = 100.0 - p.percent;
            String dcTag = (p.webhookUrl != null && !p.webhookUrl.isBlank()) ? " §9[DC]" : "";

            String top = String.format(Locale.GERMANY, "§f§l%s%s §7(%d/%d Sp. | %.0f%%/%.0f%%)", p.name, dcTag, p.spawners, totalSpawners, p.percent, mgmtPct);
            String bot = String.format(Locale.GERMANY, "§aOffen: $%,.0f §8(Gezahlt: $%,.0f) §bVerw.: $%,.0f", openPay, p.paidOut, mgmt);
            g.drawString(this.font, top, cx - 220, listY, 0xFFFFFFFF);
            g.drawString(this.font, bot, cx - 220, listY + 11, 0xFFFFFFFF);
            listY += 28;
        }

        double ownSpawnersProfit = Math.max(0.0, dayMoney - totalClientAll - totalMgmtFee);
        double totalYourProfit = ownSpawnersProfit + totalMgmtFee;

        String clientLine = String.format(Locale.GERMANY, "§7Klienten Gesamt: §a§l$%,.0f §8(Offen: §a$%,.0f §8| Gezahlt: $%,.0f)", totalClientAll, totalOpenClientPayouts, totalPaidClientPayouts);
        String ownLine = String.format(Locale.GERMANY, "§7Dein Gewinn Gesamt: §e§l$%,.0f §8(Eigene Sp.: $%,.0f + §bVerw.: $%,.0f§8)", totalYourProfit, ownSpawnersProfit, totalMgmtFee);

        g.drawCenteredString(this.font, clientLine, cx, this.height - 80, 0xFFFFFFFF);
        g.drawCenteredString(this.font, ownLine, cx, this.height - 68, 0xFFFFFFFF);

        int mgmtY = this.height - 54;
        double openMgmt = Math.max(0.0, totalMgmtFee - OrderHelperClient.CFG.mgmtPaid);
        g.fill(cx - 224, mgmtY, cx - 221, mgmtY + 20, 0xFF3B9EFF);
        g.drawString(this.font, "§b§lVerw.-Account:", cx - 216, mgmtY + 6, 0xFFFFFFFF);
        g.drawString(this.font, String.format(Locale.GERMANY, "§bOffen: $%,.0f", openMgmt), cx - 22, mgmtY + 6, 0xFFFFFFFF);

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
