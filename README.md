# TACZ 音效修复（taczsoundfix）

**一句话**：让 TACZ 播放的枪械音效跟着它所属的**物品**和**动画**一起结束 —— 换掉手里的东西、或者把检视打断时，残留的上一段声音立刻停掉。

* 目标平台：**Minecraft 1.20.1 / Forge 47.x**
* 依赖：**Timeless & Classics Guns: Zero（TACZ）1.2.0+**（客户端）
* 同时覆盖 **lrtactical（绿葡萄战术装备）** 这类基于 TACZ 动画/音效系统的附属模组
* 纯客户端、不改资源、不替换任何声音、**不打包任何模组的类**

产物：`dist/taczsoundfix-1.0.0-forge.jar`

---

## 1. 修的是什么

| # | 玩家看到的现象 | 本模组的处理 |
| --- | --- | --- |
| ① | 检视（默认 `I`）还没放完就切枪 / 切到别的物品，**上一把枪的检视音效还在响** | 主手物品一变，属于上一个物品的声音立刻停 |
| ② | 检视途中被打断（切开火模式、开枪、换弹、卸弹等），**检视音效继续放到底** | 播放这段声音的动画被 `stopAnimation` 停掉时，声音立刻停 |

对照行为（故意**不**改的）：

* 正常检视、正常换弹，声音跟着动画自然放完 —— 不会被提前掐断；
* 开枪、命中、收枪/掏枪这类短音效完全不碰（TACZ 自己的处理已经够用，少动 = 少出错）；
* 别人的枪声不碰（TACZ 自己按实体清理）。

## 2. 根因（TACZ 1.2.0 代码）

1. **音效是「发射后不管」的。** `SoundPlayManager#playClientSound` 每造一个
   `GunSoundInstance` 就交给 `SoundManager` 播放，播完为止；这个实例除了被
   `stopPlayGunSound()` 主动停掉之外，没有任何「所属物品」或「所属动画」的信息。
2. **只有一个 `tmpSoundInstance` 槽位。** 检视/换弹/拉栓/收枪/掏枪都往同一个静态字段里写，
   后一个动作会覆盖前一个 —— 于是 `stopPlayGunSound(display, INSPECT_SOUND)` 只在
   「最后一个动作音效正好是检视」时才有效，而且只匹配 `inspect` 这一个 id
   （空枪检视 `inspect_empty`、动画关键帧音效都漏掉）。
3. **动画关键帧音效没有任何生命周期。** `ObjectAnimationSoundChannel#playSound` 在动画推进到
   关键帧时直接 `playAnimationSound(...)`，动画被打断后（`context:stopAnimation(track)`）
   已经出声的实例继续放到底。lrtactical 的消耗品检视音效**全部**走这条路径。
4. **换物品时只停一个声音。** `AnimateGeoItemRenderer` 的 `triggerDraw/triggerPutAway` 只调用
   无参的 `stopPlayGunSound()`，仍然只停 `tmpSoundInstance` 那一个。

## 3. 修复方式

一句话：**给每段声音记一份「它属于哪个物品、属于哪段动画」，每 tick 检查一次，失效就 `setStop()`。**

```
SoundPlayManager.playClientSound ──► 记录：实例 + 主手物品 + (controller, track, runner)
                                              │
ClientTickEvent.END ──► 逐条判定 ─────────────┤
   · 声音已经自己放完        → 丢弃
   · 主手物品变了            → 停
   · 所属动画被 stopAnimation 停掉 → 停
```

实现要点（全部是客户端渲染线程上的普通静态字段，无 ThreadLocal、无每 tick 分配）：

覆盖范围：TACZ 枪械、lrtactical 的**消耗品 / 近战武器 / 投掷物 / 防爆盾** —— 它们都走同一套
`AnimateGeoItemRenderer` + 状态机 + 动画关键帧音效，所以一条规则全部覆盖（已逐个验证，见 §6）。

