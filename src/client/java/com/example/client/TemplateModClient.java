package com.example.client;

import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;

public class TemplateModClient implements ClientModInitializer {
    public static ChatComponent secondChat;

    public static ChatComponent getSecondChat() {
        if (secondChat == null) {
            secondChat = new ChatComponent(Minecraft.getInstance());
        }
        return secondChat;
    }

    public static boolean isSecondChatMessage(Component message) {
        String raw = message.getString();
        return raw.startsWith("[HugoSMP]")
                || raw.startsWith("[Nachricht]")
                || raw.contains("Tropsi");
    }

    public static void renderSecondChatRight(GuiGraphics graphics, int tickCount, int mouseX, int mouseY, boolean focused) {
        Minecraft mc = Minecraft.getInstance();
        int screenWidth = mc.getWindow().getGuiScaledWidth();
        int chatWidth = ChatComponent.getWidth(mc.options.chatWidth().get());
        int offsetX = screenWidth - chatWidth - 12;

        graphics.pose().pushMatrix();
        graphics.pose().translate((float) offsetX, 0.0f);
        getSecondChat().render(graphics, mc.font, tickCount, mouseX - offsetX, mouseY, focused, false);
        graphics.pose().popMatrix();
    }

    @Override
    public void onInitializeClient() {
    }
}
