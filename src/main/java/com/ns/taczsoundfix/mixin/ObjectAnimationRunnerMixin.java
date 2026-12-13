package com.ns.taczsoundfix.mixin;

import com.ns.taczsoundfix.client.AnimationHook;
import com.ns.taczsoundfix.client.RunnerState;
import com.tacz.guns.api.client.animation.ObjectAnimationRunner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 记录「当前正在更新的是哪段动画」，并区分动画是「自然播完」还是「被外部停止」。
 *
 * <p>自然播完（{@code PLAY_ONCE_STOP} 跑到最后一帧）时由 {@code updateProgress} 内部调用
 * {@code stop()}，此时声音应该让它自己放完；而检视被打断时是状态机在动画更新之外调用
 * {@code stopAnimation -> stop()}，这种情况声音要立刻停。两者都会走 {@code stop()}，
 * 所以用「是否在 update 里」来区分。
 */
@Mixin(value = ObjectAnimationRunner.class, remap = false)
public abstract class ObjectAnimationRunnerMixin implements RunnerState {

    @Unique
    private boolean taczsoundfix$naturalEnd;

    @Inject(method = "update(Z)V", at = @At("HEAD"), remap = false)
    private void taczsoundfix$beforeUpdate(boolean blend, CallbackInfo ci) {
        AnimationHook.enterRunner((ObjectAnimationRunner) (Object) this);
    }

    @Inject(method = "update(Z)V", at = @At("RETURN"), remap = false)
    private void taczsoundfix$afterUpdate(boolean blend, CallbackInfo ci) {
        AnimationHook.exitRunner();
    }

    @Inject(method = "updateSoundOnly()V", at = @At("HEAD"), remap = false)
    private void taczsoundfix$beforeSoundOnly(CallbackInfo ci) {
        AnimationHook.enterRunner((ObjectAnimationRunner) (Object) this);
    }

    @Inject(method = "updateSoundOnly()V", at = @At("RETURN"), remap = false)
    private void taczsoundfix$afterSoundOnly(CallbackInfo ci) {
        AnimationHook.exitRunner();
    }

    @Inject(method = "stop()V", at = @At("HEAD"), remap = false)
    private void taczsoundfix$onStop(CallbackInfo ci) {
        if (AnimationHook.inUpdate() && AnimationHook.runner() == (ObjectAnimationRunner) (Object) this) {
            this.taczsoundfix$naturalEnd = true;
        }
    }

    @Override
    public boolean taczsoundfix$isNaturalEnd() {
        return this.taczsoundfix$naturalEnd;
    }

    @Override
    public void taczsoundfix$markNaturalEnd() {
        this.taczsoundfix$naturalEnd = true;
    }
}
