package com.example.client.mixin;

import com.example.client.TemplateModClient;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public class ExampleClientMixin {
    @Inject(method = "renderChat", at = @At("TAIL"))
    private void renderSecondChat(GuiGraphics graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        if (Minecraft.getInstance().screen == null) {
            TemplateModClient.renderSecondChatRight(graphics, Minecraft.getInstance().gui.getGuiTicks(), 0, 0, false);
        }
    }
}
