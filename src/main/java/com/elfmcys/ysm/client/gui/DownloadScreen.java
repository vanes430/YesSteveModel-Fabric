package com.elfmcys.ysm.client.gui;

import com.elfmcys.ysm.util.RenderUtil;
import com.elfmcys.ysm.client.gui.button.FlatColorButton;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

public class DownloadScreen extends ModelScreen {
    private final PlayerModelScreen parent;
    private int x;
    private int y;

    public DownloadScreen(PlayerModelScreen parent) {
        super(Component.literal("YSM Config GUI"), parent);
        this.parent = parent;
    }

    @Override
    protected void init() {
        this.x = (width - 420) / 2;
        this.y = (height - 235) / 2;

        addRenderableWidget(new FlatColorButton(x + 5, y, 80, 18,
            Component.translatable("gui.yes_steve_model.model.return"), (b) -> showScreen(parent)));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int pMouseX, int pMouseY, float pPartialTick) {
        extractBackground(graphics, pMouseX, pMouseY, pPartialTick);
        RenderUtil.drawCenteredString(graphics, font, "Coming Soooooooooooooooooooooooooon™", width / 2, height / 2 - 5,
            ChatFormatting.DARK_RED.getColor());
        super.extractRenderState(graphics, pMouseX, pMouseY, pPartialTick);
    }
}
