package com.elfmcys.ysm.client.renderer;

import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

/**
 * In 26.1.2, EntityRenderState no longer holds an entity reference; YSM links entity to render state during EntityRenderDispatcher.extractEntity for lookup in the submit stage.
 * <p>
 * The link is stored directly on the state object via {@code EntityRenderStateLinkMixin} (render states are recreated per frame and GC'd without leaks); this class is the static entry point.
 */
public final class RenderStateEntityLink {
    private RenderStateEntityLink() {}

    /**
     * Implemented by EntityRenderStateLinkMixin, attached to each render state object.
     */
    public interface Holder {
        void ysm$link(Entity entity, float partialTick);

        @Nullable
        Entity ysm$linkedEntity();

        float ysm$linkedPartialTick();
    }

    public static void record(EntityRenderState state, Entity entity, float partialTick) {
        if (state instanceof Holder holder) {
            holder.ysm$link(entity, partialTick);
        }
    }

    @Nullable
    public static Entity entityOf(EntityRenderState state) {
        return state instanceof Holder holder ? holder.ysm$linkedEntity() : null;
    }

    public static float partialTickOf(EntityRenderState state) {
        return state instanceof Holder holder ? holder.ysm$linkedPartialTick() : 1.0F;
    }
}
