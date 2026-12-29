# Somatics-Core 受击结算管线设计（怪物猎人系列原型）

> 日期：2026-12-28（2026-12-29 更新：第 6 步通用实体状态系统已落地）。范围：仅 Somatics-Core（受击方库），不涉及 MotionValue 的实现。本文以怪物猎人系列的受击结算结构为原型，结合本库已有裁定，定稿 [open_issues.md](open_issues.md) 第 19–22 条的结算口径，并梳理后续库内开发顺序。本文的公式与参数为本库的参数化模型，不宣称逐作复制某一代游戏的精确数值；具体怪物、武器、技能数值均由使用方注册。
>
> 本文与 [design.md](design.md) 的早期草案冲突时（主要是受击相关 DTO、阶段枚举与修正器签名），以本文为准；其余未涉及部分仍以 design.md 为准。

## 一、定界与原则

1. **职责边界**：MotionValue 完成攻击判定、攻击侧伤害计算（攻击力、招式值、会心、斩味、属性攻击、攻击侧技能、格挡/防御动作响应）后输出 `DamagePacket` 或调用受击侧入口；本库只负责伤害包送达受击方之后的全部结算。格挡、精准防御、GP、见切、精确闪避、相杀、弱点特效、超会心等仍在 MotionValue，不进入本库管线。
2. **单一服务端入口**：MotionValue 伤害包、原版 `BodyPartEntity.hurt`、原版 `LivingEntity.hurt` 的攻击类来源（有伤害实体，或 DamageType 带 `is_projectile`/`is_explosion` 标签）以及显式构造的直接伤害包都进入 `DamageResolver.resolve(...)`；环境/持续伤害与无注册部位实体按 2026-12-28 裁定 P5-3 保持原版路径（不经过本库管线）；直接伤害不设独立 API，非伤害的直接硬直/积蓄分别走 `applyImpact` / `applyAccumulation`。
3. **服务端权威、确定性**：只在服务端主线程执行；遍历顺序固定，不使用随机数；同输入必得同回执。客户端读取由同步快照提供的状态，不参与结算。
4. **只提供机制与 API**：本库不内置具体怪物、具体肉质数值、具体状态或技能；所有表格、阈值、修正规则由使用方注册或通过 API 提供。
5. **先计算、后提交**：FINAL_DAMAGE 之前是纯计算与可取消/可改写阶段，不产生世界副作用；DURABILITY_HEALTH 起才提交总血、耐久、硬直、积蓄等状态。`preview` 只运行计算路径，不提交任何副作用。

## 二、怪物猎人原型到本库的映射

| 怪物猎人系列的结算概念 | 本库对应机制 |
| --- | --- |
| 物理动作值/斩味/会心后的物理原始伤害，属性攻击后的属性原始伤害，状态积蓄值，炮击/爆桶等固定伤害 | `DamagePacket.channels`（每通道原始伤害、通道类型、伤害类型标签、标志）与 `DamagePacket.accumulation` |
| 斩/打/弹肉质与火/水/雷/冰/龙属性吸收表 | 部位 `hitzones`：`DamageChannelRegistry` 的 9 个内置通道（原物理 3 + 属性 5 + 原版通用物理回退）+ 可扩展通道 |
| 猎人防御力只减免物理伤害 | 实体的本库防御属性 + `DefenseModifierApi`；公式只作用于物理通道 |
| 属性耐性影响属性伤害 | 每种属性的本库耐性属性 + 修正器；只作用于属性通道 |
| 技能/状态带来的减伤、增伤、睡眠首击倍率等 | `DamageTakenModifierApi` 与受击侧修正器链；阶段修正由 `CombatPhaseApi` 提供修正键 |
| 体力衣装/怪物状态护盾等防护层 | `DamageShieldApi` 两类护盾：免伤屏障（整击无效, 含投射物处置）与耐久护盾部位（独立碰撞箱与耐久池, 只扣自身耐久）; 在 `SHIELD` 阶段判定; 见 4.6 |
| 怪物血量、部位耐久、部位破坏/切断、断尾 | 宿主总血；已有 `PartState` 阶段耐久与 `PartBreakEvent` / `PartBrokenEvent`；`PartBreakRule` 可限制/缩放耐久伤害；报酬与残肢在 `PART_BREAK` 后处理 |
| 毒/麻/眠等异常积蓄、晕厥/减气/骑乘值、胆怯硬直阈值、抗性递增 | `packet.accumulation` 与 `CombatCounterRegistry`/`CombatCounterApi`；`STAGGER` 处理冲击与伤害派生胆怯计数，`ACCUMULATION` 处理异常与其它积蓄 |
| 愤怒/疲劳/濒死等阶段对承伤的修正 | `CombatPhaseApi` / `EnrageApi` 查询与阶段修正键，经修正器/计数器进入管线；不提供按部位肉质的动态修正 |
| 伤害数字、弹刀/卡肉反馈、部位破坏反馈、任务统计 | `HitReceipt`（分通道数值、实际扣血、阶段变化、破坏、弹刀、硬直、积蓄与触发状态、flags）与受击侧事件集 |

## 三、数据模型（定稿修订）

### 3.1 伤害通道注册表 `DamageChannelRegistry`

管线的减伤算法依赖通道类型，因此每个 `channelId` 必须先在通道注册表登记（内置 9 通道由本库注册，不是具体怪物数值）：

```java
enum DamageChannelKind { PHYSICAL, ELEMENTAL }

record DamageChannelDefinition(ResourceLocation id, DamageChannelKind kind,
                              @Nullable ResourceLocation elementId) {}

DamageChannelRegistry.register(ResourceLocation id, DamageChannelDefinition definition);
DamageChannelRegistry.get(ResourceLocation id); // -> Optional<DamageChannelDefinition>
```

内置通道（`id` 同时是默认的 `damageTypeTag`，伤害包可通过 `damageTypeTag` 指定另一个肉质标签键）：

| channelId | 类型 | elementId | 默认肉质键 |
| --- | --- | --- | --- |
| `motion_value:slash` | PHYSICAL | 无 | `motion_value:slash`（斩） |
| `motion_value:blunt` | PHYSICAL | 无 | `motion_value:blunt`（打） |
| `motion_value:projectile` | PHYSICAL | 无 | `motion_value:projectile`（弹） |
| `somatics_core:generic_physical` | PHYSICAL | 无 | `somatics_core:generic_physical`（原版来源通用物理回退, P5-2 A） |
| `somatics_core:fire` | ELEMENTAL | `somatics_core:fire` | 同 id（火） |
| `somatics_core:water` | ELEMENTAL | `somatics_core:water` | 同 id（水） |
| `somatics_core:thunder` | ELEMENTAL | `somatics_core:thunder` | 同 id（雷） |
| `somatics_core:ice` | ELEMENTAL | `somatics_core:ice` | 同 id（冰） |
| `somatics_core:dragon` | ELEMENTAL | `somatics_core:dragon` | 同 id（龙） |

- 使用方可注册自定义通道（例如 `mymod:gunlance_fixed`、`mymod:sleep_element`）；`ELEMENTAL` 通道必须提供 `elementId`（定义中给出，或在每个伤害通道条目中给出）。
- 重复注册同一 `id` 抛 `IllegalStateException`；null/非法 `ResourceLocation` 拒绝。通道注册表只登记算法分类，不登记怪物肉质。
- `channelId` 用于回执与修正器键；`damageTypeTag` 用于在部位肉质表中查找本通道的肉质/吸收百分比。

### 3.2 `DamageFlag` 与 `DamageChannelEntry`

```java
enum DamageFlag {
    IGNORE_HITZONE,      // 跳过该通道的肉质/属性吸收倍率
    IGNORE_DEFENSE,      // 跳过防御力倍率（仅对 PHYSICAL 有意义）
    IGNORE_RESISTANCE,   // 跳过属性耐性倍率（仅对 ELEMENTAL 有意义）
    IGNORE_SHIELD,       // 护盾透传：全部通道都带此标志的命中不被护盾拦截/不结算到护盾部位
    FIXED,               // 固定伤害：rawDamage 即基数，跳过肉质/防御/耐性
    PERCENT_MAX_HEALTH   // 百分比总血伤害：rawDamage 为百分比点数，基数=目标最大生命×rawDamage/100，跳过肉质/防御/耐性
}

record DamageChannelEntry(ResourceLocation channelId, float rawDamage,
                          ResourceLocation damageTypeTag,
                          @Nullable ResourceLocation elementId,
                          Set<DamageFlag> flags) {}
```

条目校验：`rawDamage` 有限且 ≥ 0；`channelId` 已注册；`damageTypeTag` 非空；`flags` 非空并复制为不可变集合；`FIXED` 与 `PERCENT_MAX_HEALTH` 不能同时设置（同时设置抛 `IllegalArgumentException`）；同一 `DamagePacket` 内 `channelId` 唯一。

- `FIXED` 与 `PERCENT_MAX_HEALTH` 只绕过肉质、防御、耐性三项减伤；仍参与 `DAMAGE_MODIFIER`（如睡眠首击倍率可影响爆桶）、最终取整与总血/耐久扣除。护盾在数值内核之外另行判定（4.6）：全通道带 `IGNORE_SHIELD` 的命中透传护盾, 否则免伤屏障仍按整击判定.
- 非固定通道：`IGNORE_HITZONE` 只跳过肉质；`IGNORE_DEFENSE` 只跳过物理防御；`IGNORE_RESISTANCE` 只跳过属性耐性；三者互相独立且可与 `FIXED`/`PERCENT_MAX_HEALTH` 同时出现（此时被绕过的字段无额外作用）。
- 元素附加伤害（如火属性武器）由攻击方拆成独立 `ELEMENTAL` 通道；炮击类“固定+火”拆成两条通道，不设复合通道。

### 3.3 `DamagePacket` 及辅助数据

```java
record ImpactSpec(ImpactLevel level, int staggerTicks, Vec3 knockback) {}

record HitContext(Vec3 hitPosition, @Nullable Vec3 sourcePosition,
                  float distance, float angle) {}

record DeflectionSpec(int sharpnessTier, boolean ignoreDeflection) {}

enum AttackForm { MELEE, PROJECTILE, AREA, OTHER, UNSPECIFIED }

record DamagePacket(@Nullable Entity source, @Nullable Entity attacker,
                    List<DamageChannelEntry> channels,
                    @Nullable ImpactSpec impact,
                    Map<ResourceLocation, Float> accumulation,
                    @Nullable HitContext hitContext,
                    @Nullable DeflectionSpec deflection,
                    @Nullable Object dedupeKey,
                    AttackForm attackForm,                       // 缺省 UNSPECIFIED（旧构造重载）
                    Set<ResourceLocation> attackTraits) {}       // 缺省空集（旧构造重载）
```

校验与约定：

- `channels` 非空、复制为不可变列表；`accumulation` 可为空，复制为不可变 Map，值有限且 ≥ 0；`source`/`attacker` 可为空（环境伤害、自伤或纯固定伤害来源）。
- `dedupeKey` 为本次伤害的“同一次伤害”标识，按对象身份比较（`==`）。为空时以 `DamagePacket` 实例自身作为标识；适配原版 `DamageSource` 或部位 `hurt` 时传入该 `DamageSource` 实例。MotionValue 多次提交同一段同一目标时应传同一个 `dedupeKey`（例如攻击段令牌/伤害包令牌）；管线另按“同 tick 同 key 同宿主同部位只结算一次”兜底。
- `DeflectionSpec` 可为空：为空或 `ignoreDeflection=true` 不弹刀；非空时由攻击方给出斩味等级（整数）与心眼标志。弹刀规则、判定与攻击方反震硬直归 MotionValue（2026-12-29 P7-2 裁定，详见 MotionValue design.md）；本库只提供输入字段、DEFLECTION 阶段扩展点、`markDeflected()`、`DamageDeflectedEvent` 与 `HitReceipt.deflected` 回执。
- `accumulation` 的键为已注册或将被注册的计数/积蓄类型 id；未知键在进入 `ACCUMULATION` 时忽略并记日志（不因未知积蓄键而丢弃整个伤害包）。
- `attackForm` 不可为空；旧 8 参构造与旧 `of` 工厂保留，缺省 `UNSPECIFIED`。`attackTraits` 不可为空/null 元素，防御性复制为不可变集合；特性 id 由攻击侧约定（例如箭矢/子弹/贯通），本库不注册具体特性。护盾的 `ShieldFilter` 据此区分近战与投射物命中。

### 3.4 `HitReceipt` 与分通道回执

