package com.elfmcys.ysm.client.compat.curios;

import com.elfmcys.ysm.api.annotation.MolangDependency;
import com.elfmcys.ysm.api.molang.MolangContextView;
import com.elfmcys.ysm.api.molang.MolangEffect;
import com.elfmcys.ysm.client.entity.AnimatableEntity;
import com.elfmcys.ysm.expression.annotation.BuiltinComponent;
import com.elfmcys.ysm.expression.annotation.BuiltinFunction;
import com.elfmcys.ysm.expression.host.EntityComponent;
import net.minecraft.world.entity.LivingEntity;

@BuiltinComponent(value = "ysm", dependencies = @MolangDependency(modId = "curios"))
public final class CuriosBuiltins implements EntityComponent<LivingEntity> {
    public CuriosBuiltins(AnimatableEntity<LivingEntity> owner) {}

    @BuiltinFunction("has_any_curios")
    public static Boolean hasAnyCurios(MolangContextView<LivingEntity> context, int argc, String slotType,
        String... names) {
        return valid(slotType, names) ? false : null;
    }

    @BuiltinFunction(value = "has_any_curios_with_all_tags", minArgs = 2)
    public static Boolean hasAnyCuriosWithAllTags(MolangContextView<LivingEntity> context, int argc, String slotType,
        String... names) {
        return valid(slotType, names) ? false : null;
    }

    @BuiltinFunction(value = "has_any_curios_with_any_tag", minArgs = 2)
    public static Boolean hasAnyCuriosWithAnyTag(MolangContextView<LivingEntity> context, int argc, String slotType,
        String... names) {
        return valid(slotType, names) ? false : null;
    }

    @BuiltinFunction(value = "dump_curios", alwaysOrigin = true, effect = MolangEffect.ACTION)
    public void dumpCurios(MolangContextView<LivingEntity> context) {}

    private static boolean valid(String slotType, String... names) {
        if (slotType.isEmpty()) {
            return false;
        }
        for (String name : names) {
            if (net.minecraft.resources.Identifier.tryParse(name) == null) {
                return false;
            }
        }
        return true;
    }
}
