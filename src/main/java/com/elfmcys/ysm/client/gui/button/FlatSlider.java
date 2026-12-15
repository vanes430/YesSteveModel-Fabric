package com.elfmcys.ysm.client.gui.button;

import com.elfmcys.ysm.YesSteveModel;
import com.elfmcys.ysm.client.entity.AnimatableEntity;
import com.elfmcys.ysm.info.roulette.forms.ConfigActionRoute;
import com.elfmcys.ysm.model.service.ClientModelActions;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

import java.text.DecimalFormat;

public class FlatSlider extends AbstractSliderButton implements IConfigFormsButton {
    private static final Identifier BUTTON_TEXTURE =
        Identifier.fromNamespaceAndPath(YesSteveModel.MOD_ID, "texture/roulette.png");
    private static final DecimalFormat DECIMAL_FORMAT = new DecimalFormat("#.##");
    private final AnimatableEntity<?> animatableEntity;
    private final long expressionGeneration;
    private final ConfigActionRoute route;
    private final Component prefix;
    private final double min;
    private final double max;
    private final double step;

    public FlatSlider(int x, int y, Component prefix, double currentValue, AnimatableEntity<?> animatableEntity,
        long expressionGeneration, ConfigActionRoute route, double step, double min, double max) {
        super(x, y, 115, 15, prefix, Mth.clamp((currentValue - min) / (max - min), 0, 1));
        this.prefix = prefix;
        this.animatableEntity = animatableEntity;
        this.expressionGeneration = expressionGeneration;
        this.route = route;
        this.step = step;
        this.min = min;
        this.max = max;
        updateMessage();
    }

    public double getValue() {
        double value = this.value * (max - min) + min;
        if (step > 0) {
            value = Math.round(value / step) * step;
        }
        return Mth.clamp(value, min, max);
    }

    public String getValueString() {
        return DECIMAL_FORMAT.format(getValue());
    }

    public void setDisplayedValue(double value) {
        this.value = Mth.clamp((value - min) / (max - min), 0, 1);
        updateMessage();
    }

    @Override
    protected void updateMessage() {
        setMessage(Component.empty().append(prefix).append(": " + getValueString()));
    }

    @Override
    protected void applyValue() {
        this.value = Mth.clamp((getValue() - min) / (max - min), 0, 1);
        try {
            ClientModelActions.submitConfigFloat(animatableEntity, expressionGeneration, route, (float)getValue());
        } catch (RuntimeException exception) {
            YesSteveModel.LOGGER.error(exception);
        }
        updateMessage();
    }

    @Override
    public void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        int v = 24 + (isHoveredOrFocused() ? 20 : 0);
        graphics.blit(RenderPipelines.GUI_TEXTURED, BUTTON_TEXTURE, getX(), getY(), 0, v, width, height, 256, 256);
        int handleX = getX() + (int)(value * (width - 8));
        graphics.blit(RenderPipelines.GUI_TEXTURED, BUTTON_TEXTURE, handleX, getY(), 0, v, 8, height, 256, 256);
        extractScrollingStringOverContents(
            graphics.textRendererForWidget(this, GuiGraphicsExtractor.HoveredTextEffects.NONE), getMessage(), 2);
    }
}
