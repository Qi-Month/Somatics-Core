# Somatics-Core 待裁定事项

> 本文件只记录尚未裁定的内容; 已定稿设计见 [design.md](design.md); 依赖的 Forge 机制见 [forge_multipart.md](forge_multipart.md).

## 待裁定

- [ ] **6. EntityType 继承**: 父类型的部位定义是否适用于子类. 待补充信息后裁定: 同类怪物可能使用有差异的骨架设计(如海龙种的泡狐龙与波衣龙骨架不完全相同).
- [ ] **7. 残肢细节(剩余)**: 生成位置已定稿(在被破坏部位的原位置原地生成, 见 design.md); 仍待裁定: 残肢是否添加动量, 朝向, 是否继承原实体的状态与部位阶段.
- [ ] **9. 死亡或移除清理(剩余)**: 已定稿: 怪物死亡后清除所有部位数据并在原地生成遗体, 遗体不保留任何部位数据(见 design.md); 玩家右键怪物遗体可抽取战利品, 右键抽取次数受玩家技能影响(2026-12-22 裁定). 仍待裁定: 遗体实体类型的指定与注册方式, 状态数据在实体死亡或移除时的清理规则.
- [ ] **10. 客户端读取部位数据接口(备选待裁定)**: 渲染需要查询当前阶段与破坏状态, 已定同步到客户端, 未定读取接口形态. 备选: A) 通用只读查询 API: 客户端与服务端共用同一组只读方法(如 PartQueryApi.getStage/getDurabilityPercent/isBroken/isSevered), 客户端直接读取本库同步快照; B) 客户端快照对象: 本库提供不可变 PartSnapshot(阶段, 耐久, 破坏状态, 碰撞箱启用状态等), 客户端按需查询或缓存, 随同步刷新; C) 同步事件驱动: 每次同步向客户端触发 PartStateSyncEvent, 使用方在渲染器中自行缓存并读取; D) 渲染器专用 PartView: 仅在渲染时把部位只读视图传给使用方渲染器. 需裁定接口形态, 读取规则(客户端/服务端)与是否提供缓存.
- [ ] **11. 两端位置回调不一致(备选待裁定)**: 客户端拾取与服务端结算可能命中不同碰撞箱. 备选: A) 以服务端为准: 服务端判定为权威命中, 客户端表现以服务端回执/同步为准; B) 服务端不判定: 需主创进一步明确其语义与适用范围(哪一层判定不放在服务端, 如何保证一致性与防作弊). 待裁定.
- [ ] **14. 玩家状态值 API 细节(剩余)**: 已裁定(见 design.md): 玩家状态值以整数注册与存储; 支持临时上限修正(适配提高/降低上限的效果). 仍待裁定: 初始值, 上限, 消耗与恢复规则, 变更事件字段; 本库不预注册任何具体状态值.

> 原第 19–22 条（肉质剩余细节、防御力与属性耐性、怪物/实体承伤数据、伤害包接收与受击侧通道结算）已于 2026-12-28 定稿，见 [damage_resolution_pipeline.md](damage_resolution_pipeline.md)；设计中的早期草案与它冲突处以它为准。

## 已裁定（2026-12-28）