```java
enum ResolutionOutcome { SETTLED, PREVIEW, CANCELLED, DUPLICATE, TARGET_UNAVAILABLE, INVALIDATED }

record ChannelReceipt(ResourceLocation channelId, float rawDamage, Set<DamageFlag> flags, int hitzonePercent,
                      float afterHitzone, float afterDefense, float afterResistance,
                      float afterModifiers, int finalDamage) {}

record HitReceipt(ResolutionOutcome outcome,
                  float finalDamage,            // 本体各通道最终整数伤害之和（护盾无效/护盾命中时为 0）
                  float totalHealthDamage,      // 宿主实际损失的生命值（healthBefore - healthAfter）
                  boolean invalidated,
                  @Nullable ResourceLocation partId, int boxIndex, Set<ResourceLocation> partTags,
                  int stageBefore, int stageAfter, boolean broken, boolean severed,
                  boolean deflected, @Nullable ImpactLevel staggerLevel,
                  Map<ResourceLocation, ChannelReceipt> channels,
                  @Nullable ResourceLocation shieldSourceId,
                  @Nullable ShieldType shieldType,
                  boolean shieldInvalidated,    // 免伤屏障令整击无效
                  boolean projectileDeflected,  // 拦截到的是投射物（配合处置方式）
                  @Nullable ProjectileDisposition projectileDisposition,
                  boolean shieldHit,            // 命中耐久护盾部位（只扣护盾耐久）
                  double shieldDurabilityDamage,
                  double shieldOverkill,        // 超过剩余耐久的过量伤害, 不转嫁本体
                  double shieldRemainingDurability,
                  boolean shieldBroken,
                  Map<ResourceLocation, Float> accumulations,
                  Set<ResourceLocation> triggeredStates,
                  Set<ResourceLocation> flags) {}
```
- `invalidated=true` 表示本次调用未提交任何伤害类副作用（取消、重复、目标不可用或免伤屏障整击无效）；`PREVIEW` 的 `invalidated` 为 false；`INVALIDATED` 专指免伤屏障/无效化结果。`outcome` 区分结算、预览与无效原因。
- `finalDamage` 是数值内核算出的本体总最终整数伤害（用于扣部位耐久与送入生命流程的数值）；`totalHealthDamage` 是走完原版生命结算后的实际掉血（可能因原版事件或不可伤害状态更小，极端情况下为 0）。护盾不在逐通道数值内核里吸收伤害。
- 免伤屏障匹配时整击无效：`finalDamage=0`，`totalHealthDamage=0`，`staggerLevel=null`，不扣部位耐久与本体血量，`packet.accumulation` 与伤害派生积蓄均不生效；`shieldSourceId`/`shieldType` 记录屏障，`shieldInvalidated=true`，投射物命中时 `projectileDeflected=true` 并给出 `projectileDisposition`（KILL/DROP）。其它情况 `projectileDeflected=false`、`projectileDisposition=null`。
- `partId`/`partTags` 在无部位命中时为 null/空集，`stageBefore`/`stageAfter` 为 `-1`，`broken`/`severed` 为 false。
- `broken` 表示本次命中使该部位首次进入完全破坏状态；`severed` 表示该部位当前为 SEVER 失活。`broken`/`severed` 在事件取消或耐久 setter 改变结果后以实际提交状态为准。
- `channels` 保留条目输入顺序；`accumulations` 给出本次被处理计数器处理后的当前值（包含未触发阈值的值）；`triggeredStates` 给出本次触发的状态 id。
- 命中耐久护盾部位时只结算护盾耐久：`shieldHit=true`，`shieldDurabilityDamage` 为实际扣除耐久，`shieldOverkill` 为超出部分（不转嫁本体），`shieldRemainingDurability=0` 时 `shieldBroken=true` 且护盾移除；这不算本体受击，不扣本体血量与本体部位耐久，也不产生本体冲击/异常积蓄（`finalDamage=0`、`staggerLevel=null`、`triggeredStates` 为空）。未与护盾交互时 `shieldSourceId`/`shieldType` 为 null，其余护盾字段为 false/0。
- `ChannelReceipt.hitzonePercent` 为该通道在 HITZONE 阶段实际使用的有效肉质/属性吸收百分比（0..100, 已含阶段肉质覆盖, 在扣除耐久/推进阶段之前抓取）, 用于 MotionValue 在攻击侧判定“是否击中弱点”及表现, 避免破坏后阶段肉质变化导致回查不一致.
- `flags` 为结果/表现标志集合（建议使用 `somatics_core:*` 命名，例如 `somatics_core:shielded`、`somatics_core:deflected`、`somatics_core:stagger_resisted`、`somatics_core:zero_damage`）。`staggerLevel` 为空表示本次未造成硬直（无冲击、被霸体挡下或被取消）；若玩家/怪物被施加了状态（如气绝、麻痹），由 `triggeredStates` 承载，不在 `staggerLevel` 重复表达。
- 回执不可修改；`preview` 返回的 `outcome=PREVIEW`，各数值/阶段/积蓄结果为“若执行将会得到”的预测，`totalHealthDamage` 同样给出预测值，但不提交任何状态。

## 四、数值模型

### 4.1 肉质与属性吸收（open issue 19 / 22）

- **取值范围统一为 0..100**（修订早先草案的 1..100；同步需要修改现有 `BodyPartDefinition.MIN_HITZONE`，后续开发顺序第 1 步执行）。`0` 表示该通道对部位不造成伤害（吸收无效/完全免疫），`100` 表示全额。未配置的通道按 100 处理（与现有裁定一致）；使用方可为 0..100 的任意整型值。
- 肉质表键为 `ResourceLocation` 的伤害类型/通道标签；管线按条目 `damageTypeTag` 查找。`BodyPartDefinition.hitzones()` 保留为基础表；`BreakStage` 增加可选 `hitzoneOverrides`（默认空 Map），用于表达“部位破坏/进入下一阶段后肉质变化”的 MH 原型行为。
- **有效肉质**：当前阶段 `stageIndex` 在该阶段存在 `hitzoneOverrides` 时使用覆盖表（未覆盖的键回退基础表）；无阶段或空列表使用基础表；完全破坏（`broken=true`）且最后阶段为 BREAK 时，若最后阶段声明了覆盖表则继续使用该覆盖表（破坏后肉质延续），否则回退基础表；SEVER 后部位已不可命中，不再查询。
- `HitzoneApi` 提供：`getBase(entity, partId, channelKey)`（仅基础表）、`getEffective(entity, partId, channelKey)`（按当前阶段/破坏状态的有效值）、`getProfile(entity, partId)`（当前有效表）。不提供任意动态修改/伤口/软化 API。
- 物理肉质（斩/打/弹）只乘物理通道，属性吸收（火/水/雷/冰/龙）只乘属性通道；同一张表、同一 API，结算时按通道类型分别套用不同公式。

### 4.2 防御力与属性耐性（open issue 20）

**数据来源（定稿）**：

- 本库注册独立的实体属性作为基础值，不自动读取原版 `Attributes.ARMOR`，也不让原版护甲在最终生命流程中再减一次；使用方若需要原版护甲/装备影响，通过属性或修正器桥接。
- 新增属性（`somatics_core` 命名空间，所有 LivingEntity 可用，默认 0）：
  - `somatics_core:defense`：物理防御力，范围 0..9999；
  - `somatics_core:fire_resistance` / `water_resistance` / `thunder_resistance` / `ice_resistance` / `dragon_resistance`：各属性耐性，范围 -100..100（负值代表易伤）。
- 自定义属性通道的耐性基础值为 0，通过 `DefenseModifierApi` 以同一组耐性键提供修正。
- 临时修正由 `DefenseModifierApi` 管理（基础属性值之上叠加）。有效值计算顺序见 4.3；防御力结果下限 0，耐性夹到 [-100, 100]。

**公式**：

```text
物理通道：  减免后 = 减免前 × 100 / (100 + D)          D = max(0, 有效防御力)
属性通道：  减免后 = 减免前 × clamp((100 - R) / 100, 0, 2)   R = 有效属性耐性
```

- 物理通道只过防御力，不过属性耐性；属性通道只过属性耐性，不过防御力。
- D=0 或 R=0 时倍率为 1；负耐性 R<0 使倍率大于 1（最多 2 倍），R=100 时倍率为 0（免疫）。
- `IGNORE_DEFENSE` 对物理通道跳过第一式；`IGNORE_RESISTANCE` 对属性通道跳过第二式；`IGNORE_HITZONE` 只跳肉质，仍分别走对应防御/耐性公式。
- 中间计算用 `double` 保存，最终每通道伤害再取整（4.4）。

### 4.3 受击侧修正器（防御力/耐性/受伤倍率）

操作枚举沿用 `ModifierOperation { FIXED, PERCENT, MULTIPLY, OVERRIDE }`。修正器记录由 `(target, key, sourceId, operation, value, priority, durationTicks)` 唯一确定；同一 `(target, key, sourceId)` 再次添加覆盖旧记录并重置时长。

- **键与基础值**：基础值取自 4.2 的属性（`somatics_core:defense` 与 `somatics_core:<element>_resistance` 五个内置属性；自定义元素基础 0）。`DefenseModifierApi` 的 key：防御力用 `somatics_core:defense`，属性耐性用 `elementId` 本身（如内置 `somatics_core:fire`，自定义元素直接使用其 id）；该键的修正器叠加在对应基础属性值上。`DamageTakenModifierApi` 的 key 为 `somatics_core:all_damage`、`somatics_core:physical_damage`、`somatics_core:elemental_damage`、通道 id 或属性 id。
- **顺序**：按 `priority` 从小到大执行；同优先级按注册先后；同一修正器只应用一次。
- **运算**（对当前值 `x` 顺序执行）：`FIXED: x += value`；`PERCENT: x *= 1 + value/100`；`MULTIPLY: x *= value`；`OVERRIDE: x = value`。防御力/耐性链结束后夹到各自范围；伤害通道链结束后 `max(0, x)`。
- **伤害通道匹配**：通道查找所有匹配其 `channelId`、其种类键（`physical_damage`/`elemental_damage`）、其 `elementId`（若有）、以及 `all_damage` 的修正器，合并为一个列表后按 `priority` 与注册顺序执行。
- **寿命**：`durationTicks < 0` 为永久直到手动移除；`durationTicks == 0` 在当前服务端 tick 结束后移除；`> 0` 为持续该数量的服务端 tick（服务器 tick 末统一递减与清理）。修正器按服务端权威存储并随实体保存/同步；具体网络与持久化在实现阶段按既有 `SomaticsNetwork`/PersistentData 模式落地。
- **战斗阶段/状态**：`CombatPhaseApi` 进入/退出阶段时把阶段声明的 `modifierKeys` 以对应阶段为 `sourceId` 加入/移出上述修正器；使用方也可在状态进入/退出时自行加/移修正器。

### 4.4 通道结算、取整与保底（open issue 22）

每个通道单独结算；流程如下：

1. **基数**：`amount = rawDamage`；若带 `PERCENT_MAX_HEALTH`，`amount = max(0, target.getMaxHealth()) * rawDamage / 100.0`。若带 `FIXED`，跳过第 2–4 步；若带 `PERCENT_MAX_HEALTH` 同样跳过第 2–4 步。
2. **肉质**：若未带 `IGNORE_HITZONE`，`amount *= effectiveHitzone(damageTypeTag) / 100.0`。
3. **防御/耐性**：物理通道在未带 `IGNORE_DEFENSE` 时 `amount *= 100.0 / (100.0 + D)`；属性通道在未带 `IGNORE_RESISTANCE` 时 `amount *= clamp((100.0 - R) / 100.0, 0.0, 2.0)`。
4. **受伤修正**：按 4.3 对通道应用 `DamageTakenModifierApi` 链（`FIXED`/`PERCENT_MAX_HEALTH` 也参与此步）。
5. **弹刀**：`DEFLECTION` 阶段为外部扩展点；攻击侧（MotionValue）判定弹刀后通过 `markDeflected()` 记录 `deflected`，本库不内置弹刀规则表或攻击侧反震硬直（见 4.5）。受击侧若由使用方处理器在 DEFLECTION 阶段调整伤害，按处理器实现。
6. **最终取整**：对每通道受伤修正后的数值 `x`：若 `x <= 0` 则 `finalDamage = 0`；否则 `finalDamage = max(1, floor(x + 0.5))`（正数四舍五入到整数，且有效正伤害至少 1 点）。`finalDamage` 为非负整数。
7. **汇总**：`finalDamage = Σ 各通道 finalDamage`（float 承载整数和）；全部通道为 0 时总最终伤害为 0；被完全格挡/取消/无效化不进入此汇总。
8. **护盾（不在逐通道数值内核内）**：本次命中在进入本体数值/提交阶段前先经 `SHIELD` 判定（见 4.6）。免伤屏障匹配则整击无效, 不被任何通道取整/汇总；命中耐久护盾部位则只结算护盾耐久, 不进入本体数值；只有透传/未被护盾拦截的命中才按第 1–7 步得到本体总伤害。

说明：

- 中间值不取整；只在最终取整。多个通道分别取整后相加（例如物理 21.33→21，属性 4→4，合计 25）。
- 单通道有效正伤害至少 1；如果肉质/耐性/修正导致该通道严格为 0（例如 0 肉质或 100 耐性），该通道为 0，不触发保底。正小数取整前小于 0.5 仍保底 1。
- `IGNORE_HITZONE` 与 `FIXED` 的区别：前者只跳肉质，仍受防御或耐性影响；后者三者全跳。`IGNORE_SHIELD` 只控制护盾：全部通道都带该标志时透传护盾，只要还有一个通道未带，免伤屏障仍按整击判定（见 4.6）。
- 本体部位耐久与本体总血使用本体最终总伤害（4.4 第 7 步结果）; 命中耐久护盾部位时只扣护盾耐久, 不扣本体部位耐久与总血。

**计算示例（用于后续纯 Java 自检）**：

| 场景 | 输入 | 计算 | 结果 |
| --- | --- | --- | --- |
| 单物理通道 | 斩 raw=45，肉质 60，D=150 | 45×0.60=27；27×100/250=10.8 | 10.8→`11` |
| 物理+属性多通道 | 斩 raw=40，肉质 80，D=50；火 raw=20，火吸收 25，R=20 | 物理 40×0.8×100/150=21.333→21；火 20×0.25×0.8=4 | 合计 `25` |
| 固定伤害基线 | FIXED raw=50 | 跳过肉质/防御/耐性，无修正器 | 合计 `50` |
| 百分比总血 | 最大生命 200，PERCENT_MAX_HEALTH raw=5 | 200×5/100=10，跳过肉质/防御/耐性 | 合计 `10` |
| 0 肉质通道 | 斩 raw=50，肉质 0 | 50×0=0，严格为 0，不触发正伤害保底 | `0`，`zero_damage` |
| 修正器顺序 | 斩 raw=100，肉质 100，D=0；修正 priority1 FIXED +10，priority2 PERCENT +20，priority3 MULTIPLY 2 | 100→110→132→264 | `264` |

### 4.5 弹刀（DEFLECTION）在管线中的接口

- 本库提供 `DEFLECTION` 阶段位置、`DeflectionSpec` 输入、`ResolutionContext.markDeflected()`、`DamageDeflectedEvent` 与 `HitReceipt.deflected`/`DamageResultFlags.DEFLECTED`。DEFLECTION 核心为空，外部可注册 `ResolutionHandler`（priority>=0）按自身规则调用 `markDeflected()`；本库不实现 `DeflectionRuleRegistry`/`DeflectionRule`/`staggerResult`。
- 弹刀后的攻击方反震硬直、动作、派生锁定与斩味消耗属于攻击动作，归 MotionValue（已写入其 design.md）；不进入本库 STAGGER 账本，也不替换本次受击方冲击。本库不内置具体弹刀阈值/伤害/硬直数值表。心眼等攻击侧修正归 MotionValue。

### 4.6 护盾（免伤屏障与耐久护盾部位，2026-12-28 主创裁定 + A1/A2/A3/B1 落地）

原“按优先级逐通道吸收的护盾池”已废弃。护盾分两类, 一个怪物同一时刻最多只有一层护盾, 转状态或被打碎即移除（增加时的 `sourceId` 仅用于移除/查询/事件）。模型与实现见 [design.md](design.md) 护盾章节与 `top.matcha.somatics.api.shield`。

