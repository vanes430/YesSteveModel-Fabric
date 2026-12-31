package com.elfmcys.ysm.client.gui.button;

import com.elfmcys.ysm.capability.PlayerAnimatableCapabilityProvider;
import com.elfmcys.ysm.capability.fabric.EntityCapabilityHolder;
import com.elfmcys.ysm.model.service.ClientModelService;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;

/** Star toggle for the currently worn model; shows ★ when favourited, ☆ otherwise. */
public class FavouriteButton extends Button {
    public FavouriteButton(int x, int y, int width, int height) {
        super(x, y, width, height, Component.empty(), button -> toggle(), DEFAULT_NARRATION);
        setTooltip(Tooltip.create(Component.translatable("gui.yes_steve_model.star_models")));
    }

    private static void toggle() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null)
            return;
        EntityCapabilityHolder.get(player, PlayerAnimatableCapabilityProvider.CAP).ifPresent(capability -> {
            var preferences = ClientModelService.instance().selection();
            var modelHash = capability.getModelHash();
            if (modelHash != null && preferences != null)
                preferences.favourite(modelHash, !preferences.favourite(modelHash));
        });
    }

    private boolean isFavourited() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null)
            return false;
        var preferences = ClientModelService.instance().selection();
        if (preferences == null)
            return false;
        var modelHash = EntityCapabilityHolder.get(player, PlayerAnimatableCapabilityProvider.CAP)
            .map(capability -> capability.getModelHash()).orElse(null);
        return modelHash != null && preferences.favourite(modelHash);
    }

    @Override
    public void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        extractDefaultSprite(graphics);
        boolean favourited = isFavourited();
        var font = Minecraft.getInstance().font;
        graphics.centeredText(font, favourited ? "★" : "☆", getX() + width / 2, getY() + (height - font.lineHeight) / 2,
            favourited ? 0xFFFFD700 : 0xFFAAAAAA);
    }
}