- [x] **2. 事件与类的最终命名**: 按提案全部采纳——已落地类名 `PartBreakEvent`, `PartBrokenEvent`, `BodyPartEntity`, `PartPositioner`; 未来状态事件提案 `EntityStateTickEvent`, `EntityStateEnteredEvent`, `EntityStateExitedEvent`; 管线事件集 `DamageReceiveEvent`, `DamageCalculatingEvent`, `DamageCalculatedEvent`, `DamageDeflectedEvent`, `DamageStaggerEvent`, `AccumulationThresholdEvent`, `AilmentTriggeredEvent`, `HealthThresholdEvent`, `PartBreakRewardEvent`, `DamageResolvedEvent`（`PartBreakEvent`/`PartBrokenEvent` 沿用）; 核心类 `DamageResolutionPipeline`, `ResolutionStage`, `ResolutionContext`, `DamageResolver`, `HitReceipt`, `ChannelReceipt`, `DamagePipelineRequest`, `ResolutionChannel`, `DamageDedupeTable`, `DamageEventPublisher` 一并定名. 旧 `DamageShieldAbsorbedEvent`/`DamageShieldDepletedEvent` 废弃, 新护盾事件见 S9.
- [x] **S8(a) 耐久护盾受击数值口径**: 选 B——护盾自身带肉质/属性吸收表（`DurabilityShieldSpec.hitzones`, 键为伤害类型标签, 0..100, 缺省 100）; `ShieldResolver.calculateDurabilityDamage` 按标准流程计算：护盾肉质 → 宿主防御/耐性 → 宿主受伤修正 → 每通道最终整数取整 → 各通道整数之和; 以整数和扣护盾耐久; `FIXED`/`PERCENT_MAX_HEALTH` 同标准流程跳过护盾肉质/防御/耐性但参与受伤修正; 免伤屏障无肉质表, 语义等价于全伤害肉质 0 与属性吸收 0.
- [x] **S8(b) 耐久护盾命中副作用**: 选 A——只扣护盾耐久, 不扣本体血量与本体部位耐久, 不向本体传导冲击硬直或异常积蓄（回执 `staggerLevel=null`, `accumulations` 为空, `triggeredStates` 为空）.
- [x] **S8(c) 免伤屏障具体过滤**: 炎王龙火缠/麒麟雷缠是怪物状态产生的护盾, 实际护盾为 `ShieldFilter.ALL`——完全免疫箭矢、弹药与近战攻击, 包括属性伤害也完全无效; 钢龙黑风只拦箭矢（包括弩的弹药）, 使用 `attackForms={PROJECTILE}` 与 MotionValue 注册的攻击特性筛选（arrow 与 bullet 共用同一伤害类型/特性, 本库不硬编码特性 id）; 近战范围龙风压仍归状态/光环与 MotionValue/使用方.
- [x] **S9 护盾事件命名**: 采用 `ShieldCreatedEvent`（护盾生成, 按主创要求新增）, `ShieldHitEvent`（耐久护盾受击扣耐久）, `ShieldBrokenEvent`（打碎移除）, `ShieldExpiredEvent`（时长到期移除）, `ShieldRicochetEvent`（拦截投射物, 原拟 `ShieldProjectileDeflectedEvent` 改名）; 均为通知型不可取消的服务端事件. 手动 `removeShield`/`clearShield` 不发布事件; `ShieldStore.tick()` 返回到期记录供 `ShieldRuntime` 发布 `ShieldExpiredEvent`.
- [x] **A5 耐久护盾管线入口**: 采用显式护盾目标入口 `DamageResolver.resolveShieldHit/previewShieldHit`（纯 Java 为 `DamagePipelineRequest.shieldHit`）; 去重键纳入目标范围（本体部位 id / 宿主哨兵 / 护盾 `(sourceId, boxIndex)`）, 贯通对液纱 1–2 次命中与本体命中分别结算不互相吞掉. 第 4 步已实现纯管线、回执与事件; 运行期本体部位/生命提交、实体碰撞命中路由与投射物 KILL/DROP 实际执行留第 5 步.

## 待处理

已完成（见 [registration_layer.md](registration_layer.md)、[runtime_parts_and_attack_dedup.md](runtime_parts_and_attack_dedup.md) 与 [damage_resolution_pipeline.md](damage_resolution_pipeline.md)）：部位/玩家状态值注册层；mixin 接管 `isMultipartEntity`/`getParts`；部位实体与运行期状态；部位 `hurt`/去重/破坏前后事件；快照同步；PersistentData 持久化；`PartQueryApi`；`PartStateApi`；伤害通道注册（8 内置通道 + 自定义）、受击 DTO 校验、肉质 0..100、阶段肉质覆盖与 `HitzoneApi`（2026-12-28，原开发顺序第 1 步；`registryCheck` 共 370 项通过）；防御/耐性属性注册（`somatics_core:defense` 与五种 `*_resistance`，原版 `RangedAttribute` + Forge `EntityAttributeModificationEvent`）、`DefenseModifierApi`/`DamageTakenModifierApi` 修正器链（优先级、四操作、注册顺序、到期）与纯 Java `DamageCalculator`（HITZONE/DEFENSE/ELEMENT_RESISTANCE/DAMAGE_MODIFIER/FINAL_DAMAGE，固定/百分比/标志/取整）（2026-12-28，原开发顺序第 2 步；当时 `registryCheck` 共 730 项通过，旧逐通道护盾吸收钩子已在第 3 步移除）；护盾子系统（2026-12-28 主创裁定重构为两类：`IMMUNITY` 免伤屏障——整击无效/无冲击/无异常积蓄，原投射物弹开并入并用 `ProjectileDisposition` KILL/DROP 处置；`DURABILITY` 耐久护盾部位——独立碰撞箱与耐久池，命中只扣护盾耐久、不扣本体血量/部位耐久，归零打碎移除；单目标最多一层；`ShieldFilter`、`ShieldPositioner`、`ShieldResolver`、`DamageShieldApi`、单层 `ShieldStore/ShieldRuntime`；`DamagePacket` 增加 `attackForm`/`attackTraits`）（2026-12-28，原开发顺序第 3 步；`registryCheck` 共 958 项通过）；第 3 步裁定落地与第 4 步管线框架：耐久护盾自身肉质表 + 按标准流程计算护盾受击（`ShieldResolver.calculateDurabilityDamage`）、护盾事件（`ShieldCreatedEvent`/`ShieldHitEvent`/`ShieldBrokenEvent`/`ShieldExpiredEvent`/`ShieldRicochetEvent`）、14 阶段 `DamageResolutionPipeline`、`ResolutionContext`/`ResolutionChannel`、`DamagePipelineRequest`/`DamageResolver`（纯 Java + 运行期适配入口、`resolveShieldHit`/`previewShieldHit`）、`DamageDedupeTable`、`HitReceipt`/`ChannelReceipt`、`Damage*` 事件集、`DamagePipelineRuntime`；运行期耐久护盾命中会提交护盾耐久, 本体部位/生命/冲击/积蓄/世界提交仍为占位（2026-12-28，原开发顺序第 4 步；`registryCheck` 共 1275 项通过）。

