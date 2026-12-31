package com.elfmcys.ysm.mixin.client;

import com.elfmcys.ysm.client.renderer.RenderStateEntityLink;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderDispatcher.class)
public class EntityRenderDispatcherExtractMixin {
    /**
     * In 26.1.2, EntityRenderState holds no entity reference; record it during extract for lookup in submit.
     */
    @Inject(method = "extractEntity", at = @At("RETURN"))
    private void ysm$recordEntity(Entity entity, float partialTick, CallbackInfoReturnable<EntityRenderState> cir) {
        RenderStateEntityLink.record(cir.getReturnValue(), entity, partialTick);
    }
}