| 文件 | 作用 |
| --- | --- |
| `mixin/SoundPlayManagerMixin` | 在唯一出口 `playClientSound(Entity, ResourceLocation, …)` 上取到「实例 + 主人 + 音效 id」；给检视/换弹/拉栓/卸弹开一个「先出声、后起动画」的窗口 |
| `mixin/AnimationControllerMixin` | 记下「哪条轨道在更新」，并在动画开始时把挂起的动作音效绑到这段动画上 |
| `mixin/ObjectAnimationRunnerMixin` | 记下「哪段动画在更新」，并区分**自然播完**与**被外部停止** |
| `client/SoundTracker` | 核心：收集、绑定、每 tick 判定 |
| `client/TrackedSound` | 一条记录 + 它的「失效」判定 |
| `client/AnimationHook` / `ActionScope` | 上面三个 Mixin 共用的现场状态 |

**为什么不会误伤**：

* 自然播完的动画（`PLAY_ONCE_STOP` 跑到最后一帧）会被标记出来，声音让它自己放完，
  不会因为「动画短、音效长」被切掉；
* **「动画被别的动画顶掉」不算打断**。连砍时每一刀都会把上一刀的动画顶掉，而刀的攻击音效
  （约 1.06 秒）比挥砍动画（约 0.67 秒）长 —— 按「顶掉就停」会把上一刀的尾音掐掉，
  那是正常的叠放，不是残留。换物品导致的顶掉由「主手物品变了」这条规则负责；
* 只跟踪**本地玩家**的声音；
* 只跟踪两类声音：**动作音效**（检视/换弹/拉栓/卸弹）和**动画关键帧音效**（枪械与 lrtactical
  物品的动画里 `sound_effects` 写的那些，包括近战挥砍音效）。TACZ 用
  `playShootSound`/`playHeadHitSound`/`playPutAwaySound`/`playDrawSound` 这些方法直接播的一次性短音效
  **完全不进跟踪表**。

**性能**：没有声音时每 tick 只多一次 `List#isEmpty()`；有声音时（通常 0~2 条）
每 tick 做几次 `SoundManager#isActive` 查表。播放音效时多一次 `ArrayList#add`。
所有判定都在客户端线程，不涉及服务端、不涉及发包。

## 4. 安装

1. Forge 1.20.1（47.x）+ TACZ 1.2.0 及以上；
2. 把 `taczsoundfix-1.0.0-forge.jar` 放进 `mods/`（**只需要客户端**）；
3. 确认它真的加载了：`logs/latest.log` 里搜 `taczsoundfix`，正常会有三行：

```
[taczsoundfix] mixin config loaded | tacz=1.2.0 supported=true
[taczsoundfix] 1.0.0 loaded | tacz=1.2.0 active=true
[taczsoundfix] mixin targets loaded 3/3
```

第 3 行是**注入是否真的生效**的证据（启动时就把三个被注入的 TACZ 类拉起来验一遍）。
如果它是 `0/3` 或者出现 `mixin target missing`，说明 TACZ 版本对不上，本模组会自动什么都不做。

## 5. 配置

`config/taczsoundfix-client.toml`

| 选项 | 默认 | 说明 |
| --- | --- | --- |
| `general.enabled` | `true` | 总开关；关闭后本模组完全不做事 |
| `general.stop_on_item_change` | `true` | 主手物品变了就停掉上一个物品的声音 |
| `general.stop_on_animation_interrupt` | `true` | 动画被打断就停掉它发出的声音 |
| `general.debug_log` | `false` | 打印每次停止（含音效 id 与原因），排查用 |

## 6. 构建与测试

```bash
# 依赖：JDK 17（本机用 tools/jdk-17.0.20.1+1）
export GRADLE_USER_HOME=/home/admin/NS/.gradle-home

./scripts/fetch-deps.sh            # 准备仅编译用的第三方 JAR（tacz / lrtactical / simplebedrockmodel）
./gradlew build --offline          # 产物 build/libs/taczsoundfix-1.0.0-forge.jar（SRG 名，可直接用）

# 真实客户端自动化测试（无显卡时用 xvfb + Mesa 软件渲染）
DISPLAY=:99 LIBGL_ALWAYS_SOFTWARE=1 ALSOFT_DRIVERS=null ./gradlew runAutotest --offline
```