剩余实现事项按 [damage_resolution_pipeline.md](damage_resolution_pipeline.md) 第八节的库内开发顺序推进（仅本库，原第 1–4 步已完成，以下从原第 5 步起）：
1. 接入现有部位与总血运行期（替换旧 hurt 直算路径、AOE 适配；耐久护盾实体碰撞箱/命中路由与投射物 KILL/DROP 实际执行）；
2. 通用实体状态系统（计时、事件、同步、持久化；含钢龙黑风近战范围龙风压等状态/光环效果）；
3. 硬直/冲击子系统；
4. 积蓄/计数器子系统（异常、气绝、减气、骑乘、胆怯阈值等）；
5. 部位破坏阶段规则/后处理、战斗阶段修正；护盾/修正器/计数器同步持久化；
6. 收尾验证与文档同步。
尚未实现的其它事项：玩家状态值运行期 API（修正器/事件/同步/持久化）、残肢生成（待第 7 条细节裁定）、遗体与剥取、捕获 API（可在计数器与状态系统之后作为独立事项）。状态计时与状态注册 API 归入上述第 2 项（原第 6 步）。护盾的实体碰撞箱命中路由、投射物 KILL/DROP 实际执行、同步与持久化随运行期步骤完成。

## 参考资料

### Dragon-Motion 复用对照

