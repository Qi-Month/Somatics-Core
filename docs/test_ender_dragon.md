# 开发验证用测试内容：原版末影龙八部位

> 日期：2026-12-29。范围：仅验证本库的部位、肉质、阶段耐久、共享计量、破坏事件播报与原版近战来源映射；属于临时测试内容，不属于 Somatics-Core 正式 API/内核，后续整体移除并迁移到应用层。

## 一、测试分包与接入点

| 位置 | 是否属于测试内容 | 说明 |
| --- | --- | --- |
| `src/main/java/top/matcha/somatics/test/`（包 `top.matcha.somatics.test`） | 是 | 全部测试定义、播报、DataGen 与测试 Mixin；当前由主类构造阶段调用 `SomaticsTestContent.register()` 无条件加载 |
| `src/main/resources/somatics_core.test.mixins.json` | 是 | 测试专用 Mixin 配置，`package` 为 `top.matcha.somatics.test.mixin`；由 `build.gradle` 的 `mixin { config "somatics_core.test.mixins.json" }` 与主配置一并加载 |
| `src/main/java/top/matcha/somatics/test/mixin/` | 是 | `EnderDragonTestMixin`、`PartAttachmentWingShareMixin`、`PartAttachmentSlotStateMixin`；接口 `SlotStateAccess` 放在 `top.matcha.somatics.test.support`（Mixin 包内不能直接引用非 Mixin 类） |
| `src/main/java/top/matcha/somatics/test/data/` | 是 | 独立 `SomaticsTestDataGenerators` 自动订阅 `GatherDataEvent`，生成测试斩击标签 |
| `src/generated/resources/data/motion_value/tags/damage_type/slash.json` | 是 | DataGen 产物；正式资源归属后续由 MotionValue 或整合方决定 |
| `src/main/java/top/matcha/somatics/SomaticsCore.java` | 否（核心仅有一行接入） | 构造阶段调用 `SomaticsTestContent.register()`；移除测试内容时同时删除该调用与 import |

后续移除/迁移清单：删除整个 `top.matcha.somatics.test` 包、`somatics_core.test.mixins.json`、`build.gradle` 中测试 mixin config 行、主类构造阶段调用、测试 DataGen 生成的 `motion_value:slash` 标签（如由应用层/MotionValue 接管则改为迁移）。核心 `somatics_core.mixins.json` 未新增末影龙或其他测试 Mixin。

## 二、末影龙测试部位

宿主：`EntityType.ENDER_DRAGON`；命名空间 `somatics_core`，路径前缀 `test/ender_dragon/`，共 8 个逻辑部位 / 10 个碰撞箱。

| 部位 id | 对应部位 | 碰撞箱 | 斩击肉质 | 破坏阶段 |
| --- | --- | --- | --- | --- |
| `somatics_core:test/ender_dragon/head` | 头部 | 1 箱，边长 1.5×1.5×1.5 的测试箱，中心为原版头部中心上移 0.5 格（见第十节） | 75 | `BREAK` 35 × 2 阶段（可破坏两次，第二阶段回满 35） |
| `somatics_core:test/ender_dragon/neck` | 脖子 | 1 箱，2×2×2 测试箱，原中心抬高 1 格；与放大头部重合时沿较近水平轴自动让位（见第十节） | 30 | 无（不可破坏） |
| `somatics_core:test/ender_dragon/body` | 身体（胸口） | 1 箱，跟随原版 body | 55 | `BREAK` 50 × 1 |
| `somatics_core:test/ender_dragon/leg_left` | 左腿 | 1 箱，身体下方后侧近似 AABB（1.5×1.75×1.5） | 25 | 无（不可破坏） |
| `somatics_core:test/ender_dragon/leg_right` | 右腿 | 1 箱，同上镜像 | 25 | 无（不可破坏） |
| `somatics_core:test/ender_dragon/wing_left` | 左翼 | 1 箱，跟随原版 wing2（-右侧偏移） | 35 | `BREAK` 30 × 1，左右翼共用同一计量 |
| `somatics_core:test/ender_dragon/wing_right` | 右翼 | 1 箱，跟随原版 wing1（+右侧偏移） | 35 | `BREAK` 30 × 1，左右翼共用同一计量 |
| `somatics_core:test/ender_dragon/tail` | 尾巴 | 3 箱，分别跟随原版 tail1/tail2/tail3 | 20 | 无（不可破坏、不切割、不生成残肢） |

