package com.ns.taczsoundfix.autotest;

import com.ns.taczsoundfix.SoundFixConfig;
import com.ns.taczsoundfix.TaczSoundFix;
import com.ns.taczsoundfix.client.SoundTracker;
import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.api.client.gameplay.IClientPlayerGunOperator;
import com.tacz.guns.api.item.builder.GunItemBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import com.tacz.guns.api.client.animation.statemachine.AnimationStateMachine;
import com.tacz.guns.client.renderer.item.AnimateGeoItemRenderer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * 仅用于开发的真实客户端自动化测试（发布 JAR 中不包含本包）。
 *
 * <p>在真实客户端里建超平坦世界、拿到一把真实的 TACZ AK47，然后验证两件事：
 * <ol>
 *   <li>检视被打断（这里用「开镜」打断，TACZ 自己的状态机就是这么处理的）后，检视音效必须停；</li>
 *   <li>检视中把主手物品换掉后，上一个物品的声音必须停。</li>
 * </ol>
 * 同时有一条对照用例：正常检视没有被任何东西打断时，音效不能被本模组提前掐掉。
 *
 * <p>启用方式：{@code -Dtaczsoundfix.autotest=true}。
 */
@Mod.EventBusSubscriber(modid = TaczSoundFix.MODID, value = Dist.CLIENT)
public final class AutoTest {

    private static final boolean ENABLED = Boolean.parseBoolean(System.getProperty("taczsoundfix.autotest", "false"));
    private static final int GLOBAL_TIMEOUT_TICKS = 20 * 120;

    private static final ResourceLocation AK47 = new ResourceLocation("tacz", "ak47");

    private static final List<String> REPORT = new ArrayList<>();
    private static int failures;
    private static int passes;

    private static boolean worldRequested;
    private static int bootTicks;
    private static int ticksInWorld;
    private static boolean gunGiven;
    private static boolean ready;
    private static int readyTicks;
    private static boolean finished;

    /** 当前用例的阶段机：0 = 未开始。 */
    private static int phase;
    private static int phaseTick;
    private static int interruptedBaseline;
    private static int itemChangeBaseline;

    private AutoTest() {
    }

