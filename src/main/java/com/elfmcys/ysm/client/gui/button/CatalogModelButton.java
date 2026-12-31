package com.elfmcys.ysm.client.gui.button;

import com.elfmcys.ysm.model.selection.SelectionTarget;
import com.elfmcys.ysm.YesSteveModel;
import com.elfmcys.ysm.client.event.RegisterEntityRenderersEvent;
import com.elfmcys.ysm.client.gui.CustomGuiPlayerEntity;
import com.elfmcys.ysm.client.demand.ClientDemandCoordinator;
import com.elfmcys.ysm.model.resource.client.ModelRenderTarget;
import com.elfmcys.ysm.model.catalog.client.entry.CatalogModelMetadata;
import com.elfmcys.ysm.model.catalog.client.entry.ClientCatalogEntry;
import com.elfmcys.ysm.client.texture.TextureHolder;
import com.elfmcys.ysm.config.ClientConfig;
import com.elfmcys.ysm.model.domain.ModelId;
import com.elfmcys.ysm.util.ModelIdUtil;
import com.elfmcys.ysm.util.RenderUtil;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.util.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import com.elfmcys.ysm.capability.fabric.EntityCapabilityHolder;
import net.minecraft.client.renderer.RenderPipelines;
import com.elfmcys.ysm.client.renderer.pip.YsmPreviewRenderState;

/** Keeps images independent from the card's temporary live presentation. */
public final class CatalogModelButton extends Button implements AutoCloseable, CatalogPageFrame.Card {
    private static final Identifier ICON = Identifier.fromNamespaceAndPath(YesSteveModel.MOD_ID, "texture/icon.png");
    private static final int CARD_OVERLAY_Z = 3500;
    private static final int TOOLTIP_Z = 4000;

    private final ClientCatalogEntry entry;
    private final CatalogModelMetadata metadata;
    private final CustomGuiPlayerEntity entity;
    private final java.util.function.BooleanSupplier authorizationRequired;
    private final SelectionHandler selection;
    private final RenderTargetHandler openRenderTarget;
    private final Component pathName;
    private final CatalogModelCardState state;
    private final java.util.function.BooleanSupplier navigation;
    private final int slot;

    public CatalogModelButton(int x, int y, ClientCatalogEntry entry,
        java.util.function.BooleanSupplier authorizationRequired, CatalogPageFrame frame,
        ClientDemandCoordinator.PageScope page, CustomGuiPlayerEntity entity, SelectionHandler selection,
        RenderTargetHandler openRenderTarget, java.util.function.BooleanSupplier navigation) {
        this(x, y, entry, authorizationRequired, frame, page, entity, selection, openRenderTarget, navigation, 0);
    }

    public CatalogModelButton(int x, int y, ClientCatalogEntry entry,
        java.util.function.BooleanSupplier authorizationRequired, CatalogPageFrame frame,
        ClientDemandCoordinator.PageScope page, CustomGuiPlayerEntity entity, SelectionHandler selection,
        RenderTargetHandler openRenderTarget, java.util.function.BooleanSupplier navigation, int slot) {
        super(x, y, 52, 90, name(CatalogModelMetadata.from(entry)), ignored -> {
        }, DEFAULT_NARRATION);
        this.slot = slot;
        this.entry = entry;
        this.metadata = CatalogModelMetadata.from(entry);
        this.entity = entity;
        this.authorizationRequired = authorizationRequired;
        this.selection = selection;
        this.openRenderTarget = openRenderTarget;
        this.navigation = navigation;
        this.pathName = Component.literal(ModelIdUtil.getFileNameFromPath(metadata.path()));
        this.state = new CatalogModelCardState(frame, page, entry, entity);
    }

    public ModelId modelHash() {
        return entry.modelHash();
    }

    public @Nullable ModelRenderTarget renderTarget() {
        return state.renderTarget();
    }

    public SelectionTarget target() {
        return state.target();
    }