要点：

- 所有可破坏阶段均为 `BreakBehavior.BREAK` 且没有 `hitzoneOverrides`；破坏前、破坏后肉质均保持不变。
- 头部两个阶段各 35 耐久；第一次破坏进入第二阶段，第二次破坏进入完全破坏。头、身体、双翼完全破坏后仍可被命中并继续扣总血，只不再产生破坏事件。
- 双翼共享计量：测试 Mixin 在末影龙 `PartAttachment` 构造完成后将 `wing_right` 槽位的 `PartState` 指向 `wing_left` 的同一对象；任意一翼受击扣除的都是同一份 30 耐久，计量归零时两翼快照同时进入完全破坏，事件只发一次（由最后命中那一翼的碰撞箱触发）。此行为完全位于测试 Mixin，不影响正式库其他实体。
- 目前只给每个部位配置 `motion_value:slash` 一个肉质键；其他伤害类型未注册，仍按本库默认肉质 100 处理。未新增/删除内置伤害通道。
- 测试数据位于 `top.matcha.somatics.test.dragon.EnderDragonTestParts`。

## 三、破坏时附近玩家播报

- 监听器：`top.matcha.somatics.test.dragon.EnderDragonBreakBroadcaster`，使用 `@Mod.EventBusSubscriber(modid = SomaticsCore.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)` 自动订阅；`PartBrokenEvent` 到达时只处理宿主为末影龙且位于服务端的事件。
- 播报半径：以末影龙当前位置为中心 64 格（`distanceToSqr`，包含边界）；覆盖该服务端世界内所有满足距离的 `ServerPlayer`，包括攻击者本人。消息通过 `ServerPlayer.sendSystemMessage(Component.literal(...))` 以黄色显示。
- 文本：
  - 头部第一阶段：`[Somatics Test] 末影龙头部被破坏了！（1/2）`
  - 头部第二阶段：`[Somatics Test] 末影龙头部被完全破坏了！（2/2）`
  - 身体/胸口：`[Somatics Test] 末影龙身体（胸口）被破坏了！`
  - 双翼（任一侧触发共享计量耗尽）：`[Somatics Test] 末影龙双翼被破坏了！`
- 不可破坏部位不会触发 `PartBrokenEvent`，因此不会播报；头/身体/双翼破坏后肉质不变。

## 四、原版近战识别为斩击

- DataGen：`top.matcha.somatics.test.data.SomaticsTestDamageTypeTagsProvider` 生成 `src/generated/resources/data/motion_value/tags/damage_type/slash.json`，内容为 `minecraft:player_attack`、`minecraft:mob_attack`、`minecraft:mob_attack_no_aggro` 三个原版直接近战伤害类型。
- 映射沿用 `VanillaDamageAdapter`：来源 DamageType 带有 `motion_value:slash` 标签且部位有效肉质表包含该键时，走内置斩击通道 `motion_value:slash` 并使用对应肉质；箭矢、三叉戟投掷、爆炸、火焰、监守者音波、荆棘等不加入该标签。
- `runData` 指令：`gradlew --offline runData`（JDK 17）；只新增测试标签文件，先前 8 个正式生成文件保持不变。

## 五、测试 Mixin 说明

