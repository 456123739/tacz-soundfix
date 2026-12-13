package com.ns.taczsoundfix.client;

import com.ns.taczsoundfix.SoundFixConfig;
import com.ns.taczsoundfix.TaczCompat;
import com.ns.taczsoundfix.TaczSoundFix;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * 客户端初始化（MOD 事件总线）。
 *
 * <p>两件事：
 * <ol>
 *   <li>把被 Mixin 注入的三个 TACZ 类强制加载一遍 —— Mixin 是在类第一次被加载时才注入的，
 *       注入点对不上（TACZ 换版本、方法改名）时，玩家要等到第一次开枪/检视才会看到异常。
 *       这里提前拉起来，失败会立刻出现在启动日志里，成功则留下一条明确的「3/3」。</li>
 *   <li>配置加载/重载后刷新缓存值（{@link ModConfigEvent} 走的是 MOD 总线）。</li>
 * </ol>
 *
 * <p>整个过程包在 try/catch 里：自检本身永远不能成为新的崩溃来源。
 */
@Mod.EventBusSubscriber(modid = TaczSoundFix.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ClientSetup {

    private static final String[] MIXIN_TARGETS = {
            "com.tacz.guns.client.sound.SoundPlayManager",
            "com.tacz.guns.api.client.animation.ObjectAnimationRunner",
            "com.tacz.guns.api.client.animation.AnimationController",
    };

    private ClientSetup() {
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        SoundFixConfig.refresh();
        if (!TaczCompat.supported()) {
            TaczSoundFix.LOGGER.info("[taczsoundfix] tacz={} 不在支持范围（需要 1.2.0+），本模组不做事",
                    TaczCompat.version());
            return;
        }
        int ok = 0;
        for (String name : MIXIN_TARGETS) {
            try {
                Class.forName(name, false, ClientSetup.class.getClassLoader());
                ok++;
            } catch (Throwable throwable) {
                TaczSoundFix.LOGGER.error("[taczsoundfix] mixin target missing: {}", name, throwable);
            }
        }
        TaczSoundFix.LOGGER.info("[taczsoundfix] mixin targets loaded {}/{}", ok, MIXIN_TARGETS.length);
    }

    @SubscribeEvent
    public static void onConfig(ModConfigEvent event) {
        SoundFixConfig.refresh();
    }
}
