# Somatics-Core API 使用指南

> 适用版本：Forge 1.20.1、Somatics-Core 当前实现（协议版本 6）。本文是实际 API 的调用手册；概念与历史提案保留在 [design.md](design.md)，源码包与类职责见 [项目结构.md](项目结构.md)。

本库只提供受击侧机制、数据存储与事件，不注册任何具体怪物、部位、状态、计数器、护盾、阶段、硬直类型或玩家状态值。所有内容 id 都由使用方通过 `ResourceLocation` 注册。

## 一、接入约定

### 1. 初始化与注册时机

- 在共同模组类的构造函数中（或可确保两端都执行、且早于实体生成的公共初始化阶段）注册全部定义。注册表是进程级静态表，重名会抛 `IllegalStateException`，请在代码中只注册一次。
- `clearForTests()` 仅用于自检清理，正式模组不要调用。
- 客户端与服务端都要加载同一套定义注册，否则客户端无法查询默认定义。
- 所有修改类 API 均要求服务端调用；客户端只读 API 会读取服务端同步的缓存，直接写会抛 `IllegalStateException`。
- 事件使用 Forge 事件总线 `MinecraftForge.EVENT_BUS`；可写 `@Mod.EventBusSubscriber(modid = "your_modid", bus = Mod.EventBusSubscriber.Bus.FORGE)` 自动订阅。

### 2. 推荐调用顺序

1. 注册伤害通道、部位模板/定义、实体状态、计数器、护盾模板、阶段、硬直类型和玩家状态值。
2. 服务端收到一次攻击意图后，在服务端构造 `DamagePacket`，调用 `AuthoritativeHitApi.resolveSegment`（近战/射线）或 `resolveNearest`（范围攻击）完成选箱与结算。
3. 读取返回的 `HitReceipt`；需要横切规则时监听受击、阈值、破部位与护盾事件。
4. 使用 `PartQueryApi`、`EntityStateApi`、`CombatCounterApi`、`DamageShieldApi`、`StaggerApi`、`PlayerStateValueApi` 驱动玩法。同步、持久化、倒计时由本库运行期自动处理。

### 3. 包入口速查

| 包 | 主要入口 | 用途 |
| --- | --- | --- |
| `api.attribute` | `AttributeIds` | 内置防御/耐性属性 id |
| `api.damage` | `DamagePacket`、`DamageResolver`、`AuthoritativeHitApi`、`DamageChannelRegistry` | 伤害包、受击管线、权威命中、生命阈值与相关事件 |
| `api.modifier` | `DefenseModifierApi`、`DamageTakenModifierApi`、`ModifierKeys` | 防御/耐性/受伤/硬直的临时修正器 |
| `api.parts` | `BodyPartRegistry`、`BodyPartTemplate`、`PartQueryApi`、`PartBreakApi`、`CarveApi` | 部位、模板、破坏、阶段、遗体与剥取 |
| `api.playerstate` | `PlayerStateValueRegistry`、`PlayerStateValueApi` | 玩家整数状态值 |
| `api.shield` | `DamageShieldApi`、`ShieldTemplateRegistry`、`ShieldFilter` | 免伤屏障与耐久护盾部位 |
| `api.stagger` | `ImpactTypeRegistry`、`StaggerApi`、`StaggerCalculator` | 冲击类型、硬直查询 |
| `api.state` | `EntityStateRegistry`、`EntityStateApi` | 通用实体状态计时与事件 |
| `api.counter` | `CombatCounterRegistry`、`CombatCounterApi`、`ThresholdRule` | 异常积蓄、通用受击计数器与阈值 |

示例中的 `id("...")` 可自行定义为：

```java
private static ResourceLocation id(String path) {
	return ResourceLocation.fromNamespaceAndPath("your_modid", path);
}
```

## 二、部位系统

### 1. 部位定义与注册

`BodyPartDefinition` 的字段：

| 字段 | 说明 |
| --- | --- |
| `id` | 部位唯一 id，不可为 null |
| `hitzones` | `伤害类型标签/通道 id -> 肉质百分比`，范围 `0..100`，缺省 `100` |
| `stages` | `BreakStage` 有序列表；空列表表示不可破坏部位 |
| `boxCount` | 碰撞箱数量，`>= 1`，运行期数量固定 |
| `positioner` | 每 tick/按部分刻返回世界空间 AABB 数组 |
| `tags` | 部位标签集合，可用于 `PartRule` 与业务判定 |

```java
public static final ResourceLocation HEAD = id("head");

PartPositioner headBox = (host, partialTick) -> {
	Vec3 center = host.getEyePosition(partialTick);
	return new AABB[]{new AABB(center.x - 0.5D, center.y - 0.5D, center.z - 0.5D,
			center.x + 0.5D, center.y + 0.5D, center.z + 0.5D)};
};

BodyPartRegistry.register(EntityType.ZOMBIE,
		new BodyPartDefinition(HEAD,
				Map.of(DamageChannelRegistry.SLASH, 75, DamageChannelRegistry.FIRE, 50),
				List.of(new BreakStage(35.0F, BreakBehavior.BREAK)),
				1, headBox, Set.of(id("boss_part"))));
```

`BreakStage` 三个构造：

