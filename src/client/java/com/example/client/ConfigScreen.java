package com.example.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class ConfigScreen extends Screen {
    private final Screen parent;
    private EditBox playerBox;
    private EditBox searchBox;
    private EditBox itemIdBox;
    private EditBox pagesBox;
    private EditBox delayBox;

    public ConfigScreen(Screen parent) {
        super(Component.literal("OrderHelper Einstellungen"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        int y = 22;

        this.addRenderableWidget(Button.builder(
            Component.literal("Modus: " + (OrderHelperClient.CFG.spawnerMode ? "Spawner + Order" : "Nur Order")),
            btn -> {
                OrderHelperClient.CFG.spawnerMode = !OrderHelperClient.CFG.spawnerMode;
                btn.setMessage(Component.literal("Modus: " + (OrderHelperClient.CFG.spawnerMode ? "Spawner + Order" : "Nur Order")));
            }
        ).bounds(cx - 110, y, 220, 20).build());
        y += 22;

        this.addRenderableWidget(Button.builder(
            Component.literal("Abgabe: " + (OrderHelperClient.CFG.playerMode ? "Spieler (/order Name)" : "Höchste Server-Order")),
            btn -> {
                OrderHelperClient.CFG.playerMode = !OrderHelperClient.CFG.playerMode;
                btn.setMessage(Component.literal("Abgabe: " + (OrderHelperClient.CFG.playerMode ? "Spieler (/order Name)" : "Höchste Server-Order")));
            }
        ).bounds(cx - 110, y, 220, 20).build());
        y += 22;

        this.addRenderableWidget(Button.builder(
            Component.literal("Not-Aus (Teleport/Chat): " + (OrderHelperClient.CFG.emergencyStop ? "AN" : "AUS")),
            btn -> {
                OrderHelperClient.CFG.emergencyStop = !OrderHelperClient.CFG.emergencyStop;
                btn.setMessage(Component.literal("Not-Aus (Teleport/Chat): " + (OrderHelperClient.CFG.emergencyStop ? "AN" : "AUS")));
            }
        ).bounds(cx - 110, y, 220, 20).build());
        y += 24;

        this.playerBox = new EditBox(this.font, cx - 110, y, 220, 18, Component.literal("Spielername"));
        this.playerBox.setMaxLength(32);
        this.playerBox.setValue(OrderHelperClient.CFG.player);
        this.playerBox.setHint(Component.literal("Spielername (für Spieler-Order)"));
        this.addRenderableWidget(this.playerBox);
        y += 21;

        this.searchBox = new EditBox(this.font, cx - 110, y, 220, 18, Component.literal("Suchbegriff"));
        this.searchBox.setMaxLength(32);
        this.searchBox.setValue(OrderHelperClient.CFG.searchTerm);
        this.searchBox.setHint(Component.literal("Order-Befehl Wort (z.B. bone)"));
        this.addRenderableWidget(this.searchBox);
        y += 21;

        this.itemIdBox = new EditBox(this.font, cx - 110, y, 220, 18, Component.literal("Item-ID"));
        this.itemIdBox.setMaxLength(64);
        this.itemIdBox.setValue(OrderHelperClient.CFG.itemId);
        this.itemIdBox.setHint(Component.literal("Item-ID (z.B. minecraft:bone)"));
        this.addRenderableWidget(this.itemIdBox);
        y += 21;

        this.pagesBox = new EditBox(this.font, cx - 110, y, 105, 18, Component.literal("Seiten"));
        this.pagesBox.setMaxLength(4);
        this.pagesBox.setValue(String.valueOf(OrderHelperClient.CFG.spawnerPages));
        this.pagesBox.setHint(Component.literal("Seiten (z.B. 15)"));
        this.addRenderableWidget(this.pagesBox);

        this.delayBox = new EditBox(this.font, cx + 5, y, 105, 18, Component.literal("Delay"));
        this.delayBox.setMaxLength(4);
        this.delayBox.setValue(String.valueOf(OrderHelperClient.CFG.delayTicks));
        this.delayBox.setHint(Component.literal("Ticks (z.B. 4)"));
        this.addRenderableWidget(this.delayBox);
        y += 23;

        this.addRenderableWidget(Button.builder(Component.literal("Spawner-Anteile & Auszahlung ->"), btn -> {
            this.applyValues();
            if (this.minecraft != null) {
                this.minecraft.setScreen(new PayoutScreen(this));
            }
        }).bounds(cx - 110, y, 220, 20).build());
        y += 23;

        this.addRenderableWidget(Button.builder(Component.literal("Speichern & Schließen"), btn -> {
            this.applyValues();
            if (this.minecraft != null) {
                this.minecraft.setScreen(this.parent);
            }
        }).bounds(cx - 110, y, 220, 20).build());
    }

    private void applyValues() {
        OrderHelperClient.CFG.player = this.playerBox.getValue().trim();
        OrderHelperClient.CFG.searchTerm = this.searchBox.getValue().trim();
        OrderHelperClient.CFG.itemId = this.itemIdBox.getValue().trim();
        try {
            OrderHelperClient.CFG.spawnerPages = Math.max(1, Integer.parseInt(this.pagesBox.getValue().trim()));
        } catch (NumberFormatException ignored) {}
        try {
            OrderHelperClient.CFG.delayTicks = Math.max(2, Integer.parseInt(this.delayBox.getValue().trim()));
        } catch (NumberFormatException ignored) {}
        OrderHelperClient.saveConfig();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, 8, 0xFFFFFFFF);
    }
}
