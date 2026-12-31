package com.elfmcys.ysm.client.gui;

import com.elfmcys.ysm.model.catalog.source.ModelCatalogSources;
import net.minecraft.util.Util;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

public class OpenModelFolderScreen extends ModelScreen {
    private final PlayerModelScreen screen;

    protected OpenModelFolderScreen(PlayerModelScreen screen) {
        super(Component.literal("Open Model Folder"), screen);
        this.screen = screen;
    }

    @Override
    protected void init() {
        int x = (width - 340) / 2;
        int y = height / 2 + 40;
        this.clearWidgets();
        this.addRenderableWidget(
            Button.builder(Component.translatable("gui.yes_steve_model.open_model_folder.open"), button -> {
                Util.getPlatform().openFile(ModelCatalogSources.modelsPath().toFile());
            }).bounds(x, y, 160, 20).build());
        this.addRenderableWidget(Button.builder(Component.translatable("gui.yes_steve_model.model.return"), button -> {
            showScreen(this.screen);
        }).bounds(x + 180, y, 160, 20).build());
    }
}
