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
    private boolean pendingUntilReset;

    public PartnerEditScreen(Screen parent, OrderHelperClient.Partner partner) {
        super(Component.literal("Partner bearbeiten: " + partner.name));
        this.parent = parent;
        this.partner = partner;
        this.shareMgmtFee = partner.shareMgmtFee;
        this.getsMgmtShare = partner.getsMgmtShare;
        this.pendingUntilReset = partner.pendingUntilReset;
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        int y = 24;

        this.nameBox = new EditBox(this.font, cx - 120, y, 240, 17, Component.literal("Name"));
        this.nameBox.setMaxLength(24);
        this.nameBox.setValue(this.partner.name);
        this.addRenderableWidget(this.nameBox);
        y += 28;

        this.spawnerBox = new EditBox(this.font, cx - 120, y, 115, 17, Component.literal("Spawner"));
        this.spawnerBox.setMaxLength(6);
        this.spawnerBox.setValue(String.valueOf(this.partner.spawners));
        this.addRenderableWidget(this.spawnerBox);

        this.percentBox = new EditBox(this.font, cx + 5, y, 115, 17, Component.literal("Klient %"));
        this.percentBox.setMaxLength(5);
        this.percentBox.setValue(String.valueOf((int) this.partner.percent));
        this.addRenderableWidget(this.percentBox);
        y += 22;

        this.addRenderableWidget(Button.builder(
            Component.literal("Status: " + (this.pendingUntilReset ? "§6Ab nächstem Reset" : "§aSofort Aktiv")),
            btn -> {
                this.pendingUntilReset = !this.pendingUntilReset;
                btn.setMessage(Component.literal("Status: " + (this.pendingUntilReset ? "§6Ab nächstem Reset" : "§aSofort Aktiv")));
            }
        ).bounds(cx - 120, y, 240, 18).build());
        y += 20;

        this.addRenderableWidget(Button.builder(
            Component.literal("Verw.-Gebühr teilen: " + (this.shareMgmtFee ? "§aJA" : "§cNEIN (Nur Ich)")),
            btn -> {
                this.shareMgmtFee = !this.shareMgmtFee;
                btn.setMessage(Component.literal("Verw.-Gebühr teilen: " + (this.shareMgmtFee ? "§aJA" : "§cNEIN (Nur Ich)")));
            }
        ).bounds(cx - 120, y, 240, 18).build());
        y += 20;

        this.addRenderableWidget(Button.builder(
            Component.literal("Bekommt Verw.-Anteil: " + (this.getsMgmtShare ? "§bJA" : "§7NEIN")),
            btn -> {
                this.getsMgmtShare = !this.getsMgmtShare;
                btn.setMessage(Component.literal("Bekommt Verw.-Anteil: " + (this.getsMgmtShare ? "§bJA" : "§7NEIN")));
            }
        ).bounds(cx - 120, y, 165, 18).build());

        this.mgmtPercentBox = new EditBox(this.font, cx + 50, y, 70, 17, Component.literal("Verw %"));
        this.mgmtPercentBox.setMaxLength(5);
        this.mgmtPercentBox.setValue(this.partner.mgmtSharePercent > 0 ? String.valueOf((int) this.partner.mgmtSharePercent) : "");
        this.mgmtPercentBox.setHint(Component.literal("Auto %"));
        this.addRenderableWidget(this.mgmtPercentBox);
        y += 30;
        this.discordIdBox = new EditBox(this.font, cx - 120, y, 240, 17, Component.literal("Discord User-ID"));
        this.discordIdBox.setMaxLength(30);
        this.discordIdBox.setValue(this.partner.discordUserId != null ? this.partner.discordUserId : "");
        this.discordIdBox.setHint(Component.literal("z.B. 123456789012345678"));
        this.addRenderableWidget(this.discordIdBox);
        y += 29;

        this.webhookBox = new EditBox(this.font, cx - 120, y, 240, 17, Component.literal("Webhook URL"));
        this.webhookBox.setMaxLength(250);
        this.webhookBox.setValue(this.partner.webhookUrl != null ? this.partner.webhookUrl : "");
        this.webhookBox.setHint(Component.literal("https://discord.com..."));
        this.addRenderableWidget(this.webhookBox);
        y += 22;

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
            this.partner.pendingUntilReset = this.pendingUntilReset;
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
        g.drawString(this.font, "Spawner:", cx - 120, 42, 0xFFCCCCCC);
        g.drawString(this.font, "Klient %:", cx + 5, 42, 0xFFCCCCCC);
        g.drawString(this.font, "Discord User-ID:", cx - 120, 134, 0xFFCCCCCC);
        g.drawString(this.font, "Discord-Webhook-URL:", cx - 120, 163, 0xFFCCCCCC);
    }
}