- `new BreakStage(durability, behavior)`：阶段满耐久与行为；`BREAK` 表示破坏阶段，`SEVER` 表示断肢并使部位失活。
- `new BreakStage(durability, behavior, severedEntity)`：`SEVER` 时指定自动生成的残肢实体类型。
- `new BreakStage(durability, behavior, severedEntity, hitzoneOverrides)`：为下一阶段覆盖肉质。

### 2. 命名模板与按实体绑定

“按 Java 父类继承部位定义”不会发生。需要复用一组部位时，显式登记 `BodyPartTemplate` 再绑定到具体 `EntityType`。

```java
public static final ResourceLocation TEMPLATE_ID = id("template");

BodyPartTemplate template = new BodyPartTemplate(TEMPLATE_ID,
		new BodyPartDefinition(HEAD, Map.of(DamageChannelRegistry.SLASH, 75),
				List.of(new BreakStage(35.0F, BreakBehavior.BREAK)), 1, headBox, Set.of()),
		new BodyPartDefinition(id("body"), Map.of(DamageChannelRegistry.SLASH, 55),
				List.of(new BreakStage(50.0F, BreakBehavior.BREAK)), 1, bodyBox, Set.of()));
BodyPartRegistry.registerTemplate(template);
BodyPartRegistry.registerFromTemplate(EntityType.ENDER_DRAGON, TEMPLATE_ID);
```

覆盖或追加部位：

```java
BodyPartRegistry.registerFromTemplate(EntityType.WITHER, TEMPLATE_ID,
		new BodyPartDefinition(HEAD, Map.of(DamageChannelRegistry.SLASH, 90),
				List.of(new BreakStage(60.0F, BreakBehavior.BREAK)), 1, anotherHeadBox, Set.of()),
		new BodyPartDefinition(id("shield_core"), Map.of(), List.of(), 1, coreBox, Set.of()));
```

- 与模板同 `partId` 的子定义**整条替换**；新 `partId` 追加到末尾。
- 未知模板抛 `IllegalArgumentException`；重复模板 id、重复覆盖 id、重复绑定已有部位的实体、模板内部重复部位 id 均抛 `IllegalStateException`。
- `BodyPartRegistry.getTemplate/hasTemplate/getAllTemplates` 可查询模板；`get/getAll/hasParts/totalBoxCount` 查询绑定结果。返回集合均为不可变快照。
- 本库自带末影龙测试内容就是模板用法的实例，见 `EnderDragonTestParts.register()`。

### 3. 肉质只读查询

```java
HitzoneProfile base = HitzoneApi.getBaseProfile(definition);
HitzoneProfile effective = HitzoneApi.getEffectiveProfile(definition, stageIndex, broken, severed);
int baseSlash = HitzoneApi.getBase(dragon, HEAD, DamageChannelRegistry.SLASH);
int currentSlash = HitzoneApi.getEffective(dragon, HEAD, DamageChannelRegistry.SLASH);
```

`getProfile(entity, partId)` 返回实体当前快照对应的有效肉质表；`HitzoneProfile.get(key)` 在缺省或空 key 时返回 `100`。

### 4. 运行期查询与控制

```java
Optional<PartSnapshot> head = PartQueryApi.getState(dragon, HEAD);
Map<ResourceLocation, PartSnapshot> all = PartQueryApi.getAllStates(dragon);
List<BodyPartEntity> boxes = PartQueryApi.getParts(dragon);
List<BodyPartEntity> headBoxes = PartQueryApi.getParts(dragon, HEAD);
```

`PartSnapshot` 字段：`partId, stageIndex, stageCount, durability, stageMaxDurability, durabilityPercent, broken, severed, enabled, pickable, breakable, boxCount, tags`。

服务端控制 API（`PartStateApi`）：

| 方法 | 效果 |
| --- | --- |
| `setEnabled(entity, partId, boolean)` | 启用/停用部位 |
| `setPickable(entity, partId, boolean)` | 是否可被命中拾取 |
| `setBreakable(entity, partId, boolean)` | 是否可继续损失耐久 |
| `advanceStage(entity, partId)` | 推进到下一阶段 |
| `resetStage(entity, partId)` | 回到初始阶段 |
| `repairDurability(entity, partId, amount)` | 回复当前阶段耐久 |
| `restore(entity, partId)` | 恢复部位到完好状态 |

### 5. 阶段破坏规则、奖励与事件

默认阶段按命中伤害扣耐久。需要限制破阶段条件或调整倍率时，按 `EntityType + partId + stageIndex` 注册规则：

```java
PartBreakApi.registerRule(EntityType.ZOMBIE, HEAD, 0,
		new PartBreakRule(Set.of(id("slash")), Set.of(id("heavy")), 1.25D, false,
				(target, part, context) -> { return part.stageIndex() >= 0; }));
```

`PartBreakRule` 参数为允许的伤害类型标签集合、攻击特性集合、耐久伤害倍率、是否免疫、可选解锁条件；`PartBreakRule.allowAll()` 与 `new PartBreakRule(1.0D)` 可直接构造默认规则。`PartBreakApi.getProgress(host, partId)` 返回 `PartBreakProgress`（包含规则是否存在、是否免疫、是否解锁、倍率等）。

