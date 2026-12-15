package com.elfmcys.ysm.client.event;

import com.elfmcys.ysm.YesSteveModel;
import com.elfmcys.ysm.client.ClientStartup;
import com.elfmcys.ysm.client.gui.overlay.DebugAnimationScreen;
import com.elfmcys.ysm.client.gui.overlay.ExtraPlayerScreen;
import com.elfmcys.ysm.client.gui.overlay.LoadingStateScreen;
import com.elfmcys.ysm.client.gui.overlay.TraceOverlay;
import com.elfmcys.ysm.client.input.AnimationRouletteKey;
import com.elfmcys.ysm.client.input.DebugAnimationKey;
import com.elfmcys.ysm.client.input.ExtraAnimationKey;
import com.elfmcys.ysm.client.input.ExtraPlayerConfigKey;
import com.elfmcys.ysm.client.input.PlayerModelScreenKey;
import com.elfmcys.ysm.model.ModelRuntime;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.resources.Identifier;

public class ClientSetupEvent {
    public static void onClientSetup() {
        if (YesSteveModel.isAvailable()) {
            ClientStartup.start(ModelRuntime.system());
        }
    }

    public static void registerKeyMappings() {
        KeyMappingHelper.registerKeyMapping(PlayerModelScreenKey.PLAYER_MODEL_KEY);
        PlayerModelScreenKey.register();

        if (!YesSteveModel.isAvailable()) {
            return;
        }
        KeyMappingHelper.registerKeyMapping(AnimationRouletteKey.ANIMATION_ROULETTE_KEY);
        KeyMappingHelper.registerKeyMapping(AnimationRouletteKey.LOCK_ROULETTE_KEY);
        KeyMappingHelper.registerKeyMapping(DebugAnimationKey.DEBUG_ANIMATION_KEY);
        KeyMappingHelper.registerKeyMapping(ExtraPlayerConfigKey.EXTRA_PLAYER_RENDER_KEY);
        AnimationRouletteKey.register();
        DebugAnimationKey.register();
        ExtraPlayerConfigKey.register();
        ExtraAnimationKey.register();
    }

    public static void registerGuiOverlays() {
        if (!YesSteveModel.isAvailable()) {
            return;
        }
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(YesSteveModel.MOD_ID, "ysm_debug_info"),
            DebugAnimationScreen.getHudElement());
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(YesSteveModel.MOD_ID, "ysm_extra_player"),
            new ExtraPlayerScreen());
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(YesSteveModel.MOD_ID, "ysm_loading_state"),
            new LoadingStateScreen());
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(YesSteveModel.MOD_ID, "ysm_trace"),
            TraceOverlay.get().getHudElement());
    }
}
