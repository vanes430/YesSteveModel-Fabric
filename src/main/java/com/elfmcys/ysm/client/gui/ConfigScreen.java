package com.elfmcys.ysm.client.gui;

import com.elfmcys.ysm.config.ClientConfig;
import com.elfmcys.ysm.config.ExtraPlayerScreenConfig;
import com.elfmcys.ysm.config.LoadingStateScreenConfig;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

/** Simple settings page: one labelled row per option, vanilla widgets only. */
public class ConfigScreen extends ModelScreen {
    @Nullable
    private final PlayerModelScreen parent;

    public ConfigScreen(@Nullable PlayerModelScreen parent) {
        super(Component.literal("YSM Settings"), parent);
        this.parent = parent;
    }

    @Override
    protected void init() {
        int x = (width - 420) / 2;
        int y = (height - 320) / 2;

        var title = new StringWidget(Component.translatable("gui.yes_steve_model.config.title"), font);
        title.setPosition(x + 5, y + 6);
        title.setMaxWidth(200);
        addRenderableWidget(title);
        addRenderableWidget(Button.builder(Component.translatable("gui.yes_steve_model.model.return"),
            button -> showScreen(parent)).bounds(x + 325, y + 2, 90, 20).build());

        addRenderableWidget(new VolumeSlider(x + 5, y + 32, 330));

        int row = y + 60;
        row = checkbox(x, row, "show_model_id_first", ClientConfig.SHOW_MODEL_ID_FIRST);
        row = checkbox(x, row, "disable_self_model", ClientConfig.DISABLE_SELF_MODEL);
        row = checkbox(x, row, "disable_other_model", ClientConfig.DISABLE_OTHER_MODEL);
        row = checkbox(x, row, "print_animation_roulette_msg", ClientConfig.PRINT_ANIMATION_ROULETTE_MSG);
        row = checkbox(x, row, "disable_self_hands", ClientConfig.DISABLE_SELF_HANDS);
        row = checkbox(x, row, "disable_player_render", ExtraPlayerScreenConfig.DISABLE_PLAYER_RENDER);
        row = checkbox(x, row, "disable_projectile_model", ClientConfig.DISABLE_PROJECTILE_MODEL);
        row = checkbox(x, row, "disable_vehicle_model", ClientConfig.DISABLE_VEHICLE_MODEL);
        row = checkbox(x, row, "disable_external_first_person_anim", ClientConfig.DISABLE_EXTERNAL_FIRST_PERSON_ANIM);
        row = checkbox(x, row, "disable_loading_state_screen", LoadingStateScreenConfig.DISABLE_LOADING_STATE_SCREEN);
        row = checkbox(x, row, "use_compatibility_renderer", ClientConfig.USE_COMPATIBILITY_RENDERER);

        var positionLabel = new StringWidget(
            Component.translatable("gui.yes_steve_model.config.loading_state_position"), font);
        positionLabel.setPosition(x + 5, row + 6);
        positionLabel.setMaxWidth(200);
        addRenderableWidget(positionLabel);
        addRenderableWidget(CycleButton.<LoadingStateScreenConfig.Position>builder(
            position -> Component.translatable("gui.yes_steve_model.config.loading_state_position."
                + position.name().toLowerCase()),
            () -> LoadingStateScreenConfig.LOADING_STATE_POSITION.get())
            .withValues(LoadingStateScreenConfig.Position.values())
            .displayOnlyValue()
            .create(x + 215, row, 120, 20, Component.translatable("gui.yes_steve_model.config.loading_state_position"),
                (button, position) -> LoadingStateScreenConfig.LOADING_STATE_POSITION.set(position)));
    }

    private int checkbox(int x, int y, String key, com.elfmcys.ysm.config.spec.YsmConfigSpec.BooleanValue config) {
        addRenderableWidget(Checkbox
            .builder(Component.translatable("gui.yes_steve_model.config." + key), font)
            .pos(x + 5, y).maxWidth(400).selected(config.get())
            .onValueChange((checkbox, selected) -> config.set(selected)).build());
        return y + 20;
    }

    private static class VolumeSlider extends AbstractSliderButton {
        VolumeSlider(int x, int y, int width) {
            super(x, y, width, DEFAULT_HEIGHT, Component.empty(),
                Mth.clamp(ClientConfig.SOUND_VOLUME.get() / 100.0, 0, 1));
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.empty().append(Component.translatable("gui.yes_steve_model.config.sound_volume"))
                .append(": " + (int)(this.value * 100) + "%"));
        }

        @Override
        protected void applyValue() {
            ClientConfig.SOUND_VOLUME.set(this.value * 100);
            updateMessage();
        }
    }
}
