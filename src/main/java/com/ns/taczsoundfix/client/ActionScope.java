package com.ns.taczsoundfix.client;

/**
 * 「一次性动作音效」的标记窗口。
 *
 * <p>TACZ 里检视/换弹/拉栓/卸弹这四个动作的顺序固定是：
 *
 * <pre>
 *   SoundPlayManager.stopPlayGunSound();
 *   SoundPlayManager.playXxxSound(...);   // ← 先出声
 *   stateMachine.trigger("xxx");           // ← 后起动画
 * </pre>
 *
 * <p>出声时动画还没起，拿不到「这段声音属于哪段动画」。所以在这四个方法的外面开一个窗口：
 * 窗口里产生的声音先记成「待绑定」，等到紧接着的那次 {@code runAnimation} 再绑到它的 runner 上。
 * 窗口只在同一个 tick 内有效，绑不上就作废（退回只按「换物品」判断）。
 */
public final class ActionScope {

    private static int depth;

    private ActionScope() {
    }

    public static void begin() {
        depth++;
    }

    public static void end() {
        if (depth > 0) {
            depth--;
        }
    }

    public static boolean isActive() {
        return depth > 0;
    }

    public static void reset() {
        depth = 0;
    }
}
