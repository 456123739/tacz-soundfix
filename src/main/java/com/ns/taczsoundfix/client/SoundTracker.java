package com.ns.taczsoundfix.client;

import com.ns.taczsoundfix.SoundFixConfig;
import com.ns.taczsoundfix.TaczSoundFix;
import com.tacz.guns.api.client.animation.AnimationController;
import com.tacz.guns.api.client.animation.ObjectAnimationRunner;
import com.tacz.guns.client.sound.GunSoundInstance;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * 核心：记住「谁在放什么声音、这段声音属于哪个物品/哪段动画」，并在失效时把它停掉。
 *
 * <p>成本：只在 TACZ 真的播放音效时记一条（每秒最多几条），每 tick 只在有记录时做几次
 * 列表遍历 + {@link SoundManager#isActive} 查表；没有记录时整个 tick 只多一次
 * {@code isEmpty()} 判断。
 */
public final class SoundTracker {

    /** 正常游戏里同时存在的声音通常 0~3 条，32 是防止异常情况无限增长的保险。 */
    private static final int MAX_ACTIVE = 32;

    private static final List<TrackedSound> ACTIVE = new ArrayList<>(8);

    /** 已出声、但还没等到它那段动画起来的动作音效（只在同一个 tick 内有效）。 */
    private static final List<TrackedSound> PENDING = new ArrayList<>(4);

    /** 停止原因（同时用于计数，诊断/测试用）。 */
    public static final int STOP_ITEM_CHANGED = 0;
    public static final int STOP_INTERRUPTED = 1;

    private static int itemChangedStops;
    private static int interruptedStops;

    private SoundTracker() {
    }

    // ------------------------------------------------------------------
    // 采集
    // ------------------------------------------------------------------

    /**
     * TACZ 每造出一个 {@link GunSoundInstance} 都会走到这里。
     *
     * @param entity 声音的主人（只关心本地玩家）
     * @param soundId 音效 id（调试用）
     */
    public static void onSoundPlayed(GunSoundInstance instance, Entity entity, ResourceLocation soundId) {
        if (!SoundFixConfig.enabled()) {
            return;
        }
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || entity != player) {
            // 别人的枪声、别的实体的声音：TACZ 自己会按实体清理，不归我们管。
            return;
        }

        boolean actionSound = ActionScope.isActive();
        AnimationController controller = AnimationHook.controller();
        ObjectAnimationRunner runner = AnimationHook.runner();

        if (actionSound) {
            // 检视/换弹/拉栓/卸弹：声音先出、动画后起，先挂起等它的动画。
            PENDING.add(new TrackedSound(instance, player.getMainHandItem(), soundId));
            debug("queue sound={}", soundId);
            return;
        }

        if (runner == null || controller == null) {
            // 射击/命中/收枪/掏枪之类的一次性音效：本来就短，TACZ 自己的处理足够，
            // 不去碰它们（少动 = 少出错）。
            return;
        }

        if (!ItemAnimation.isHeldController(controller)) {
            // 不是「我现在手里这件物品」的动画（例如切枪后仍在播的上一个物品的收枪动画）。
            // 这些声音本来就该正常放完，不跟踪。
            return;
        }

        TrackedSound tracked = new TrackedSound(instance, player.getMainHandItem(), soundId);
        tracked.bind(controller, AnimationHook.track(), runner);
        addActive(tracked);
    }

    /** 某段动画刚刚在某个轨道上开始播放：把挂起的动作音效绑到它身上。 */
    public static void onAnimationStarted(AnimationController controller, int track, ObjectAnimationRunner runner) {
        if (PENDING.isEmpty()) {
            return;
        }
        for (int i = 0; i < PENDING.size(); i++) {
            TrackedSound tracked = PENDING.get(i);
            tracked.bind(controller, track, runner);
            addActive(tracked);
            debug("bind sound={} anim={} track={}", tracked.soundId, tracked.animationName(), track);
        }
        PENDING.clear();
    }

    // ------------------------------------------------------------------
    // 每 tick 判定
    // ------------------------------------------------------------------

    public static void onClientTickEnd() {
        ActionScope.reset();

        // 挂起的动作音效只在同一个 tick 内等待它那段动画。等不到（例如状态机还没初始化、
        // 动作被模组自己拒掉）也不要直接丢掉：留在跟踪里，至少「换掉物品就停」这条还生效。
        if (!PENDING.isEmpty()) {
            for (int i = 0; i < PENDING.size(); i++) {
                TrackedSound tracked = PENDING.get(i);
                addActive(tracked);
                debug("unbound sound={}", tracked.soundId);
            }
            PENDING.clear();
        }

        if (ACTIVE.isEmpty()) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null) {
            ACTIVE.clear();
            return;
        }

        ItemStack held = player.getMainHandItem();
        SoundManager soundManager = minecraft.getSoundManager();
        boolean stopOnItemChange = SoundFixConfig.stopOnItemChange();
        boolean stopOnInterrupt = SoundFixConfig.stopOnAnimationInterrupt();

        for (int i = ACTIVE.size() - 1; i >= 0; i--) {
            TrackedSound tracked = ACTIVE.get(i);

            if (!soundManager.isActive(tracked.instance)) {
                // 已经自己放完了，不用管。
                ACTIVE.remove(i);
                continue;
            }

            if (stopOnItemChange && tracked.itemAtPlay != held) {
                stop(tracked, STOP_ITEM_CHANGED);
                ACTIVE.remove(i);
                continue;
            }

            if (stopOnInterrupt && tracked.animationDead()) {
                stop(tracked, STOP_INTERRUPTED);
                ACTIVE.remove(i);
                continue;
            }

            if (!tracked.aliveLogged) {
                tracked.aliveLogged = true;
                debug("alive sound={} anim={}#{} cur={}#{} bound={}",
                        tracked.soundId, tracked.animationName(), tracked.runnerId(),
                        tracked.currentAnimationName(), tracked.currentRunnerId(), tracked.boundToAnimation());
            }
        }
    }

    public static void clear() {
        ACTIVE.clear();
        PENDING.clear();
        ActionScope.reset();
        AnimationHook.reset();
    }

    /** 当前跟踪中的声音条数（诊断/测试用）。 */
    public static int trackedCount() {
        return ACTIVE.size();
    }

    /** 当前仍在播放的被跟踪声音条数（诊断/测试用）。 */
    public static int activeTrackedCount() {
        if (ACTIVE.isEmpty()) {
            return 0;
        }
        SoundManager soundManager = Minecraft.getInstance().getSoundManager();
        int active = 0;
        for (TrackedSound tracked : ACTIVE) {
            if (soundManager.isActive(tracked.instance)) {
                active++;
            }
        }
        return active;
    }

    /** 「因为换掉物品」被停掉的累计次数（诊断/测试用）。 */
    public static int itemChangedStops() {
        return itemChangedStops;
    }

    /** 「因为动画被打断」被停掉的累计次数（诊断/测试用）。 */
    public static int interruptedStops() {
        return interruptedStops;
    }

    /** 当前仍在播放、并且已经绑到某段动画上的声音条数（诊断/测试用）。 */
    public static int boundActiveTrackedCount() {
        if (ACTIVE.isEmpty()) {
            return 0;
        }
        SoundManager soundManager = Minecraft.getInstance().getSoundManager();
        int bound = 0;
        for (TrackedSound tracked : ACTIVE) {
            if (tracked.boundToAnimation() && soundManager.isActive(tracked.instance)) {
                bound++;
            }
        }
        return bound;
    }

    private static void addActive(TrackedSound tracked) {
        if (ACTIVE.size() >= MAX_ACTIVE) {
            // 理论上不会发生；真发生了就先丢掉最早的一条，避免列表无限增长。
            ACTIVE.remove(0);
        }
        ACTIVE.add(tracked);
    }

    private static void stop(TrackedSound tracked, int reason) {
        try {
            tracked.instance.setStop();
        } catch (Throwable ignored) {
            // 声音已经不在播放器里时 setStop 可能抛异常，忽略即可。
            return;
        }
        if (reason == STOP_ITEM_CHANGED) {
            itemChangedStops++;
        } else {
            interruptedStops++;
        }
        debug("stop sound={} anim={}#{} cur={}#{} reason={}",
                tracked.soundId, tracked.animationName(), tracked.runnerId(),
                tracked.currentAnimationName(), tracked.currentRunnerId(),
                reason == STOP_ITEM_CHANGED ? "item_changed" : "animation_interrupted");
    }

    private static void debug(String pattern, Object... args) {
        if (SoundFixConfig.debugLog()) {
            TaczSoundFix.LOGGER.info("[taczsoundfix] " + pattern, args);
        }
    }
}
