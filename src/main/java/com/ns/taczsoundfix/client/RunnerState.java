package com.ns.taczsoundfix.client;

/**
 * 「这一段声音属于哪段动画」的标记。
 *
 * <p>由 {@code ObjectAnimationRunnerMixin} 实现，用来区分一段动画是「自然播完」
 * （{@code PLAY_ONCE_STOP} 播到最后一帧，声音该跟着自然结束）还是「被外部停止」
 * （检视被打断、被别的动画顶掉，声音该立刻停）。
 */
public interface RunnerState {

    /** 这段动画是否已经自然播完（而不是被 {@code stopAnimation} 之类的外部调用停掉）。 */
    boolean taczsoundfix$isNaturalEnd();

    void taczsoundfix$markNaturalEnd();
}