奖励按 `(EntityType, partId, stageIndex)` 登记，支持物品与战利品表，均可带生成偏移：

```java
PartBreakRewardRegistry.register(EntityType.ZOMBIE, HEAD, 0, List.of(
		PartBreakReward.item(new ItemStack(Items.BONE), new Vec3(0.0D, 0.5D, 0.0D)),
		PartBreakReward.lootTable(id("gameplay/head_loot"))));
PartBreakRewardRegistry.append(EntityType.ZOMBIE, HEAD, 0,
		PartBreakReward.item(new ItemStack(Items.ROTTEN_FLESH)));
```

破阶段事件顺序：

| 事件 | 时机与能力 |
| --- | --- |
| `PartBreakEvent` | 可取消；`setRemainingDurability(float)` 可改已造成的耐久扣除结果 |
| `PartBrokenEvent` | 通知；携带 `fullyBroken`、`severed`、阶段、箱下标 |
| `PartBreakRewardEvent` | 奖励生成后通知；可读取生成物品与残肢实体 id |

### 6. 死亡、遗体与剥取

死亡时部位运行态清理。需要生成可交互遗体时注册 `CorpseRegistry`，不需要注册任何右键事件：

```java
CorpseRegistry.register(EntityType.ZOMBIE,
		(level, host, source, deathPosition) -> {
			SomeCorpseEntity corpse = new SomeCorpseEntity(level);
			corpse.setPos(deathPosition);
			return corpse;
		}, 6000);
CarveRegistry.register(EntityType.ZOMBIE, 3, List.of(
		PartBreakReward.item(new ItemStack(Items.BONE))));
```

`CorpseRegistry` 的第三参存活 tick 数（默认 6000）。`CarveApi` 提供 `isCorpse(entity)`、`getSourceType(entity)`、`getRemaining(corpse)`、`getRemaining(player, corpse)`、`carve(player, corpse)`；剥取次数修正用 `CarveRegistry.addCountModifier` 注册 `CarveCountModifier`。玩家是否处于狩猎状态、何时调用 `carve`、剥取界面与交互均由 MotionValue/使用方决定。

`TemporaryEntityApi` 可管理任意临时实体存活时间：`scheduleDespawn(entity, ticks)`、`cancelDespawn(entity)`、`hasDespawnSchedule(entity)`、`getRemainingTicks(entity)`。

## 三、通用实体状态

### 1. 注册与运行期

状态不是计数器，也不是异常触发器；它只负责实体的有限/无限时长标签。异常触发器由使用方监听事件后决定是否调用状态 API。

```java
public static final ResourceLocation STUN = id("stun");
EntityStateRegistry.register(STUN, new EntityStateDefinition(40));

boolean added = EntityStateApi.add(zombie, STUN);
boolean addedTenTicks = EntityStateApi.add(zombie, STUN, 10);
boolean active = EntityStateApi.has(zombie, STUN);
OptionalInt remaining = EntityStateApi.getRemainingTicks(zombie, STUN);
Map<ResourceLocation, Integer> states = EntityStateApi.getActiveStates(zombie);
boolean removed = EntityStateApi.remove(zombie, STUN);
int cleared = EntityStateApi.clear(zombie);
```

时长规则：`-1` 永久；`0` 与 `1` 都在当前服务端 tick 末到期；`N >= 1` 生效 N 个 tick。小于 `-1` 抛 `IllegalArgumentException`。重复添加已有状态刷新时长，保持首次加入顺序，不重复发进入事件。

### 2. 事件

| 事件 | 时机与能力 |
| --- | --- |
| `EntityStateEnteredEvent` | 提交前、可取消；`setDurationTicks(int)` 可改写本次时长 |
| `EntityStateTickEvent` | 扣减前通知；可读取剩余 tick |
| `EntityStateExitedEvent` | 移除/到期后通知；`StateExitReason` 为 `DURATION_EXPIRED` 或 `REMOVED_BY_API` |

客户端读 API 返回同步快照并本地倒计时，服务端 tick 末对齐权威快照。状态自动持久化、同步；死亡/离开世界按运行期清理，停服清理。

```java
@SubscribeEvent
public static void onStateEntered(EntityStateEnteredEvent event) {
	if (event.getStateId().equals(STUN)) {
		event.setDurationTicks(60);
	}
}
```

## 四、玩家状态值

### 1. 注册与基本操作

```java
public static final ResourceLocation STAMINA = id("stamina");
PlayerStateValueRegistry.register(STAMINA, new PlayerStateValueDefinition(100, 100));

// 以下写操作只在服务端，目标必须是 ServerPlayer。
int value = PlayerStateValueApi.get(player, STAMINA);
int max = PlayerStateValueApi.getEffectiveMax(player, STAMINA);
PlayerStateValueSnapshot snapshot = PlayerStateValueApi.getSnapshot(player, STAMINA);
Map<ResourceLocation, PlayerStateValueSnapshot> all = PlayerStateValueApi.getAllSnapshots(player);

int added = PlayerStateValueApi.add(player, STAMINA, 10, id("potion"));
int recovered = PlayerStateValueApi.recover(player, STAMINA, 20, id("rest"));
boolean consumed = PlayerStateValueApi.consume(player, STAMINA, 15, id("dodge"));
int set = PlayerStateValueApi.set(player, STAMINA, 80, id("command"));
int reset = PlayerStateValueApi.reset(player, STAMINA, id("retry"));
PlayerStateValueApi.resetAll(player, id("script"));
```