- **免伤屏障 `ShieldType.IMMUNITY`**：`ImmunityShieldSpec(sourceId, filter, durationTicks, projectileDisposition)`。`ShieldFilter` 字段 channels, kinds, elements, damageTypeTags, attackForms, attackTraits, 每个字段内部任一匹配、字段之间为且、空集不限；通道级条件只要任一通道满足即整击匹配。匹配后整次受击直接无效——所有通道伤害为 0, 不产生冲击硬直, 不结算异常/积蓄, 不扣本体部位耐久与本体血量；无耐久, 命中不消耗, 由持续时间到期或所属状态退出移除。**2026-12-28 裁定 (B1)**：炎王龙火缠、麒麟雷缠是怪物状态产生的护盾, 实际 `ShieldFilter` 为 `ALL`——完全免疫箭矢、弹药与近战攻击, 包括属性伤害也完全无效。免伤屏障没有耐久与肉质表, 语义上等价于全伤害肉质 0 与属性吸收 0。
- **投射物（原“直接弹开箭矢”并入免伤屏障）**：`ShieldFilter.attackForms = {PROJECTILE}`（可再加 `attackTraits`）。匹配的投射物命中整击无效并标记 `projectileDeflected=true`, 消耗的 `projectileDisposition` 为 `KILL`（直接移除弹射物）或 `DROP`（失去命中并坠落）; 两种处置都要求弹射物不再命中任何实体, 表现即未击中。本库只做判定并给出处置决定并发布 `ShieldRicochetEvent`, 实际 kill/坠落由后续投射物执行层（MotionValue 投射物或本库原版箭矢适配器）执行。**2026-12-28 裁定 (B1)**：钢龙黑风只拦箭矢, 且包括弩的弹药；攻击特性由 MotionValue 注册, arrow 与 bullet 共用同一伤害类型/特性, 本库只按 `ResourceLocation` 比较而不硬编码特性 id；具体黑风数据使用 `attackForms={PROJECTILE}` 加对应攻击特性筛选。近战攻击范围内向玩家施加龙风压使其无法攻击属于状态/光环效果与怪物招式, 后续由通用实体状态系统与 MotionValue/使用方承载, 不在护盾 API 内。
- **耐久护盾部位 `ShieldType.DURABILITY`**：`DurabilityShieldSpec(sourceId, durationTicks, maxDurability, boxCount, ShieldPositioner positioner, Map<ResourceLocation, Integer> hitzones)`（旧 5 参构造保留, 缺省空表 = 全部伤害类型 100）。相当于怪物在指定状态下额外生成的受击部位：有自己的世界空间碰撞箱（`DamageShieldApi.getHitboxes`）、自己的肉质/属性吸收表（键为伤害类型标签, 0..100, 与 `BodyPartDefinition.hitzones` 同口径）与耐久池。**裁定 A1(B) / A2(A)**：护盾受击按标准数值流程计算——`ShieldResolver.calculateDurabilityDamage(packet, hostInput, spec)` 以护盾肉质替换本体肉质, 防御力、属性耐性、受伤修正链沿用宿主当前值；`FIXED`/`PERCENT_MAX_HEALTH` 仍跳过护盾肉质/防御/耐性但参与受伤修正；每通道最终整数取整, 各通道整数之和即护盾受击值（`DamagePipelineRequest.shieldHit` 与 `DamageResolver.resolveShieldHit` 走同一逻辑）。以该整数和扣护盾耐久（`ShieldResolver.applyDurabilityDamage` / `DamageShieldApi.applyDurabilityDamage`）；命中只扣护盾耐久, 不扣本体血量, 不扣本体部位耐久, 不向本体传导冲击硬直或异常积蓄（`HitReceipt.staggerLevel=null`、`accumulations` 为空、`triggeredStates` 为空）；耐久归零即打碎并立即移除, 过量伤害计入 `shieldOverkill` 不转嫁。波衣龙液纱属此类。
- **贯通几何穿透**：贯通弹/贯通箭矢在攻击侧投射物碰撞中沿弹道先后/同时命中液纱碰撞箱与下方本体碰撞箱；对液纱的 1–2 次命中照常按护盾肉质扣液纱耐久（每次命中独立走护盾命中结算）, 穿透到下方本体的碰撞箱另行提交本体受击。这是投射物几何多段命中, 不是护盾侧特性穿透, 也不再用 `penetratedByTraits` 之类规则。
- **单层与生命周期**：同一目标再次 `addShield` 抛 `IllegalStateException`; 状态切换由调用方 `removeShield`/`clearShield` 后添加新状态护盾; 时长语义与修正器一致（负数永久, 0 与 1 当前 tick 末移除, N 生效 N tick）。`ShieldStore.tick()` 返回到期记录, `ShieldRuntime` 在服务端 tick END 发布 `ShieldExpiredEvent`; 离开世界/停服清理。
- **`IGNORE_SHIELD` 透传**：伤害包全部通道都带 `DamageFlag.IGNORE_SHIELD` 时, 本次命中不被免伤屏障拦截也不结算到耐久护盾部位（管线按当前通道标志判断全部带齐）; 本体命中透传后正常结算并记录 `somatics_core:shield_bypassed`; 显式耐久护盾目标若全通道带该标志, 不扣护盾耐久, 回执 `outcome=INVALIDATED`、`invalidated=true`、`shieldHit=false` 并记录该标志; 混合标志时免伤屏障仍按整击判定。
- **护盾事件（2026-12-28 裁定 S9）**：`ShieldCreatedEvent`（`addShield` 成功写入账本后）、`ShieldHitEvent`（耐久护盾受击扣耐久后）、`ShieldBrokenEvent`（耐久归零打碎并移除后, 紧随 `ShieldHitEvent`）、`ShieldExpiredEvent`（时长到期移除后）、`ShieldRicochetEvent`（免伤屏障拦截投射物并给出 KILL/DROP 时, 原拟 `ShieldProjectileDeflectedEvent` 改名）。均为通知型、不可取消、仅服务端；手动 `removeShield`/`clearShield` 不发布事件。旧名 `DamageShieldAbsorbedEvent`/`DamageShieldDepletedEvent` 废弃。
- **第 3–4 步实现与边界**：`DurabilityShieldSpec.hitzones`、`ShieldResolver.calculateDurabilityDamage`、五个护盾事件与 `ShieldStore.tick()` 到期记录已实现。第 4 步 `DamageResolutionPipeline` 已接入 SHIELD 阶段与回执：本体命中若当前为 `IMMUNITY` 且非透传、filter 匹配则整击无效, 跳过后继阶段并返回 `INVALIDATED`（无伤害/冲击/积蓄/部位与血量扣减）; 投射物命中同时给出 `projectileDeflected=true` 与 `projectileDisposition`, 并发布 `ShieldRicochetEvent`。耐久护盾命中走显式目标入口 `DamageResolver.resolveShieldHit/previewShieldHit`（纯 Java：`DamagePipelineRequest.shieldHit`）; SHIELD 阶段确定护盾肉质路径与 `shieldHit=true`, 在 FINAL_DAMAGE 取整（含 `DamageCalculatedEvent` 改写/取消）之后以各通道最终整数之和计算护盾耐久结果并发布 `ShieldHitEvent`（打碎时再发布 `ShieldBrokenEvent`）。纯 Java 入口只返回预测/结果不修改外部状态；运行期 `resolveShieldHit` 在非预览 `SETTLED` 时由管线先提交耐久变化到 `ShieldStore` 再发布 `ShieldHitEvent`/`ShieldBrokenEvent`（监听者读到扣减后的剩余耐久；不重复发事件）。2026-12-28 第 5 步已完成：`VanillaDamageAdapter` 在有耐久护盾时按来源位置到目标中心线段与护盾 AABB 相交优先路由到 `resolveShieldHit`；`VanillaProjectileAdapter` + `AbstractArrowMixin` 为原版箭矢家族实现 `KILL`（`discard`）、`DROP`（`Pickup.ALLOWED` 时 `spawnAtLocation(getPickupItem(), 0.1F)` 后 `discard`）及耐久盾 AABB 移动前扫掠截获（与方块遮挡比较），普通箭矢命中护盾后停止不伤本体；死亡时 `ShieldRuntime` 静默清空护盾。MotionValue 投射物仍由 MotionValue 依据回执执行；同步与持久化留原第 9 步（现第 4 项）。

| 场景 | 输入 | 结果 |
| --- | --- | --- |
| 免伤屏障（火缠/雷缠类, 整击无效） | `ShieldFilter.ALL` 或匹配条件命中, 任意多通道/冲击/积蓄 | 整击无效：伤害 0, 无冲击, 无积蓄, 不扣部位/本体; 无耐久 |
| 箭矢被黑风拦下 | PROJECTILE 命中, 带 MotionValue 共用箭矢/弩弹特性, disposition = KILL | `invalidated=true`, `projectileDeflected=true`, 弹射物处置 KILL; 无伤害/冲击/积蓄; 发布 `ShieldRicochetEvent` |
| 液纱耐久受击（护盾肉质） | 斩 raw=100 护盾肉质 50%, 火 raw=40 护盾肉质 100%, 宿主防御 100 火耐性 -100 | 斩 100×0.5×100/200=25；火 40×1×2=80；合计 105 扣护盾耐久 |
| 液纱耐久 180 依次受 60/75/45 三次命中 | 每次按护盾肉质算出受击值并只扣护盾耐久 | 剩余 120 → 45 → 0, 第三次打碎移除并发布 `ShieldHitEvent` + `ShieldBrokenEvent`; 本体血量未因这三次命中扣减 |
| 液纱护盾肉质 0 | 斩 raw=100 护盾肉质 0 | 护盾受击值 0, 不扣耐久; 本体无伤 |
| 贯通同时命中液纱与本体 | 攻击侧分别提交护盾命中与本体命中 | 护盾按命中次数、各按护盾肉质扣耐久; 本体命中另走本体数值管线; 去重范围区分护盾 (sourceId, boxIndex) 与本体部位, 互不替代 |

### 4.7 原版（非 MotionValue）受击适配（2026-12-28 第 5 步落地，P5-1～P5-8 按推荐）

- **接管范围**：`LivingEntityPartsMixin` 在 `LivingEntity.hurt` HEAD 调用 `VanillaDamageAdapter.interceptLivingHurt`；仅当目标是注册了部位的 LivingEntity、服务端、原伤害源非内部类型、攻击类来源（存在直接/来源实体，或 DamageType 带 `is_projectile`/`is_explosion` 标签）时接管。环境/持续伤害、无部位实体保持原版（含原版无敌帧）。内部已结算伤害源为 `somatics_core:settled_damage`，由 `SomaticsDamageTypes.isSettledDamage` 直接放行原版流程。
- **来源映射（P5-2 A）**：`VanillaDamageAdapter.fromVanillaSource` 生成单通道包，`dedupeKey = 原 DamageSource 实例`；`selectMapping` 在有效肉质表（部位 `HitzoneApi.getProfile` 或耐久护盾 `spec.hitzones()`）键的插入顺序中找来源标签的首个匹配：命中键已注册为通道则用该通道与该键，否则用 `somatics_core:generic_physical` 并保留该肉质键；无肉质命中时再找来源标签中的已注册通道，最后回退 `generic_physical` + 同名肉质键（默认 100）。
- **AOE 最近部位与护盾优先**：`origin` 取 `DamageSource.getSourcePosition()`，为空取来源实体/直接实体位置，再空则命中宿主本体；遍历可命中 `BodyPartEntity` 取 AABB 最近欧氏距离，距离相同保持注册/扫描顺序；无可用部位命中宿主本体。耐久护盾在 `origin → 宿主包围盒中心` 线段与护盾碰撞箱相交时优先走 `resolveShieldHit`（最早交点碰撞箱）。
- **返回值（P5-4）**：`VanillaDamageAdapter.isHurtHandled` 仅对 `SETTLED`/`INVALIDATED` 返回 true；其余结果与非法参数返回 false。
- **内部生命提交（P5-5/P5-6）**：`DamageHealthApplier.applySettledDamage` 保留原 `packet.source()`/`packet.attacker()` 构造 `somatics_core:settled_damage` 伤害源并调用原版 `LivingEntity.hurt`；数据包注册该伤害类型及 `bypasses_armor/shield/invulnerability/cooldown/effects/resistance/enchantments` 标签；原版生命阶段事件照常触发并可取消/改写，`totalHealthDamage = max(0, healthBefore - healthAfter)`；不主动重放原版着火/护甲耐久等附加效果。部位破坏事件在原版来源时以原 `DamageSource` 触发，其它来源使用内部伤害源。
- **原版箭矢（P5-1 B/P5-7/P5-8）**：`AbstractArrowMixin` 在 `AbstractArrow.tick` HEAD 调用 `VanillaProjectileAdapter.interceptArrowSweep`（移动前对附近有耐久护盾的部件宿主做线段-AABB 扫掠并与方块遮挡距离比较，命中则结算耐久、`discard` 箭矢并取消本 tick）；`onHitEntity` HEAD 调用 `interceptArrowOnEntity`（免疫屏障按 `VanillaDamageAdapter` 构造的包匹配并整击无效，按回执 `KILL`/`DROP` 处置；耐久护盾若在 `xo..当前位置` 线段相交则结算并移除箭矢）。箭矢伤害按原版 `ceil(clamp(速度 × baseDamage))` 加暴击加值计算。`attackForm` 分类：`is_explosion`→AREA；直接实体为 `Projectile` 或带 `is_projectile`→PROJECTILE；实体攻击者为 LivingEntity→MELEE；否则 OTHER。原版投射物的 `attackTraits` 取 `VanillaDamageAdapter.addProjectileAttackTrait(ResourceLocation)` 登记的共用特性（默认空，由 MotionValue/使用方在运行期登记；本库不硬编码 id）。
- **死亡清理（关联第 9 条）**：`PartEvents.onLivingDeath` 清空部位（重置状态/停用碰撞箱/清 PersistentData），`ShieldRuntime` 与 `ModifierRuntime` 各自新增 `onLivingDeath` 静默清空护盾与修正器（不发布事件）。
- **性能优化**：每 hit 以 1 物理 + 1 属性为常见上限；`ModifierChain.applyForKey/applyForChannel` 等价快速求值（0/1 匹配不分配列表）；`ResolutionContext` 预计算物理防御倍率与本次出现元素的耐性倍率，物理 3 通道共用同一倍率/同一路径、属性 5 通道共用同一路径；`DamageCalculator` 使用同一缓存与快速链；`DamageResolver.buildTargetInput` 只读取本次通道实际用到的属性。通用循环保留以兼容自定义通道/额外通道组合。

## 五、收尾：管线阶段、处理器与上下文

### 5.1 阶段枚举（定稿修订）

将早期草案的 `DAMAGE_REDUCTION` 拆为可按子步骤扩展的显式阶段，最终顺序固定如下：

```java
enum ResolutionStage {
    RECEIVE, DEDUPLICATE,
    HITZONE, DEFENSE, ELEMENT_RESISTANCE, DAMAGE_MODIFIER, DEFLECTION,
    SHIELD, FINAL_DAMAGE,
    DURABILITY_HEALTH, STAGGER, ACCUMULATION, PART_BREAK, RECEIPT
}
```