1. `EnderDragonTestMixin`（目标 `net.minecraft.world.entity.boss.enderdragon.EnderDragon`，类名与所在包均带 Test）：
   - 构造器 TAIL：仅在 `ENDER_DRAGON` 已注册部位时按 `BodyPartRegistry.totalBoxCount` 重新分配连续实体 ID 块（本测试 10 个碰撞箱 + 宿主 = 11 个 ID），并用 `setId` 同步；解决原版构造器按自带 8 个 subEntities 分配 9 个 ID 覆盖本库预留的问题。
   - `getParts()` HEAD：已注册部位时返回本库 `PartAttachment.partArray()`（10 个 `BodyPartEntity`），原版 `subEntities` 只留给原版 AI/动画/风压等内部使用，不暴露给 Forge 命中与追踪。
   - `hurt(DamageSource, float)` HEAD：仅当来源为本库内部已结算伤害类型 `somatics_core:settled_damage` 时直接调用 `reallyHurt`，避开原版末影龙按阶段 `onHurt`/非头部四分之一衰减的二次折减；生命损失由本库管线结算的结果保持一致，死亡流程沿用原版 `tickDeath`。
   - `hurt(EnderDragonPart, DamageSource, float)` HEAD：直接调用原版末影龙头部/身体/尾等部件入口时（如水晶爆炸/原版内部调用），若来源满足原版末影龙可受伤条件（玩家或 `ALWAYS_HURTS_ENDER_DRAGONS` 标签），映射到对应本库 `BodyPartEntity` 并走统一管线，避免原版预减免叠加本库减伤。
2. `PartAttachmentWingShareMixin`（目标正式类 `PartAttachment`，`remap = false`）：仅在宿主为 `ENDER_DRAGON` 的构造完成时，将右翼槽位的 `PartState` 指向左翼的同一 `PartState`。
3. `PartAttachmentSlotStateMixin`（目标 `PartAttachment$Slot`，`remap = false`）：提供字段访问接口 `SlotStateAccess`，供双翼共享计量替换引用；该接口位于 `top.matcha.somatics.test.support`。

由于 Mixin 全在 `somatics_core.test.mixins.json` 下且位于 `top.matcha.somatics.test.mixin` 包，路径与配置 ID 均带 `test` 标记；迁移时整体移走即可。

## 六、验证结果

| 验证 | 结果 |
| --- | --- |
| `gradlew --offline compileJava compileTestJava` | 通过；测试 Mixin 注解处理无未映射报错 |
| `gradlew --offline runData` | 生成 `motion_value:slash` 标签；再次运行哈希一致、`written: 0`；先前 8 个正式生成 JSON 保持不变 |
| 临时 `RuntimeProbe`（`runGameTestServer`，结束后已删除源码并 clean） | **111 项通过 / 0 失败**，日志 `%TEMP%\somatics-testcontent-probe2.log`：三近战标签命中斩击、箭矢不命中；`getParts` 暴露 10 个本库碰撞箱且 ID 连续；8 逻辑部位肉质/阶段数；头部 30/8 扣血、35×2 耐久、两次破坏事件与播报文本、破坏后肉质不变；身体 28 扣血、50 耐久一次破坏；颈/腿/尾不可破坏且尾不切割；双翼跨侧共享耐久（12→8→4→0）、两翼同时 broken、仅一次破坏事件；致死结算绕开原版四分之一衰减、第 7 次 30 点死亡、死亡清空部位、205 tick 后原版移除 |
| `gradlew --offline clean compileJava compileTestJava registryCheck` | 最终 clean 全量通过；自检总数保持 1731 项 |

**验证边界**：运行期探针使用服务端事件与 `DamageSources.mobAttack` 验证来源标签、部位路由与事件；没有真实客户端/玩家实体参与，因此“附近玩家”的实际聊天 UI 显示与玩家近战射线拾取未实机覆盖；手动验证请在 `runClient` 中生成末影龙并用剑/斧等原版近战攻击头部、胸口、双翼观察播报与耐久表现。

## 七、修复记录：F3+B 部位碰撞箱高速上下漂移（2026-12-29）

