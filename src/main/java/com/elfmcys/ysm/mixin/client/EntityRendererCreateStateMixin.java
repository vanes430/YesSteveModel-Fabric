package com.elfmcys.ysm.mixin.client;

import com.elfmcys.ysm.client.renderer.RenderStateEntityLink;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * In 26.1.2, GUI paperdolls use {@code renderer.createRenderState(entity, partialTick)}, bypassing
 * EntityRenderDispatcher.extractEntity; link the entity during creation so the mixin can find it.
 */
@Mixin(EntityRenderer.class)
public class EntityRendererCreateStateMixin {
    @Inject(
        method = "createRenderState(Lnet/minecraft/world/entity/Entity;F)Lnet/minecraft/client/renderer/entity/state/EntityRenderState;",
        at = @At("RETURN"))
    private void ysm$linkCreatedState(Entity entity, float partialTick, CallbackInfoReturnable<EntityRenderState> cir) {
        RenderStateEntityLink.record(cir.getReturnValue(), entity, partialTick);
    }
}