**来源**: [Rotten-flower/Dragon-Motion](https://github.com/Rotten-flower/Dragon-Motion) `master` 的 `README.md`, `AGENTS.md`, `CONTRIBUTING.md`(该仓库无独立 `docs` 目录, `README.md` 即当前开发与扩展说明), 以及 `lib/` 与 `addition/hunter/` 的关键公开接口.

**原则**: 本库与 MotionValue 由 Dragon-Motion 的 HuntLib 拆分而来. 拆分不改变原设计语义时优先复用原有接口与数据模型; 只有跨越拆分边界或依赖方向不允许时才另设接口.

#### 怪物注册与受击承伤(本库优先复用)
- `Hitzone`(cut/blunt/shot/fire/water/thunder/ice/dragon/stun 九项) + `HitzoneProvider.hitzone(Entity part, Vec3 origin)` + `enraged()`: 对应第19, 20, 21, 28条; 复用为肉质, 属性吸收与愤怒补正的基线.
- `PartAnchorProvider`/`PartAnchor`: 相对宿主原点的部位锚点, 部位消失返回 null; 对应第7, 10, 11条与部位位置回调.
- `Combat`: 每只怪物一个服务端实例, 逐 tick 推进并随宿主 save/load; `hit` 的回调只执行实际扣血并返回扣血量; 部位, 异常与剥取物统一结算; 对应第21, 22, 23, 27条.
- `HitEvent`/`HitEventResult(damage, stages, statuses)`: 每个造成实际扣血的命中只发布一次, 携带伤害, 阈值阶段结果与异常状态结果; `PartBreakEventPre`(@Cancelable)与 `PartBreakEventPost`(带 dropped): 对应第2, 27条.
- `PartRuleProfile`: schema=1 的不可变 JSON 规则, 含 `counters`(`part`, `id`, `label`, `initial`, `max`, `gain.source` 为 accepted_damage/base_damage/effective_damage/fixed, `scale`, `fixed`, `round_size`, `decay.delay_ticks/per_tick`, `thresholds` 的 `id/value/mode/reset/states`) 与 `damage_rules`; 对应第21, 23条.
- `Ailment`(POISON/PARALYSIS/SLEEP/BLAST/STUN/EXHAUST) 与 `StatusProfile`(数值化运行数据: damageScale/thresholdScale/stamina/fatigueTicks/recoveryTicks 等)/`StatusState`: 已有同击先结算独立效果再依次尝试晕/麻/眠, 受阻异种控制保留积累的规则; 对应第23条.
- `Impact(source, point, region, part, kind, damage, rates, buildup, hitzoneApplied, suppliesResolved)` 与 `ImpactKind`(CUT/BLUNT/SHOT/OTHER): 每段实际接触单独提交, region 是碰撞区, part 是计数部位, 伤害与异常积累各自计量; 对应第22, 24, 27条.

#### 武器与防御侧(拆分边界参考)
- `WeaponPlugin.defend(ServerPlayer, DamageSource, float): double` 与 `HunterDefenseEventPre/Post/Triggered/Outcome`: Dragon-Motion 中防御/受击响应挂在 Hunter 武器插件侧. 格挡/防御体系已归 MotionValue(2026-12-22 分工裁定); 第 26 条与 S7-R 中其余受击响应仍按待裁定处理.
- `HunterDamageEventHit(player, target, source, contact, raw, element, elementDamage, affinityMultiplier)` 与 `HunterDamageEventPre/Post`: 攻击侧伤害包与事件模板; 第22, 27条接收伤害包时沿用其字段语义(raw/element/elementDamage/affinityMultiplier 由攻击方给出, 受击侧只做减免与最终结算).

#### 使用原则
- 设计受击、部位与承伤相关条目时先对照上述接口; 能复用且不越过拆分边界的设计默认沿用, 必须扩展的差异按 [damage_resolution_pipeline.md](damage_resolution_pipeline.md) 与待裁定条目处理.

## 护盾分类与语义（2026-12-28 主创已裁定，第 3 步据此重构）

原“有耐久、按优先级逐通道吸收的护盾池”草案废弃。主创设定的模型与实现口径：

- [x] **S1 分类**: 护盾只分两类——`IMMUNITY` 免伤屏障与 `DURABILITY` 耐久护盾部位；原第三类“直接弹开箭矢”并入第一类 `IMMUNITY`（配合 `attackForm=PROJECTILE` 筛选与 `ProjectileDisposition` 处置）。一个怪物最多只有一层护盾，转状态或被打碎即移除，无多层/优先级吸收池。
- [x] **S2 免伤范围**: 火缠/雷缠这类免伤护盾直接使整次受击无效，确定没有伤害、冲击硬直与异常积蓄；`ShieldResolver.resolveImmunity` 返回 invalidated，第 4 步管线据此不进入耐久/总血/硬直/积蓄。
- [x] **S3 钢龙黑风**: 只拦箭矢；近战攻击范围内向玩家施加龙风压使其无法攻击属于状态/光环效果与怪物招式行为，不归护盾 API；护盾只负责箭矢整击无效与弹射物处置。
- [x] **S4 液纱与贯通**: 波衣龙液纱是额外生成的独立受击部位，有自己的碰撞箱与耐久（`boxCount` + `ShieldPositioner` + `maxDurability`）；命中只扣护盾耐久，不扣本体血量与本体部位耐久，耐久归零打碎移除。贯通弹/贯通箭矢是攻击侧投射物的几何穿透：可穿透到液纱下方击中本体碰撞箱，同时仍对液纱造成 1–2 次命中伤害（每次走 `applyDurabilityDamage`）。不再使用“特性穿透/无视护盾”表达贯通；`ShieldSpec` 无 `penetratedByTraits`。
- [x] **S5 弹开表现**: 箭矢被弹开的实际表现是未击中，并且之后不会再命中任何实体；处置方式为 `ProjectileDisposition.KILL`（直接移除）或 `DROP`（坠落），不再提供反弹/反射伤害/速度倍率。本库判定并给出处置，实际实体操作由后续投射物执行层完成（MotionValue 投射物或本库原版箭矢适配器）。
- [x] **S6 单层与生命周期**: 同一目标再次 `addShield` 抛 `IllegalStateException`；由调用方在状态切换时 `removeShield`/`clearShield` 后添加新状态护盾；耐久归零立即移除；时长语义与修正器一致（负数永久, 0 与 1 当前 tick 末移除, N 生效 N tick）；服务端 tick END 到期, 离开世界/停服清理。
- [x] **S7 输入扩展**: `DamagePacket` 已增加 `attackForm`（MELEE/PROJECTILE/AREA/OTHER/UNSPECIFIED）与 `attackTraits`（不可变 `ResourceLocation` 集合），旧 8 参构造与旧 `of` 保留并缺省 UNSPECIFIED/空集；全通道带 `IGNORE_SHIELD` 的命中透传护盾（`ShieldResolver.passesThroughShield`），混合标志时免伤屏障仍按整击判定。