    @Override
    public boolean containsPointer(double mouseX, double mouseY) {
        return isMouseOver(mouseX, mouseY);
    }

    @Override
    public Component getMessage() {
        return ClientConfig.SHOW_MODEL_ID_FIRST.get() ? pathName : super.getMessage();
    }

    @Override
    public void onPress(net.minecraft.client.input.InputWithModifiers input) {
        if (!authorizationRequired.getAsBoolean()) {
            selection.select(entry.modelHash(), metadata.defaultTexture());
        }
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();
        if (isMouseOver(mouseX, mouseY) && Minecraft.getInstance() != null && Minecraft.getInstance().hasControlDown()
            && CatalogCardActions.click(true, button, metadata.path(), entry,
                Minecraft.getInstance().hasSingleplayerServer(),
                value -> Minecraft.getInstance().keyboardHandler.setClipboard(value),
                CatalogModelButton::openDirectory))
            return true;
        if (button == 1 && isMouseOver(mouseX, mouseY) && !authorizationRequired.getAsBoolean()
            && navigation.getAsBoolean()) {
            openRenderTarget.open(target());
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    private static void openDirectory(java.nio.file.Path directory) {
        try {
            if (!java.nio.file.Files.readAttributes(directory, java.nio.file.attribute.BasicFileAttributes.class)
                .isDirectory())
                throw new java.io.IOException("Model entry directory is unavailable");
            Util.getPlatform().openFile(directory.toFile());
        } catch (java.io.IOException | RuntimeException failure) {
            YesSteveModel.LOGGER.error("Failed to open model entry directory", failure);
            var player = Minecraft.getInstance().player;
            if (player != null)
                player.sendSystemMessage(Component.literal("Unable to open the model directory"));
        }
    }

    @Override
    public void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        var color = authorizationRequired.getAsBoolean() ? 0x7F000000 : 0xFF434242;
        RenderUtil.fillGradient(graphics, getX(), getY(), getX() + width, getY() + height, color, color);
        switch (state.presentation()) {
            case MODEL -> {
                renderImage(graphics, state.background());
                renderEntity(graphics);
                renderImage(graphics, state.foreground());
            }
            case IMAGE -> renderImage(graphics, state.preview());
            case PREPARING -> renderLoading(graphics);
            case ABSENT -> RenderUtil.drawCenteredString(graphics, Minecraft.getInstance().font, "?",
                getX() + width / 2, getY() + (height - 20) / 2, 0xFFAAAAAA);
            case FAILED -> RenderUtil.drawCenteredString(graphics, Minecraft.getInstance().font, "!",
                getX() + width / 2, getY() + (height - 20) / 2, 0xFFFF5555);
            case IDLE -> {
            }
        }
        renderName(graphics);
        renderState(graphics);
    }

    public void renderTooltip(GuiGraphicsExtractor graphics, Screen screen, int mouseX, int mouseY) {
        if (!isHovered()) {
            return;
        }
        var locale = Minecraft.getInstance().getLanguageManager().getSelected();
        var input = CatalogModelTooltipFormatter.input(metadata, entry, locale, state.loadError());
        var player = Minecraft.getInstance().player;
        var lines = CatalogModelTooltipFormatter.format(input, Minecraft.getInstance().hasShiftDown(),
            Component::translatable, state.presentation() == CatalogModelCardState.Presentation.ABSENT,
            player != null && com.elfmcys.ysm.util.CommandUtil.hasPermission(player, 2));
        graphics.setComponentTooltipForNextFrame(Minecraft.getInstance().font, lines, mouseX, mouseY);
    }

    @Override
    public void close() {
        state.close();
        // Card-exclusive entity: release on close (remove ticker + clean up resources)
        entity.retire();
    }

    private void renderEntity(GuiGraphicsExtractor graphics) {
        RenderUtil.pushScissor(graphics, getX(), getY(), getX() + width, getY() + height - 20);
        try {
            RenderUtil.renderModelInGui(graphics,
                new net.minecraft.client.gui.navigation.ScreenRectangle(getX(), getY(), width, height - 20), 30.0F,
                Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true), entity,
                RegisterEntityRenderersEvent.getPlayerRenderer(),
                metadata.info().getSettings().disablePreviewRotation(), true,
                YsmPreviewRenderState.Lane.modelCard(slot));
        } finally {
            RenderUtil.popScissor(graphics);
        }
    }

