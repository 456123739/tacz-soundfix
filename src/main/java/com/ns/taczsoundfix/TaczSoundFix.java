package com.ns.taczsoundfix;

import com.mojang.logging.LogUtils;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import org.slf4j.Logger;

/**
 * TACZ 音效修复（1.20.1 Forge）。
 *
 * <p>本模组只做一件事：让 TACZ（以及基于 TACZ 动画/音效系统的附属模组，例如 lrtactical）
 * 播放的「物品音效」跟着它所属的物品/动画一起结束。它不修改任何模组的资源，
 * 不替换任何声音，只在以下两种时刻把已经不该继续播放的声音停掉：
 *
 * <ol>
 *   <li>主手物品变了（切枪、切到别的物品）——上一个物品的声音立刻停；</li>
 *   <li>播放这段声音的动画被打断（检视被射击/瞄准/蓄力/卸弹打断、被换弹顶掉等）——声音立刻停。</li>
 * </ol>
 *
 * <p>没有安装 TACZ（或版本低于 1.2）时本模组完全不做事：Mixin 不应用、事件不注册。
 */
@Mod(TaczSoundFix.MODID)
public final class TaczSoundFix {

    public static final String MODID = "taczsoundfix";

    public static final Logger LOGGER = LogUtils.getLogger();

    public TaczSoundFix() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, SoundFixConfig.SPEC);
        // 这两行是「模组到底有没有进游戏」的唯一可靠证据：
        // 只要 JAR 在 mods 目录里，它们一定出现。
        LOGGER.info("[taczsoundfix] mixin config loaded | tacz={} supported={}",
                TaczCompat.version(), TaczCompat.supported());
        LOGGER.info("[taczsoundfix] {} loaded | tacz={} active={}",
                ownVersion(), TaczCompat.version(), TaczCompat.supported());
    }

    private static String ownVersion() {
        return ModList.get().getModContainerById(MODID)
                .map(container -> container.getModInfo().getVersion().toString())
                .orElse("dev");
    }
}
