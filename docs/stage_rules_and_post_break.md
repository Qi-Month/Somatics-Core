# 阶段规则、破坏后处理与战斗阶段

> 2026-12-29 第 9 步实现说明。本库仍不预注册具体怪物阈值、奖励、遗体或阶段；全部由使用方注册。

## 一、部位破坏规则

- `PartBreakRule` 字段：`allowedDamageTypeTags`、`attackTraits`（空白名单均不限）、`damageMultiplier`（非负有限，默认 1）、`immune`、可选 `PartBreakCondition unlockCondition`。
- `PartBreakApi.registerRule(type, partId, stageIndex, rule)` 精确匹配 `EntityType + partId + stageIndex`，不支持继承或通配，重复键抛 `IllegalStateException`。
- `PartBreakApi.durabilityDamage(context, fallback)` 在 `DURABILITY_HEALTH` 前按当前规则过滤各通道最终整数伤害后求和、乘倍率；保留浮点结果，不额外取整。
- `immune` 或解锁条件失败时耐久伤害为 0，总血伤害、硬直、护盾与计数器不受该规则改写；解锁条件每次命中只读求值，异常记录日志并视为未解锁，已扣耐久不因后续锁定恢复。
- `PartBreakApi.getProgress(host, partId)` 返回 `PartBreakProgress` 不可变快照（阶段索引/数量、当前与最大耐久、百分比、broken/severed、是否有规则、免疫、解锁、倍率）；两端均可通过 `PartQueryApi` 读取同步数据。
- 本步不将独立破坏积蓄计数器接入阶段耐久判定；阶段耐久仍是唯一默认破坏轨道。

## 二、PART_BREAK 奖励与残肢

- `PartBreakRewardRegistry.register(type, partId, stageIndex, rewards)` 替换式登记并拒绝重复键；`append(...)` 追加。奖励支持固定 `ItemStack` 与战利品表 `ResourceLocation`，可带相对偏移 `Vec3`。
- 奖励仅在成功破坏且未被 `PartBreakEvent` 取消时发放一次；宿主同击死亡仍按上下文捕获的阶段/破坏快照发放。`PartBreakRewardEvent` 在奖励与残肢处理后发布，不可取消，携带阶段索引、行为、broken/severed、实际奖励副本与残肢实体网络 id；旧两参构造保留。
- 奖励在部位锚点（命中碰撞箱中心，退回宿主中心）加偏移生成 `ItemEntity`；战利品表使用服务端 `LootParams`，玩家击杀时传入击杀者/幸运。
- `SEVER` 阶段且 `BreakStage.severedEntity` 非空时按实体类型创建残肢，放置于锚点，继承宿主位置朝向与当前速度，不继承实体状态或旧部位阶段；生成失败只记日志；残肢默认在 6000 tick 后自动消失，可用 `TemporaryEntityApi.scheduleDespawn` 调整或取消。

## 三、遗体与剥取

- `CorpseRegistry.register(sourceType, CorpseSpawner[, lifetimeTicks])` 按原实体类型登记生成回调与自动消失时长（默认 6000 tick，必须大于 0），重复拒绝；本库不内置具体遗体实体。
- 宿主死亡时 `PartEvents` 将遗体登记入队，管线 `PART_BREAK` 完成后 `CorpseRuntime.flushDeferred` 立即生成，非管线死亡由服务端 tick END 兜底生成。遗体只写 `somatics_core:corpse_source` 与 `somatics_core:carves_used`，不转移部位/状态/计数器数据；生成后按登记时长安排自动消失。
- `CarveRegistry.register(sourceType, baseCount, rewards)` 定义基础剥取次数与奖励；`addCountModifier(CarveCountModifier)` 追加按玩家、原类型、基础次数与遗体求值的技能修正器。
- `CarveApi.isCorpse/getSourceType/getRemaining/carve`：仅提供服务端 API，不注册任何右键事件；断肢与遗体交互由 MotionValue 在玩家狩猎状态下自行实现并调用 `carve(player, corpse)`；每次剥取按当前玩家修正次数检查剩余并生成奖励，耗尽后取消消失计划并移除遗体；`getRemaining(player, corpse)` 可查询技能修正后的剩余次数。
- `TemporaryEntityApi.scheduleDespawn/cancelDespawn/hasDespawnSchedule/getRemainingTicks` 提供通用限时自动消失；剩余 tick 随实体 PersistentData 保存，区块卸载或离线期间冻结，重载后继续，死亡/移除/耗尽时清理追踪。

