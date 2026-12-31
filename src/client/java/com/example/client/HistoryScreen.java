package com.example.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class HistoryScreen extends Screen {
    private final Screen parent;
    private EditBox searchBox;
    private String searchQuery = "";
    private int scrollOffset = 0;

    public HistoryScreen(Screen parent) {
        super(Component.literal("Auszahlungs-Historie"));
        this.parent = parent;
    }

    private List<OrderHelperClient.PayoutEntry> getFilteredEntries() {
        List<OrderHelperClient.PayoutEntry> result = new ArrayList<>();
        String q = this.searchQuery.trim().toLowerCase(Locale.ROOT);
        for (int i = OrderHelperClient.CFG.history.size() - 1; i >= 0; i--) {
            OrderHelperClient.PayoutEntry e = OrderHelperClient.CFG.history.get(i);
            if (q.isEmpty() || e.player.toLowerCase(Locale.ROOT).contains(q) || e.type.toLowerCase(Locale.ROOT).contains(q)) {
                result.add(e);
            }
        }
        return result;
    }

    @Override
    protected void init() {
        this.clearWidgets();
        int cx = this.width / 2;

        this.searchBox = new EditBox(this.font, cx - 180, 24, 240, 18, Component.literal("Suche"));
        this.searchBox.setMaxLength(32);
        this.searchBox.setValue(this.searchQuery);
        this.searchBox.setHint(Component.literal("Nach Spielername suchen..."));
        this.searchBox.setResponder(val -> {
            this.searchQuery = val;
            this.scrollOffset = 0;
        });
        this.addRenderableWidget(this.searchBox);

        this.addRenderableWidget(Button.builder(Component.literal("Filter löschen"), btn -> {
            this.searchQuery = "";
            this.scrollOffset = 0;
            this.init();
        }).bounds(cx + 66, 23, 114, 20).build());

        int bottomY = this.height - 28;
        this.addRenderableWidget(Button.builder(Component.literal("<- Zurück"), btn -> {
            if (this.minecraft != null) this.minecraft.setScreen(this.parent);
        }).bounds(cx - 180, bottomY, 95, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Historie leeren"), btn -> {
            OrderHelperClient.CFG.history.clear();
            OrderHelperClient.saveConfig();
            this.scrollOffset = 0;
        }).bounds(cx - 78, bottomY, 130, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("▲"), btn -> {
            if (this.scrollOffset > 0) this.scrollOffset--;
        }).bounds(cx + 60, bottomY, 56, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("▼"), btn -> {
            int maxVisible = Math.max(1, (this.height - 92) / 22);
            int total = getFilteredEntries().size();
            if (this.scrollOffset + maxVisible < total) this.scrollOffset++;
        }).bounds(cx + 124, bottomY, 56, 20).build());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        int cx = this.width / 2;
        g.drawCenteredString(this.font, this.title, cx, 8, 0xFFFFFFFF);

        List<OrderHelperClient.PayoutEntry> list = getFilteredEntries();
        int maxVisible = Math.max(1, (this.height - 92) / 22);
        int start = Math.min(this.scrollOffset, Math.max(0, list.size() - 1));
        int end = Math.min(list.size(), start + maxVisible);

        if (list.isEmpty()) {
            g.drawCenteredString(this.font, "§7Noch keine Auszahlungen protokolliert.", cx, 75, 0xFFAAAAAA);
            return;
        }

        int y = 52;
        int x1 = cx - 180;
        int x2 = cx + 180;

        for (int i = start; i < end; i++) {
            OrderHelperClient.PayoutEntry e = list.get(i);
            boolean isMgmt = "Verwaltung".equalsIgnoreCase(e.type) || e.type.contains("Verw.");
            int accent = isMgmt ? 0xFF3B9EFF : 0xFF33FF66;

            g.fill(x1, y, x2, y + 19, 0x66000000);
            g.fill(x1, y, x1 + 3, y + 19, accent);

            String left = String.format("§7[%s] §f§l%s §8(%s)", e.timestamp, e.player, e.type);
            String right = String.format(Locale.GERMANY, "§a§l$%,d", e.amount);
            g.drawString(this.font, left, x1 + 8, y + 6, 0xFFFFFFFF);
            int rw = this.font.width(right);
            g.drawString(this.font, right, x2 - rw - 8, y + 6, accent);
            y += 22;
        }
    }
}
