package com.elfmcys.ysm.model.service;

import com.elfmcys.ysm.capability.PlayerAnimatableCapability;
import com.elfmcys.ysm.client.entity.AnimatableEntity;
import com.elfmcys.ysm.expression.inventory.ProgramRole;
import com.elfmcys.ysm.info.roulette.forms.ConfigActionRoute;
import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.Nullable;

/** Qualifies client actions against the live installation before executing them locally. */
public final class ClientModelActions {
    private ClientModelActions() {}

    /** The installation that supplied the options, retained while the roulette is open. */
    public record AnimationSource(PlayerAnimatableCapability player, @Nullable Object operation, long generation) {
        private boolean canAct() {
            if (player.getEntity() != Minecraft.getInstance().player)
                return false;
            player.waitForAsyncUpdate();
            return player.installedSelectionOperation() == operation
                && player.getExpressionRuntime().generation() == generation;
        }
    }

    public static AnimationSource animationSource(PlayerAnimatableCapability player) {
        player.waitForAsyncUpdate();
        return new AnimationSource(player, player.installedSelectionOperation(),
            player.getExpressionRuntime().generation());
    }

    public static boolean playSelfAnimation(AnimationSource source, String animation) {
        if (!source.canAct())
            return false;
        source.player().playExtraAnimation(animation);
        return true;
    }

    public static void stopSelfAnimation(AnimationSource source) {
        if (source.canAct()) {
            source.player().stopExtraAnimation();
        }
    }

    public static void submitConfigBoolean(AnimatableEntity<?> animatable, long generation, ConfigActionRoute route,
        boolean value) {
        var runtime = validate(animatable, generation);
        runtime.validateConfigAction(generation, route.location(), ProgramRole.CONFIG_WRITE_BOOL, "write");
        animatable.writeConfigBoolean(generation, route, value);
    }

    public static void submitConfigFloat(AnimatableEntity<?> animatable, long generation, ConfigActionRoute route,
        float value) {
        if (!Float.isFinite(value)) {
            throw new IllegalArgumentException("config F32 value must be finite");
        }
        var runtime = validate(animatable, generation);
        runtime.validateConfigAction(generation, route.location(), ProgramRole.CONFIG_WRITE_F32, "write");
        animatable.writeConfigFloat(generation, route, value);
    }

    public static void submitConfigLabel(AnimatableEntity<?> animatable, long generation, ConfigActionRoute route,
        String labelName, int labelIndex) {
        var runtime = validate(animatable, generation);
        runtime.validateConfigAction(generation, route.labelLocation(), ProgramRole.CONFIG_LABEL_ACTION,
            route.labelDiscriminator(labelName, labelIndex));
        animatable.executeConfigLabel(generation, route, labelName, labelIndex);
    }

    private static com.elfmcys.ysm.expression.aot.EntityExpressionRuntime validate(AnimatableEntity<?> animatable,
        long generation) {
        animatable.waitForAsyncUpdate();
        var runtime = animatable.getExpressionRuntime();
        if (generation <= 0 || runtime.generation() != generation) {
            throw new IllegalStateException("config action belongs to a stale entity generation");
        }
        if (animatable.getModelRenderTarget() == null)
            throw new IllegalStateException("entity has no consumer render target");
        return runtime;
    }
}
