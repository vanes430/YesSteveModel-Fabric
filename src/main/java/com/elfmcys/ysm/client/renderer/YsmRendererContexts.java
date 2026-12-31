package com.elfmcys.ysm.client.renderer;

import com.elfmcys.ysm.mixin.client.EntityRenderDispatcherAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRendererProvider;

/**
 * In 26.1.2, all parts of EntityRendererProvider.Context are held by EntityRenderDispatcher; retrieve and assemble them via an accessor mixin to avoid maintaining a second copy of
 * resources like EquipmentAssetManager.
 */
public final class YsmRendererContexts {
    private static EntityRendererProvider.Context context;

    private YsmRendererContexts() {}

    public static EntityRendererProvider.Context get() {
        if (context == null) {
            Minecraft mc = Minecraft.getInstance();
            var dispatcher = mc.getEntityRenderDispatcher();
            var accessor = (EntityRenderDispatcherAccessor)dispatcher;
            context = new EntityRendererProvider.Context(dispatcher, accessor.ysm$blockModelResolver(),
                accessor.ysm$itemModelResolver(), accessor.ysm$mapRenderer(), mc.getResourceManager(),
                mc.getEntityModels(), accessor.ysm$equipmentAssets(), accessor.ysm$atlasManager(), mc.font,
                accessor.ysm$playerSkinRenderCache());
        }
        return context;
    }
}
