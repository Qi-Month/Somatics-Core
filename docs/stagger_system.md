# 硬直/冲击子系统（第 7 步）

> 2026-12-29 落地；对应主创裁定 P7-1～P7-10。实现位置：`api.stagger`、`common.stagger`、`StaggerSyncPacket`、`ClientStaggerSync`、`LivingEntityStaggerMixin`、`MobStaggerMixin`，以及受击管线 `STAGGER` 阶段。

## 1. 职责边界

- 本库负责：可扩展冲击类型注册、冲击源结算（优先级/霸体/抗性/取整）、硬直条目账本、击退冲量、服务端基线控制、只读查询与清除 API、瞬时快照同步。
- 本库不内置具体伤害/硬直数值表、不预注册具体状态、不实现动作/动画/镜头/姿态/残肢。
- **弹刀后攻击方硬直**属于攻击动作，归 MotionValue；本库不实现 `DeflectionRuleRegistry` / `DeflectionRule` / 攻击侧 `staggerResult`。本库保留 `DeflectionSpec` 输入、DEFLECTION 阶段、`DamageDeflectedEvent`、`HitReceipt.deflected` 与 `markDeflected()` 供后续对接。
- **胆怯（口水硬）计数**：累计、衰减、阈值与抗性递增归第 8 步通用计数器；本步只提供硬直施加接口与事件，后续第 8 步达到阈值后调用 `DamageResolver.applyImpact` 或编写 `ResolutionHandler`。与荒野处决动作的联动由使用方基于第 6 步实体状态/事件与第 8 步计数器编排。

## 2. 冲击类型注册（可扩展，非枚举）

```java
record ImpactTypeDefinition(int priority, @Nullable ResourceLocation resistanceKey)
ImpactTypeRegistry.register(ResourceLocation id, ImpactTypeDefinition definition);
```

- 内置：`somatics_core:physical`（priority 0）、`somatics_core:roar` / `wind` / `tremor`（priority -1，分别使用 `roar_resistance` / `wind_resistance` / `tremor_resistance`）。
- `priority` 数值越大越优先；同类型内再比较 `ImpactLevel.rank()`（INTERRUPT=1 .. LAUNCH=5）。物理基础优先级高于内置特殊硬直，便于新物理冲击在无敌帧结束后清除内置硬直；自定义类型可注册任意优先级（例如麻痹蛙纯硬直）。
- `resistanceKey` 可为 null；`stagger_resistance` 始终对所有类型生效，类型专属键与通用键的修正器链结果相加后夹到 0..100。
- 重复 id 抛 `IllegalStateException`；`getAll()` 为不可变注册顺序快照。
- `ImpactSpec(level, staggerTicks, knockback)` 旧三参构造保留并缺省 `physical`；完整构造为 `(level, staggerTicks, knockback, kind)`，kind 必须已注册。

## 3. 数值口径（`StaggerCalculator` 纯 Java）

1. **霸体等级**：`somatics_core:super_armor_level` 基础 0，对 `ModifierChain.applyForKey(0, statModifiers, key)` 的结果夹到 [0,5] 后四舍五入。冲击等级 `rank <= superArmorLevel` 时被挡下：伤害照常结算，无硬直、无击退、无硬直记录；回执 `staggerLevel=null` 且 flags 含 `somatics_core:stagger_resisted`。
2. **硬直抗性**：`R = clamp(通用 stagger_resistance + 类型专属 resistanceKey, 0, 100)`，两键分别对基础 0 求修正器链再相加。`factor = 1 - R/100`。
3. **最终时长**：`rawTicks > 0` 时 `finalTicks = floor(rawTicks * factor + 0.5)`。若 `finalTicks <= 0`（含 R=100 或取整为 0）视为抗性完全抵消：无硬直、击退归零、flags 含 `stagger_resisted`。
4. **击退**：`knockback = rawKnockback.scale(factor)`。`rawTicks=0` 且击退非零时只施加一次击退冲量，不建立硬直条目；回执 `staggerLevel=null` 且 flags 含 `somatics_core:knockback_only`。`rawTicks=0` 且击退为零时无任何效果。
5. **硬直修正键**：`super_armor_level`、`stagger_resistance`、`roar_resistance`、`wind_resistance`、`tremor_resistance` 及自定义类型专属键通过 `DefenseModifierApi.add/remove/getModifiers` 写入现有防御/耐性修正器账本（不新增账本），由 `StaggerCalculator` 解释；`DefenseModifierApi.getEffective` 仅用于防御/耐性。
6. **冲击类型结算顺序**不改变伤害数值阶段：STAGGER 在 DURABILITY_HEALTH 之后，不重复扣血/耐久。

