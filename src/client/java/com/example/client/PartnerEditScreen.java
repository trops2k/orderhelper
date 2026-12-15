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
    private EditBox discordIdBox;
    private EditBox webhookBox;

    public PartnerEditScreen(Screen parent, OrderHelperClient.Partner partner) {
        super(Component.literal("Klient bearbeiten: " + partner.name));
        this.parent = parent;
        this.partner = partner;
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        int y = 32;

        this.nameBox = new EditBox(this.font, cx - 130, y, 260, 18, Component.literal("Name"));
        this.nameBox.setMaxLength(32);
        this.nameBox.setValue(this.partner.name);
        this.addRenderableWidget(this.nameBox);
        y += 30;

        this.spawnerBox = new EditBox(this.font, cx - 130, y, 125, 18, Component.literal("Spawner"));
        this.spawnerBox.setMaxLength(6);
        this.spawnerBox.setValue(String.valueOf(this.partner.spawners));
        this.addRenderableWidget(this.spawnerBox);

        this.percentBox = new EditBox(this.font, cx + 5, y, 125, 18, Component.literal("Klient %"));
        this.percentBox.setMaxLength(6);
        this.percentBox.setValue(String.valueOf(this.partner.percent));
        this.addRenderableWidget(this.percentBox);
        y += 30;

        this.discordIdBox = new EditBox(this.font, cx - 130, y, 260, 18, Component.literal("Discord User-ID"));
        this.discordIdBox.setMaxLength(30);
        this.discordIdBox.setValue(this.partner.discordUserId != null ? this.partner.discordUserId : "");
        this.discordIdBox.setHint(Component.literal("z.B. 987654321098765432 (für @Ping im Ticket)"));
        this.addRenderableWidget(this.discordIdBox);
        y += 30;

        this.webhookBox = new EditBox(this.font, cx - 130, y, 260, 18, Component.literal("Discord Webhook"));
        this.webhookBox.setMaxLength(300);
        this.webhookBox.setValue(this.partner.webhookUrl != null ? this.partner.webhookUrl : "");
        this.webhookBox.setHint(Component.literal("https://discord.com... (Strg+V)"));
        this.addRenderableWidget(this.webhookBox);
        y += 28;

        this.addRenderableWidget(Button.builder(Component.literal("Speichern"), btn -> {
            String newName = this.nameBox.getValue().trim();
            if (!newName.isEmpty()) this.partner.name = newName;
            try {
                this.partner.spawners = Math.max(1, Integer.parseInt(this.spawnerBox.getValue().trim()));
            } catch (NumberFormatException ignored) {}
            try {
                this.partner.percent = Math.max(0.0, Math.min(100.0, Double.parseDouble(this.percentBox.getValue().trim().replace(",", "."))));
            } catch (NumberFormatException ignored) {}
            this.partner.discordUserId = this.discordIdBox.getValue().trim().replaceAll("[^0-9]", "");
            this.partner.webhookUrl = this.webhookBox.getValue().trim();
            OrderHelperClient.saveConfig();
            if (this.minecraft != null) this.minecraft.setScreen(this.parent);
        }).bounds(cx - 130, y, 125, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Abbrechen"), btn -> {
            if (this.minecraft != null) this.minecraft.setScreen(this.parent);
        }).bounds(cx + 5, y, 125, 20).build());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        int cx = this.width / 2;
        g.drawCenteredString(this.font, this.title, cx, 8, 0xFFFFFFFF);
        g.drawString(this.font, "Spielername:", cx - 130, 21, 0xFFCCCCCC);
        g.drawString(this.font, "Spawner-Anzahl:", cx - 130, 51, 0xFFCCCCCC);
        g.drawString(this.font, "Klient Anteil (%):", cx + 5, 51, 0xFFCCCCCC);
        g.drawString(this.font, "Discord User-ID (optional für @Ping):", cx - 130, 81, 0xFFCCCCCC);
        g.drawString(this.font, "Discord-Webhook-URL (optional):", cx - 130, 111, 0xFFCCCCCC);
    }
}