    @Override
    public CatalogModelCardState prepareFrame(float partialTick, int mouseX, int mouseY, long now) {
        state.captureInput(partialTick, isMouseOver(mouseX, mouseY), isFocused(), now,
            metadata.info().getSettings().disablePreviewRotation());
        return state;
    }

    private void renderImage(GuiGraphicsExtractor graphics, @Nullable TextureHolder image) {
        if (image == null) {
            return;
        }
        graphics.blit(image.id(), getX(), getY(), 0, 0, width, height, width, height);
    }

    private void renderLoading(GuiGraphicsExtractor graphics) {
        var phase = (int)((Util.getMillis() / 250L) % 4L);
        var dots = ".".repeat(phase);
        RenderUtil.drawCenteredString(graphics, Minecraft.getInstance().font, dots, getX() + width / 2,
            getY() + (height - 20) / 2, 0xFFF3EFE0);
    }

    private void renderName(GuiGraphicsExtractor graphics) {
        Font font = Minecraft.getInstance().font;
        List<FormattedCharSequence> split = font.split(getMessage(), 45);
        if (split.size() > 1) {
            graphics.centeredText(font, split.get(0), getX() + width / 2, getY() + height - 19, 0xFFF3EFE0);
            graphics.centeredText(font, split.get(1), getX() + width / 2, getY() + height - 10, 0xFFF3EFE0);
        } else {
            graphics.centeredText(font, getMessage(), getX() + width / 2, getY() + height - 15, 0xFFF3EFE0);
        }
    }

    private void renderState(GuiGraphicsExtractor graphics) {
        var z = CARD_OVERLAY_Z;
        if (!authorizationRequired.getAsBoolean() && isHoveredOrFocused() && navigation.getAsBoolean()) {
            RenderUtil.fillGradient(graphics, getX(), getY() + 1, getX() + 1, getY() + height - 1, 0xFFF3EFE0,
                0xFFF3EFE0);
            RenderUtil.fillGradient(graphics, getX(), getY(), getX() + width, getY() + 1, 0xFFF3EFE0, 0xFFF3EFE0);
            RenderUtil.fillGradient(graphics, getX() + width - 1, getY() + 1, getX() + width, getY() + height - 1,
                0xFFF3EFE0, 0xFFF3EFE0);
            RenderUtil.fillGradient(graphics, getX(), getY() + height - 1, getX() + width, getY() + height, 0xFFF3EFE0,
                0xFFF3EFE0);
        }
        if (authorizationRequired.getAsBoolean()) {
            RenderUtil.fillGradient(graphics, getX(), getY(), getX() + width, getY() + height, 0x9F222222, 0x9F222222);
        }
        var selection = com.elfmcys.ysm.model.service.ClientModelService.instance().selection();
        if (selection != null && selection.favourite(entry.modelHash()))
            graphics.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, ICON, getX() + width - 14, getY(),
                0, 0, 16, 16, 256, 256);
    }

    private static Component name(CatalogModelMetadata metadata) {
        return Component.literal(CatalogModelTooltipFormatter.displayName(metadata,
            Minecraft.getInstance().getLanguageManager().getSelected()));
    }

    @FunctionalInterface
    public interface SelectionHandler {
        void select(ModelId hash, String defaultTexture);
    }

    @FunctionalInterface
    public interface RenderTargetHandler {
        void open(SelectionTarget target);
    }
}
