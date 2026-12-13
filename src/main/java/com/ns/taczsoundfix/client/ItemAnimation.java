package com.ns.taczsoundfix.client;

import com.tacz.guns.api.client.animation.AnimationController;
import com.tacz.guns.api.client.animation.statemachine.AnimationStateMachine;
import com.tacz.guns.client.renderer.item.AnimateGeoItemRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

/**
 * 取「本地玩家当前手持物品的动画控制器」。
 *
 * <p>TACZ 枪械和 lrtactical 的消耗品/近战/投掷物都走同一套
 * {@link AnimateGeoItemRenderer} + 状态机 + {@link AnimationController}，
 * 所以这一个判断就能同时覆盖两类物品。
 */
public final class ItemAnimation {

    private ItemAnimation() {
    }

    /** 给定物品的动画控制器；不是动画物品时返回 null。 */
    public static AnimationController controllerOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        try {
            if (IClientItemExtensions.of(stack.getItem()).getCustomRenderer() instanceof AnimateGeoItemRenderer<?, ?> renderer) {
                AnimationStateMachine<?> machine = renderer.getStateMachine(stack);
                return machine == null ? null : machine.getAnimationController();
            }
        } catch (Throwable ignored) {
            // 某些物品的客户端扩展初始化失败时不要让修复本身把游戏搞崩。
        }
        return null;
    }

    /** 本地玩家主手物品的动画控制器。 */
    public static AnimationController heldController() {
        LocalPlayer player = Minecraft.getInstance().player;
        return player == null ? null : controllerOf(player.getMainHandItem());
    }

    /** 这个 controller 是不是本地玩家手持物品的那一个（用来排除别人的动画/上一件物品的残留动画）。 */
    public static boolean isHeldController(AnimationController controller) {
        if (controller == null) {
            return false;
        }
        AnimationController held = heldController();
        return held != null && held == controller;
    }
}