## 4. 多条硬直与优先级（`StaggerStore`）

每个目标可同时存在多条硬直；条目字段：`typeId, typePriority, level, totalTicks, remainingTicks, knockback, sourceId`，另含内部施加序号。

- **优先级**：先比 `typePriority`，再比 `level.rank()`；全部条目按优先级从高到低、同级按最近施加在前输出，第一条为当前主导硬直。
- **提交一条有效硬直**：
  1. 先移除同 `(typeId, sourceId)` 的旧条目（同来源刷新/改写，即使新等级更低也替换旧条目）；
  2. 再移除优先级 **不高于** 新条目的全部现存条目（新冲击会解除同级/更低级的眩晕等硬直）；
  3. 保留优先级严格高于新条目的条目，并把新条目写入为次级共存条目；
  4. 所有条目各自独立倒计时，高条目到期后次级条目自动成为主导，不重置其剩余时长。
- **纯硬直无冲击**（`knockback=Vec3.ZERO`、`rawTicks>0`）：同普通硬直一样提交；无需击退冲量。若其优先级高于或等于现有条目，会取代旧硬直直接成为主导；低于现有条目时仍写入为共存次级条目。
- 默认物理 `priority=0`、内置特殊硬直 `priority=-1`；自定义类型通过注册的 `priority` 调整被新冲击解除的难易程度（数值越高越不易被低优先级冲击打断）。
- `StaggerStore.store().tick()` 每个服务端 tick 末递减所有条目，到 0 移除；返回发生条目到期的目标 UUID 列表。

## 5. 运行期与基线控制（`StaggerRuntime`，服务端权威）

- **击退冲量**：提交时 `target.setDeltaMovement(current + resolution.knockback())` 一次，设置 `hasImpulse/hurtMarked`；随后交给原版重力、摩擦、碰撞处理，不逐 tick 重放或直接改坐标。纯击退只执行此步。
- **原版控制**：
  - `LivingEntityStaggerMixin` 注入 `isImmobile` HEAD：任意硬直条目存在时返回 true，使 `LivingEntity.aiStep` 跳过 `serverAiStep` 并清零跳跃/移动意图，同时保留速度与重力；生物 AI 不行动、不寻路。
  - `MobStaggerMixin` 注入 `Mob.doHurtTarget` HEAD：硬直期间阻止新原版近战伤害并返回 false。
  - `StaggerRuntime` 订阅 `LivingEntityUseItemEvent.Start` 与 `AttackEntityEvent`：硬直期间取消新物品使用与玩家近战攻击；提交硬直时 `stopUsingItem()`。
  - 已飞出的投射物不回收；自定义动作/玩家移动/派生/闪避输入由 MotionValue 查询 `StaggerApi` 或监听事件后自行锁定。
- **受身/起身无敌帧**：本库不内置时间轴；使用方以第 6 步通用实体状态注册起身/受身状态，在状态期间取消 `DamageReceiveEvent` 或在 STAGGER 处理器清空待提交硬直。无敌帧结束后新冲击按第 4 节优先级规则解除旧硬直。
- **生命周期**：瞬时内存，不写入 PersistentData/不跨重载或跨维度；死亡/离开世界/停服静默清空。死亡/存活检查：伤害导致死亡后 STAGGER 跳过，无硬直记录、无 `DamageStaggerEvent`、回执 `staggerLevel=null`。

## 6. 事件与管线接入