| 顺序 | 阶段 | 库内固定职责 | 外部可扩展点 | 可取消/改写 |
| --- | --- | --- | --- | --- |
| 1 | `RECEIVE` | 校验输入（null、非法数值、未注册通道、hitPart 归属、boxIndex 范围）；构造上下文；触发 `DamageReceiveEvent` | 事件监听 | 可取消 |
| 2 | `DEDUPLICATE` | 按 `(tick, dedupeKey 身份, target UUID, partId)` 查重；首次出现即登记；重复返回 `DUPLICATE` 回执且不产生副作用 | 不开放处理器（防止绕过去重） | 只读 |
| 3 | `HITZONE` | 按当前有效肉质表乘 `h` / 100；跳过 `IGNORE_HITZONE`、`FIXED`、`PERCENT_MAX_HEALTH` | 仅通过 `DamageCalculatingEvent` 调整输入 | 可在计算事件改写 raw/flags |
| 4 | `DEFENSE` | 对 PHYSICAL 通道按 `100/(100+D)` 乘算；跳过 `IGNORE_DEFENSE`/固定类 | 属性与 `DefenseModifierApi` 链在阶段内取值 | 不可直接取消单个通道 |
| 5 | `ELEMENT_RESISTANCE` | 对 ELEMENTAL 通道按耐性倍率乘算 | 属性与修正器链 | 不可直接取消单个通道 |
| 6 | `DAMAGE_MODIFIER` | 应用匹配的 `DamageTakenModifierApi` 链；阶段修正键已转为修正器 | 修正器注册/事件 | 可通过 `DamageCalculatingEvent`（前）与后续取消 |
| 7 | `DEFLECTION` | 外部处理器可按攻击侧规则比较 `DeflectionSpec`/有效肉质并调用 `markDeflected()`；核心为空，仅负责回执标记与事件 | 外部 `ResolutionHandler`（MotionValue 弹刀规则归攻击侧） | 不可在阶段内取消 |
| 8 | `SHIELD` | 按当前通道标志判断 `IGNORE_SHIELD` 全通道透传；本体命中若当前为 `IMMUNITY` 且 filter 匹配则整击无效（零伤害、无冲击、无异常积蓄、不扣本体部位耐久与血量；投射物记录处置并发布 `ShieldRicochetEvent`）；显式耐久护盾目标则确认护盾肉质路径并标记 `shieldHit`（以各通道最终整数之和扣护盾耐久在 FINAL_DAMAGE 取整与事件之后执行，并发布 `ShieldHitEvent`/`ShieldBrokenEvent`） | `ShieldResolver`、外部处理器、护盾事件（名称已定） | 整击无效为护盾核心结果, 不由外部处理器单独取消 |
| 9 | `FINAL_DAMAGE` | 逐通道最终取整（正数至少 1）；汇总 | `DamageCalculatedEvent` 可在提交前改写最终整数/取消 | 可取消（提交前最后闸门） |
| 10 | `DURABILITY_HEALTH` | 先部位耐久与破坏事件，再生命结算；记录阶段变化、弹刀、实际扣血 | `PartBreakRule`、`PartBreakEvent`/`PartBrokenEvent`、`HealthThresholdEvent` | 不可取消 |
| 11 | `STAGGER` | 处理 `ImpactSpec`（可扩展冲击类型）、霸体比较、硬直抗性、多条硬直优先级、击退与硬直提交；胆怯计数留第 12/8 步 | `ImpactTypeRegistry`、`StaggerCalculator`、`StaggerRuntime`、`DamageStaggerEvent`、`DamageResolvedEvent` | 不可取消（外部处理器可改写硬直待提交结果） |
| 12 | `ACCUMULATION` | 应用 `packet.accumulation` 与伤害派生异常计数；阈值、抗性递增、触发状态/事件 | `CombatCounterRegistry`、阈值事件/异常触发事件 | 不可取消 |
| 13 | `PART_BREAK` | 部位破坏后的派生处理：破坏报酬、残肢/遗体相关事件、破坏计数；阶段推进与破坏事件已在阶段 10 完成 | `PartBreakRewardRegistry` 等 | 不可取消 |
| 14 | `RECEIPT` | 冻结回执并返回；可选触发 `DamageResolvedEvent` | 只读监听 | 不可取消 |

**实现边界（2026-12-28，第 4 步 + 第 5 步更新；2026-12-29 第 7 步同步弹刀归属）**：`DEFLECTION` 核心仅预留阶段与 `DamageDeflectedEvent`（外部处理器可调用 `context.markDeflected()`）；弹刀后的攻击方反震硬直、动作与斩味消耗归 MotionValue（见其 design.md），本库不实现弹刀规则表。**第 5 步起**：运行期非预览 `SETTLED` 本体的 `DURABILITY_HEALTH` 已提交真实部位耐久/破坏事件/同步持久化与内部生命扣除（`totalHealthDamage` 为实际掉血，`stageAfter/broken/severed` 取 `PartAttachment.commitDamage` 实际结果；纯 Java 无实体/世界与 preview 仍为预测值、阶段不推进且不提交外部状态）。第 7 步起 `STAGGER` 已接入真实硬直子系统（详见 [stagger_system.md](stagger_system.md)）：按注册冲击类型、霸体与硬直抗性计算最终时长/击退，运行期非预览提交到瞬时 `StaggerStore` 并叠加一次击退冲量，死亡/离开世界/停服静默清理；`STAGGER` 外部处理器（priority>=0）可通过 `ResolutionContext.setStaggerLevel/setStaggerTicks/setStaggerKnockback` 改写待提交结果。第 8 步已接入 `ACCUMULATION`（`CombatCounterRuntime` 只处理计数器与阈值/异常事件，不直接调用状态或硬直 API）；第 9 步已接入 `PART_BREAK`（`PartBreakRuntime` 处理规范奖励、残肢、遗体生成顺序）与 `DURABILITY_HEALTH` 的 `PartBreakRule` 耐久过滤/倍率，且生命提交后发布 `HealthThresholdEvent`、管线末尾求值战斗阶段。`DamageCalculatedEvent` 不改写已免伤整击无效的命中（该路径在 SHIELD 阶段结束前直接进入 RECEIPT，不经过 FINAL_DAMAGE）。

### 5.2 处理器注册与执行规则

```java
interface ResolutionHandler { void handle(ResolutionContext context); }
DamageResolutionPipeline.registerHandler(ResolutionStage stage, int priority, ResolutionHandler handler);
```

- 每个阶段按 `priority` 升序执行处理器；同优先级按注册顺序；数值越大越晚执行。库内核心逻辑占用 `priority = 0`（按上表的固定顺序执行）；外部处理器 priority < 0 插到库内核心前，priority >= 0（含 0）在核心后按优先级/注册顺序执行（在非只读阶段修改上下文需遵守阶段允许范围，越界修改抛 `UnsupportedOperationException`）。`DamageCalculatingEvent` 在 `RECEIVE`/`DEDUPLICATE` 之后、`HITZONE` 之前触发；`DamageCalculatedEvent` 在 `FINAL_DAMAGE` 取整完成后、`DURABILITY_HEALTH` 前触发。
- `RECEIVE`、`DEDUPLICATE`、`FINAL_DAMAGE`、`DURABILITY_HEALTH`、`RECEIPT` 为结构性阶段；它们与 `HITZONE`/`DEFENSE`/`ELEMENT_RESISTANCE` 均不接受外部 `ResolutionHandler`（`registerHandler` 抛 `UnsupportedOperationException`）。`HITZONE`/`DEFENSE`/`ELEMENT_RESISTANCE` 的扩展通过属性/修正器与 `DamageCalculatingEvent` 完成；`DAMAGE_MODIFIER`、`DEFLECTION`、`SHIELD`、`STAGGER`、`ACCUMULATION`、`PART_BREAK` 接受外部处理器。
- 处理器抛出异常：提交前阶段应保证上下文已回滚/未产生副作用，异常向上抛出由调用方处理（记日志）；进入 `DURABILITY_HEALTH` 后核心处理器不得抛异常并不得调用外部处理器；外部处理器在这些阶段的只读事件监听中抛异常由 Forge 事件总线常规处理，不应破坏已提交状态。
- 取消：仅 `DamageReceiveEvent`（RECEIVE 阶段, 取消后不登记去重）、`DamageCalculatingEvent`（位于 `HITZONE` 之前，可改写输入、可取消）、`DamageCalculatedEvent`（位于 `FINAL_DAMAGE` 内取整后、提交前，可改写最终整数、可取消）可取消；取消后返回 `outcome=CANCELLED`、`invalidated=true`、`finalDamage=0` 的回执（`flags` 含 `somatics_core:cancelled`），不产生任何耐久/总血/硬直/积蓄副作用；若已经在 `DEDUPLICATE` 登记，去重键保持占用（同一次伤害不会因取消而在同 tick 被再次结算）。`DamageCalculatingEvent` 的取消与改写发生在去重登记之后、任何数值阶段之前。
- `ResolutionContext` 已实现接口：`level()`（纯 Java 为 null）, `target()`/`hitPart()`（纯 Java 为 null）, `boxIndex()`, `partId()`, `originalPacket()`, `request()`, `isPreview()`, `isShieldTarget()`, `shieldState()`, `durabilityShieldState()`, `channels()`（`ResolutionChannel` 只读视图 + 受控写方法）, `channel(id)`/`findChannel(id)`, `effectiveDefense()`, `effectiveResistance(elementId)`, `effectiveHitzone(channelId)`, `maxHealth()`, `currentStage()`, `cancel(reason)`, `markDeflected()`, `setStaggerLevel(level)`, `setFinalDamage(channelId, int)`. 第 7 步新增硬直相关：`staggerResolution()` 读取当前待提交 `StaggerResolution`；`setStaggerLevel(@Nullable ImpactLevel)`（null 取消硬直与击退）、`setStaggerTicks(int)`、`setStaggerKnockback(Vec3)` 仅 STAGGER 阶段可用；`staggerLevel` 只在最终会生效的硬直非空时为该等级（纯击退/被抵消/致死为 null）。 回执由上下文在 RECEIPT 冻结构建, 不开放外部 `receiptBuilder`。`ResolutionChannel` 的 `setRawDamage` 仅 `DamageCalculatingEvent` 窗口可用；`setCurrentDamage` 仅 `HITZONE` 至 `FINAL_DAMAGE`；`addFlag`/`removeFlag` 可在 `DamageCalculatingEvent` 窗口或 `HITZONE` 至 `SHIELD` 使用；`setFinalDamage` 仅 `DamageCalculatedEvent` 窗口；越界抛 `UnsupportedOperationException`。
- 预览（`DamagePipelineRequest.preview=true` / `DamageResolver.preview`）：不发布任何 Damage/Shield 事件、不登记去重、不提交护盾耐久或其它状态；返回 `outcome=PREVIEW`、`invalidated=false`，即使预测到免伤屏障整击无效也会在回执中给出 `shieldInvalidated=true` 与零伤害预测。
- 事件取消或改写通过 `DamageEventPublisher` 发布：运行期使用 `DamagePipelineRuntime.publisher()`（Forge 事件总线）；纯 Java 自检注入记录器。事件发布顺序严格按阶段推进；免伤整击无效跳过 `FINAL_DAMAGE` 及之后各阶段的事件（因此不发布 `DamageCalculatedEvent`、`DamageStaggerEvent` 等），直接进入 RECEIPT 发布 `DamageResolvedEvent`。

### 5.3 去重与重复入口

- 实现：`DamageDedupeTable`（纯 Java）+ `DamagePipelineRuntime`（按标准自动订阅 `@Mod.EventBusSubscriber(BUS.FORGE)`，服务端 tick END 与停服清空）。键为 `(gameTime, dedupeKey 身份, target UUID, 目标范围)`：`dedupeKey` 按对象身份 `==` 比较，为空时以 `DamagePacket` 实例自身作为标识；目标范围：有部位为本体 `partId`，无部位为宿主哨兵，显式耐久护盾目标为 `(shieldSourceId, shieldBoxIndex)`。因此贯通同一次投射物对液纱与下方本体、以及不同护盾碰撞箱的命中不会互相吞掉。同目标同范围同键同 tick 重复返回 `outcome=DUPLICATE`（`invalidated=true`、零伤害、`somatics_core:duplicate`），只发布 `DamageReceiveEvent` 后即返回。preview 不登记去重；`DamageReceiveEvent` 取消不登记；`DamageCalculatingEvent` / `DamageCalculatedEvent` 取消后键保持占用。运行期 `DamageResolver.resolve/resolveShieldHit` 使用全局表；纯 Java `resolve(request, gameTime, table, publisher)` 可注入独立表。
- MotionValue 攻击段级去重仍在 MotionValue（同段同宿主只选一个部位）；本库去重处理同一次伤害的重复提交与原版 `DamageSource` 实例路径。
- 非 MotionValue 来源的范围伤害（原版爆炸等）：由 `LivingEntity` 的受击适配路径拦截，在宿主与碰撞箱混扫的情况下优先确认部位（按伤害来源位置到部位/AABB 的最近距离选择部位；距离相同按注册槽位顺序），并以同一个 `dedupeKey`（原版 `DamageSource` 实例）对同宿主只结算一次。适配路径不得同时让宿主本体与部位各扣一次血。

### 5.4 `DURABILITY_HEALTH` 的提交顺序（与现有部位运行期兼容）

1. 记录 `stageBefore`、`brokenBefore`、`severedBefore`；对 `hitPart` 计算本击耐久伤害：若未命中部位则跳过；否则 `durabilityDamage = Σ 该通道最终伤害`，若该阶段注册了 `PartBreakRule`，按规则的允许通道过滤并乘 `damageMultiplier`（默认允许全部通道、倍率 1、不禁用）。`breakable=false`、已完全破坏/失活或空阶段时跳过耐久扣除（但仍计算总血伤害）。
2. **先扣部位耐久并完成部位事件**（与现有 `PartAttachment.hurt` 语义一致）：当前阶段耐久降为 `old - durabilityDamage`；若仍 > 0 写回并同步；若 ≤ 0，先将当前阶段置 0，触发可取消的 `PartBreakEvent`：
   - 取消：沿用现行裁定——监听者调用过 `setRemainingDurability(v)` 则写回 `[0, 该阶段满值]` 的 v，否则恢复命中前耐久；阶段不推进、不发 `PartBrokenEvent`、不扣本次部位破坏奖励；
   - 未取消：调用 `PartState.completeCurrentStage()` 推进阶段/完全破坏/SEVER，触发 `PartBrokenEvent`；SEVER 立即停用该部位全部碰撞箱。
