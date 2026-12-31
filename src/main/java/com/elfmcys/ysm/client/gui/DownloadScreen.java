package com.elfmcys.ysm.client.gui;

import com.elfmcys.ysm.util.RenderUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

public class DownloadScreen extends ModelScreen {
    private final PlayerModelScreen parent;

    public DownloadScreen(PlayerModelScreen parent) {
        super(Component.literal("YSM Download"), parent);
        this.parent = parent;
    }

    @Override
    protected void init() {
        int x = (width - 420) / 2;
        int y = (height - 235) / 2;
        addRenderableWidget(Button.builder(Component.translatable("gui.yes_steve_model.model.return"),
            button -> showScreen(parent)).bounds(x + 5, y, 90, 20).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int pMouseX, int pMouseY, float pPartialTick) {
        super.extractRenderState(graphics, pMouseX, pMouseY, pPartialTick);
        RenderUtil.drawCenteredString(graphics, font, "Coming Soooooooooooooooooooooooooon™", width / 2, height / 2 - 5,
            ChatFormatting.DARK_RED.getColor());
    }
}
