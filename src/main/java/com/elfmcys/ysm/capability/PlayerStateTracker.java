package com.elfmcys.ysm.capability;

import com.elfmcys.ysm.client.entity.HumanoidStateTracker;
import com.elfmcys.ysm.event.LivingShieldBlockEvent;
import com.elfmcys.ysm.expression.host.PlayerQueryAccess;
import com.elfmcys.ysm.expression.host.PlayerQueryProjection;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

public class PlayerStateTracker extends HumanoidStateTracker<Player> {
    private final boolean localPlayer;
    private final PlayerQueryAccess query;

    private static float YAW_SPEED;
    private static float LAST_YAW;

    public PlayerStateTracker(Player player, boolean localPlayer) {
        super(player);
        this.localPlayer = localPlayer;
        this.query = (PlayerQueryAccess)player;
    }

    @Override
    public void reset() {
        super.reset();

        query.ysm$playerQueryProjection(PlayerQueryProjection.MISSING);
    }

    public boolean isFlying() {
        if (localPlayer) {
            return entity.getAbilities().flying;
        }
        return Boolean.TRUE.equals(query.ysm$playerQueryProjection().flying());
    }

    public int expLevel() {
        return (int)query.ysm$playerQueryProjection().experienceLevel();
    }

    public int health() {
        return (int)query.ysm$playerQueryProjection().health();
    }

    public int maxHealth() {
        return (int)query.ysm$playerQueryProjection().maxHealth();
    }

    public int foodLevel() {
        return (int)query.ysm$playerQueryProjection().foodLevel();
    }

    public float xxa() {
        return query.ysm$playerQueryProjection().xxa();
    }

    public float yya() {
        return query.ysm$playerQueryProjection().yya();
    }

    public float zza() {
        return query.ysm$playerQueryProjection().zza();
    }

    public boolean inShieldBlockCooldown() {
        if (localPlayer) {
            return LivingShieldBlockEvent.inShieldBlockCooldown(entity);
        }
        return Boolean.TRUE.equals(query.ysm$playerQueryProjection().shieldCooldown());
    }

    public byte getEffectLevel(Holder<MobEffect> effect) {
        if (localPlayer) {
            var instance = entity.getEffect(effect);
            return instance != null ? (byte)(instance.getAmplifier() + 1) : 0;
        } else {
            return (byte)query.ysm$playerQueryProjection().effectLevel(effect.value());
        }
    }

    @Override
    protected void updateEntityTickData(int previousTick, int currentTick) {
        if (localPlayer) {
            updateLocalPlayerYawSpeed(entity, previousTick, currentTick);
        }
        super.updateEntityTickData(previousTick, currentTick);
    }

    private static void updateLocalPlayerYawSpeed(Player entity, int previousTick, int currentTick) {
        float yaw = entity.getYRot(); // Local player yRot updates every frame; no need to handle partialTicks
        YAW_SPEED = currentTick > previousTick ? (yaw - LAST_YAW) * 20 / (currentTick - previousTick) : 0;
        LAST_YAW = yaw;
    }

    public static float getLocalPlayerYawSpeed() {
        return YAW_SPEED;
    }
}
