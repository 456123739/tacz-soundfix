package com.ns.taczsoundfix.client;

import com.tacz.guns.api.client.animation.AnimationController;
import com.tacz.guns.api.client.animation.ObjectAnimationRunner;
import com.tacz.guns.client.sound.GunSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * 一段被本模组跟踪的 TACZ 声音。
 *
 * <p>两条「失效」依据：
 * <ul>
 *   <li>{@link #itemAtPlay}：出声那一刻主手拿的是什么。主手换成别的东西 → 这段声音属于上一个物品，停掉。</li>
 *   <li>{@link #controller}/{@link #track}/{@link #runner}：这段声音属于哪段动画。动画被停止或顶掉 → 停掉。</li>
 * </ul>
 */
final class TrackedSound {

    final GunSoundInstance instance;

    /** 出声那一刻的主手物品（用对象同一性比较，弹药数变化不会换对象，切物品会换对象）。 */
    final ItemStack itemAtPlay;

    /** 出声时用的音效 id，仅用于调试日志。 */
    final ResourceLocation soundId;

    AnimationController controller;
    int track = -1;
    ObjectAnimationRunner runner;

    /** 调试用：只打印一次「为什么还活着」。 */
    boolean aliveLogged;

    TrackedSound(GunSoundInstance instance, ItemStack itemAtPlay, ResourceLocation soundId) {
        this.instance = instance;
        this.itemAtPlay = itemAtPlay;
        this.soundId = soundId;
    }

    void bind(AnimationController controller, int track, ObjectAnimationRunner runner) {
        this.controller = controller;
        this.track = track;
        this.runner = runner;
    }

    boolean boundToAnimation() {
        return runner != null && controller != null && track >= 0;
    }

    /** 调试用：绑定的动画名。 */
    String animationName() {
        try {
            return runner == null ? "-" : runner.getAnimation().name;
        } catch (Throwable ignored) {
            return "?";
        }
    }

    /** 调试用：当前轨道上的动画名。 */
    String currentAnimationName() {
        try {
            ObjectAnimationRunner current = controller == null ? null : controller.getAnimation(track);
            return current == null ? "null" : current.getAnimation().name;
        } catch (Throwable ignored) {
            return "?";
        }
    }

    /** 调试用：runner 的身份（区分同一动画的不同实例）。 */
    String runnerId() {
        return runner == null ? "-" : Integer.toHexString(System.identityHashCode(runner));
    }

    /** 调试用：轨道上当前 runner 的身份。 */
    String currentRunnerId() {
        try {
            ObjectAnimationRunner current = controller == null ? null : controller.getAnimation(track);
            return current == null ? "-" : Integer.toHexString(System.identityHashCode(current));
        } catch (Throwable ignored) {
            return "?";
        }
    }

    /**
     * 这段声音所属的动画是否已经被**打断**了。
     *
     * <p>只认一种情况：动画被外部停止（{@code context:stopAnimation(track)}，也就是检视被
     * 射击/瞄准/蓄力/切开火模式/卸弹打断，或者状态机退出时主动停掉）。
     *
     * <p>刻意**不**认「被别的动画顶掉」：连砍时每一刀都会把上一刀的动画顶掉，而刀的攻击音效
     * （约 1 秒）比挥砍动画（约 0.67 秒）长，按「顶掉就停」会把上一刀的尾音掐掉 —— 那是正常
     * 叠放，不是残留。换物品导致的顶掉由「主手物品变了」这条规则负责。
     *
     * <p>动画自然播完（{@code PLAY_ONCE_STOP} 跑到最后一帧）同样不算打断：声音让它自己放完，
     * 免得把「动画短、音效长」的枪包音效切掉。
     */
    boolean animationDead() {
        if (!boundToAnimation()) {
            return false;
        }
        if (runner instanceof RunnerState state && state.taczsoundfix$isNaturalEnd()) {
            return false;
        }
        ObjectAnimationRunner current = controller.getAnimation(track);
        if (current == runner) {
            return runner.isStopped();
        }
        // 轨道上已经不是它了（被别的动画顶掉 / 轨道被清空）：交给「换物品」那条规则处理，
        // 这里不主动掐声音。
        return false;
    }
}
