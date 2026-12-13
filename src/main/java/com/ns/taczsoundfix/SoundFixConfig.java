package com.ns.taczsoundfix;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * 客户端配置（{@code config/taczsoundfix-client.toml}）。
 *
 * <p>取值在配置加载/重载时缓存到静态字段：Mixin 注入点在声音播放与每 tick 的判定里，
 * 不希望每次都走一遍 Forge 的配置查询。
 */
public final class SoundFixConfig {

    public static final ForgeConfigSpec SPEC;

    private static final ForgeConfigSpec.BooleanValue ENABLED;
    private static final ForgeConfigSpec.BooleanValue STOP_ON_ITEM_CHANGE;
    private static final ForgeConfigSpec.BooleanValue STOP_ON_ANIMATION_INTERRUPT;
    private static final ForgeConfigSpec.BooleanValue DEBUG_LOG;

    private static volatile boolean enabled = true;
    private static volatile boolean stopOnItemChange = true;
    private static volatile boolean stopOnAnimationInterrupt = true;
    private static volatile boolean debugLog = false;
    private static volatile boolean forcedDebug = false;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();

        builder.comment("TACZ sound fix settings.").push("general");

        ENABLED = builder
                .comment("Master switch. When false the mod does nothing at all.")
                .define("enabled", true);

        STOP_ON_ITEM_CHANGE = builder
                .comment("Stop sounds that belong to the previous held item when the main hand item changes.")
                .define("stop_on_item_change", true);

        STOP_ON_ANIMATION_INTERRUPT = builder
                .comment("Stop sounds whose owning animation was interrupted (e.g. inspect cut short by shooting/aiming).")
                .define("stop_on_animation_interrupt", true);

        DEBUG_LOG = builder
                .comment("Log every stopped sound with its reason (debug only).")
                .define("debug_log", false);

        builder.pop();

        SPEC = builder.build();
    }

    private SoundFixConfig() {
    }

    /** 配置加载/重载后刷新缓存值；读不到时保持默认值。 */
    public static void refresh() {
        try {
            enabled = ENABLED.get();
            stopOnItemChange = STOP_ON_ITEM_CHANGE.get();
            stopOnAnimationInterrupt = STOP_ON_ANIMATION_INTERRUPT.get();
            debugLog = DEBUG_LOG.get();
        } catch (Throwable ignored) {
            // 配置还没加载完：保持默认值。
        }
    }

    public static boolean enabled() {
        return enabled;
    }

    public static boolean stopOnItemChange() {
        return stopOnItemChange;
    }

    public static boolean stopOnAnimationInterrupt() {
        return stopOnAnimationInterrupt;
    }

    public static boolean debugLog() {
        return debugLog || forcedDebug;
    }

    /** 自动化测试用：无视配置文件强制打开调试日志。 */
    public static void forceDebug(boolean value) {
        forcedDebug = value;
    }
}