| API | 语义 |
| --- | --- |
| `add` / `recover` | 非负增量，夹取到有效上限，返回实际变化量；原因 `ADDED` / `REGEN` |
| `consume` | 不足返回 false 不修改；足够则扣除并返回 true；0 消耗直接返回 true 且不发事件 |
| `set` | 负数抛异常；超过有效上限夹取；返回最终值 |
| `reset` / `resetAll` | 恢复定义初值（仍受有效上限夹取） |

不内置任何自动消耗/恢复；玩法逻辑（耐力消耗、翔虫恢复等）必须在合适时机调用上述 API。

### 2. 有效上限修正

有效上限 = 修正器链作用于 `baseMax` 后向下取整，范围 `0..Integer.MAX_VALUE`。修正器复用通用修正器账本与持久化、同步、期限语义。

```java
PlayerStateValueApi.addMaxModifier(player, STAMINA, id("well_fed"),
		ModifierOperation.PERCENT, 20.0D, 200);
PlayerStateValueApi.addMaxModifier(player, STAMINA, id("armor_bonus"),
		ModifierOperation.FIXED, 15.0D, 10, -1);
boolean removed = PlayerStateValueApi.removeMaxModifier(player, STAMINA, id("well_fed"));
```

两参时长版本使用默认优先级 0；带 `priority` 的版本按修正器优先级运算。上限下降时服务端 tick END 立即把超限当前值夹到新上限并发布 `MAX_CLAMPED`。

### 3. 持久化、同步与事件

- 首次进入：每个已注册值初始化并发布 `INITIALIZED`；死亡清空，重生恢复初值并发布 `RESPAWN_RESET`。
- 持久化在玩家 `PersistentData`，读档过滤非法/未注册条目；同步只发给玩家自身。
- `PlayerStateValueChangedEvent` 为提交后通知：读取 `getPlayerId/getPlayer/getValueId/getOldValue/getNewValue/getRequestedDelta/getActualDelta/getEffectiveMax/getSourceId/getCause`；`getPlayer()` 可空。
- `PlayerStateChangeCause`：`INITIALIZED, ADDED, CONSUMED, SET, RESET, REGEN, RESPAWN_RESET, MAX_CLAMPED`。

## 五、受击入口、伤害包与回执

### 1. 构造伤害包

```java
public static final ResourceLocation FIRE_BUILDUP = id("fire_buildup");

DamagePacket packet = new DamagePacket(
		sourceEntity, attackerEntity,
		List.of(new DamageChannelEntry(
				DamageChannelRegistry.SLASH, 12.0F, DamageChannelRegistry.SLASH, null, Set.of())),
		new ImpactSpec(ImpactLevel.STAGGER, 20, new Vec3(0.0D, 0.25D, 0.0D)),
		Map.of(FIRE_BUILDUP, 6.0F),
		new HitContext(hitPosition, sourcePosition, distance, angle),
		new DeflectionSpec(1, false),
		"combo-1-hit-2",
		AttackForm.MELEE, Set.of(id("heavy_slash")));
```

- `source`：直接伤害来源实体（可空）；`attacker`：造成伤害的攻击者（可空）。
- `channels`：至少一项且通道 id 不得重复。每项包含通道 id、原始伤害、用于肉质查表的 `damageTypeTag`、元素 id（可空，仅元素通道可用）与标志集合。
- 内置通道：`SLASH, BLUNT, PROJECTILE, GENERIC_PHYSICAL`（物理）；`FIRE, WATER, THUNDER, ICE, DRAGON`（元素）。自定义用 `DamageChannelRegistry.register(id, new DamageChannelDefinition(id, kind, elementId))`。
- `DamageFlag`：`IGNORE_HITZONE, IGNORE_DEFENSE, IGNORE_RESISTANCE, IGNORE_SHIELD, FIXED, PERCENT_MAX_HEALTH`；`FIXED` 与 `PERCENT_MAX_HEALTH` 互斥。
- `accumulation`：本次受击向各计数器提供的原始贡献，具体增益规则由计数器定义决定。
- `impact` 可空；有值时进入硬直结算。
- `hitContext` 可空；携带命中位置、来源位置、距离、角度，供自定义处理器读取。
- `deflection` 可空；`DeflectionSpec(sharpnessTier, ignoreDeflection)`。
- `dedupeKey` 可空；非空时同一 tick 内相同键 + 目标 + 作用域的重复送入会被去重。
- `attackForm` 为 `MELEE, PROJECTILE, AREA, OTHER, UNSPECIFIED`；`attackTraits` 是攻击侧自定义特性集合，被护盾过滤与破部位规则读取。

简化构造：`DamagePacket.of(source, attacker, channels, dedupeKey)` 与带 `attackForm/attackTraits` 的重载。

### 2. 服务端权威命中（推荐给 MotionValue）

