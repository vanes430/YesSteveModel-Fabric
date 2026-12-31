package com.elfmcys.ysm.client.gui.button;

import com.elfmcys.ysm.YesSteveModel;
import com.elfmcys.ysm.client.entity.AnimatableEntity;
import com.elfmcys.ysm.info.roulette.forms.ConfigActionRoute;
import com.elfmcys.ysm.model.service.ClientModelActions;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.text.DecimalFormat;

/** Vanilla-styled slider for roulette config forms; submits on release like other config widgets. */
public class ConfigSlider extends AbstractSliderButton {
    private static final DecimalFormat DECIMAL_FORMAT = new DecimalFormat("#.##");
    private final AnimatableEntity<?> animatableEntity;
    private final long expressionGeneration;
    private final ConfigActionRoute route;
    private final Component prefix;
    private final double min;
    private final double max;
    private final double step;

    public ConfigSlider(int x, int y, int width, Component prefix, double currentValue,
        AnimatableEntity<?> animatableEntity, long expressionGeneration, ConfigActionRoute route, double step,
        double min, double max) {
        super(x, y, width, DEFAULT_HEIGHT, prefix, Mth.clamp((currentValue - min) / (max - min), 0, 1));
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
        try {
            ClientModelActions.submitConfigFloat(animatableEntity, expressionGeneration, route, (float)getValue());
        } catch (RuntimeException exception) {
            YesSteveModel.LOGGER.error(exception);
        }
        updateMessage();
    }
}
