package com.ns.taczsoundfix.client;

import com.tacz.guns.api.client.animation.AnimationController;
import com.tacz.guns.api.client.animation.ObjectAnimationRunner;

/**
 * 「当前正在跑哪段动画」的现场。
 *
 * <p>TACZ 的动画关键帧音效是从 {@code ObjectAnimationRunner#update} 里、经由
 * {@code ObjectAnimationSoundChannel} 播放的，播放时只会传一个 {@code Entity}，
 * 拿不到「这段声音属于哪段动画」。所以在下面两个方法的头尾记一下现场：
 *
 * <ul>
 *   <li>{@code AnimationController#updateByTrack(track, isSoundOnly)} —— 记录 controller + track；</li>
 *   <li>{@code ObjectAnimationRunner#update(boolean) / updateSoundOnly()} —— 记录 runner。</li>
 * </ul>
 *
 * <p>随后 {@code SoundPlayManager#playClientSound} 里就能把新声音绑到「它所属的 runner」上。
 * 全部是客户端渲染线程上的普通静态字段（无 ThreadLocal、无分配），开销可以忽略。
 */
public final class AnimationHook {

    private static final int MAX_DEPTH = 32;

    private static final AnimationController[] CONTROLLERS = new AnimationController[MAX_DEPTH];
    private static final int[] TRACKS = new int[MAX_DEPTH];
    private static int trackDepth;

    private static final ObjectAnimationRunner[] RUNNERS = new ObjectAnimationRunner[MAX_DEPTH];
    private static int runnerDepth;

    private AnimationHook() {
    }

    // --- updateByTrack ---

    public static void enterTrack(AnimationController controller, int track) {
        if (trackDepth < MAX_DEPTH) {
            CONTROLLERS[trackDepth] = controller;
            TRACKS[trackDepth] = track;
            trackDepth++;
        }
    }

    public static void exitTrack() {
        if (trackDepth > 0) {
            trackDepth--;
            CONTROLLERS[trackDepth] = null;
        }
    }

    /** 当前正在更新的动画控制器，没有则为 null。 */
    public static AnimationController controller() {
        return trackDepth > 0 ? CONTROLLERS[trackDepth - 1] : null;
    }

    /** 当前正在更新的轨道号，没有则为 -1。 */
    public static int track() {
        return trackDepth > 0 ? TRACKS[trackDepth - 1] : -1;
    }

    // --- update / updateSoundOnly ---

    public static void enterRunner(ObjectAnimationRunner runner) {
        if (runnerDepth < MAX_DEPTH) {
            RUNNERS[runnerDepth] = runner;
            runnerDepth++;
        }
    }

    public static void exitRunner() {
        if (runnerDepth > 0) {
            runnerDepth--;
            RUNNERS[runnerDepth] = null;
        }
    }

    /** 当前正在更新的动画实例，没有则为 null。 */
    public static ObjectAnimationRunner runner() {
        return runnerDepth > 0 ? RUNNERS[runnerDepth - 1] : null;
    }

    /** 是否处于某段动画的 update 里（用于区分「自然播完」与「被外部停止」）。 */
    public static boolean inUpdate() {
        return runnerDepth > 0;
    }

    public static void reset() {
        trackDepth = 0;
        runnerDepth = 0;
        java.util.Arrays.fill(CONTROLLERS, null);
        java.util.Arrays.fill(RUNNERS, null);
    }
}