```java
AuthoritativeHitResult result = AuthoritativeHitApi.resolveSegment(
		serverLevel, requesterPlayer, requestId, packet, target, start, end);
if (result.hit()) {
	HitReceipt receipt = result.receipt();
	// 使用 receipt 更新表现与预测。
}
```

| 方法 | 用途 |
| --- | --- |
| `resolveSegment(level, packet, target, start, end)` | 服务端用当前姿态做线段选箱并结算，不发反馈 |
| `resolveSegment(level, requester, requestId, packet, target, start, end)` | 同上，并向 requester 发送请求 id 对应的反馈包 |
| `resolveNearest(level, packet, target, origin)` | 范围攻击按到 `origin` 最近选择，不发反馈 |
| `resolveNearest(level, requester, requestId, packet, target, origin)` | 同上，并发送反馈 |

选择顺序固定为：可用的耐久护盾碰撞箱 → 可拾取部位碰撞箱 → 宿主本体包围盒；未命中返回 `AuthoritativeHitResult.miss(targetId)`。权威 API 不做客户端位置回退。`requester` 可传 null 表示只结算不反馈。

`AuthoritativeHitResult` 字段：`hit, targetEntityId, partId, boxIndex, shieldHit, shieldSourceId, receipt`（Lombok fluent getter）。客户端在主线程收到 `AuthoritativeHitFeedbackEvent`，可读取 `getRequestId/getTargetEntityId/isHit/isShieldHit/getPartId/getShieldSourceId/getBoxIndex/getOutcome/getFinalDamage/getTotalHealthDamage/getStageAfter/isBroken/isSevered/isDeflected/isShieldInvalidated/isShieldBroken/getStaggerLevel`。

如果攻击方已完成自己的选箱，也可直接进入指定目标：

```java
HitReceipt receipt = DamageResolver.resolve(level, packet, target, hitPartOrNull, boxIndex);
HitReceipt preview = DamageResolver.preview(level, packet, target, hitPartOrNull, boxIndex);
HitReceipt shieldReceipt = DamageResolver.resolveShieldHit(level, packet, target, shieldSourceId, boxIndex);
```

`preview` 只计算不提交伤害、耐久、硬直和计数器；`resolveShieldHit` 用于显式命中耐久护盾来源。更底层的纯 Java 入口还有 `DamageResolver.resolve(DamagePipelineRequest)`、`DamageResolver.preview`、`new DamagePipelineRequest(...)`。原版近战/弹射物适配器由本库 mixin 自动接入。

### 3. 结算回执

`HitReceipt` 为不可变结果，主要读取：

- 结算状态：`outcome`（`SETTLED, PREVIEW, CANCELLED, DUPLICATE, TARGET_UNAVAILABLE, INVALIDATED`）、`invalidated()`、`flags()`。
- 伤害：`finalDamage()`、`totalHealthDamage()`、`channels()`（每个 `ChannelReceipt` 含原始/各阶段后数值、肉质、最终整数）。
- 部位：`partId()`、`boxIndex()`、`partTags()`、`stageBefore()`、`stageAfter()`、`broken()`、`severed()`。
- 硬直/弹刀：`staggerLevel()`、`deflected()`。
- 护盾：`shieldHit()`、`shieldSourceId()`、`shieldType()`、`shieldDurabilityDamage()`、`shieldOverkill()`、`shieldRemainingDurability()`、`shieldBroken()`、`shieldInvalidated()`、`projectileDeflected()`、`projectileDisposition()`。
- 异常：`accumulations()`、`triggeredStates()`、`triggeredAilments()`（别名）。

`ResolutionOutcome` 不是布尔值：只有 `SETTLED` 表示真正提交；预览为 `PREVIEW`，取消/重复/无效/不可用分别看对应枚举。

### 4. 受击事件

| 事件 | 时机与可执行操作 |
| --- | --- |
| `DamageReceiveEvent` | 接收后、去重前；可 `cancel(reason)` |
| `DamageCalculatingEvent` | 数值计算前可改原始伤害 `setRawDamage`、增删 `DamageFlag`、取消 |
| `DamageCalculatedEvent` | 各通道最终整数得出后、提交前可 `setFinalDamage(channelId, value)` 或取消 |
| `DamageDeflectedEvent` | 弹刀通知 |
| `DamageStaggerEvent` | 硬直结算通知（直接调用硬直 API 或管线内均会发布） |
| `DamageResolvedEvent` | 完整结算后通知；`getTargetId()` + `getReceipt()` |
| `HealthThresholdEvent` | 生命阈值规则触发通知 |
| `AuthoritativeHitFeedbackEvent` | 客户端收到权威命中反馈 |

取消只能发生在对应预事件阶段；提交之后不可取消。

### 5. 生命阈值

```java
HealthThresholdRegistry.register(EntityType.ZOMBIE,
		HealthThresholdRule.ratio(id("half_health"), 0.5F),
		HealthThresholdRule.absolute(id("last_ten"), 10.0F));
```

`HealthThresholdRegistry.getRules(type)` 查询规则；触发时监听 `HealthThresholdEvent`，读取 `getRuleId/getPreviousHealth/getHealth/getMaxHealth/getThreshold`。

## 六、修正器

### 1. 添加、移除与查询