- STAGGER 核心调用 `StaggerCalculator`，将结果写入 `ResolutionContext.pendingStagger`。外部 `ResolutionHandler`（`priority >= 0`，核心之后）可调用：
  - `setStaggerLevel(@Nullable ImpactLevel)`：null 取消本次硬直与击退；非 null 改写等级；
  - `setStaggerTicks(int)`：最终硬直 tick 数（>=0；0 且击退非零变为纯击退）；
  - `setStaggerKnockback(Vec3)`：改写击退向量；
  - `staggerResolution()`：读取当前待提交 `StaggerResolution`。
  被改写过的结果 `overridden=true`，不附带 `stagger_resisted` 标志。`priority < 0` 处理器仍在核心前执行；纯 Java 无实体路径只计算与回执，不提交账本/速度、不发 Forge 事件。
- `DamageStaggerEvent`（通知型不可取消，服务端）在实际提交成功后发布；同时适用于管线命中（携带 `ResolutionContext`、原 `DamagePacket`）与 `applyImpact`（`getContext()/getPacket()` 为 null，携带 `getTarget()/getImpact()/getStaggerResolution()`）。被霸体/抗性抵消、被处理器清除、纯击退、致死时不发布。
- `DamageResolver.applyImpact(LivingEntity, ImpactSpec, ResourceLocation sourceId)`：仅服务端；不创建伤害、不扣血、不扣耐久、不过护盾与减伤阶段；使用当前 `ModifierRuntime.defenseStore()` 修正器计算并提交。有效硬直发布 `DamageStaggerEvent`，随后（以及被抵消/纯击退时）发布 `DamageResolvedEvent`；回执 `finalDamage=0,totalHealthDamage=0`，`staggerLevel` 仅在实际硬直提交时为等级；`sourceId` 用作账本来源标识。
- 新增 flags：`somatics_core:stagger_resisted`、`somatics_core:knockback_only`。
- 既有免伤屏障/耐久护盾命中不进入 STAGGER，不产生硬直；纯 Java preview 不改外部状态。

## 7. 查询/清除 API 与同步

```java
List<StaggerState> StaggerApi.getActive(LivingEntity);   // 优先级从高到低
Optional<StaggerState> StaggerApi.getDominant(LivingEntity);
boolean StaggerApi.isStaggered(LivingEntity);
int StaggerApi.clear(LivingEntity);                      // 仅服务端
int StaggerApi.clearBySource(LivingEntity, ResourceLocation sourceId);
```

- 服务端读权威 `StaggerRuntime`；客户端读 `StaggerClientCache` 同步快照，每 client tick 本地倒计时，下一次完整快照覆盖；客户端写操作抛 `IllegalStateException`。
- `SomaticsNetwork` 协议版本 3，新增消息 id 2 `StaggerSyncPacket`：实体 id + 有序 `StaggerState` 全量列表（最多 256 条）。加入/刷新/清除/到期时发送追踪者及自身；开始追踪、玩家登录/重生补发。死亡同步空快照；离开世界/停服清理内存；客户端 tick 清理已不存在实体与断线缓存。

## 8. 验证记录

- 纯 JVM `registryCheck`：新增 `stagger` 125 项 + `stagger store` 59 项，共 184 项；全量总数 1731 项。覆盖类型注册/重复/未知、ImpactSpec 三参兼容与 kind 校验、等级 1..5、霸体 0..5 与取整、通用/专属抗性叠加与上限、R=100、纯击退、多条优先级清除/保留/同级替换/同来源替换、独立倒计时、处理期改写等级/时长/向量、flags、同步包往返与畸形包、客户端倒计时。
- 真实 Forge 服务端临时探针（`runGameTestServer`，验证后源码已删除，日志 `%TEMP%\somatics_step7_probe.log`）：**102 项通过 / 0 失败**。覆盖 `applyImpact` 无伤害与击退、霸体/抗性运行时修正器、纯击退、优先级共存/高清除低/自定义类型、逐 tick 到期与次级接管、Mixin 使硬直生物 `isImmobile=true`、`doHurtTarget` 被阻止与清除后恢复、真实管线伤害+硬直提交、致死命中无硬直无事件、事件载荷与 flags。
- 未做：真实客户端网络收发/渲染实机验证（专用服务端探针无客户端）；玩家 `AttackEntityEvent`/物品使用事件取消与客户端预测表现仅编译与代码核对。
