package com.elfmcys.ysm.client.gui.button;

import com.elfmcys.ysm.util.RenderUtil;
import com.elfmcys.ysm.client.gui.PreviewRenderHost;
import com.elfmcys.ysm.model.selection.SelectionTarget;
import net.minecraft.util.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

public final class CatalogTextureButton extends Button implements AutoCloseable {
    public static final int WIDTH = 54;
    public static final int PREVIEW_HEIGHT = 82;
    public static final int BACKGROUND = 0xFF434242;
    private static final int HEIGHT = PREVIEW_HEIGHT + 20;
    private static final int CARD_OVERLAY_Z = 3500;
    private static final int TEXT_COLOR = 0xFFF3EFE0;

    private final SelectionTarget target;
    private @Nullable PreviewRenderHost.Image preview;
    private boolean failed;

    public CatalogTextureButton(SelectionTarget target, Component name, Consumer<SelectionTarget> select) {
        super(0, 0, WIDTH, HEIGHT, name, ignored -> select.accept(target), DEFAULT_NARRATION);
        this.target = target;
    }

    public SelectionTarget target() {
        return target;
    }

    public void setPreview(PreviewRenderHost.Image image) {
        preview = image;
    }

    public void failPreview() {
        failed = true;
    }

    @Override
    public void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        int x = getX();
        int y = getY();
        RenderUtil.fillGradient(graphics, x, y, x + width, y + height, BACKGROUND, BACKGROUND);
        if (preview != null) {
            preview.draw(graphics, x, y, width, PREVIEW_HEIGHT);
        } else {
            var status = failed ? "!" : ".".repeat((int)((Util.getMillis() / 250L) % 4L));
            RenderUtil.drawCenteredString(graphics, Minecraft.getInstance().font, status, x + width / 2,
                y + PREVIEW_HEIGHT / 2, failed ? 0xFFFF5555 : TEXT_COLOR);
        }
        renderName(graphics);
        if (isHoveredOrFocused()) {
            RenderUtil.fillGradient(graphics, x, y + 1, x + 1, y + height - 1, TEXT_COLOR, TEXT_COLOR);
            RenderUtil.fillGradient(graphics, x, y, x + width, y + 1, TEXT_COLOR, TEXT_COLOR);
            RenderUtil.fillGradient(graphics, x + width - 1, y + 1, x + width, y + height - 1, TEXT_COLOR, TEXT_COLOR);
            RenderUtil.fillGradient(graphics, x, y + height - 1, x + width, y + height, TEXT_COLOR, TEXT_COLOR);
        }
    }

    private void renderName(GuiGraphicsExtractor graphics) {
        var font = Minecraft.getInstance().font;
        var name = getMessage();
        var lines = font.split(name, width - 4);
        int center = getX() + width / 2;
        int bottom = getY() + height;
        if (lines.size() > 1) {
            RenderUtil.drawCenteredString(graphics, font, lines.get(0), center, bottom - 19, TEXT_COLOR);
            RenderUtil.drawCenteredString(graphics, font, lines.get(1), center, bottom - 10, TEXT_COLOR);
        } else {
            RenderUtil.drawCenteredString(graphics, font, name, center, bottom - 15, TEXT_COLOR);
        }
    }

    @Override
    public void close() {
        if (preview != null) {
            preview.close();
            preview = null;
        }
    }
}