## 四、生命阈值与战斗阶段

- `HealthThresholdRule.ratio(id, 0..1)` 或 `absolute(id, value)` 由 `HealthThresholdRegistry.register(type, rules)` 登记，同类型重复 id 拒绝。
- `HealthThresholdRuntime` 在受击管线生命提交后，对从高到低排列的规则只在实际向下跨越 `previous > threshold && current <= threshold` 时通过当前发布器发 `HealthThresholdEvent`；事件保持不可取消通知型，扩展 `ruleId`、前后生命、阈值，旧构造兼容。仅管线生命变化触发。
- `CombatPhaseRegistry` 按实体类型登记阶段，同类型重复 id 拒绝，按 `priority` 降序求值；每实体同一时刻只有一个主阶段，无匹配即无阶段。
- `CombatPhaseDefinition(id, priority, enterCondition, exitCondition, modifiers)`：条件为只读 `CombatPhaseCondition`，异常记日志视为不满足；当前阶段 `exitCondition` 为 true 且更高优先级可进入或自身不再满足进入条件时切换，当前 `exitCondition` 为 false 时保持。tick END、受击管线完成后、直接积蓄变化后与显式 `refresh` 求值；`setPhase` 可手动切换。
- 阶段修正器 `CombatPhaseModifier(target=DEFENSE/DAMAGE_TAKEN, key, operation, value, priority)` 以 `CombatPhaseApi.modifierSourceId(phaseId)` 为内部来源写入既有修正器账本；进入前先移除旧阶段来源，退出移除该来源；切换后发布不可取消 `CombatPhaseChangedEvent`。
- `EnrageApi` 是薄封装：约定阶段 id `somatics_core:enraged`，提供 `isEnraged/getPhase/refresh`，不维护第二份状态。
- 阶段 id 以 `somatics_core:combat_phase` 写入宿主 PersistentData，读档静默恢复并重建修正器；变化向追踪者同步完整快照，死亡/移除清理，未加载冻结。

## 五、修正器与护盾同步持久化

- 修正器：`ModifierNbt` 版本 1 编解码防御与受伤列表；`ModifierRuntime` 在宿主 PersistentData 键 `somatics_core:modifiers` 保存来源、键、操作、值、优先级与剩余时长（永久为 -1）。读档过滤非法条目，死亡/移除静默清理，未加载冻结；追踪开始/登录/重生发送完整快照，变化后立即同步并由客户端本地倒计时。
- 护盾：新增 `ShieldTemplate` 与 `ShieldTemplateRegistry`，使用方登记可重建规格（类型、过滤/处置、默认时长、耐久/数量/位置回调/肉质）；`DamageShieldApi.addShield(target, templateId, sourceId[, durationTicks])` 绑定模板。`ShieldNbt` 版本 1 只保存模板 id、来源 id、剩余时长与当前耐久到 `somatics_core:shield`；读档按模板静默恢复（缺失模板/非法丢弃，不发创建事件）。旧 `addShield(target, spec)` 仍可用但不关联模板、不持久化。
- 协议版本升至 5，新增消息 id 4 `ModifierSyncPacket`、5 `ShieldSyncPacket`、6 `CombatPhaseSyncPacket`；均为主线程完整快照。`ModifierQueryApi`、`ShieldQueryApi` 与 `CombatPhaseApi.getPhase` 在客户端读取同步缓存，服务端读取权威账本。
- 平台专属未覆盖项：本库不监听右键交互，断肢与遗体剥取由 MotionValue 狩猎状态逻辑调用上述 API；真实客户端网络/表现未实机验证。