```java
DefenseModifierApi.add(id("armor_down"), target, AttributeIds.DEFENSE,
		ModifierOperation.FIXED, -5.0D, 100);
DefenseModifierApi.add(id("fire_weak"), target, AttributeIds.FIRE_RESISTANCE,
		ModifierOperation.FIXED, -20.0D, 0, 100);
boolean removed = DefenseModifierApi.remove(id("armor_down"), target, AttributeIds.DEFENSE);

DamageTakenModifierApi.add(id("vulnerable"), target, ModifierKeys.ALL_DAMAGE,
		ModifierOperation.PERCENT, 25.0D, -1);
boolean removedTaken = DamageTakenModifierApi.remove(id("vulnerable"), target, ModifierKeys.ALL_DAMAGE);

double defense = DefenseModifierApi.getEffective(target, AttributeIds.DEFENSE);
List<ModifierEntry> defenseMods = ModifierQueryApi.getDefenseModifiers(target);
List<ModifierEntry> takenMods = ModifierQueryApi.getDamageTakenModifiers(target);
```

`ModifierOperation`：`FIXED` 当前值加常量；`PERCENT` 当前值乘 `1 + value/100`；`MULTIPLY` 当前值乘 value；`OVERRIDE` 替换为 value。`durationTicks` 为 `-1` 永久，非负整数为持续时间，0/1 于当前服务端 tick 末到期；同一目标、键、来源 id 再次添加会覆盖。

可用键：`AttributeIds.DEFENSE/FIRE_RESISTANCE/WATER_RESISTANCE/THUNDER_RESISTANCE/ICE_RESISTANCE/DRAGON_RESISTANCE`；`ModifierKeys.ALL_DAMAGE/PHYSICAL_DAMAGE/ELEMENTAL_DAMAGE/SUPER_ARMOR_LEVEL/STAGGER_RESISTANCE/ROAR_RESISTANCE/WIND_RESISTANCE/TREMOR_RESISTANCE`；派生键 `ModifierKeys.counterThresholdKey(counterId)`、`counterResistanceKey(counterId)`、`playerStateMaxKey(valueId)`、`kindKey(kind)`。

`DamageTakenModifierApi.apply(target, entry, amount)` 与 `DefenseMath`/`ModifierChain` 为纯计算/高级入口，一般只需标准 API 与事件。

## 七、异常积蓄与通用计数器

### 1. 注册定义

```java
CombatCounterRegistry.register(FIRE_BUILDUP, new CombatCounterDefinition(
		CounterScope.ENTITY, 0.0F, 100.0F, 0.5F, 40, 3, 0,
		List.of(
				CounterGainRule.of(CounterGainSource.PACKET_CONTRIBUTION, 1.0F),
				new CounterGainRule(CounterGainSource.ACCEPTED_DAMAGE, 0.5F, 0.0F)),
		List.of(new ThresholdRule(40.0F, id("burn"), true, 0.0F))));
```

`CombatCounterDefinition(scope, initialValue, maxValue, decayPerTick, decayDelayTicks, maxResistanceLayers, priority, gainRules, thresholds)`；便捷构造 `(scope, decayPerTick, decayDelayTicks, gainRules, thresholds)` 使用默认初值 0、上限 1000、无限抗性层。`CounterScope` 为 `ENTITY` 或 `PART`。

`CounterGainSource`：`PACKET_CONTRIBUTION, BASE_DAMAGE, ACCEPTED_DAMAGE, EFFECTIVE_DAMAGE, FIXED`。`CounterGainRule(source, scale, fixed)` 按来源计算增益；`CounterGainRule.of(source, scale)` 的 fixed 为 0。

`ThresholdRule(value, triggerId, priority, controlGroup, resetOnTrigger, resistanceStep)`，另有四参简化构造 `(value, triggerId, resetOnTrigger, resistanceStep)`。阈值触发后仅由使用方在事件中执行业务效果（例如调用 `EntityStateApi.add`）；计数器系统不会自动应用实体状态。

### 2. 输入与查询

- 自动输入：`DamagePacket.accumulation` 中 `counterId -> amount`，管线在 `ACCUMULATION` 阶段按 `CounterGainRule` 叠加。
- 手动输入：`CombatCounterApi.add(target, counterId, amount[, sourceId])`；部位作用域用带 `partId` 的重载。
- 读取：`getValue`、`getState`、`getAllStates`、`getEffectiveThreshold`、`getResistanceLayers`、`getDecayDelayRemaining`、`isDecaying`。
- 控制：`setValue`、`resetValue`、`resetResistance`、`clearCounter`、`clearPart`、`clearAll`。这些修改仅服务端执行，自动持久化并同步。
- `PartRuleRegistry.register(new PartRule(entityType, partId, null, counterId, condition))` 或 `PartRule.forPart/forTag` 可限制哪些目标的哪些部位允许累积。

### 3. 触发事件

| 事件 | 说明 |
| --- | --- |
| `AccumulationThresholdEvent` | 阈值达到通知；读取 `getTarget/getCounterId/getTriggerId/getValue/getTrigger` 等 |
| `AilmentTriggeredEvent` | 可取消的异常触发确认；`cancel` 阻止该触发被记为已触发，业务监听常用 `getAilmentId()` 映射到具体实体状态 |

监听示例：

