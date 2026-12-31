package com.elfmcys.ysm.mixin.client;

import com.elfmcys.ysm.client.renderer.RenderStateEntityLink;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * Attach entity reference directly on render state (recreated every frame and GC'd, avoiding static Map leaks).
 */
@Mixin(EntityRenderState.class)
public abstract class EntityRenderStateLinkMixin implements RenderStateEntityLink.Holder {
    @Unique
    @Nullable
    private Entity ysm$entity;

    @Unique
    private float ysm$partialTick = 1.0F;

    @Override
    public void ysm$link(Entity entity, float partialTick) {
        this.ysm$entity = entity;
        this.ysm$partialTick = partialTick;
    }

    @Override
    @Nullable
    public Entity ysm$linkedEntity() {
        return this.ysm$entity;
    }

    @Override
    public float ysm$linkedPartialTick() {
        return this.ysm$partialTick;
    }
}