- **现象**：实机中启用 F3+B 后，末影龙部位碰撞箱每 tick 在错误位置与本体之间高速往返，贴图本体正常；用户按显示框瞄准时近战与箭矢大量落空。
- **根因**：`BodyPartEntity` 每 tick 只更新了 `xo/yo/zo`，没有同步 Forge 1.20.1 `EntityRenderDispatcher.renderHitbox` 的 `PartEntity` 分支读取的 `xOld/yOld/zOld`。这两组旧坐标初始为 0，且部位实体不单独 tick，于是调试命中箱每帧按 `lerp(0, 当前坐标, partialTick)` 平移，表现成从世界原点附近扫向本体的高速上下漂移。实际碰撞用当前 `getBoundingBox()`；服务端探针中当前 AABB 始终与对应原版部件一致。
- **修复**：`BodyPartEntity.applyBox` 与 `applyInactiveBox` 统一调用 `capturePreviousPosition()`，同时写入 `xo/yo/zo` 与 `xOld/yOld/zOld`。
- **验证**：临时服务端探针手动上下移动末影龙 30 tick，10 个本库碰撞箱当前 AABB 与原版部件对比 `currentBoxMismatch=0`，两组旧坐标与上一 tick 位置对比 `oldPositionsMismatch=0`，日志 `%TEMP%\somatics-oldpos-probe3.log`，探针源码已删除。真实客户端 F3+B 观感与玩家交互仍需进游戏确认。

## 八、修复记录：实机攻击头部只造成 2 点伤害且不触发破坏（2026-12-29）

- **现象**：下界合金剑（面板攻击力 8）持续攻击头部，每次实际只扣 2 点生命，35 耐久头部始终不破坏、无播报。
- **定位**：原版 3×3×3 的 `neck` 部件 AABB 在任意朝向下都完整包住 1×1×1 的 `head` 部件 AABB。此前本库把原版头颈 AABB 原样作为两个可拾取的 `BodyPartEntity`，服务端射线 `ProjectileUtil.getEntityHitResult` 总是先命中更靠近玩家、包围范围更大的脖子，导致命中脖子（斩击 30%：`floor(8×0.30+0.5)=2`，且脖子不可破坏）。直接调用头部部位实体承受原始 8 点伤害则正常得到 6 点最终伤害、头部耐久 35→29。因此问题不是伤害管线，而是头颈碰撞箱重叠造成的目标选择错误。
- **修复**：仅调整测试部位的 `neckPositioner`：取头部包围盒中心沿飞行反方向退 2 格，生成边长 1 的正方体作为脖子测试箱。头箱半边 0.5、脖子箱半边 0.5、中心距离 2，任意朝向下至少一轴分离量 ≥ `2/√3 > 1.0`，头颈 AABB 永不重叠；头部继续使用原版 AABB，肉质、耐久、破坏阶段、播报均未改动。
- **验证**（临时服务端探针，日志 `%TEMP%\somatics-hit-probe7.log`，源码已删除）：末影龙正常手动 tick 20 tick 后，从正前、斜上、斜下、左、右、正上、正下七个方向向头部中心发射与玩家近战相同的射线，全部命中 `BodyPartEntity(head)`；每次原始 8 点均扣 6 点生命（200→194），头部耐久 35→29。连续 12 次正面射线攻击：第 6 次后生命 164、头部进入第 2 阶段且触发 1 次 `PartBrokenEvent`；第 12 次后生命 128、头部 `stage=2`、`broken=true`、触发第 2 次 `PartBrokenEvent`。真实客户端近战准星/播报 UI 仍须重装新 jar 后确认。

## 九、行为验证扩展：脖子 2×2、双翼破坏降速、头部完全破坏禁吐息（2026-12-29，吐息规则见第十节更新）

