package com.ns.taczsoundfix.mixin;

import com.ns.taczsoundfix.TaczCompat;
import com.ns.taczsoundfix.TaczSoundFix;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/**
 * 只在 TACZ >= 1.2 存在时应用 Mixin。
 *
 * <p>低版本 TACZ 的音效方法签名不同，注入会直接让游戏崩在启动阶段；
 * 这里先判断版本，不满足就一个 Mixin 都不应用，模组安静地什么都不做。
 */
public final class SoundFixMixinPlugin implements IMixinConfigPlugin {

    @Override
    public void onLoad(String mixinPackage) {
        TaczSoundFix.LOGGER.info("[taczsoundfix] mixin config loaded | tacz={} supported={}",
                TaczCompat.version(), TaczCompat.supported());
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return TaczCompat.supported();
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
