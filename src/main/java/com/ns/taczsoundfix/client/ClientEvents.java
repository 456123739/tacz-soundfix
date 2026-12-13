package com.ns.taczsoundfix.client;

import com.ns.taczsoundfix.TaczCompat;
import com.ns.taczsoundfix.TaczSoundFix;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 客户端事件（FORGE 总线）：每 tick 一次判定 + 退出/换世界时清空记录。 */
@Mod.EventBusSubscriber(modid = TaczSoundFix.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ClientEvents {

    /** TACZ 是否可用（第一次 tick 时算一次就够；不可用时本模组完全不碰 TACZ 的类）。 */
    private static Boolean active;

    private ClientEvents() {
    }

    private static boolean active() {
        if (active == null) {
            active = TaczCompat.supported();
        }
        return active;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END && active()) {
            SoundTracker.onClientTickEnd();
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        if (active()) {
            SoundTracker.clear();
        }
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide() && active()) {
            SoundTracker.clear();
        }
    }

}