3. **再扣宿主总血**：通过本库内部的“已结算伤害”入口把 `finalDamage` 交给原版 `LivingEntity.hurt`，该次伤害的来源使用专用内部伤害类型并设置绕过原版护甲/抗性/附魔/吸收/无敌帧的语义，使其只执行生命值扣除、死亡流程、仇恨/受击反馈，不再乘一次防御/护甲；实际掉血记录为 `healthBefore - healthAfter`（不低于 0）。原版 `LivingAttackEvent` 等仍可取消生命阶段，此时 `totalHealthDamage=0`，部位耐久按第 2 步已提交。
4. 若宿主死亡，现有 `LivingDeathEvent` 清理会在这次 `LivingEntity.hurt` 调用内部同步触发，清空部位状态并广播默认快照；`HitReceipt` 的 `stageAfter`、`broken`、`severed` 捕获清理前的本次结算结果（例如致命一击造成的破坏仍会如实记录），并附加 `KILLED` 标志。
5. 触发 `HealthThresholdEvent`（总血比例/绝对阈值由使用方或阶段规则注册）供阶段/捕获/表现监听。

### 5.5 管线与现有事件/状态的衔接

- 现有 [PartBreakEvent.java](src/main/java/top/matcha/somatics/api/parts/PartBreakEvent.java) 与 [PartBrokenEvent.java](src/main/java/top/matcha/somatics/api/parts/PartBrokenEvent.java) 继续由部位阶段结算抛出，不新建重复的事件类；`PartBrokenEvent(box, stage, boxIndex, source, broken, severed)` 字段语义不变，管线从回执暴露同样结果。
- 现有 [PartAttachment.java](src/main/java/top/matcha/somatics/common/parts/PartAttachment.java) 的 `hurt` 将被移除/改为适配器：去重表迁入管线，肉质计算、数值、事件调用顺序、总血扣除统一由管线完成；`PartState` / `PartStateApi` / `PartQueryApi` / 同步/持久化保持不变。
- 受击事件集（2026-12-28 主创裁定问题 2 按提案定名）：`DamageReceiveEvent`（@Cancelable）、`DamageCalculatingEvent`（@Cancelable，可改 raw/flags）、`DamageCalculatedEvent`（@Cancelable，可改最终整数）、`DamageDeflectedEvent`、`DamageStaggerEvent`、`DamageResolvedEvent` 已由第 4 步管线实现；第 7 步起 `DamageStaggerEvent` 为硬直实际提交后的通知型事件，管线命中携带 `ResolutionContext`/原 `DamagePacket`，`DamageResolver.applyImpact` 直接冲击携带目标/冲击/计算结果（context/packet 为 null），被抵消、被处理器清除、纯击退、致死时不发布；`applyImpact` 成功/被抵消/纯击退均随后发布 `DamageResolvedEvent`；`AccumulationThresholdEvent`、`AilmentTriggeredEvent`、`HealthThresholdEvent`、`PartBreakRewardEvent` 已定名并建立骨架类, 待第 5–8 步接入对应子系统后发布。`PartBreakEvent`（沿用，可取消）、`PartBrokenEvent`（沿用，不可取消）不变。
- 护盾事件集（S9 定名, 均为通知型不可取消的服务端事件）：`ShieldCreatedEvent`（`DamageShieldApi.addShield` 成功写入后）、`ShieldHitEvent`（耐久护盾扣耐久后）、`ShieldBrokenEvent`（打碎移除后）、`ShieldExpiredEvent`（`ShieldRuntime` tick END 到期移除后）、`ShieldRicochetEvent`（免伤屏障拦截投射物时）。事件携带目标 UUID 与可空的实体引用（纯 Java 管线发布时实体为 null；`ShieldExpiredEvent` 仅 UUID/规格）。旧 `DamageShieldAbsorbedEvent`/`DamageShieldDepletedEvent` 废弃不实现。护盾事件由纯管线核心/API 发布；运行期 `resolveShieldHit` 之后的账本提交直接调用 `ShieldStore.damageDurability`, 不重复发事件。
- 触发顺序严格按 5.1 阶段顺序；同一阶段多个监听器按 Forge 事件总线注册顺序执行。正常本体命中事件顺序示例：`DamageReceiveEvent` → `DamageCalculatingEvent` → `DamageCalculatedEvent` → `DamageStaggerEvent`（有实际生效硬直时）→ `DamageResolvedEvent`；`applyImpact` 顺序：`DamageStaggerEvent`（实际硬直）→ `DamageResolvedEvent`；耐久护盾命中在 `DamageCalculatedEvent` 之后发布 `ShieldHitEvent`（打碎时再 `ShieldBrokenEvent`）→ `DamageResolvedEvent`；免伤屏障整击无效：`DamageReceiveEvent` → `DamageCalculatingEvent` →（投射物时 `ShieldRicochetEvent`）→ `DamageResolvedEvent`。
- 受击事件与回执均在服务端触发/生成；客户端表现由调用方/同步层决定，本库不将完整回执广播给无关客户端。

## 六、承伤数据接口（open issue 21）

本库只提供注册与结算机制，不预注册任何怪物数值、状态或门槛值。各类承伤数据的归属和接入阶段：

| 数据类别 | 注册入口与字段 | 消费阶段 |
| --- | --- | --- |
| 部位肉质/属性吸收 | `BodyPartDefinition.hitzones`（0..100，空则默认 100）；`BreakStage.hitzoneOverrides`（可选）；`HitzoneApi.getBase/getEffective/getProfile` | `HITZONE` |
| 实体防御力/属性耐性 | 属性 `somatics_core:defense`、五种元素耐性；`DefenseModifierApi` | `DEFENSE` / `ELEMENT_RESISTANCE` |
| 部位破坏规则 | `PartBreakApi.registerRule(type, partId, stageIndex, PartBreakRule)`：允许的伤害类型标签（空=全部）、`damageMultiplier`（默认1）、`immune`、`unlockCondition`（默认 true）、可选破坏积蓄计数器引用；阶段耐久是唯一默认破坏进度轨（不为每个部位自动建第二轨） | `DURABILITY_HEALTH`（阶段耐久过滤与倍率） / `PART_BREAK`（后处理） |
| 通用受击计数器/积蓄（异常、气绝、减气、骑乘、破坏积蓄、胆怯、口水硬、愤怒等自定义） | `CombatCounterRegistry.register(ResourceLocation id, CombatCounterDefinition)`；字段：`scope(ENTITY/PART)`、`initialValue`、`maxValue`、`decayPerTick`、`decayDelayTicks`、`maxResistanceLayers`、`priority`、`gain(source: PACKET_CONTRIBUTION/BASE_DAMAGE/ACCEPTED_DAMAGE/EFFECTIVE_DAMAGE/FIXED, scale, fixed)`、`thresholds: List<ThresholdRule>`；`ThresholdRule(value, triggerId, priority, controlGroup, resetOnTrigger, resistanceStep)`；`CombatCounterApi` 提供查询、`add/setValue/resetValue/resetResistance/clearCounter/clearPart/clearAll`；`PartRuleRegistry` 提供部位白名单准入 | 攻击方贡献与伤害派生计数器统一在 `ACCUMULATION`；自然衰减由服务端 tick END 推进；阈值只发布事件，不直接写实体状态或硬直 |
| 冲击/硬直 | 攻击方 `DamagePacket.impact: ImpactSpec(level, staggerTicks, knockback, kind)`（旧三参缺省 `physical`）；类型由 `ImpactTypeRegistry` 注册（内置 physical/roar/wind/tremor，自定义特殊硬直）；霸体 `super_armor_level`、通用 `stagger_resistance` 与类型专属 `roar/wind/tremor_resistance` 通过现有防御修正器 API 提供 | `STAGGER`（`StaggerCalculator` + 运行期 `StaggerRuntime`；弹刀产生的攻击方硬直归 MotionValue，不入本表；胆怯计数归第 8 步计数器） |
| 战斗阶段/愤怒补正 | `CombatPhaseApi.register(EntityType, CombatPhaseDefinition(id, enterCondition, exitCondition, modifierKeys))`；`CombatPhaseApi.getPhase/isInPhase`、切换事件；阶段进入/退出时把 modifierKeys 以阶段为 sourceId 写入/移除修正器 | 修正器在 `DAMAGE_MODIFIER` / `DEFENSE` / `ELEMENT_RESISTANCE` 生效；阶段条件可由总血/状态/计数器/手动触发 |
| 弹刀规则 | 弹刀后的攻击方反震硬直、动作与斩味消耗属于攻击动作，归 MotionValue（见 MotionValue design.md，2026-12-29 P7-2 裁定）；本库不实现 `DeflectionRuleRegistry`/`DeflectionRule`/`staggerResult`，仅保留 `DeflectionSpec` 输入、DEFLECTION 阶段、`DamageDeflectedEvent` 与 `HitReceipt.deflected` 跨库接口 | `DEFLECTION`（阶段保留，外部处理器可 `markDeflected()`） |
| 护盾/屏障 | `DamageShieldApi` + `top.matcha.somatics.api.shield`: 免伤屏障 `ImmunityShieldSpec(sourceId, filter, durationTicks, projectileDisposition)` 与耐久护盾部位 `DurabilityShieldSpec(sourceId, durationTicks, maxDurability, boxCount, positioner, hitzones)`；单目标最多一层；`ShieldResolver`（免伤判定、`calculateDurabilityDamage` 护盾肉质计算、耐久扣除）；`ShieldStore/ShieldRuntime` 内存态、tick/清理与五个护盾事件 | `SHIELD`（免伤整击无效 / 耐久护盾按自身肉质与宿主减伤计算并只扣护盾耐久）；第 4 步已接入纯管线与回执, 运行期可提交护盾耐久；本体部位/生命提交、实体碰撞/投射物执行与同步持久化随后续步骤 |

规则补充：

- **2026-12-29 主创裁定（第 8 步落地）**：异常不是严格意义上的实体状态，而是保留怪物当前状态的硬直（眠异常可直接进入睡眠状态）。积蓄子系统达到阈值时只发布 `AccumulationThresholdEvent`（通知）与 `AilmentTriggeredEvent`（可取消），**不直接调用 `EntityStateApi` 或硬直 API**；由使用方监听并调用 `DamageResolver.applyImpact`/`StaggerApi` 与 `EntityStateApi.add` 等完成硬直、状态改变。使用方在异种控制阻断时取消 `AilmentTriggeredEvent`，核心保留已达到的积累值、不重置且不增加抗性层数，下一次积累或显式施加时再检查。同一命中多个计数器按定义 `priority` 与注册顺序处理，规则携带的 `priority`/`controlGroup` 供使用方排序与互斥判断。
- 部位限定规则 `PartRule`（已有设计：按部位声明参与哪些机制，可带条件）在 `ACCUMULATION`/`STAGGER` 阶段作为计数器准入条件：例如头部限定气绝积蓄时，非头部命中不增加气绝计数；`PartRule` 不绕过受击减伤/修正器，除非规则显式允许。
- 计数器自然衰减与剩余延迟由服务端 tick END 推进；抗性层数按触发递增、默认不自然衰减，仅死亡/显式重置/清除处理；数据写入实体 PersistentData 的 `somatics_core:combat_counters`（version 1）并经 `CombatCounterSyncPacket`（协议 v4，消息 id 3）同步；死亡/移除清理沿用状态清理规则；区块卸载与离线冻结剩余延迟。
- 阶段的 `modifierKeys` 只作用于防御力/耐性/受伤倍率等实体级修正，不改写部位 `hitzones`（伤口/软化不加入本库，2026-12-22 裁定）。

## 七、入口与现有实现的关系

| 入口 | 转换/处理 |
| --- | --- |
| MotionValue `DamagePacket`（本体或本体部位） | 直接 `DamageResolver.resolve(level, packet, target, hitPart, boxIndex)`；`preview` 走 `preview(...)` 只做预测回执, 不登记去重、不发事件、不提交状态。运行期非预览 `SETTLED` 时在 `DURABILITY_HEALTH` 提交部位耐久/破坏事件（`PartAttachment.commitDamage`）与内部生命扣除（`DamageHealthApplier`），随后 `STAGGER` 按第 7 步硬直子系统提交硬直/击退（死亡目标跳过）；积蓄/部位后处理仍为占位（第 8/9 步） |
| 原版 `BodyPartEntity.hurt(DamageSource, float)` | `PartAttachment.hurt` 经 `VanillaDamageAdapter.fromVanillaSource` 映射（P5-2 A：肉质键优先，已注册通道则用该通道，否则 `somatics_core:generic_physical`），生成单通道 packet，`dedupeKey = DamageSource`，进入 `DamageResolver.resolve(level, packet, host, part, part.boxIndex)`；返回按 P5-4：`SETTLED`/`INVALIDATED` true，其余 false |
| 原版 `LivingEntity.hurt`（带注册部位的宿主、非 MotionValue 攻击类来源） | `LivingEntityPartsMixin` 在 HEAD 调用 `VanillaDamageAdapter.interceptLivingHurt`：内部已结算源/环境持续伤害/无部位实体不接管（走原版）；攻击类来源按 4.7 优先耐久护盾线段相交或选择最近可命中部位进入统一管线，返回 P5-4 布尔值。环境/持续伤害保留原版路径，不触发本库部位/护盾/防御 |
| 直接伤害（环境、异常持续伤害、爆桶、落石等） | 不设新 API：构造 packet，通道带 `FIXED` 或 `PERCENT_MAX_HEALTH`（或相应覆盖）并调用 `resolve`；`source`/`attacker` 可为空，`dedupeKey` 由调用方提供（如同一次爆炸用同一 `DamageSource`） |
| 非伤害硬直/冲击 | `DamageResolver.applyImpact(target, impact, sourceId)`：仅服务端；用当前防御修正器账本计算，直接提交瞬时硬直接口/一次击退与基线控制，产生回执，不创建伤害/不扣血/不扣耐久/不过护盾与减伤阶段；有效硬直发布 `DamageStaggerEvent`，随后/被抵消/纯击退发布 `DamageResolvedEvent`（详见 stagger_system.md） |
| 非伤害积蓄施加 | `DamageResolver.applyAccumulation(target, accumulationType, amount, sourceId)` 与带 `@Nullable ResourceLocation partId` 的重载：进入同一套 `ACCUMULATION` 计数器处理并返回回执，不经过伤害阶段；只发布阈值/异常事件，不直接写状态或硬直 |
| 命中耐久护盾部位 | 显式入口 `DamageResolver.resolveShieldHit(level, packet, target, shieldSourceId, boxIndex)`（预览用 `previewShieldHit`）：按护盾肉质与宿主减伤走标准管线, FINAL_DAMAGE 取整后以最终整数之和通过 `ShieldResolver.applyDurabilityDamage` 计算护盾耐久结果；运行期非预览 `SETTLED` 时管线先提交 `ShieldStore`（归零移除）再发布 `ShieldHitEvent`（打碎时再发 `ShieldBrokenEvent`），监听者读到扣减后的剩余耐久。不进入本体数值/部位耐久/总血/冲击/积蓄。直接 API `DamageShieldApi.applyDurabilityDamage` 仍可用于调用方已自行算好护盾受击值的场景（发布同样事件）。原版箭矢/近战/爆炸由 4.7 的适配器查询护盾 AABB 后路由到本入口；MotionValue 贯通投射物分别提交液纱碰撞箱命中与下方本体命中 |
| 免伤屏障拦截（本体入口） | `resolve(level, packet, target, hitPart, boxIndex)` 在 SHIELD 阶段按当前通道标志与 `ImmunityShieldSpec.filter` 判定整击无效（不经过 FINAL_DAMAGE/部位/生命/冲击/积蓄）; 投射物记录 `projectileDeflected` + `ProjectileDisposition`（KILL/DROP）并发布 `ShieldRicochetEvent`。原版 `AbstractArrow` 家族的 KILL/DROP 实体处置已由第 5 步 `VanillaProjectileAdapter` 落地（见 4.7）；MotionValue 投射物由 MotionValue 执行 |