```java
@SubscribeEvent
public static void onAilment(AilmentTriggeredEvent event) {
	if (event.getAilmentId().equals(id("burn"))) {
		LivingEntity target = event.getTarget();
		if (target != null && !target.level().isClientSide()) {
			EntityStateApi.add(target, id("burned"), 80);
		}
	}
}
```

## 八、战斗阶段与愤怒封装

```java
CombatPhaseRegistry.register(EntityType.ZOMBIE,
		new CombatPhaseDefinition(id("enraged"), 10,
				(entity) -> { return entity.getHealth() <= entity.getMaxHealth() * 0.5F; },
				(entity) -> { return entity.getHealth() > entity.getMaxHealth() * 0.5F; },
				List.of(new CombatPhaseModifier(CombatPhaseModifierTarget.DEFENSE,
						AttributeIds.DEFENSE, ModifierOperation.PERCENT, -20.0D, 0))));
CombatPhaseApi.refresh(zombie);
Optional<ResourceLocation> phase = CombatPhaseApi.getPhase(zombie);
boolean inPhase = CombatPhaseApi.isInPhase(zombie, id("enraged"));
CombatPhaseApi.setPhase(zombie, id("enraged"));
```

- 同一类型多个阶段按 `priority` 降序匹配，进入条件满足的最高优先阶段生效；退出条件满足时退出。
- 阶段附带修正器由系统以 `CombatPhaseApi.modifierSourceId(phaseId)` 自动添加/移除，目标为 `DEFENSE` 或 `DAMAGE_TAKEN`。
- `CombatPhaseChangedEvent` 通知旧/新阶段；`EnrageApi.ENRAGED_PHASE` 是内置查询 id（`somatics_core:enraged`），注册该 id 的阶段后 `EnrageApi.isEnraged/getPhase/refresh` 可直接读取/求值。

## 九、硬直与冲击

- `ImpactSpec(level, staggerTicks, knockback[, kind])`，`ImpactLevel` 从轻到重：`INTERRUPT, STAGGER, SIT_DOWN, KNOCKDOWN, LAUNCH`（rank 1..5）。
- 内置冲击类型：`ImpactTypeRegistry.PHYSICAL`（优先级 0，无专属抗性）、`ROAR/WIND/TREMOR`（优先级 -1，对应专属抗性键）。
- 自定义类型：`ImpactTypeRegistry.register(id("sonic"), new ImpactTypeDefinition(priority, id("sonic_resistance")))`；`resistanceKey` 可传 null。
- 将 `ImpactSpec` 放入 `DamagePacket` 后由管线自动应用；也可直接调用 `DamageResolver.applyImpact(target, impact, sourceId)`。
- 纯计算预览：`StaggerCalculator.calculate(impact, ModifierQueryApi.getDefenseModifiers(target))`；有效霸体/抗性读取 `effectiveSuperArmorLevel`、`effectiveResistancePercent`。
- 运行期查询：`StaggerApi.getActive(target)`、`getDominant(target)`、`isStaggered(target)`、`clear(target)`、`clearBySource(target, sourceId)`。`StaggerState` 包含类型/等级/总时长/剩余/击退/来源。
- 使用 `ModifierKeys.SUPER_ARMOR_LEVEL`、`STAGGER_RESISTANCE`、`ROAR_RESISTANCE`、`WIND_RESISTANCE`、`TREMOR_RESISTANCE` 配合修正器调整。
- 事件 `DamageStaggerEvent` 携带 `getTarget/getImpact/getStaggerResolution/getStaggerLevel`。

## 十、护盾与屏障

同一目标同一时刻只允许一层护盾；重复添加抛 `IllegalStateException`，切换前先 `removeShield/clearShield`。

### 1. 免伤屏障

```java
ShieldFilter windFilter = new ShieldFilter(
		Set.of(), Set.of(), Set.of(), Set.of(),
		Set.of(AttackForm.PROJECTILE), Set.of(id("arrow")));
ShieldTemplateRegistry.register(ShieldTemplate.immunity(
		id("black_wind"), windFilter, ProjectileDisposition.KILL, 100));
DamageShieldApi.addShield(target, id("black_wind"), id("state_source"), 100);
```

`ShieldFilter` 六个集合依次为 `channels, kinds, elements, damageTypeTags, attackForms, attackTraits`。空集合表示不限制该维度；`attackForms` 需命中攻击形态、`attackTraits` 需与任一特性相交；通道级四项条件需存在至少一个伤害通道同时满足全部非空条件，满足后整次攻击即被屏障命中。`ShieldFilter.ALL` 对所有伤害生效。匹配后整次受击无效，无耐久，不触发硬直/异常/部位耐久/本体生命。命中投射物时 `ProjectileDisposition` 为 `KILL` 或 `DROP`，并发布 `ShieldRicochetEvent`。

### 2. 耐久护盾部位

```java
ShieldPositioner veilBox = (host, partialTick) -> {
	return new AABB[]{host.getBoundingBox().inflate(0.2D, 0.1D, 0.2D)};
};
ShieldTemplateRegistry.register(ShieldTemplate.durability(
		id("water_veil"), 200, 80.0D, 1, veilBox,
		Map.of(DamageChannelRegistry.SLASH, 80, DamageChannelRegistry.PROJECTILE, 100)));
DamageShieldApi.addShield(target, id("water_veil"), id("state_source"));
```