    @SubscribeEvent
    public static void onClientTickEnd(TickEvent.ClientTickEvent event) {
        if (!ENABLED || finished || event.phase != TickEvent.Phase.END) {
            return;
        }
        try {
            tick();
        } catch (Throwable throwable) {
            fail("harness", "测试自身异常: " + throwable);
            finish();
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        bootTicks++;

        if (mc.player == null || mc.level == null) {
            if (mc.screen != null && !worldRequested && bootTicks > 80) {
                createWorld(mc);
            }
            if (bootTicks > GLOBAL_TIMEOUT_TICKS) {
                fail("world", "客户端在超时前没有进入世界（screen=" + mc.screen + "）");
                finish();
            }
            return;
        }

        ticksInWorld++;
        if (ticksInWorld > GLOBAL_TIMEOUT_TICKS) {
            fail("timeout", "测试整体超时，卡在阶段 " + phase);
            finish();
            return;
        }

        LocalPlayer player = mc.player;

        if (ticksInWorld < 20) {
            SoundFixConfig.forceDebug(true);
            mc.options.pauseOnLostFocus = false;
            mc.options.renderDistance().set(2);
            return;
        }

        if (!gunGiven) {
            giveGun(player);
            gunGiven = true;
            return;
        }

        if (!ready) {
            if (gunReady(player)) {
                if (++readyTicks >= 10) {
                    ready = true;
                    log("setup", "TACZ 枪械索引与动画状态机已就绪，开始测试");
                }
            } else {
                readyTicks = 0;
                if (ticksInWorld > 900) {
                    fail("setup", "等待 TACZ 枪械索引/动画状态机超时");
                    finish();
                }
            }
            return;
        }

        phaseTick++;
        step(player);
    }

    // ------------------------------------------------------------------
    // 用例
    // ------------------------------------------------------------------

    private static void step(LocalPlayer player) {
        switch (phase) {
            // ---- 对照：正常检视，音效不能被提前掐掉 ----
            case 0 -> {
                inspect(player);
                phase = 1;
                phaseTick = 0;
            }
            case 1 -> {
                if (phaseTick >= 10) {
                    int active = SoundTracker.activeTrackedCount();
                    int bound = SoundTracker.boundActiveTrackedCount();
                    check("inspect_runs_untouched", active >= 1,
                            "正常检视 10 tick 后检视音效应仍在播放，实际跟踪中在播=" + active);
                    check("inspect_sound_bound_to_animation", bound >= 1,
                            "检视音效应被绑到检视动画上（打断时才能精确停止），实际绑定=" + bound);
                    interruptedBaseline = SoundTracker.interruptedStops();
                    // 切开火模式：TACZ 的检视状态机会收到 fire_select 输入并 stopAnimation(主轨道)，
                    // 这就是玩家在检视途中按下开火模式键时发生的事（AK47 脚本显式处理了这个输入）。
                    fireSelect(player);
                    phase = 2;
                    phaseTick = 0;
                }
            }
            // ---- 用例 1：检视被「开镜」打断 ----
            case 2 -> {
                if (phaseTick >= 6) {
                    int stopped = SoundTracker.interruptedStops() - interruptedBaseline;
                    check("inspect_interrupted_by_action", stopped >= 1,
                            "检视被打断后应停掉检视音效，实际被停=" + stopped);
                    int active = SoundTracker.activeTrackedCount();
                    check("no_leftover_after_interrupt", active == 0,
                            "打断后不应再有上一个物品的检视音效在播，实际仍在播=" + active);
                    phase = 3;
                    phaseTick = 0;
                }
            }
            // ---- 用例 2：检视中换掉主手物品 ----
            case 3 -> {
                // 切开火模式会让 TACZ 短暂锁住状态，等它解锁再检视，否则 inspect() 会被直接忽略。
                if (phaseTick >= 25) {
                    inspect(player);
                    phase = 4;
                    phaseTick = 0;
                }
            }
            case 4 -> {
                if (SoundTracker.activeTrackedCount() >= 1) {
                    check("inspect_before_switch", true, "");
                    itemChangeBaseline = SoundTracker.itemChangedStops();
                    player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                    phase = 5;
                    phaseTick = 0;
                } else if (phaseTick >= 40) {
                    check("inspect_before_switch", false, "换物品前检视音效始终没有出现");
                    finish();
                }
            }
            case 5 -> {
                if (phaseTick >= 3) {
                    int stopped = SoundTracker.itemChangedStops() - itemChangeBaseline;
                    check("item_switch_stops_sounds", stopped >= 1,
                            "换掉主手物品后应停掉上一个物品的音效，实际被停=" + stopped);
                    int active = SoundTracker.activeTrackedCount();
                    check("inspect_stopped_on_item_switch", active == 0,
                            "换掉主手物品后，上一个物品的音效应已停止，实际仍在播=" + active);
                    giveLrItem(player, "getConsumableIndexes", "ai2");
                    phase = 6;
                    phaseTick = 0;
                }
            }
            // ---- 用例 3：lrtactical（TACZ 附属）物品的检视音效 ----
            case 6 -> {
                if (lrItemReady(player)) {
                    inspect(player);
                    phase = 7;
                    phaseTick = 0;
                } else if (phaseTick > 100) {
                    fail("lrtactical_ready", "等待 lrtactical 物品的动画状态机初始化超时");
                    finish();
                }
            }
            case 7 -> {
                if (phaseTick >= 8) {
                    int active = SoundTracker.activeTrackedCount();
                    int bound = SoundTracker.boundActiveTrackedCount();
                    check("lrtactical_inspect_sound_tracked", active >= 1,
                            "lrtactical 物品检视时音效应被跟踪，实际在播=" + active);
                    check("lrtactical_inspect_sound_bound", bound >= 1,
                            "lrtactical 物品检视音效应绑到它自己的动画上，实际绑定=" + bound);
                    itemChangeBaseline = SoundTracker.itemChangedStops();
                    player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                    phase = 8;
                    phaseTick = 0;
                }
            }
            case 8 -> {
                if (phaseTick >= 3) {
                    int stopped = SoundTracker.itemChangedStops() - itemChangeBaseline;
                    check("lrtactical_item_switch_stops_sounds", stopped >= 1,
                            "换掉 lrtactical 物品后应停掉它的音效，实际被停=" + stopped);
                    int active = SoundTracker.activeTrackedCount();
                    check("lrtactical_no_leftover_after_switch", active == 0,
                            "换掉 lrtactical 物品后不应再有它的音效在播，实际仍在播=" + active);
                    giveLrItem(player, "getMeleeIndexes", "dagger");
                    phase = 9;
                    phaseTick = 0;
                }
            }
            // ---- 用例 4：lrtactical 近战武器（匕首）的检视音效 ----
            case 9 -> {
                if (lrItemReady(player)) {
                    inspect(player);
                    phase = 10;
                    phaseTick = 0;
                } else if (phaseTick > 100) {
                    fail("lrtactical_melee_ready", "等待 lrtactical 近战武器的动画状态机初始化超时");
                    finish();
                }
            }
            case 10 -> {
                if (phaseTick >= 8) {
                    int active = SoundTracker.activeTrackedCount();
                    int bound = SoundTracker.boundActiveTrackedCount();
                    check("lrtactical_melee_inspect_sound_tracked", active >= 1,
                            "lrtactical 近战武器检视时音效应被跟踪，实际在播=" + active);
                    check("lrtactical_melee_inspect_sound_bound", bound >= 1,
                            "lrtactical 近战武器检视音效应绑到它自己的动画上，实际绑定=" + bound);
                    itemChangeBaseline = SoundTracker.itemChangedStops();
                    player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                    phase = 11;
                    phaseTick = 0;
                }
            }
            case 11 -> {
                if (phaseTick >= 3) {
                    int stopped = SoundTracker.itemChangedStops() - itemChangeBaseline;
                    check("lrtactical_melee_switch_stops_sounds", stopped >= 1,
                            "换掉 lrtactical 近战武器后应停掉它的音效，实际被停=" + stopped);
                    int active = SoundTracker.activeTrackedCount();
                    check("lrtactical_melee_no_leftover_after_switch", active == 0,
                            "换掉 lrtactical 近战武器后不应再有它的音效在播，实际仍在播=" + active);
                    giveLrItem(player, "getMeleeIndexes", "dagger");
                    phase = 12;
                    phaseTick = 0;
                }
            }
            // ---- 对照用例：连砍时上一刀的尾音不能被掐掉（动画被顶掉 ≠ 打断） ----
            case 12 -> {
                if (lrItemReady(player)) {
                    // 先把「拔刀」留下的记录清掉，这样下面数到的就一定是挥砍音效
                    SoundTracker.clear();
                    swing(player, "attack_left");
                    phase = 13;
                    phaseTick = 0;
                } else if (phaseTick > 100) {
                    fail("melee_swing_ready", "等待近战武器状态机初始化超时");
                    finish();
                }
            }
            case 13 -> {
                // 刀的攻击冷却 12 tick，音效约 1.06 秒：此刻上一刀的尾音一定还在播
                if (phaseTick >= 12) {
                    int active = SoundTracker.activeTrackedCount();
                    check("melee_swing_sound_playing", active >= 1,
                            "第一刀的攻击音效应还在播，实际在播=" + active);
                    swing(player, "attack_left");
                    phase = 14;
                    phaseTick = 0;
                }
            }
            case 14 -> {
                if (phaseTick >= 4) {
                    int active = SoundTracker.activeTrackedCount();
                    check("melee_swing_tail_not_cut", active >= 2,
                            "第二刀开始时上一刀的尾音不应被掐掉（应能同时听到两段），实际在播=" + active);
                    finish();
                }
            }
            default -> finish();
        }
    }

    /** 直接触发近战武器的挥砍动画（lrtactical 的输入处理也是这么做的）。 */
    private static void swing(LocalPlayer player, String animation) {
        ItemStack stack = player.getMainHandItem();
        try {
            if (IClientItemExtensions.of(stack.getItem()).getCustomRenderer() instanceof AnimateGeoItemRenderer<?, ?> renderer) {
                renderer.triggerAnimation(stack, animation);
            } else {
                fail("melee_swing", "主手物品不是动画物品: " + stack);
            }
        } catch (Throwable throwable) {
            fail("melee_swing", "触发挥砍动画失败: " + throwable);
        }
    }

    /**
     * 给玩家一个 lrtactical 物品。
     *
     * <p>lrtactical 的物品是「一个通用 item + 数据里描述具体是哪件装备」，所以不能直接 new ItemStack，
     * 要走它的 API 造。这里用反射调用，避免为了一个开发用测试把 lrtactical 变成编译期依赖。
     *
     * @param apiMethod {@code LrTacticalAPI} 上取索引集合的方法名（消耗品 / 近战 / 投掷物）
     * @param preferredId 优先选用的索引 id（找不到就用第一个）
     */
    private static void giveLrItem(LocalPlayer player, String apiMethod, String preferredId) {
        try {
            Class<?> api = Class.forName("me.xjqsh.lrtactical.api.LrTacticalAPI");
            Object indexes = api.getMethod(apiMethod).invoke(null);
            Object chosen = null;
            if (indexes instanceof Iterable<?> iterable) {
                for (Object index : iterable) {
                    Object id = index.getClass().getMethod("getId").invoke(index);
                    if (id instanceof ResourceLocation location && preferredId.equals(location.getPath())) {
                        chosen = index;
                        break;
                    }
                    if (chosen == null) {
                        chosen = index;
                    }
                }
            }
            if (chosen == null) {
                fail("lrtactical_setup", "lrtactical 没有可用的索引: " + apiMethod);
                return;
            }
            ItemStack stack = (ItemStack) chosen.getClass().getMethod("createItemStack").invoke(chosen);
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            log("setup", "已把 lrtactical 物品放进主手: " + stack);
        } catch (Throwable throwable) {
            fail("lrtactical_setup", "生成 lrtactical 物品失败: " + throwable);
        }
    }

    /** lrtactical 物品的动画状态机是否已经初始化（初始化之后 trigger 才有效）。 */
    private static boolean lrItemReady(LocalPlayer player) {
        ItemStack stack = player.getMainHandItem();
        if (stack.isEmpty()) {
            return false;
        }
        try {
            if (IClientItemExtensions.of(stack.getItem()).getCustomRenderer() instanceof AnimateGeoItemRenderer<?, ?> renderer) {
                AnimationStateMachine<?> machine = renderer.getStateMachine(stack);
                return machine != null && machine.isInitialized();
            }
        } catch (Throwable ignored) {
            return false;
        }
        return false;
    }

    private static void inspect(LocalPlayer player) {
        try {
            IClientPlayerGunOperator.fromLocalPlayer(player).inspect();
        } catch (Throwable throwable) {
            fail("inspect", "调用检视失败: " + throwable);
        }
    }

    private static void fireSelect(LocalPlayer player) {
        try {
            IClientPlayerGunOperator.fromLocalPlayer(player).fireSelect();
        } catch (Throwable throwable) {
            fail("fire_select", "调用开火模式切换失败: " + throwable);
        }
    }

    // ------------------------------------------------------------------
    // 环境准备
    // ------------------------------------------------------------------

    private static void giveGun(LocalPlayer player) {
        try {
            player.setItemInHand(InteractionHand.MAIN_HAND, GunItemBuilder.create()
                    .setId(AK47)
                    .setCount(1)
                    .setAmmoCount(30)
                    .forceBuild());
            log("setup", "已把 tacz:ak47 放进主手");
        } catch (Throwable throwable) {
            fail("setup", "无法生成 TACZ 枪械: " + throwable);
            finish();
        }
    }

    private static boolean gunReady(LocalPlayer player) {
        if (TimelessAPI.getClientGunIndex(AK47).isEmpty()) {
            return false;
        }
        // 动画状态机要等第一帧把手持物品渲染出来才会初始化；没初始化时 trigger 是空操作，
        // 音效也不会绑到任何动画上，测出来的结论不可信。
        return TimelessAPI.getGunDisplay(player.getMainHandItem())
                .map(display -> display.getAnimationStateMachine())
                .map(machine -> machine != null && machine.isInitialized())
                .orElse(false);
    }

    private static void createWorld(Minecraft mc) {
        worldRequested = true;
        try {
            LevelSettings settings = new LevelSettings(
                    "taczsoundfix_autotest",
                    GameType.CREATIVE,
                    false,
                    Difficulty.PEACEFUL,
                    true,
                    new GameRules(),
                    WorldDataConfiguration.DEFAULT
            );
            WorldOptions options = new WorldOptions(42424242L, false, false);
            mc.createWorldOpenFlows().createFreshLevel(
                    "taczsoundfix_autotest",
                    settings,
                    options,
                    access -> access.registryOrThrow(Registries.WORLD_PRESET)
                            .getOrThrow(WorldPresets.FLAT)
                            .createWorldDimensions()
            );
            log("world", "已请求创建超平坦测试世界");
        } catch (Throwable throwable) {
            fail("world", "创建世界失败: " + throwable);
            finish();
        }
    }

    // ------------------------------------------------------------------
    // 报告
    // ------------------------------------------------------------------

    private static void check(String name, boolean condition, String message) {
        if (condition) {
            passes++;
            REPORT.add("PASS " + name);
        } else {
            failures++;
            REPORT.add("FAIL " + name + " | " + message);
        }
    }

    private static void log(String name, String message) {
        TaczSoundFix.LOGGER.info("[taczsoundfix-autotest] {} | {}", name, message);
        REPORT.add("INFO " + name + " | " + message);
    }

    private static void fail(String name, String message) {
        failures++;
        REPORT.add("FAIL " + name + " | " + message);
        TaczSoundFix.LOGGER.error("[taczsoundfix-autotest] FAIL {} | {}", name, message);
    }

    private static void finish() {
        if (finished) {
            return;
        }
        finished = true;
        StringBuilder builder = new StringBuilder();
        builder.append("taczsoundfix autotest report\n");
        builder.append("passes=").append(passes).append(" failures=").append(failures).append('\n');
        for (String line : REPORT) {
            builder.append(line).append('\n');
        }
        String text = builder.toString();
        TaczSoundFix.LOGGER.info("[taczsoundfix-autotest] RESULT passes={} failures={}", passes, failures);

        try {
            Path dir = Minecraft.getInstance().gameDirectory.toPath().resolve("autotest");
            Files.createDirectories(dir);
            Files.writeString(dir.resolve("taczsoundfix-autotest.txt"), text, StandardCharsets.UTF_8);
        } catch (Throwable ignored) {
            // 报告写不出来不影响退出码。
        }

        System.exit(failures == 0 ? 0 : 1);
    }
}