2026-12-28 第 5 步已移除 `PartAttachment.hurt` 旧直算路径与 `settledHits`：原版入口仅作适配器，肉质/减伤/去重/部位破坏/生命提交统一由管线完成。旧入口仍保留以兼容原版 `BodyPartEntity.hurt` 调用。

## 八、库内开发顺序（仅 Somatics-Core）

基线（2026-12-28 已完成）：部位/玩家状态值注册层；部位实体与 `PartAttachment` 运行期；阶段/耐久/破坏/失活事件；`PartQueryApi`；快照同步与 PersistentData；`PartStateApi`；`registryCheck` 自检。以下步骤仅涉及本库，不包含 MotionValue 的接入或改动；所有步骤完成前不进入下一步的破坏性重构。

| 顺序 | 开发事项（本库内） | 依赖 | 完成判据（可执行） |
| --- | --- | --- | --- |
| 1 | **基础数据与注册（2026-12-28 已完成）**：`DamageChannelRegistry` + 8 内置通道；`DamageFlag`/`DamageChannelEntry`/`DamagePacket`/`DeflectionSpec` DTO 与校验；`BodyPartDefinition.MIN_HITZONE` 改 0、`BreakStage` 增加 `hitzoneOverrides`、`HitzoneApi` 基础/有效查询（含阶段覆盖） | 无 | 已完成：`compileJava` / `registryCheck` 全绿；自检覆盖 DTO 校验、0..100 肉质、阶段覆盖与 8 通道注册（实现位置：`top.matcha.somatics.api.damage` 与 `top.matcha.somatics.api.parts.HitzoneApi`） |
| 2 | **属性、修正器与纯数值内核（2026-12-28 已完成）**：注册 defense/五种 resistance 属性；`DefenseModifierApi`/`DamageTakenModifierApi`（含优先级、操作链、到期）、修正器数据；纯 Java `DamageCalculator` 实现 HITZONE/DEFENSE/ELEMENT_RESISTANCE/DAMAGE_MODIFIER/FINAL_DAMAGE（含固定/百分比/标志/取整） | 1 | 已完成：数值自检覆盖第 4.4 节全部示例、各操作顺序与边界（0 肉质、耐性 -100/100、固定/百分比、多通道取整保底）全绿 |
| 3 | **护盾 API 与判定/耐久计算（2026-12-28 已完成）**：按主创裁定重构为两类——免伤屏障 `IMMUNITY`（含原投射物弹开并入：整击无效, 投射物给 KILL/DROP 处置）与耐久护盾部位 `DURABILITY`（独立碰撞箱与耐久池, 命中只扣护盾耐久, 不扣本体血量, 归零打碎移除）；单目标最多一层；`DamageShieldApi`、`ShieldSpec/ShieldState`、`ShieldResolver`、`ShieldStore/ShieldRuntime`；`DamagePacket` 增加 `attackForm`/`attackTraits`；移除原逐通道护盾吸收钩子与旧吸收池口径 | 1、2 | 已完成：护盾规格/筛选/投射物处置/免伤整击判定/耐久扣除与打碎/单层约束/到期清理自检全绿；真实实体碰撞箱与投射物执行、同步持久化未做（留第 4/5/9 步） |
| 4 | **管线框架与回执（2026-12-28 已完成）**：`ResolutionStage` 14 阶段枚举、`ResolutionHandler` 注册与优先级、`ResolutionContext`/`ResolutionChannel`、`DamageResolutionPipeline`、`DamageResolver.resolve/preview/resolveShieldHit/previewShieldHit/applyImpact/applyAccumulation`、`DamageDedupeTable`/`DamagePipelineRuntime`、`HitReceipt`/`ChannelReceipt`、`DamagePipelineRequest`、`DamageEventPublisher`、事件集（Damage* 与护盾五事件）；完成裁定落地：耐久护盾肉质表与标准流计算、全额宿主减伤、事件命名与 `ShieldCreatedEvent`/`ShieldRicochetEvent`、`ShieldFilter.ALL` 等口径写回文档 | 1–3 | 已完成：纯 Java 自检覆盖阶段顺序、handler 优先级、取消、重复、preview 无副作用、回执字段、护盾肉质/事件顺序；`registryCheck` 共 1275 项通过（原有 958 + shield durability 70 + damage pipeline 247）；运行期本体部位/生命/世界提交与真实 Forge 探针留第 5 步 |
| 5 | **接入现有部位与生命（2026-12-28 已完成）**：`PartAttachment.hurt` 改走统一管线；`DURABILITY_HEALTH` 提交 `PartState`/`PartBreakEvent`/`PartBrokenEvent`/同步持久化；内部伤害类型 `somatics_core:settled_damage` 绕过原版二次减伤并记录实际掉血；`LivingEntityPartsMixin.hurt` + `VanillaDamageAdapter` 接管攻击类原版来源（AOE 最近部位、耐久护盾线段优先、环境/无部位保持原版）；`VanillaProjectileAdapter` + `AbstractArrowMixin` 执行原版箭矢免疫屏障 KILL/DROP 与耐久盾 AABB 扫掠；死亡清空部位/护盾/修正器；旧直算路径与 `settledHits` 删除（保留原版入口适配器）；新增第 9 内置通道 `generic_physical` 与物理/属性倍率缓存快速路径 | 4 | 已完成：`registryCheck` 1353 项通过（含新增 fast path 38、vanilla adapter 36）；真实 Forge 服务端临时探针（`runGameTestServer`，验证后删除）97 项通过/0 失败：混合通道取整与生命/耐久实际提交、预览无副作用、`PartBreakEvent` 取消+setter 与不取消推进/回执、原版部位 hurt 与同 `DamageSource` 去重、环境来源走原版不改部位、免伤屏障整击无效+冲击/积蓄无+`ShieldRicochetEvent`、耐久护盾肉质计算+扣耐久+`ShieldHitEvent` 读到扣减后值+打碎移除、原版箭矢 DROP 生成可拾取物/KILL 丢弃/耐久盾扫掠截获、原版 `LivingEntity.hurt` 最近部位与内部伤害绕过护甲、死亡清理与实际掉血记录 |
| 6 | **通用实体状态系统（2026-12-29 已完成）**：主创裁定 P6-1～P6-9 全部按推荐执行 + 状态集合变化 tick 额外兜底同步；只提供通用注册/账本/计时/三类事件/API/同步/持久化，不预注册具体状态、不内置效果或光环 API；定义只含 defaultDurationTicks；客户端本地倒计时 + 服务端完整快照权威 | 4（可与 1–4 并行开发，但须在第 7/8 前完成） | 已完成：纯 JVM `registryCheck` 1547 项通过（新增 entity states 89、entity state store 105）；真实 Forge 服务端临时探针 220 项通过/0 失败（验证后删除），覆盖事件取消/改写时长、到期/刷新/移除/新增重入、持久化逐 tick 写回、save→load mixin 恢复、未知/非法条目清理、离开/重入冻结、死亡静默清理；真实客户端网络/渲染未实机验证（见 [entity_state_system.md](entity_state_system.md)） |
| 7 | **硬直/冲击子系统（2026-12-29 已完成）**：`STAGGER` 阶段接入可扩展 `ImpactTypeRegistry`、`ImpactSpec`、霸体等级比较、通用/专属硬直抗性、多硬直优先级账本、硬直时长/一次击退与基线控制；`applyImpact` 真实提交；`DamageStaggerEvent`/回执 flags/同步；胆怯计数留第 8 步，弹刀攻击方硬直归 MotionValue | 5、6 | 已完成：纯 JVM `registryCheck` 1731 项全绿（新增 stagger 125 + stagger store 59）；真实 Forge 服务端临时探针 102 项通过/0 失败（验证后删除），覆盖五级冲击、霸体/抗性、多硬直优先级、applyImpact 无伤害回执、真实管线/事件/致死与运行期锁定；胆怯阈值用例归第 8 步、弹刀规则归 MotionValue |
| 8 | **积蓄/计数器子系统（2026-12-29 已完成）**：`CombatCounterRegistry/Api`、`CombatCounterDefinition` 扩展字段、`PartRule` 限定、阈值抗性递增、自然衰减 tick、`ACCUMULATION` 接入、`applyAccumulation` 重载、同步持久化；阈值仅发布事件，由使用方触发硬直与状态改变（不直接调用状态系统） | 6 | 已完成：`registryCheck` 1841 项通过（新增 combat counters 67 + store 43）；真实 Forge 服务端临时探针 31 项通过/0 失败（验证后删除），覆盖积累/阈值/抗性/受阻保留/部位准入/衰减/同步协议与 NBT 恢复；真实客户端网络与显示未实机验证 |
| 9 | **阶段规则与破坏后处理（2026-12-29 已完成）**：`PartBreakRule` 接入 `DURABILITY_HEALTH`（伤害类型标签/attackTraits 过滤、倍率、免疫、解锁条件）；`PART_BREAK` 接入破坏报酬、残肢生成、遗体排队与 `CarveApi`；`CombatPhaseApi/EnrageApi`、`HealthThresholdRegistry/Event` 与阶段修正器接入；护盾模板与修正器/护盾/阶段同步持久化补全（计数器已在第 8 步完成） | 5、8 | 已完成：纯 Java `registryCheck` 1922 项通过（新增 part break 25、combat phases 9、health thresholds 9、modifier persistence 14、shield persistence 24）；真实 Forge 服务端临时探针 19 项通过/0 失败（源文件与编译产物已删除），覆盖规则倍率/总血不变、破坏奖励与事件、生命阈值、阶段进入/退出与修正器写入、修正器/护盾/阶段存档重载恢复、遗体生成标记 |
| 10 | **收尾验证与文档**：补全端到端运行期探针/自检、更新 design/open_issues/实现说明、核对与现有运行时序和网络同步的一致性；`CaptureApi` 等可在 8 之后作为独立 P2 跟踪（非管线通车主路径） | 1–9 | `gradlew --offline clean compileJava compileTestJava registryCheck` 通过；运行期探针通过；文档与实现一致 |

第 1 步实现记录（2026-12-28）：新增 `top.matcha.somatics.api.damage`（`DamageChannelKind`、`DamageChannelDefinition`、`DamageChannelRegistry` 及 8 个内置通道常量、`DamageFlag`、`DamageChannelEntry`、`ImpactLevel`、`ImpactSpec`、`HitContext`、`DeflectionSpec`、`DamagePacket`）与 `top.matcha.somatics.api.parts` 的 `HitzoneProfile`、`HitzoneApi`；`BodyPartDefinition.MIN_HITZONE` 改为 0；`BreakStage` 增加 `hitzoneOverrides` 并保留旧构造重载；现有 `PartAttachment.hurt` 的肉质查询同步改为按当前阶段有效表计算。`gradlew --offline compileJava compileTestJava registryCheck` 通过，共 370 项自检：damage channels 127、hitzones 52、body parts 81、player state values 31、part runtime state 79。

第 2 步实现记录（2026-12-28）：新增 `top.matcha.somatics.api.attribute.AttributeIds`（属性 id、范围与内置元素→耐性属性映射）、`top.matcha.somatics.common.attributes.SomaticsAttributes`（`DeferredRegister<Attribute>` 注册 `somatics_core:defense` 与五种 `*_resistance`，用原版 `RangedAttribute` 承载基础值与夹取，经 `EntityAttributeModificationEvent` 挂到全部有属性表的生物类型）；新增 `top.matcha.somatics.api.modifier`（`ModifierOperation`、`ModifierEntry`、`ModifierKeys`、`ModifierChain`、`DefenseMath`、`DefenseModifierApi`、`DamageTakenModifierApi`）、`top.matcha.somatics.common.modifier`（`ModifierStore`、`ModifierRuntime`）与 `top.matcha.somatics.api.damage` 的 `DamageCalculationInput`、`ChannelDamageResult`、`DamageCalculationResult`、`DamageCalculator`；`SomaticsCore` 接入属性注册与修正器运行期钩子（服务端 tick END 推进到期、实体离开世界/服务器停止清理）。实现口径：同一 (目标, 键, 来源) 再次添加覆盖内容并重置时长、保留首次注册位次（先移除再添加才排到末尾）；时长 0 与 1 都在当前 tick 末移除，N（N>=1）生效 N 个服务端 tick；受伤修正键按 all_damage、类别键、通道 id、条目有效 elementId 匹配且每条只应用一次；防御/耐性链后分别夹到 [0, 9999] / [-100, 100]，伤害链后 max(0, x)；属性基础值随原版 LivingEntity 属性 NBT 保存且 `setSyncable(true)`，自定义修正器当前仅内存存储（同步/持久化留第 9 步）。第 2 步完成时为 730 项自检（原有 370 + modifiers 126、modifier store 54、damage calculator 180）；第 3 步重构时移除了当时预留的 `ShieldAbsorber` 逐通道护盾吸收钩子, damage calculator 自检现为 154 项。尚未进行真实 Forge 运行期探针（属性挂接与 tick 钩子仅编译与源码核对，运行期验证随第 5 步探针补）。

