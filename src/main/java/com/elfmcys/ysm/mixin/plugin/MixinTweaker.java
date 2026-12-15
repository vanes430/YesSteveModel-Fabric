package com.elfmcys.ysm.mixin.plugin;

import com.elfmcys.ysm.client.compat.create.CreateCompat;
import com.elfmcys.ysm.client.compat.parcool.ParCoolCompat;
import com.google.common.collect.Lists;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

public class MixinTweaker implements IMixinConfigPlugin {
    public MixinTweaker() {
        ParCoolCompat.init();
        CreateCompat.init();
    }

    @Override
    public void onLoad(String mixinPackage) {}

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return true;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}

    @Override
    public List<String> getMixins() {
        if (FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT) {
            List<String> list = Lists.newArrayList();

            if (FabricLoader.getInstance().isDevelopmentEnvironment()) {
                list.add("client.TextureManagerMixin");
            }

            if (ParCoolCompat.isInstalled()) {
                list.add("client.parcool.AnimationAccessor");
                list.add("client.parcool.DodgeAnimatorAccessor");
                list.add("client.parcool.FlippingAnimatorAccessor");
                list.add("client.parcool.HorizontalWallRunAnimatorAccessor");
                list.add("client.parcool.RollAnimatorAccessor");
                list.add("client.parcool.SpeedVaultAnimatorAccessor");
                list.add("client.parcool.WallJumpAnimatorAccessor");
            }

            if (CreateCompat.isInstalled()) {
                list.add("client.create.PlayerSkyhookRendererAccessor");
            }

            if (list.isEmpty()) {
                return null;
            } else {
                return list;
            }
        }
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
}