- **脖子碰撞箱**：测试用 `neck` 改为边长 2 的正方体（按原版宽×高 2×2 口径即 2×2×2 AABB）；中心随头部中心沿飞行反方向退 3 格。头箱半边 0.5 + 脖子箱半边 1.0 = 1.5，两中心距离 3 任意朝向下至少一轴分离量 ≥ `3/√3 ≈ 1.732 > 1.5`，因此不会再次出现脖子包住头部抢占命中的问题。
- **双翼完全破坏后降低飞行速度**：规则查询在 `test.dragon.EnderDragonTestRules`：读取共享的左翼 `PartState`，`broken=true` 时 `flightThrustMultiplier` 返回常量 `WING_BROKEN_FLIGHT_THRUST_MULTIPLIER = 0.5F`。`EnderDragonTestMixin` 对原版 `aiStep` 中的 `moveRelative(0.06F × …, 相对输入)` 做 `@Redirect`，把推进量乘以该倍率；原版每 tick 的阻力、重力、转向、相位目标不变，实际表现为加速/巡航速度降低（当前测试倍率 0.5，即一半推进力，可按需调整该常量）。`apply`/修复恢复双翼后倍率自动恢复 1.0。
- **头部完全破坏后取消吐息能力**：判定为 `head` 两阶段均破坏（`PartSnapshot.broken=true`）。范围按原版“从口部发出的龙息类能力”处理，包括：
  1. `DragonSittingFlamingPhase` 的坐地吐息阶段：`DragonSittingFlamingPhaseTestMixin` 服务端 tick 检测到头部完全破坏时直接切换到 `TAKEOFF` 并取消该 tick；客户端同条件取消吐息粒子 tick。
  2. `DragonStrafePlayerPhase` 的环绕火球阶段：`DragonStrafePlayerPhaseTestMixin` 服务端 tick 检测到头部完全破坏时切回 `HOLDING_PATTERN`，不再蓄力/发射末影龙火球。
  3. 兜底 `EnderDragonAbilitySuppression`（FORGE 自动订阅）：`EntityJoinLevelEvent` 取消头部完全破坏的末影龙所拥有的 `DragonFireball` 与 `AreaEffectCloud` 加入世界；`PartBrokenEvent` 在头部完全破坏瞬间遍历当前世界实体，`discard()` 该末影龙已存在的火球与龙息云（包括火球命中的 `AreaEffectCloud`）。
  - 阶段类通过测试接口 `test.support.DragonPhaseDragonAccess` 读取所属末影龙，由 `AbstractDragonPhaseInstanceAccessMixin` 暴露基类字段；不修改正式内核。
  - 使用 `PartStateApi.restore` 恢复头部或重置阶段后，规则实时查询快照，自动恢复吐息/火球能力；已被清除的实体不会复活。
- **测试 Mixin 配置**：`somatics_core.test.mixins.json` 新增 `AbstractDragonPhaseInstanceAccessMixin`、`DragonSittingFlamingPhaseTestMixin`、`DragonStrafePlayerPhaseTestMixin`；全部仍在 `top.matcha.somatics.test.mixin` 下。
- **验证**（临时服务端探针，日志 `%TEMP%\somatics-dragon-tune-probe4.log`，源码与编译探针类均已删除）：**17 项通过 / 0 失败**。覆盖：脖子箱 `2.0×2.0×2.0`；多种偏航/俯仰旋转下头颈 AABB 均不相交；双翼未破坏倍率 1.0、破坏左翼后共享状态两翼均 broken、倍率 0.5；相同 `moveRelative` 输入下水平速度 `0.0599975 → 0.0299987` 恰为一半；正常头部时火球/龙息云可加入、吐息阶段正常停留；两次原始 50 点头部命中（各用新伤害源）后完全破坏，已存在火球与龙息云均 `isRemoved=true`；破坏期间新火球/龙息云加入返回 `false`；坐地吐息 tick 直接跳 `TAKEOFF`；恢复头部后新火球可再次加入、正常吐息 tick 保持 `SITTING_FLAMING`。
- **构建**：临时探针删除前 `runGameTestServer` 已完整编译并运行 `BUILD SUCCESSFUL`；探针源码及编译产物从工作区移除后未再自动执行构建（遵循最新 AGENTS 由用户构建），请重新构建并替换 Prism 实例的 `somatics_core-1.0.0.jar` 后实机验证。

