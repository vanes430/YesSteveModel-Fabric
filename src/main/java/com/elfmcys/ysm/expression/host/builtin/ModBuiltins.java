package com.elfmcys.ysm.expression.host.builtin;

import com.elfmcys.ysm.api.molang.MolangContextView;
import com.elfmcys.ysm.client.entity.AnimatableEntity;
import com.elfmcys.ysm.expression.annotation.BuiltinComponent;
import com.elfmcys.ysm.expression.annotation.BuiltinFunction;
import com.elfmcys.ysm.expression.host.EntityComponent;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.entity.Entity;

@BuiltinComponent("ysm")
public final class ModBuiltins implements EntityComponent<Entity> {
    public ModBuiltins(AnimatableEntity<Entity> owner) {}

    @BuiltinFunction(value = "mod_version", alwaysOrigin = true)
    public String modVersion(MolangContextView<Entity> context, String modId) {
        return FabricLoader.getInstance().getModContainer(modId)
            .map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse("");
    }
}