`libs/` 里的第三方 JAR（tacz 约 66 MB）**不进仓库**，由 `scripts/fetch-deps.sh` 现场准备：
它优先从本机其它工程/`servermods` 里复制，其次尝试下载；`simplebedrockmodel` 直接从 TACZ 的
jarjar 里解出来；`lrtactical` 是可选的（缺了照样能构建，只是开发客户端里少这个模组）。

`runAutotest` 会在真实客户端里建超平坦世界、拿到真实的 `tacz:ak47` 与
`lrtactical:consumable`（ai2 急救包），然后用 TACZ 自己的 API 触发检视/打断/换物品，
逐条断言「该停的停了、不该停的没停」，结果写到 `run/autotest/autotest/taczsoundfix-autotest.txt`，
失败时以非 0 退出码结束。

### 验证结果

| 场景 | 结果 |
| --- | --- |
| 真实客户端（xvfb + llvmpipe），TACZ 1.2.0 + lrtactical 0.4.4 | **17/17 断言通过**（多次运行稳定通过） |
| 同上，但把 `stop_on_item_change` / `stop_on_animation_interrupt` 都关掉（**反向验证**） | **9 通过 / 8 失败**，失败项正是玩家反馈的两类现象，三类物品全部复现：<br>`inspect_interrupted_by_action`（打断后仍在播=1）、`no_leftover_after_interrupt`、`item_switch_stops_sounds` / `inspect_stopped_on_item_switch`、`lrtactical_*_switch_stops_sounds`、`lrtactical_*_no_leftover_after_switch`（消耗品与近战武器都是 **仍在播=2**） |

断言清单：

| # | 断言 | 说明 |
| --- | --- | --- |
| 1 | `inspect_runs_untouched` | 正常检视 10 tick 后音效仍在播（没有被提前掐掉） |
| 2 | `inspect_sound_bound_to_animation` | 检视音效确实绑到了检视动画上 |
| 3 | `inspect_interrupted_by_action` | 切开火模式打断检视 → 有声音被「打断」规则停掉 |
| 4 | `no_leftover_after_interrupt` | 打断后没有残留 |
| 5 | `inspect_before_switch` | 换物品前检视音效确实在播 |
| 6 | `item_switch_stops_sounds` | 换物品 → 有声音被「换物品」规则停掉 |
| 7 | `inspect_stopped_on_item_switch` | 换物品后没有残留 |
| 8–11 | `lrtactical_*` | lrtactical **消耗品**（ai2 急救包）的检视音效同样被跟踪、被绑定、换物品后停掉 |
| 12–15 | `lrtactical_melee_*` | lrtactical **近战武器**（匕首）的检视音效同样被跟踪、被绑定、换物品后停掉 |
| 16–17 | `melee_swing_*` | 连砍对照用例：第二刀开始时，第一刀的尾音仍在播（不被误掐） |

发布 JAR 检查：只包含本模组自己的类 + `META-INF/mods.toml` + `taczsoundfix.mixins.json` +
`taczsoundfix.refmap.json`，**不含** `com/ns/taczsoundfix/autotest/**`，也**不含** TACZ / lrtactical 的任何类。

## 7. 边界

* **TACZ 1.1.x 不支持**：1.2.0 之前 `SoundPlayManager` 的内部结构不同，注入点不存在。
  本模组会在启动时发现版本不满足，直接不应用任何 Mixin（游戏照常运行，只是没有修复效果）。
* 声音的「所属动画」是靠 TACZ 的动画更新现场（`updateByTrack` → `ObjectAnimationRunner#update`）
  推出来的，不依赖任何枪包的命名约定 —— 因此第三方枪包、lrtactical 的自定义动画同样适用。
* 如果某个枪包的检视音效**长于**检视动画，正常播完时不会被切（自然结束豁免）；
  但如果在动画结束后又发生了「换物品」，仍会按换物品规则停掉 —— 这是期望行为。