耐久护盾拥有自己的碰撞箱、肉质与耐久池。`AuthoritativeHitApi` 会优先选护盾碰撞箱；命中只扣护盾耐久，不扣本体生命/部位耐久，不传导硬直和异常，过量伤害不转嫁。耐久归零立即移除并发布破盾事件。

### 3. 查询、API 与事件

- 添加：`DamageShieldApi.addShield(target, ShieldSpec)` 或模板重载 `addShield(target, templateId, sourceId[, durationTicks])`；直接构造 `new ImmunityShieldSpec(sourceId, filter, durationTicks, disposition)`、`new DurabilityShieldSpec(sourceId, durationTicks, maxDurability, boxCount, positioner, hitzones)`。
- 移除：`removeShield(target, sourceId)`、`clearShield(target)`。
- 查询：`DamageShieldApi.getShield/getShields/hasShield/getRemaining/getHitboxes`；`ShieldQueryApi` 提供同样读取入口。
- 事件：`ShieldCreatedEvent`、`ShieldHitEvent`、`ShieldBrokenEvent`、`ShieldExpiredEvent`、`ShieldRicochetEvent` 均为成功提交后的通知。
- 时长：`-1` 永久，非负 tick；服务端 tick END 到期、离开世界/停服清理；版本化持久化与同步自动完成。

## 十一、按场景组合的完整范式

### 1. 服务端权威近战命中

```java
// 在服务端收到请求玩家的攻击意图后执行。
DamagePacket packet = new DamagePacket(source, attacker,
		List.of(new DamageChannelEntry(DamageChannelRegistry.SLASH, 12.0F,
				DamageChannelRegistry.SLASH, null, Set.of())),
		new ImpactSpec(ImpactLevel.INTERRUPT, 5, new Vec3(0.0D, 0.1D, 0.0D)),
		Map.of(FIRE_BUILDUP, 4.0F), null, null, "combo-7",
		AttackForm.MELEE, Set.of());
AuthoritativeHitResult result = AuthoritativeHitApi.resolveSegment(
		serverLevel, requester, requestId, packet, dragon, start, end);
if (result.hit() && result.receipt() != null && result.receipt().outcome() == ResolutionOutcome.SETTLED) {
	// 服务端权威提交完成；反馈包已自动发给 requester。
}
```

### 2. 状态驱动的护盾与阶段

```java
@SubscribeEvent
public static void onStateEntered(EntityStateEnteredEvent event) {
	if (event.getEntity() instanceof EnderDragon dragon
			&& event.getStateId().equals(id("black_wind"))) {
		if (!dragon.level().isClientSide()) {
			DamageShieldApi.addShield(dragon, id("black_wind"), id("black_wind_state"));
		}
	}
}

@SubscribeEvent
public static void onStateExited(EntityStateExitedEvent event) {
	if (event.getEntity() instanceof EnderDragon dragon
			&& event.getStateId().equals(id("black_wind"))) {
		if (!dragon.level().isClientSide()) {
			DamageShieldApi.removeShield(dragon, id("black_wind_state"));
		}
	}
}
```

### 3. 玩家耐力与上限增益

```java
if (PlayerStateValueApi.consume(player, STAMINA, 12, id("sprint"))) {
	// 位移或动作已获准执行。
}
PlayerStateValueApi.addMaxModifier(player, STAMINA, id("meal"),
		ModifierOperation.PERCENT, 20.0D, 600);
// 状态退出时移除上限修正。
PlayerStateValueApi.removeMaxModifier(player, STAMINA, id("meal"));
```

## 十二、边界与排障要点

1. **本库不包含捕获**：捕获条件、麻醉积蓄、成功/失败、解除与奖励由使用方组合现有事件、实体状态与计数器实现；本库不提供 `CaptureApi` 或捕获事件。
2. **没有自动内容**：不预注册具体状态、护盾、阶段或玩家值；只注册机制定义。
3. **先注册再使用**：所有 `get`/修改 API 遇到未注册 id 通常抛 `IllegalArgumentException`；重复注册抛 `IllegalStateException`。
4. **不要直接改客户端缓存或内部 Store**：客户端只调用查询 API；所有写入在服务端执行并等待自动同步。
5. **`preview` 与 `resolve` 别混**：`preview` 不提交；`resolve*` 返回 `HitReceipt`，用 `outcome()` 区分 SETTLED/CANCELLED/DUPLICATE/INVALIDATED。
6. **权威命中不要信客户端位置**：即使客户端上报位置也只可作为触发意图；服务端 API 使用当前实体姿态和服务器碰撞箱，不做客户端位置回退。
7. **既有 Forge 事件映射**：原版攻击与箭矢/弹射物已有适配器；MotionValue 自定义攻击请显式构造 `DamagePacket` 并调用权威命中 API。
8. **未注册键、非法数值会快速失败**：NaN、负数、越界肉质、重复通道、非法时长等会抛异常，应在玩法注册代码中尽早暴露。
9. **事件是唯一横切入口**：通过事件实现破阶段奖励、状态联动、UI/音效、捕获等玩法，不要修改内部运行期 Store。
