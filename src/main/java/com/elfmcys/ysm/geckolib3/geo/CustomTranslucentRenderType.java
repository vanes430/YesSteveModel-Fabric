package com.elfmcys.ysm.geckolib3.geo;

import net.minecraft.util.Util;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

import java.util.function.Function;

/**
 * In 26.1.2, RenderType is no longer subclassable (create is package-private); use a cached factory over entityTranslucent to keep call sites unchanged.
 */
public final class CustomTranslucentRenderType {
    private static final Function<Identifier, RenderType> CUSTOM_TRANSLUCENT =
        Util.memoize((Function<Identifier, RenderType>)RenderTypes::entityTranslucent);

    private CustomTranslucentRenderType() {}

    public static RenderType create(Identifier textureLocation) {
        return CUSTOM_TRANSLUCENT.apply(textureLocation);
    }
}