## 十、头部/脖子碰撞箱与分阶段吐息规则调整（2026-12-29，当前生效）

- **头部碰撞箱**：由跟随原版 1×1×1 改为 `headPositioner()` 自定义测试箱：边长 1.5（半边长 0.75），中心取原版 head AABB 中心上移 0.5 格，形成 1.5×1.5×1.5 的轴对齐立方体。肉质与 35×2 阶段耐久不变。
- **脖子碰撞箱**：中心在原公式（原版头部中心沿飞行反方向退 3 格）基础上Y轴上移 1.0 格，仍为 2×2×2 测试箱。因放大后的头箱与上移后的脖子箱在部分斜向航迹下可能重叠，`separateNeckFromHead` 在检测到相交时把脖子沿 X/Z 中所需位移较小的轴推离头部至间隙 0.01 格；只调整脖子水平避让，不改变脖子抬高 1 格的 Y 坐标，也不改变头部位置。
- **火球与龙息云分阶段**：
  1. **头部一阶段破坏（`head` 第一次破坏、`stageIndex>=1`）**：末影龙仍正常发射 `DragonFireball`，命中仍执行原版爆炸流程（含爆炸音效/粒子事件），但不再生成其命中后产生的 `AreaEffectCloud`。新增测试 Mixin `DragonFireballTestMixin` 对 `DragonFireball.onHit` 中的 `Level.addFreshEntity(AreaEffectCloud)` 重定向：头部至少破坏一次时，不加入空中的龙息云，改为按该云半径、位置与 `Harm II`（amplifier 1，proximity 0.5）对范围内受药水影响的活体立即施加一次原版瞬时伤害，保留爆炸伤害；未破坏或仅其他部位破坏时保持原版行为。
  2. **头部二阶段完全破坏（`head` 两次破坏、`broken=true`）**：除继承一阶段的火球“只炸不留云”外，另取消直接吐息：`DragonSittingFlamingPhaseTestMixin` 在服务端中止坐地吐息阶段并转 `TAKEOFF`、客户端停止吐息粒子；`EntityJoinLevelEvent` 拦截二阶段后任意归属该龙的新 `AreaEffectCloud`；`PartBrokenEvent` 清除二阶段瞬间已存在的全部该龙龙息云。
  3. **既有与恢复**：一阶段破头瞬间只清除已有的火球源龙息云（`duration=600` 且粒子为 `DRAGON_BREATH`），已在场的直接吐息云保留，因为一阶段尚未禁用直接吐息；二阶段清除全部该龙龙息云。已飞出的火球不再被提前删除，仍会命中并造成爆炸瞬时伤害。`PartStateApi.restore` 恢复头部后按同级快照实时解除对应限制。
- **环绕火球阶段不再被取消**：已删除 `DragonStrafePlayerPhaseTestMixin.java` 并从 `somatics_core.test.mixins.json` 移除；无论哪一阶段都允许原版 `DragonStrafePlayerPhase` 正常蓄力发射火球。配置新增 `DragonFireballTestMixin`。
- **验证**：`gradlew --offline runData` 通过（`BUILD SUCCESSFUL in 40s`，DataGen `written: 0`，生成资源无变更）；以 200000 个随机朝向对当前几何公式做数值校验，头颈 AABB 相交 0 次，最小分离余量约为正 `0.0000125` 格。本次未运行 `runGameTestServer` 实机探针（遵循 AGENTS 仅执行 runData），火球命中实体、立即瞬时伤害数值与阶段切换的实机观感需进入游戏验证。

