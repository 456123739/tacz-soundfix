package com.ns.taczsoundfix.mixin;

import com.ns.taczsoundfix.client.AnimationHook;
import com.ns.taczsoundfix.client.SoundTracker;
import com.tacz.guns.api.client.animation.AnimationController;
import com.tacz.guns.api.client.animation.ObjectAnimation;
import com.tacz.guns.api.client.animation.ObjectAnimationRunner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 记录「哪条轨道正在更新」（配合 {@code ObjectAnimationRunner} 的现场），
 * 并在某段动画开始时把挂起的动作音效绑到它身上。
 */
@Mixin(value = AnimationController.class, remap = false)
public abstract class AnimationControllerMixin {

    @Unique
    private ObjectAnimationRunner taczsoundfix$previousRunner;

    @Inject(method = "updateByTrack(IZ)V", at = @At("HEAD"), remap = false)
    private void taczsoundfix$beforeTrack(int track, boolean isSoundOnly, CallbackInfo ci) {
        AnimationHook.enterTrack((AnimationController) (Object) this, track);
    }

    @Inject(method = "updateByTrack(IZ)V", at = @At("RETURN"), remap = false)
    private void taczsoundfix$afterTrack(int track, boolean isSoundOnly, CallbackInfo ci) {
        AnimationHook.exitTrack();
    }

    @Inject(method = "runAnimation(ILjava/lang/String;Lcom/tacz/guns/api/client/animation/ObjectAnimation$PlayType;F)V",
            at = @At("HEAD"), remap = false)
    private void taczsoundfix$beforeRun(int track, String animationName, ObjectAnimation.PlayType playType,
                                        float transitionTimeS, CallbackInfo ci) {
        this.taczsoundfix$previousRunner = ((AnimationController) (Object) this).getAnimation(track);
    }

    @Inject(method = "runAnimation(ILjava/lang/String;Lcom/tacz/guns/api/client/animation/ObjectAnimation$PlayType;F)V",
            at = @At("RETURN"), remap = false)
    private void taczsoundfix$afterRun(int track, String animationName, ObjectAnimation.PlayType playType,
                                       float transitionTimeS, CallbackInfo ci) {
        ObjectAnimationRunner current = ((AnimationController) (Object) this).getAnimation(track);
        ObjectAnimationRunner previous = this.taczsoundfix$previousRunner;
        this.taczsoundfix$previousRunner = null;

        // 原型不存在时 run() 什么都不会做（getAnimation 还是原来那个），此时不要绑。
        if (current == null || (current == previous && current.getTransitionTo() == null)) {
            return;
        }

        // 有过渡时真正在播的是过渡目标。
        ObjectAnimationRunner started = current;
        while (started.getTransitionTo() != null) {
            started = started.getTransitionTo();
        }
        SoundTracker.onAnimationStarted((AnimationController) (Object) this, track, started);
    }
}
