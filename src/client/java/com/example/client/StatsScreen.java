package com.example.client;

import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class StatsScreen extends Screen {
    private final Screen parent;

    public StatsScreen(Screen parent) {
        super(Component.literal("OrderHelper Gesamt-Statistiken"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        int bottomY = this.height - 28;

        this.addRenderableWidget(Button.builder(Component.literal("<- Zurück"), btn -> {
            if (this.minecraft != null) this.minecraft.setScreen(this.parent);
        }).bounds(cx - 155, bottomY, 145, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Statistiken auf 0 setzen"), btn -> {
            OrderHelperClient.CFG.allTimeItems = 0L;
            OrderHelperClient.CFG.allTimeEarned = 0.0;
            OrderHelperClient.CFG.allTimeClientPaid = 0.0;
            OrderHelperClient.CFG.allTimeMgmtEarned = 0.0;
            OrderHelperClient.saveConfig();
        }).bounds(cx + 10, bottomY, 145, 20).build());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        int cx = this.width / 2;
        g.drawCenteredString(this.font, this.title, cx, 14, 0xFFFFFFFF);
        g.drawCenteredString(this.font, "§7Dauerhafte Gesamt-Bilanz (bleibt beim Abrechnen erhalten)", cx, 28, 0xFFAAAAAA);

        double ownNetProfit = Math.max(0.0, OrderHelperClient.CFG.allTimeEarned - OrderHelperClient.CFG.allTimeClientPaid);

        int boxW = 330;
        int x1 = cx - boxW / 2;
        int x2 = cx + boxW / 2;
        int y = 48;

        drawStatRow(g, x1, x2, y, 0xFF55FF55, "Weg-georderte Items (Gesamt):", String.format(Locale.GERMANY, "%,d Items", OrderHelperClient.CFG.allTimeItems));
        y += 28;
        drawStatRow(g, x1, x2, y, 0xFFFFFF55, "Gesamt-Einnahmen (Brutto):", String.format(Locale.GERMANY, "$%,.0f", OrderHelperClient.CFG.allTimeEarned));
        y += 28;
        drawStatRow(g, x1, x2, y, 0xFFFF7755, "An Klienten ausgezahlt (Gesamt):", String.format(Locale.GERMANY, "$%,.0f", OrderHelperClient.CFG.allTimeClientPaid));
        y += 28;
        drawStatRow(g, x1, x2, y, 0xFF3B9EFF, "Durch Verwaltung verdient (Gesamt):", String.format(Locale.GERMANY, "$%,.0f", OrderHelperClient.CFG.allTimeMgmtEarned));
        y += 28;
        drawStatRow(g, x1, x2, y, 0xFFFFAA00, "Dein Netto-Gewinn (Eigene + Verw.):", String.format(Locale.GERMANY, "$%,.0f", ownNetProfit));
    }

    private void drawStatRow(GuiGraphics g, int x1, int x2, int y, int accentColor, String label, String value) {
        g.fill(x1, y, x2, y + 22, 0x66000000);
        g.fill(x1, y, x1 + 3, y + 22, accentColor);
        g.drawString(this.font, "§f" + label, x1 + 10, y + 7, 0xFFFFFFFF);
        int valW = this.font.width(value);
        g.drawString(this.font, "§l" + value, x2 - valW - 10, y + 7, accentColor);
    }
}