第 4 步实现记录（2026-12-28，含主创 A1/A2/A3/A4/A5/B1 裁定落地）：**护盾裁定落地**——`DurabilityShieldSpec` 增加按伤害类型标签的 `hitzones`（0..100, 缺省 100, 旧 5 参构造保留缺省空表）；`ShieldResolver.calculateDurabilityDamage(packet, hostInput, spec)` 用护盾肉质替换本体肉质、沿用宿主防御/耐性/受伤修正并按标准流程取整（FIXED/PERCENT_MAX_HEALTH 跳过护盾肉质/防御/耐性但参与修正）；免伤屏障语义等价全伤害肉质 0/属性吸收 0；耐久护盾命中只扣自身耐久, 不向本体传导冲击/异常积蓄。新增护盾事件 `ShieldCreatedEvent`（addShield 成功后）、`ShieldHitEvent`（扣耐久后）、`ShieldBrokenEvent`（打碎后）、`ShieldExpiredEvent`（ShieldStore.tick 返回到期记录由 ShieldRuntime tick END 发布）、`ShieldRicochetEvent`（免伤屏障拦截投射物, 原拟 ShieldProjectileDeflectedEvent 改名, 用户裁定）；均为通知型不可取消服务端事件；手动 remove/clear 不发事件。**第 4 步管线**——新增 `top.matcha.somatics.api.damage` 的 `ResolutionStage`（14 阶段）、`ResolutionOutcome`、`DamageResultFlags`、`ChannelReceipt`、`HitReceipt`、`DamageEventPublisher`、`DamageDedupeTable`、`DamagePipelineRequest`、`ResolutionHandler`、`ResolutionChannel`、`ResolutionContext`、`DamageResolutionPipeline`、`DamageResolver` 与事件类 `DamageReceiveEvent`/`DamageCalculatingEvent`/`DamageCalculatedEvent`（@Cancelable）、`DamageDeflectedEvent`/`DamageStaggerEvent`/`AccumulationThresholdEvent`/`AilmentTriggeredEvent`/`HealthThresholdEvent`/`PartBreakRewardEvent`/`DamageResolvedEvent`；新增 `top.matcha.somatics.common.damage.DamagePipelineRuntime`（按标准自动订阅: 服务端 tick END/停服清去重表, Forge 事件发布器）。`DamageCalculator.roundFinalDamage/saturatingAdd` 公开供管线复用。实现口径：外部处理器仅允许 DAMAGE_MODIFIER/DEFLECTION/SHIELD/STAGGER/ACCUMULATION/PART_BREAK, priority<0 在核心前、>=0 在核心后（同级注册序）；结构性与 HITZONE/DEFENSE/ELEMENT_RESISTANCE 拒绝外部 handler；`DamageReceiveEvent` 取消不登记去重, `DamageCalculatingEvent/DamageCalculatedEvent` 取消后去重键保持占用；preview 不登记去重、不发事件、不改状态且 `invalidated=false`；去重键含目标范围（本体 partId / 宿主哨兵 / 护盾 (sourceId,boxIndex)）；免伤屏障匹配整击无效跳过后继阶段与 `DamageCalculatedEvent`/`DamageStaggerEvent`；耐久护盾命中在 FINAL_DAMAGE 取整与 `DamageCalculatedEvent` 改写/取消后以最终整数和调用 `ShieldResolver.applyDurabilityDamage`, 发布 `ShieldHitEvent`/`ShieldBrokenEvent`; 运行期 `resolveShieldHit` 非预览 SETTLED 时把耐久变化提交 `ShieldStore`（不重复发事件）。运行期 `resolve`/`preview`/`resolveShieldHit` 读取实体属性/修正器/部位肉质/护盾账本组装快照；本体部位耐久/生命/冲击/积蓄/世界提交仍为占位（`totalHealthDamage=finalDamage` 预测、`stageAfter=stageBefore`、`broken=false`、`staggerLevel=packet.impact.level()`、`accumulations` 暂填输入贡献），`applyImpact`/`applyAccumulation` 仅返回回执骨架, 留第 5–8 步。新增自检 `ShieldDurabilityChecks`（70 项）与 `DamagePipelineChecks`（247 项）, `RegistrySelfCheck` 接入后 `gradlew --offline compileJava compileTestJava registryCheck` 通过, 共 1275 项（damage channels 127、hitzones 52、body parts 81、player state values 31、part runtime state 79、modifiers 126、modifier store 54、damage calculator 154、shields 167、shield durability 70、shield store 87、damage pipeline 247）。未进行真实 Forge 运行期探针；纯 JVM 自检覆盖管线/护盾事件发布与回执, 运行期实体入口仅编译与源码核对。

第 3 步实现记录（2026-12-28，护盾模型按主创裁定重构）：原逐通道吸收池草案废弃, 改为两类护盾——`ShieldType.IMMUNITY`（免伤屏障：整击无效, 无伤害/冲击/异常积蓄; 原投射物弹开并入, `ProjectileDisposition` 为 `KILL` 或 `DROP`, 表现即未击中且弹射物不再命中任何实体）与 `ShieldType.DURABILITY`（耐久护盾部位：独立碰撞箱与耐久池, 命中只扣自身耐久, 不扣本体血量与本体部位耐久/冲击/积蓄, 耐久归零打碎移除；相当于状态生成的额外受击部位）。一个目标同一时刻最多一层护盾（重复 add 抛 `IllegalStateException`）, 转状态由调用方 remove/clear 后按新状态添加。新增 `top.matcha.somatics.api.shield`：`ShieldType`、`ProjectileDisposition`、`ShieldFilter`（channels/kinds/elements/damageTypeTags/attackForms/attackTraits, 每字段任一、字段间且、任一通道满足即整击匹配）、`ShieldPositioner`、`ShieldSpec`（sealed：`ImmunityShieldSpec(sourceId, filter, durationTicks, projectileDisposition)`、`DurabilityShieldSpec(sourceId, durationTicks, maxDurability, boxCount, positioner)`）、`ShieldState`（`ImmunityShieldState`、`DurabilityShieldState`）、`ImmunityResolution`、`DurabilityHitResult`、`ShieldResolver`、`DamageShieldApi`（addShield/removeShield/clearShield/getShield/getShields/hasShield/getRemaining/getHitboxes/applyDurabilityDamage）；新增 `top.matcha.somatics.common.shield`：`ShieldStore`（单层内存账本, 时长语义与修正器一致, 所有通道带 `IGNORE_SHIELD` 时透传由 `ShieldResolver.passesThroughShield` 判定）、`ShieldRuntime`（服务端 tick END 到期, 实体离开世界/停服清理, 已在 `SomaticsCore` 注册）。`DamagePacket` 增加 `attackForm`（`AttackForm`：MELEE/PROJECTILE/AREA/OTHER/UNSPECIFIED）与 `attackTraits`（不可变 `ResourceLocation` 集合）, 旧 8 参构造与旧 `of` 工厂保留并缺省 UNSPECIFIED/空集。原 `ShieldAbsorber` 逐通道吸收钩子及 `DamageCalculationInput.shieldAbsorber`、`ChannelDamageResult.absorbedByShield` 已移除, 数值内核不再吸收护盾伤害；损伤换算到耐久护盾部位的数值口径与实体碰撞/投射物执行留第 4/5 步。自检：`gradlew --offline compileJava compileTestJava registryCheck` 通过, 共 958 项（damage channels 127、hitzones 52、body parts 81、player state values 31、part runtime state 79、modifiers 126、modifier store 54、damage calculator 154、shields 167、shield store 87）。`gradlew --offline clean compileJava compileTestJava registryCheck` 全量重建亦通过（BUILD SUCCESSFUL in 21s, exit=0, 958 项）。尚未进行真实 Forge 运行期探针（护盾事件监听、实体碰撞箱与投射物处置仅编译与纯 Java 自检）。

第 5 步实现记录（2026-12-28，主创裁定 P5-1～P5-8 全部按推荐执行 + 性能优化）：**护盾/原版适配**——新增 `top.matcha.somatics.common.damage`：`VanillaDamageAdapter`（纯映射 `selectMapping/isAttackLike/classifyAttackForm/isHurtHandled`，运行时 `fromVanillaSource/interceptLivingHurt`，投射物共用特性登记 `addProjectileAttackTrait/clearProjectileAttackTraits`）、`VanillaProjectileAdapter`（箭矢伤害计算、免疫屏障 KILL/DROP、耐久盾 tick HEAD 扫掠与 onHitEntity 回退）、`DamageHealthApplier`（事件伤害源 + 内部结算生命扣除记录实际掉血）、`SomaticsDamageTypes`（内部伤害类型 `somatics_core:settled_damage`）；伤害类型与 7 个 bypasses_* 标签改由 Forge DataGen 生成：入口 `top.matcha.somatics.data.SomaticsDataGenerators`（模组总线自动订阅 `GatherDataEvent`），Provider 为 `SomaticsDamageTypeProvider`（`DatapackBuiltinEntriesProvider` + `RegistrySetBuilder` 写入 `Registries.DAMAGE_TYPE`）与 `SomaticsDamageTypeTagsProvider`（`DamageTypeTagsProvider`）；`runData` 输出到 `src/generated/resources/data/somatics_core/damage_type/settled_damage.json` 与 `src/generated/resources/data/minecraft/tags/damage_type/bypasses_*.json`，`src/main/resources/data` 不再保留手写 JSON；生成资源纳入资源集与版本管理，`processResources` 排除 `.cache/**`。新增 mixin `AbstractArrowMixin`（tick HEAD 耐久盾扫掠、onHitEntity HEAD 免疫/耐久盾拦截）与 `AbstractArrowAccessor`（`getPickupItem` invoker），`LivingEntityPartsMixin` 增加 `hurt` HEAD 注入，均登记于 `somatics_core.mixins.json`。**部位/生命提交**——`PartAttachment.hurt` 改为调用 `VanillaDamageAdapter.fromVanillaSource` 后走 `DamageResolver.resolve(level, packet, host, part, part.getBoxIndex())`，旧 `applyStageDamage`/`hitzoneFor`/`settledHits` 删除；新增 `PartAttachment.commitDamage(hitBox, damage, source)` 返回实际 `DamageCommit(stageAfter, broken, severed, durabilityAfter)`，由 `DamageResolutionPipeline` 在非预览运行期 `DURABILITY_HEALTH` 阶段调用并更新上下文/回执字段，再经 `DamageHealthApplier.applySettledDamage` 调原版 `LivingEntity.hurt`（内部伤害源保留攻击者/直接实体）并记录实际 `totalHealthDamage`；`PartBreakEvent`/`PartBrokenEvent` 保持原取消/setter语义与原版来源事件源。`ShieldRuntime`/`ModifierRuntime` 新增 `onLivingDeath` 死亡静默清理。耐久护盾运行期提交并入管线 `SHIELD` 分支（先 `ShieldStore.damageDurability` 再发布 `ShieldHitEvent`/`ShieldBrokenEvent`），`DamageResolver.resolveShieldRuntime` 不再重复提交；原版箭矢/近战/爆炸适配与 `LivingEntity.hurt` 路由见 4.7。**性能优化**——`ModifierChain.applyForKey/applyForChannel`（0/1 匹配零列表分配）与 `apply` 空/单元素短路；`ResolutionContext` 预计算物理防御倍率与本次出现元素的耐性倍率（物理 3 通道共用、属性 5 通道共用同一路径）；`DamageCalculator` 使用 `applyForKey/applyForChannel` 与按需缓存的耐性倍率；`DamageResolver.buildTargetInput` 仅读取本次通道用到的防御/属性。**自检**：`DamageChannelChecks` 131（内置 9 通道）、`DamageFastPathChecks` 38（按键/按通道快速路径与原 `apply/collectForChannel` 等价、物理 3/属性 5 共用公式、混合 1 物理+1 属性与纯管线/计算器一致）、`VanillaDamageAdapterChecks` 36（映射顺序/攻击类判定/AttackForm 分类/特性登记/返回值映射）；`gradlew --offline compileJava compileTestJava registryCheck` 通过，共 1353 项。**真实 Forge 运行期探针**（`gradlew --offline runGameTestServer`，临时 `RuntimeProbe` 已删除）：97 项全部通过、0 失败，覆盖单/多通道取整提交、预览无副作用、PartBreakEvent 取消/setter/不取消推进、耐久护盾肉质/扣耐久/打碎/事件读取扣减后剩余、原版箭矢 DROP/KILL/耐久盾扫掠、原版 `LivingEntity.hurt` 最近部位+内部伤害绕过护甲、环境来源走原版、死亡清空部位/护盾/修正器与实际掉血。尚未验证/未实现：真实客户端的网络同步、护盾/修正器/计数器持久化（留原第 9 步）、冲击/积蓄/破坏后处理（留第 7/8/9 步）、`ShieldHitEvent` 运行时在纯 Java 下无事件发布器时仅由运行期发布。

第 6 步实现记录（2026-12-29，主创裁定 P6-1～P6-9 全部按推荐执行 + 主创补充“状态转变的那一 tick 额外网络同步兜底”）：新增 `top.matcha.somatics.api.state`（`EntityStateDefinition`、`EntityStateRegistry`、`StateExitReason`、`EntityStateEnteredEvent`(@Cancelable)、`EntityStateTickEvent`、`EntityStateExitedEvent`、`EntityStateApi`）、`top.matcha.somatics.common.state`（`EntityStateStore` 纯 Java 账本与版本化条目、`EntityStateNbt` 编解码、`EntityStateRuntime` 自动订阅/生命周期/持久化/同步、`EntityStateClientCache` 纯 Java 客户端缓存）、`common.network.EntityStateSyncPacket`、`client.ClientEntityStateSync`、`mixin.LivingEntityStateMixin`（`readAdditionalSaveData` TAIL 恢复，已登记 mixins.json）。`SomaticsNetwork` 协议版本升至 2，新增消息 id 1。**语义**：时长仅 -1 或非负整数（小于 -1 拒绝）；-1 永久，0/1 当前服务端 tick 末到期，N 生效 N tick；进入事件提交前发布，可取消并改写本次时长，取消不加入/不 tick/不持久化/不同步；重复添加只刷新、保持首次加入顺序、无额外刷新事件；退出原因仅 `DURATION_EXPIRED`/`REMOVED_BY_API`，死亡/销毁/离开世界/停服/读档过滤静默；退出事件在移除后发布，`clear` 按首次加入顺序逐个发布并保留监听者期间新加入的状态。tick 在 `ServerTickEvent` END 推进：先发 `EntityStateTickEvent`（扣减前剩余值），条目版本未变才扣减/到期；本轮移除不重复处理、本轮刷新不扣减、本轮新增下一 tick 才 tick。持久化写入宿主 `PersistentData` 键 `somatics_core:entity_states` `{version:1,states:[{id,remainingTicks}]}`，加入/刷新/移除/清空/倒计时变化/到期更新；未 tick 时冻结，重载/重登/跨维度恢复不发进入事件；死亡静默清空并移除记录、玩家重生不继承；未注册/重复/非法/损坏条目静默丢弃并重写干净数据。同步：加入/刷新/移除/清空/到期/死亡清空/追踪开始/登录/重生发送有序完整快照（id→remainingTicks，最多 4096 条）给追踪者及自身；客户端每 client tick 本地倒计时（正数减一，为 1 或 0 移除，永久 -1 不变），下一次服务端快照整表覆盖；进入、退出/到期、清空等状态集合变化时标记并在该服务端 tick END 合并额外补发一次最终快照兜底（刷新由立即快照覆盖）。状态系统不自动绑定护盾/修正器/伤害管线/异常积蓄；状态影响肉质、出招、派生、护盾等由使用方在状态事件中调用相应 API 或用 `EntityStateApi` 查询实现。**验证**：`EntityStateChecks` 89 + `EntityStateStoreChecks` 105，最终 clean 全量 `registryCheck` 1547 项全绿；真实 Forge 服务端 `runGameTestServer` 临时探针（`%TEMP%\somatics_step6_probe.log`）220 项通过/0 失败，覆盖事件时序/取消/改写时长/重入、逐 tick NBT 写回、完整 `saveWithoutId`→`load` 经 mixin 恢复、未知/重复/非法条目过滤重写、离开/重新加入冻结剩余时长与死亡静默清理；探针源码已删除。未实机验证真实客户端网络收发/渲染与整张世界存档跨会话/跨维度切换。详见 [entity_state_system.md](entity_state_system.md)。

第 7 步实现记录（2026-12-29，主创裁定 P7-1～P7-10 及补充）：新增 `top.matcha.somatics.api.stagger`：`ImpactTypeDefinition`、`ImpactTypeRegistry`（内置 physical priority 0 与 roar/wind/tremor priority -1；自定义注册）、`StaggerState`、`StaggerResolution`、`StaggerCalculator`（霸体 0..5 四舍五入、抗性通用+专属相加夹 0..100、`finalTicks=floor(raw*(1-R/100)+0.5)`、击退同系数、纯击退判定）、`StaggerApi`；`top.matcha.somatics.common.stagger`：`StaggerStore`（多条目优先级账本：先类型 priority 后等级 rank，新条目移除同 type/source 旧条目并清除 <= 新优先级的条目、保留更高条目，独立倒计时）、`StaggerRuntime`（服务端瞬时内存、击退叠加一次 deltaMovement、tick 到期、死亡/离开/停服清理、追踪/登录/重生同步、AttackEntityEvent/物品使用事件取消）、`StaggerClientCache`；`StaggerSyncPacket` + `ClientStaggerSync`（协议 v3 消息 id 2，完整有序快照≤256条，客户端本地倒计时）；`LivingEntityStaggerMixin`（isImmobile HEAD 返回 true 跳过 AI 控制并清输入）与 `MobStaggerMixin`（doHurtTarget HEAD 阻止）。修改 `ImpactLevel.rank()`、`ImpactSpec` 增加 kind（旧三参缺省 physical）、`ModifierKeys` 增加 5 个硬直键、`DamageResultFlags` 增加 STAGGER_RESISTED/KNOCKBACK_ONLY、`ResolutionContext` 增加 pendingStagger/staggerResolution()/setStaggerTicks/setStaggerKnockback 并调整 setStaggerLevel（null 取消、overridden 标记）、`DamageResolutionPipeline` STAGGER 核心计算与 commit、`DamageResolver.applyImpact` 真实提交与事件、`DamageStaggerEvent` 支持直接冲击载荷。弹刀后的攻击方硬直归 MotionValue，本库不实现 DeflectionRuleRegistry/DeflectionRule/staggerResult；变更同步到 MotionValue docs/design.md。验证：`stagger` 125 + `stagger store` 59 自检，总数 1731；真实 Forge 服务端临时探针 102 通过/0 失败（`%TEMP%\somatics_step7_probe.log`，源码已删除），含 applyImpact/霸体/抗性/纯击退/优先级/逐 tick/自定义类型/管线真实伤害+硬直/致死无硬直/isImmobile Mixin/doHurtTarget 阻止与清除恢复；真实客户端网络与渲染未实机验证，玩家 AttackEntityEvent 与物品使用事件仅编译核对。详见 [stagger_system.md](stagger_system.md)。

第 8 步实现记录（2026-12-29，主创裁定 P8-1～P8-16 全部按推荐执行 + 异常不直写状态补充）：新增 `top.matcha.somatics.api.counter`（`CounterScope`、`CounterGainSource`、`CounterGainRule`、`ThresholdRule`、`CombatCounterDefinition`、`CombatCounterRegistry`、`CombatCounterState`、`CombatCounterTrigger`、`PartRule`/`PartRuleContext`/`PartRuleCondition`/`PartRuleRegistry`、`CombatCounterApi`）与 `top.matcha.somatics.common.counter`（`CombatCounterStore`、`CombatCounterEngine`、`CombatCounterNbt`、`CombatCounterRuntime`、`CombatCounterClientCache`）；新增 `CombatCounterSyncPacket`、`ClientCombatCounterSync`、`LivingEntityCounterMixin`。统一账本支持实体级与按逻辑 `partId` 聚合的部位级计数器，值为 float 并夹到 `[0,maxValue]`；无内置计数器/阈值/状态；每次增量只触发最低的已达成阈值，重置到初始值并丢弃溢出（`resetOnTrigger=false` 保留已达值），接受触发抗性层 +1 并以 `rule.value + resistanceStep×layers` 叠加阈值修正器链，默认抗性不衰减。攻击方 `packet.accumulation` 与伤害派生 `BASE_DAMAGE`/`ACCEPTED_DAMAGE`/`EFFECTIVE_DAMAGE`/`FIXED` 在 `ACCUMULATION` 统一处理，致死命中跳过、护盾不传导、外部处理器核心前可改贡献、预览不写账本/不发事件；`PartRuleRegistry` 对声明了规则的计数器采用白名单默认拒绝，实体类型/部位 id/标签与实时条件均可约束。衰减在服务端 tick END 推进（延迟后每 tick 扣减，未加载冻结），死亡/移除静默清空，部位完全破坏/失活清空该部位计数器；持久化键 `somatics_core:combat_counters`（version 1）。**关键裁定**：阈值达成依次发布 `AccumulationThresholdEvent`（通知）与 `AilmentTriggeredEvent`（可取消），不直接调用 `EntityStateApi`/硬直 API；使用方自行施加保留原状态的硬直或眠状态，取消异常事件即视为受阻并保留当前值/层数，待下一次积累重试。`DamageResolver.applyAccumulation` 增加 partId 重载，`HitReceipt` 增加 `triggeredAilments()` 语义别名。协议版本升至 v4，消息 id 3；增加/设置/重置/清除/触发/衰减到零立即同步，衰减期间客户端按定义本地推算、服务端每 20 tick 校准完整快照。验证：`registryCheck` 1841 项通过（新增 `CombatCounterChecks` 67 + `CombatCounterStoreChecks` 43）；真实 Forge 服务端临时探针 31 项通过/0 失败（`%TEMP%\somatics_step8_probe_server.log`，源文件与编译产物已删除），覆盖伤害管线、直接施加、阈值/抗性、事件取消保留、部位白名单、NBT 恢复与运行期衰减。详见 [combat_counter_system.md](combat_counter_system.md)。

第 9 步实现记录（2026-12-29，主创裁定 P9-1～P9-16 全部按推荐执行）：新增 `api.parts` 的 `PartBreakRule`/`PartBreakCondition`/`PartBreakProgress`/`PartBreakApi`、`PartBreakReward`/`PartBreakRewardType`/`PartBreakRewardRegistry`、`CorpseSpawner`/`CorpseRegistry`/`CarveCountModifier`/`CarveRegistry`/`CarveDefinition`/`CarveApi`、`TemporaryEntityApi`、`CombatPhaseApi`/`CombatPhaseRegistry`/`CombatPhaseDefinition`/`CombatPhaseCondition`/`CombatPhaseModifier`/`CombatPhaseModifierTarget`/`CombatPhaseChangedEvent`/`EnrageApi`；新增 `api.damage` 的 `HealthThresholdRule`/`HealthThresholdRegistry` 并扩展 `HealthThresholdEvent`、`PartBreakRewardEvent`；新增 `common.parts` 的 `PartBreakRuntime`、`RewardDropRuntime`、`CorpseRuntime`、`TemporaryEntityRuntime`、`HealthThresholdRuntime`、`CombatPhaseRuntime`/`CombatPhaseClientCache`；新增 `common.modifier` 的 `ModifierNbt`、`ModifierClientCache` 并扩展 `ModifierStore`/`ModifierRuntime`；新增 `ShieldTemplate`/`ShieldTemplateRegistry`、`ShieldNbt`、`ShieldClientCache`、`api.modifier.ModifierQueryApi`、`api.shield.ShieldQueryApi`；新增协议 v5 消息 id 4/5/6 同步包与客户端同步类。`PartBreakApi` 精确按 `EntityType+partId+stageIndex` 拒绝重复注册，空白名单不限伤害类型标签/攻击特性，倍率作用于耐久总和且保留浮点，免疫或解锁失败仅使耐久为 0，不改写总血/硬直/护盾/计数器；不接入独立破坏积蓄计数器。奖励支持固定物品与战利品表，成功破坏后发放一次（宿主同击死亡仍发放），在 `PART_BREAK` 发布不可取消 `PartBreakRewardEvent`（兼容旧构造）；残肢仅在 SEVER 且声明 severedEntity 时于命中碰撞箱中心生成，继承朝向/速度而不继承状态或旧阶段，默认 6000 tick 后自动消失；遗体按 `CorpseSpawner` 回调生成并在死亡时排队、`PART_BREAK` 后立即生成，不携带部位数据，按登记时长（默认 6000 tick，可通过重载配置）自动消失；`TemporaryEntityApi` 提供限时自动消失的调整、取消、查询，剩余时长持久化且未加载冻结；`CarveRegistry` 支持基础次数、奖励与玩家技能修正回调；本库不注册右键事件，断肢与遗体剥取由 MotionValue 在玩家狩猎状态下调用 `CarveApi`，耗尽或超时后移除。生命阈值仅在实际向下跨越时发布通知型事件；战斗阶段按实体类型注册、priority 降序互斥求值，当前阶段 exitCondition 为 false 时保持，tick/管线/直接积蓄后/显式 refresh 求值，保留手动 setPhase；阶段修改器以内部 source 写入既有两修正器账本，退出移除；EnrageApi 为 `somatics_core:enraged` 阶段薄封装。修正器持久化键 `somatics_core:modifiers` v1、护盾模板持久化键 `somatics_core:shield` v1、阶段持久化键 `somatics_core:combat_phase`；护盾新增模板式 `addShield(target, templateId, sourceId[, durationTicks])`，旧 `addShield(target,spec)` 保留但不持久化；读档静默恢复，死亡/移除清理，未加载冻结，客户端只读查询走缓存。验证：`registryCheck` 1922 项通过（新增 part break 25、combat phases 9、health thresholds 9、modifier persistence 14、shield persistence 24）；真实 Forge 服务端临时探针 19 项通过/0 失败（日志 `%TEMP%\somatics-step9-probe.log`，源文件与编译产物已删除），覆盖规则倍率与总血不变、奖励物品生成与事件、生命阈值、阶段进入/退出与修正器移除、修正器/护盾/阶段 NBT 存档重载恢复、遗体生成与剥取计数。详见 [stage_rules_and_post_break.md](stage_rules_and_post_break.md)。

**不列入本开发顺序**：MotionValue 的攻击段/格挡/斩味与攻击侧技能实现与接入（只以本库输入契约对接）；具体怪物数值、状态定义、UI/渲染；伤口/软化系统；玩家状态值运行期 API 可独立于本管线另行推进，不阻塞上述 1–10。

## 九、与 open_issues 的对应

- 第 19 条（肉质剩余细节）：已定稿——统一 0..100；默认 100；`BreakStage.hitzoneOverrides` 可选阶段覆盖；BREAK 后肉质按最后阶段覆盖延续（若声明）；不提供任意动态改表。
- 第 20 条（防御力与属性耐性）：已定稿——本库独立属性作基础值 + 修正器链；物理仅防御、属性仅耐性；公式与范围见 4.2；`double` 中间、最终通道取整；`DamageCalculatingEvent`/`DamageCalculatedEvent` 与修正器作为扩展点。
- 第 21 条（承伤数据）：已定稿——数据分类、注册入口、字段与消费阶段见第六节（计数定义/阈值规则/阶段修正/PartRule）；弹刀与攻击方反震硬直按 2026-12-29 P7-2 裁定归 MotionValue。
- 第 22 条（伤害包与通道结算）：已定稿——`DamageFlag` 语义、固定/百分比/无视规则、多通道相加、最终取整与正伤害保底、与阶段耐久/总血关系见 3.2、4.4、5.4。
- 问题 2（事件与类命名）：2026-12-28 按提案采纳（见 [open_issues.md](open_issues.md)）。
- S8/S9 与 A5（护盾）：已裁定并落地——S8(a) 护盾自身肉质表 + 标准流程（B）、S8(b) 不向本体传导冲击/积蓄（A）、S8(c) 火缠/雷缠 `ShieldFilter.ALL` 全免伤、黑风只拦箭矢含弩弹（特性由 MotionValue 注册, arrow/bullet 共用同一伤害类型）、S9 事件 `ShieldCreatedEvent`/`ShieldHitEvent`/`ShieldBrokenEvent`/`ShieldExpiredEvent`/`ShieldRicochetEvent`、A5 显式耐久护盾管线入口 `resolveShieldHit/previewShieldHit`。详见 4.6 与 open_issues。
- 第 5 步 P5-1～P5-8（2026-12-28 按推荐执行）：P5-1 纯 AABB + 显式适配、原版 `AbstractArrow` 适配器；P5-2 原版来源肉质键优先映射与第 9 内置通道 `somatics_core:generic_physical`；P5-3 仅攻击类来源接管、环境/无部位保留原版；P5-4 hurt 返回值 `SETTLED`/`INVALIDATED` 为 true；P5-5 内部伤害类型 `somatics_core:settled_damage` 绕过原版减免并沿用原版事件/实际掉血记录；P5-6 不重放原版附加效果；P5-7 箭矢 KILL/DROP 与耐久盾扫掠；P5-8 原版 `attackForm` 分类与可登记原版投射物攻击特性；性能优化按 1 物理 + 1 属性上限缓存倍率并保持通用循环。死亡清理按第 9 条推荐实现（立即清空部位/护盾/修正器），遗体注册与剥取已在第 9 步落地。详见 4.7、第八节第 5 步记录与 open_issues。