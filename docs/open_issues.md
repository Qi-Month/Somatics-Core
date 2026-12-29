# Somatics-Core 待裁定事项

> 本文件只记录尚未裁定的内容; 已定稿设计见 [design.md](design.md); 依赖的 Forge 机制见 [forge_multipart.md](forge_multipart.md).

## 待裁定

- [ ] **6. EntityType 继承**: 父类型的部位定义是否适用于子类. 待补充信息后裁定: 同类怪物可能使用有差异的骨架设计(如海龙种的泡狐龙与波衣龙骨架不完全相同).
- [x] **7. 残肢细节**: 2026-12-29 第 9 步裁定——生成于命中碰撞箱中心（部位锚点，失败退回宿主中心）；默认继承宿主当前速度、不额外加冲量，保留可配置倍率方向；朝向继承宿主 yRot/xRot；不继承原实体状态与部位阶段；宿主同击死亡仍生成；`BreakStage.severedEntity` 由使用方提供；残肢默认 6000 tick 后自动消失，可按实体调整或取消。
- [x] **9. 死亡或移除清理**: 2026-12-28 第 5 步实现死亡立即清空部位/护盾/修正器；2026-12-29 第 9 步按推荐裁定遗体：本库不内置遗体实体，使用方通过 `CorpseRegistry.register(原实体类型, CorpseSpawner[, lifetimeTicks])` 注册生成回调与自动消失时长（默认 6000 tick）；遗体只保留来源标记与剥取次数，不转移部位数据；`CarveRegistry` 登记基础剥取次数/奖励，`CarveCountModifier` 按玩家技能修正；本库不注册右键事件，断肢与遗体剥取由 MotionValue 在狩猎状态下调用 `CarveApi` 完成，耗尽或超时后移除。
- [x] **10. 客户端读取部位数据接口**: 2026-12-29 第 9 步裁定选 A+B——继续使用两端可读的 `PartQueryApi` 与不可变 `PartSnapshot`，新增 `PartBreakApi.getProgress` 返回不可变 `PartBreakProgress`；不增加同步事件驱动缓存或渲染器专用视图。修正器/护盾/阶段另提供 `ModifierQueryApi`、`ShieldQueryApi` 与 `CombatPhaseApi.getPhase` 只读查询。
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

### 第 5 步裁定与落地（2026-12-28，全部按推荐执行）

- [x] **P5-1 耐久护盾形态**：选 B——保持纯 AABB（`ShieldPositioner` + `DamageShieldApi.getHitboxes`）与显式适配；MotionValue 查询碰撞箱后调用 `DamageResolver.resolveShieldHit`，本库为原版箭矢/近战/爆炸写适配器（`VanillaDamageAdapter`、`VanillaProjectileAdapter`、`AbstractArrowMixin`、`LivingEntityPartsMixin.hurt` 注入）。不引入动态盾牌 `PartEntity`。
- [x] **P5-2 原版来源映射**：选 A——新增第 9 个内置通道 `somatics_core:generic_physical`（PHYSICAL）；原版来源按 DamageType 标签与部位/护盾肉质表插入顺序匹配，命中键已注册通道则用该通道，否则用通用物理通道并保留匹配肉质键；无匹配回退通用物理 + 默认 100 肉质。
- [x] **P5-3 原版伤害路由**：选 A——仅攻击类来源（存在直接/来源实体，或带 `is_projectile`/`is_explosion` 标签）进入本库管线；环境/持续伤害（着火 tick、中毒、凋零、溺水、窒息、坠落、虚空、仙人掌、冻结、饥饿等）与无注册部位的 LivingEntity 保持原版路径（含原版受击无敌帧）；部件宿主不再使用原版无敌帧处理攻击类来源，仅用管线去重。AOE 按来源位置到可命中部位 AABB 最近距离选部位，距离相同按注册/扫描顺序；无来源位置或没有可用部位则命中宿主本体。耐久护盾在攻击来源到目标中心线段与护盾 AABB 相交时优先路由到护盾。
- [x] **P5-4 原版 hurt 返回值**：`SETTLED`/`INVALIDATED` 返回 true；`CANCELLED`/`DUPLICATE`/`TARGET_UNAVAILABLE`/非法输入/预览返回 false。
- [x] **P5-5 内部伤害来源**：数据注册 `somatics_core:settled_damage`，由 Forge DataGen（`src/main/java/top/matcha/somatics/data`，`runData`）生成到 `src/generated/resources/data/somatics_core/damage_type/settled_damage.json`，标签含 bypasses_armor/shield/invulnerability/cooldown/effects/resistance/enchantments（同样由 DataGen 生成到 `src/generated/resources/data/minecraft/tags/damage_type/`，`src/main/resources/data` 不再手写 JSON）；`DamageHealthApplier.applySettledDamage` 保留原直接实体与攻击者调用原版 `LivingEntity.hurt`，原版生命阶段事件照常以内部伤害源触发并可取消/改写，实际掉血记录为 `healthBefore - healthAfter`；不绕过死亡保护类效果；部位破坏事件在原版来源时保留原 `DamageSource`，其它来源使用内部结算伤害源。
- [x] **P5-6 原版附加效果**：选 A——只保证生命/死亡/仇恨与内层原版自然触发的击退/受击反馈；不额外重放原版着火/护甲耐久等附加效果。
- [x] **P5-7 投射物拦截执行**：选推荐——本库内置仅 `AbstractArrow` 家族（箭矢/药箭/光灵箭/弩箭/三叉戟等）；`KILL` 直接 `discard()`，`DROP` 在 `Pickup.ALLOWED` 时以 `spawnAtLocation(getPickupItem(), 0.1F)` 生成可拾取掉落物后 `discard()`，否则仅丢弃；普通箭矢命中耐久护盾时由 `AbstractArrow.tick` HEAD 的扫掠检测截获（与方块遮挡比较），结算护盾并停止箭矢，不伤本体。MotionValue 投射物由 MotionValue 依据回执执行。
- [x] **P5-8 原版 attackForm/attackTraits**：`AttackForm` 分类为 `is_explosion` 标签→AREA，否则直接实体为 Projectile 或带 `is_projectile` 标签→PROJECTILE，否则实体攻击者为 LivingEntity→MELEE，其余 OTHER；原版投射物 `attackTraits` 通过 `VanillaDamageAdapter.addProjectileAttackTrait(ResourceLocation)` 接受 MotionValue 注册的共用箭矢/弩弹特性 id（默认空集，本库不硬编码）；原生箭矢是否进入黑风筛选取决于黑风数据 filter 与所登记特性。
- [x] **性能优化口径（主创 2026-12-28）**：每 hit 通常至多 1 物理 + 1 属性通道。`ModifierChain.applyForKey/applyForChannel` 提供 0/1 匹配零列表分配的等价快速路径；`ResolutionContext` 预计算一次物理防御倍率与本次出现元素的耐性倍率，物理 3 通道共用同一倍率/同一路径、属性 5 通道共用同一路径；`DamageCalculator` 复用同一缓存与快速修正器求值；`DamageResolver` 仅查询本次通道实际用到的防御/耐性属性。保留通用循环以兼容自定义通道/额外通道；新增 38 项等价性自检全部通过。

### 第 6 步裁定与落地（2026-12-29，全部按推荐执行 + 主创补充）

- [x] **P6-1 范围与注册定义**：只实现通用实体状态系统，不内置具体状态/光环 API/效果；`EntityStateDefinition` 只含 `int defaultDurationTicks`。状态可影响肉质、出招、派生、护盾等，具体效果与光环由 MotionValue/使用方通过状态事件与查询 API 编排。
- [x] **P6-2 时长取值**：只接受 `-1` 或非负整数；`-1` 永久，`0` 与 `1` 当前服务端 tick 末到期，`N>=1` 生效 N 个 tick；小于 `-1` 抛 `IllegalArgumentException`。
- [x] **P6-3 退出原因与静默清理**：`StateExitReason` 只有 `DURATION_EXPIRED` 与 `REMOVED_BY_API`；仅到期与公开 API remove/clear 发布 `EntityStateExitedEvent`；死亡、销毁、离开世界、停服、读档过滤等静默清理。
- [x] **P6-4 公开 API**：`add/remove/clear/has/getRemainingTicks/getActiveStates`；`getRemainingTicks` 返回 `OptionalInt`（缺失空、永久 -1），`getActiveStates` 返回不可变有序 Map，`clear` 返回移除数量；客户端查询读同步快照，写操作抛 `IllegalStateException`。
- [x] **P6-5 刷新事件**：不增加额外的刷新事件；对已存在状态再次添加只刷新时长并保持首次加入顺序，不重发进入事件。
- [x] **P6-6 时序与重入**：进入事件在提交前发布、可取消并改写时长；tick 在扣减前发布；退出在移除后发布；账本按首次加入顺序；版本化推进保证本轮移除不重复到期、本轮刷新不扣减、本轮新增下一 tick 才开始 tick。
- [x] **P6-7 同步**：变更驱动的完整快照 + 客户端本地倒计时；主创补充：进入、退出/到期、清空等状态集合变化的 tick，在服务端 tick END 合并额外补发一次最终完整快照兜底；刷新由立即快照覆盖。协议版本升至 2，新增消息 id 1 `EntityStateSyncPacket`。
- [x] **P6-8 持久化**：写入宿主 `PersistentData` 的 `somatics_core:entity_states`（version 1），剩余时长在未 tick 时冻结；重载/重登/跨维度保留，死亡静默清空并移除记录、玩家重生不继承；未注册/重复/非法/损坏条目静默丢弃并重写干净数据。`LivingEntityStateMixin` 在 `readAdditionalSaveData` TAIL 恢复。
- [x] **P6-9 与其他子系统关系**：独立账本/持久化/同步，不自动绑定护盾、修正器、伤害管线或异常积蓄；使用方在状态事件中调用相应 API，本库不因状态退出自动清理同名来源护盾/修正器。
- [x] **落地与验证**：新增 `api.state`（定义/注册/事件/API）、`common.state`（`EntityStateStore`/`EntityStateNbt`/`EntityStateRuntime`/`EntityStateClientCache`）、`EntityStateSyncPacket`、`ClientEntityStateSync`、`LivingEntityStateMixin`，说明见 [entity_state_system.md](entity_state_system.md)。纯 JVM 自检总 1547 项通过（新增 entity states 89 + entity state store 105）；真实 Forge 服务端临时探针 220 项通过/0 失败（源文件已删除，结果日志 `%TEMP%\somatics_step6_probe.log`）。专用服务端未覆盖真实客户端网络/渲染，数据包与客户端倒计时由纯 JVM 自检覆盖。

### 第 7 步裁定与落地（2026-12-29，P7-1～P7-10）

- [x] **P7-1 胆怯计数归属**：胆怯（口水硬）的累计/衰减/阈值/抗性递增留第 8 步 `CombatCounterRegistry`；第 7 步只提供硬直施加接口与事件，达到阈值后由第 8 步/使用方调用；与荒野“伤口”系统处决动作的联动后续在使用方状态/计数器层编排。第 7 步完成判据不含胆怯阈值用例（移入第 8 步）。
- [x] **P7-2 弹刀硬直归属**：弹刀后攻击方反震硬直属于攻击动作，归 MotionValue；已写入 `MotionValue/docs/design.md`。本库不实现 `DeflectionRuleRegistry` / `DeflectionRule` / `staggerResult`，仅保留 `DeflectionSpec` 输入、DEFLECTION 阶段、`DamageDeflectedEvent`、`HitReceipt.deflected` 与 `markDeflected()` 供后续对接。
- [x] **P7-3 冲击类型注册**：采用可扩展注册表而非枚举——`ImpactTypeDefinition(priority, resistanceKey)` + `ImpactTypeRegistry`；内置 `physical`（priority 0）与 `roar`/`wind`/`tremor`（priority -1，各带专属抗性键）；`ImpactSpec` 增加 `kind`，旧三参构造缺省 `physical`；自定义类型由使用方注册后可直接用于特殊硬直。
- [x] **P7-4 霸体与硬直抗性**：`ImpactLevel.rank()` 对外 1..5；`super_armor_level` 基础 0、链结果夹到 0..5 并四舍五入，冲击等级不高于霸体时伤害照常、无硬直无击退、回执 `staggerLevel=null` + `stagger_resisted`；通用 `stagger_resistance` 与类型专属键分别对基础 0 求链后相加夹到 0..100；`finalTicks=floor(rawTicks*(1-R/100)+0.5)`、击退向量乘同一系数；正时长取整为 0 或 R=100 视为抗性抵消且击退归零；`rawTicks=0` 且击退非零为纯击退（无硬直记录、`staggerLevel=null`、flags `knockback_only`）。硬直键复用现有防御修正器账本，`StaggerCalculator` 纯 Java 解释。
- [x] **P7-5 硬直记录、优先级与 API**：独立 `StaggerStore/StaggerRuntime`，不注册为具体实体状态；每目标可同时存在多条硬直，优先级先比注册类型 `priority` 再比 `ImpactLevel.rank()`，高优先在前、同级最近施加在前。新条目先移除同 `(typeId, sourceId)` 旧条目，再移除所有不高于新条目的条目，严格更高的条目保留；所有条目独立倒计时，高条目到期后次级条目自动接管。`StaggerApi.getActive/getDominant/isStaggered/clear/clearBySource`，客户端只读。
- [x] **P7-6 执行边界**：`knockback` 为一次叠加到当前 `deltaMovement` 的冲量，仅提交一次，之后交原版物理；`LivingEntityStaggerMixin` 使 `isImmobile` 为 true（跳过生物 AI 控制、清零移动意图同时保留速度/重力），`MobStaggerMixin` 阻止硬直生物 `doHurtTarget`，Forge 事件取消硬直玩家的 `AttackEntityEvent` 与 `LivingEntityUseItemEvent.Start`。自定义动作、玩家移动、派生与动画表现由 MotionValue 查询 `StaggerApi`/监听事件处理。
- [x] **P7-7 连续受击与特殊硬直**：新冲击先过霸体/抗性；被挡下或完全抵消不改动现有记录；有效新冲击按 P7-5 优先级清除同级/更低级硬直（如物理冲击清除低优先级眩晕）并写入新记录；高于新条目的条目保留并与新条目共存。纯硬直无冲击（零击退、正时长）照常提交；优先级足够即取代旧硬直直接成为主导，低于现有条目时作为次级共存。原 P7-7“同级仅更长才刷新/低等级忽略”的简单覆盖规则被本条替代。
- [x] **P7-8 受身与起身无敌帧**：本步不内置恢复期/无敌帧字段或时间轴；使用方以通用实体状态与 `DamageReceiveEvent`/STAGGER 处理器编排起身无敌与受身，MotionValue 主动受身通过 API 缩短/清除硬直。设计稿相应职责已改为本库提供接口、使用方编排。
- [x] **P7-9 事件与扩展点**：`DamageStaggerEvent` 保持通知型不可取消，实际提交后发布；管线命中携带 `ResolutionContext` 与原 `DamagePacket`，`applyImpact` 携带目标/冲击/计算结果（context/packet 为 null）。STAGGER 核心写入 `pendingStagger`，外部处理器（优先级 >=0）可通过 `setStaggerLevel/setStaggerTicks/setStaggerKnockback` 受控改写，`setStaggerLevel(null)` 取消全部硬直与击退；被改写的解析 `overridden=true` 不再标 `stagger_resisted`。致死命中跳过提交与 `DamageStaggerEvent`，回执 `staggerLevel=null`。新增 flags：`stagger_resisted`、`knockback_only`。
- [x] **P7-10 同步与生命周期**：瞬时内存、不持久化；`SomaticsNetwork` 协议 v3 消息 id 2 `StaggerSyncPacket`（完整有序状态列表，最多 256 条）；加入/刷新/清除/到期立即同步，追踪开始/登录/重生补发空或当前快照，客户端本地倒计时，死亡/离开世界/停服静默清理。探针覆盖服务端提交与过期路径，真实客户端网络/渲染未实机验证。
- [x] **落地与验证**：新增 `api.stagger`（ImpactTypeDefinition/ImpactTypeRegistry/StaggerState/StaggerResolution/StaggerCalculator/StaggerApi）、`common.stagger`（StaggerStore/StaggerRuntime/StaggerClientCache）、`StaggerSyncPacket`、`ClientStaggerSync`、`LivingEntityStaggerMixin`、`MobStaggerMixin`；修改 `ImpactSpec`、`ImpactLevel`、`ResolutionContext`、`DamageResolutionPipeline`、`DamageResolver`、`DamageStaggerEvent`、`DamageResultFlags`、`ModifierKeys`、`SomaticsNetwork` 与注释。详见 [stagger_system.md](stagger_system.md)。纯 JVM 自检总数 1731（新增 stagger 125 + stagger store 59）；真实 Forge 服务端临时探针 102 项通过/0 失败（源文件已删除，日志 `%TEMP%\somatics_step7_probe.log`）。

### 第 8 步裁定与落地（2026-12-29，P8-1～P8-16 全部按推荐执行 + 主创补充）

- [x] **P8-1 范围**：通用计数器 + 最小 `PartRule` 部位准入 + 阈值/抗性/衰减/事件同步持久化；不包含具体异常状态效果、战斗阶段/捕获。
- [x] **P8-2 共用账本**：异常与通用计数器共用同一账本/定义，不预注册任何计数器 id、阈值或状态。
- [x] **P8-3 作用域**：支持 `ENTITY` 与 `PART`；部位级按逻辑 `partId` 聚合全部碰撞箱/共享部位状态，部位完全破坏或失活时清空该部位计数器。
- [x] **P8-4 数值**：当前值/阈值/衰减用 `float`，夹在 `[0,maxValue]`，阈值升序并拒绝重复；不使用记录类。
- [x] **P8-5 注册**：不内置标准异常/气绝等具体计数器或数值，全部由使用方注册。
- [x] **P8-6 贡献语义**：`PACKET_CONTRIBUTION` 取包内贡献，`BASE_DAMAGE` 汇总原始通道，`ACCEPTED_DAMAGE` 取最终伤害，`EFFECTIVE_DAMAGE` 取实际生命损失，`FIXED` 固定值；每目标每命中汇总一次，护盾不传导，致死命中跳过。
- [x] **P8-7 多阈值**：每次增量只触发最低的已达成阈值；`resetOnTrigger=true` 回到初始值并丢弃溢出，`false` 保留已达值；同击不同计数器各自最多一次。
- [x] **P8-8 抗性递增**：每被接受的触发层数 +1，受 `maxResistanceLayers` 限制；有效阈值 = `rule.value + resistanceStep × 层数` 并过修正器链；默认抗性不自然衰减，只由死亡/重置/清除处理。
- [x] **P8-9 衰减**：增益重置延迟；tick END 先递减延迟，到 0 后每 tick 扣 `decayPerTick` 至 0；状态存在不暂停，卸载/离线冻结并继续剩余延迟。
- [x] **P8-10 顺序与冲突**：定义 `priority` 决定多计数器处理顺序，规则携带 `priority`/`controlGroup` 元数据；不硬编码具体状态 id，异种控制由使用方判断，受阻保留已达值/层数并在下一次积累重试，不自动每 tick 重试。
- [x] **P8-11/P8-12 事件与不直写状态**：主创补充——异常并非严格实体状态而是保留当前状态的硬直（眠可直接进入睡眠状态）；阈值达到先发不可取消 `AccumulationThresholdEvent`，再发可取消 `AilmentTriggeredEvent`；核心不调用 `EntityStateApi`/硬直 API，由使用方监听事件施加硬直/状态；取消异常事件表示受阻。事件扩展触发规则、有效阈值、抗性层数、目标/上下文/来源，旧构造与 `getStateId()` 兼容保留。
- [x] **P8-13 PartRule**：最小白名单规则，可按实体类型、逻辑 `partId`、部位标签与实时条件约束；对声明规则的计数器默认拒绝，无规则默认允许；条件不满足不增益也不重置衰减延迟。
- [x] **P8-14 修正器**：`ModifierKeys.counterThresholdKey(counterId)` 修正最终阈值，`counterResistanceKey(counterId)` 修正单层抗性步长，均走现有修正器链实时求值。
- [x] **P8-15 同步与持久化**：服务端权威完整快照，协议 v4 消息 id 3；增加/设置/重置/清除/触发/衰减到零立即同步，客户端按定义本地推算衰减，服务端每 20 tick 校准；`somatics_core:combat_counters` v1 写入宿主 PersistentData，读档过滤未注册/非法/重复条目；死亡/移除清理，卸载冻结。
- [x] **P8-16 API**：沿用 `CombatCounterRegistry/Api`、`CombatCounterDefinition`、`ThresholdRule`；`applyAccumulation` 增加带 `partId` 重载，旧签名保留；查询含单值/状态/全部快照/有效阈值/抗性层数/衰减延迟/是否正在衰减；重置区分当前值、抗性层数、全部清除；客户端写操作抛 `IllegalStateException`。
- [x] **落地与验证**：新增 `api.counter` 13 类、`common.counter` 5 类、`CombatCounterSyncPacket`、`ClientCombatCounterSync`、`LivingEntityCounterMixin`；修改管线/事件/回执/上下文/修正器键/网络/Mixin 配置；说明见 [combat_counter_system.md](combat_counter_system.md)。`registryCheck` 总数 1841（新增 counters 67 + store 43）；真实 Forge 服务端临时探针 31 项通过/0 失败（源文件与编译产物已删除，日志 `%TEMP%\somatics_step8_probe_server.log`）。真实客户端网络/本地显示未实机验证。

### 第 9 步裁定与落地（2026-12-29，P9-1～P9-16 全部按推荐执行）

- [x] **P9-1 范围**：核心闭环 + 残肢生成 + 遗体与 `CarveApi` + 客户端只读接口；`CaptureApi` 不进入本步，留独立事项。
- [x] **P9-2/P9-3 PartBreakRule**：按 `EntityType+partId+stageIndex` 精确匹配，不支持继承/通配，重复键拒绝；规则只控制部位耐久，不改写总血/硬直/护盾/计数器；支持伤害类型标签与 `attackTraits` 过滤（空不限），耐久总伤害乘倍率保留浮点，免疫/未解锁仅令耐久为 0；条件只读实时求值，异常日志并视为未解锁；本步不接入独立破坏积蓄计数器。
- [x] **P9-4/P9-15 只读接口**：新增不可变 `PartBreakProgress` 与 `PartBreakApi.getProgress`，通过现有 `PartQueryApi` 读同步快照；客户端修正器/护盾/阶段均提供只读缓存查询。
- [x] **P9-5/P9-8 破坏奖励与事件顺序**：按 `(类型,部位,阶段)` 登记奖励并拒绝重复，`append` 追加；支持固定物品与战利品表、偏移；成功破坏且未被 `PartBreakEvent` 取消时发放一次，宿主同击死亡仍按上下文快照发放；`PartBreakRewardEvent` 在奖励/残肢后发布，不可取消，字段扩展并保留旧构造；奖励物品按锚点生成 `ItemEntity`，战利品表走服务端 `LootParams`。
- [x] **P9-6 残肢**：仅 SEVER 且声明 `severedEntity` 时生成一次，位置为命中碰撞箱中心，继承宿主朝向与当前速度，不继承状态/旧阶段，失败只记日志；宿主同击死亡仍生成。
- [x] **P9-7/P9-8 遗体与剥取**：`CorpseRegistry` 注册 `CorpseSpawner`；死亡先排队，`PART_BREAK` 后 flush，非管线死亡由 tick END 兜底；遗体不转移部位数据，仅写来源与剥取次数；`CarveRegistry` 基础次数/奖励与玩家技能修正回调，右键服务端主手 4 tick 冷却，耗尽移除。
- [x] **P9-9 生命阈值**：`HealthThresholdRule.ratio/absolute` 与 `HealthThresholdRegistry` 按实体类型登记并拒绝重复；受击管线生命提交后仅从高到低实际向下跨越时发布通知型 `HealthThresholdEvent`，扩展规则/前后生命/阈值，旧构造保留；仅管线生命变化触发。
- [x] **P9-10～P9-12 战斗阶段**：`CombatPhaseRegistry` 按实体类型登记并 priority 降序，单主阶段互斥，无匹配无阶段；当前阶段 exitCondition 为 false 时保持；tick END/受击管线后/直接积蓄后/显式 refresh 求值读档静默恢复；`setPhase` 手动切换；`CombatPhaseChangedEvent` 不可取消通知；阶段修改器写既有防御/受伤账本，内部 source 退出移除；`EnrageApi` 为 `somatics_core:enraged` 薄封装；阶段 id 持久化并同步追踪客户端。
- [x] **P9-13/P9-14 同步持久化**：修正器版本化标签 `somatics_core:modifiers` 保存两类修正器及剩余时长，死亡/移除清理、未加载冻结，追踪/登录/重生补发；新增 `ShieldTemplate`/`ShieldTemplateRegistry` 模板注册与 `addShield(target, templateId, sourceId[,durationTicks])`，`ShieldNbt` 仅存模板 id/来源/剩余时长/耐久，旧来源规格入口保留但不持久化；协议 v5 消息 4/5/6 分别同步修正器/护盾/阶段，客户端本地倒计时并只读缓存。
- [x] **P9-16 CaptureApi**：不进入本步，继续作为独立 P2 事项。
- [x] **落地与验证**：新增说明见 [stage_rules_and_post_break.md](stage_rules_and_post_break.md)；`registryCheck` 1922 项通过（新增 part break 25、combat phases 9、health thresholds 9、modifier persistence 14、shield persistence 24）；真实 Forge 服务端临时探针 19 项通过/0 失败（源文件与编译产物已删除，日志 `%TEMP%\somatics-step9-probe.log`）。真实客户端网络/表现未实机验证。

### 开发验证用测试内容：末影龙八部位（2026-12-29，不属于正式设计）

- 在 `top.matcha.somatics.test` 测试分包中登记原版末影龙 8 个逻辑部位（head/neck/body/leg_left/leg_right/wing_left/wing_right/tail，共 10 个碰撞箱）：仅斩击肉质 75/30/55/25/25/35/35/20；头部两阶段 35×2、身体 50×1、双翼共享 30×1、其余不可破坏；无阶段肉质覆盖、不生成残肢/断尾。
- 破坏时经 `PartBrokenEvent` 向 64 格内玩家播报；测试 DataGen 生成 `motion_value:slash` 标签包含 `player_attack/mob_attack/mob_attack_no_aggro`。
- 测试兼容 Mixin 全部位于 `top.matcha.somatics.test.mixin` 与 `somatics_core.test.mixins.json`（末影龙 ID 块/getParts/已结算伤害入口/原版部件受击路由；双翼共享 `PartState`），主库正式 Mixin 配置未新增测试项；后续整体移除并迁移到应用层。
- 说明与验证见 [test_ender_dragon.md](test_ender_dragon.md)；临时运行期探针 111 项通过/0 失败后已删除，`registryCheck` 保持 1731 项全绿。

## 待处理

已完成（见 [registration_layer.md](registration_layer.md)、[runtime_parts_and_attack_dedup.md](runtime_parts_and_attack_dedup.md) 与 [damage_resolution_pipeline.md](damage_resolution_pipeline.md)）：部位/玩家状态值注册层；mixin 接管 `isMultipartEntity`/`getParts`；部位实体与运行期状态；部位 `hurt`/去重/破坏前后事件；快照同步；PersistentData 持久化；`PartQueryApi`；`PartStateApi`；伤害通道注册（8 内置通道 + 自定义）、受击 DTO 校验、肉质 0..100、阶段肉质覆盖与 `HitzoneApi`（2026-12-28，原开发顺序第 1 步；`registryCheck` 共 370 项通过）；防御/耐性属性注册（`somatics_core:defense` 与五种 `*_resistance`，原版 `RangedAttribute` + Forge `EntityAttributeModificationEvent`）、`DefenseModifierApi`/`DamageTakenModifierApi` 修正器链（优先级、四操作、注册顺序、到期）与纯 Java `DamageCalculator`（HITZONE/DEFENSE/ELEMENT_RESISTANCE/DAMAGE_MODIFIER/FINAL_DAMAGE，固定/百分比/标志/取整）（2026-12-28，原开发顺序第 2 步；当时 `registryCheck` 共 730 项通过，旧逐通道护盾吸收钩子已在第 3 步移除）；护盾子系统（2026-12-28 主创裁定重构为两类：`IMMUNITY` 免伤屏障——整击无效/无冲击/无异常积蓄，原投射物弹开并入并用 `ProjectileDisposition` KILL/DROP 处置；`DURABILITY` 耐久护盾部位——独立碰撞箱与耐久池，命中只扣护盾耐久、不扣本体血量/部位耐久，归零打碎移除；单目标最多一层；`ShieldFilter`、`ShieldPositioner`、`ShieldResolver`、`DamageShieldApi`、单层 `ShieldStore/ShieldRuntime`；`DamagePacket` 增加 `attackForm`/`attackTraits`）（2026-12-28，原开发顺序第 3 步；`registryCheck` 共 958 项通过）；第 3 步裁定落地与第 4 步管线框架：耐久护盾自身肉质表 + 按标准流程计算护盾受击（`ShieldResolver.calculateDurabilityDamage`）、护盾事件（`ShieldCreatedEvent`/`ShieldHitEvent`/`ShieldBrokenEvent`/`ShieldExpiredEvent`/`ShieldRicochetEvent`）、14 阶段 `DamageResolutionPipeline`、`ResolutionContext`/`ResolutionChannel`、`DamagePipelineRequest`/`DamageResolver`（纯 Java + 运行期适配入口、`resolveShieldHit`/`previewShieldHit`）、`DamageDedupeTable`、`HitReceipt`/`ChannelReceipt`、`Damage*` 事件集、`DamagePipelineRuntime`；运行期耐久护盾命中会提交护盾耐久, 本体部位/生命/冲击/积蓄/世界提交仍为占位（2026-12-28，原开发顺序第 4 步；`registryCheck` 共 1275 项通过）；**原第 5 步（2026-12-28 已完成）**：接入现有部位与总血运行期——`PartAttachment.hurt` 改为构建单通道包调用 `DamageResolver.resolve`，旧直算路径与 `settledHits` 移除；`commitDamage` 在 `DURABILITY_HEALTH` 提交阶段耐久/破坏事件/同步持久化，并为破坏事件选择原版或内部伤害源；`DamageHealthApplier` 用数据注册的内部伤害类型 `somatics_core:settled_damage` 调原版 `LivingEntity.hurt` 记录实际掉血；`VanillaDamageAdapter`/`VanillaProjectileAdapter`、`LivingEntityPartsMixin` hurt 注入与 `AbstractArrowMixin` 实现原版来源映射（新增第 9 内置通道 `somatics_core:generic_physical`）、AOE 最近部位、免疫盾拦截与耐久盾 AABB 扫掠、箭矢 KILL/DROP；死亡时静默清空部位/护盾/修正器；管线与数值内核增加物理/属性倍率缓存与无分配修正器快速路径。`registryCheck` 共 1353 项通过（新增 damage fast path 38、vanilla damage adapter 36、damage channels +4）；真实 Forge 服务端临时探针 97 项全部通过后已删除。运行期冲击/积蓄/部位破坏后处理仍为占位。

**原第 6 步（2026-12-29 已完成）**：通用实体状态系统——注册定义/注册表、内存账本、三类事件与取消/时长改写、版本化 tick 计时、API（add/remove/clear/has/getRemainingTicks/getActiveStates）、宿主 PersistentData 持久化与 `LivingEntityStateMixin` 读档恢复、死亡/离开/加入/停服生命周期、完整快照同步与客户端本地倒计时（协议 v2 消息 id 1，状态集合变化 tick END 额外兜底快照）。自检总 1547 项全绿（新增 entity states 89、entity state store 105），真实 Forge 服务端临时探针 220 项通过/0 失败（源文件已删除，结果 `%TEMP%\somatics_step6_probe.log`）；仍未在真实客户端验证网络/渲染。详见 [entity_state_system.md](entity_state_system.md)。

剩余实现事项按 [damage_resolution_pipeline.md](damage_resolution_pipeline.md) 第八节的库内开发顺序推进（仅本库，原第 1–8 步已完成，以下从原第 9 步起）：
1. 部位破坏阶段规则/后处理、战斗阶段修正；护盾/修正器同步持久化；
2. 收尾验证与文档同步。
尚未实现的其它事项：具体怪物状态与光环效果（由 MotionValue/使用方基于已实现的通用状态系统编排）、玩家状态值运行期 API（修正器/事件/同步/持久化）、残肢生成（待第 7 条细节裁定）、遗体与剥取、捕获 API（可在计数器与状态系统之后作为独立事项）。护盾耐久同步与持久化随原第 9 步完成。弹刀判定输入/受击侧规则与攻击方反震由 MotionValue 设计承载（见其 design.md），本库仅保留接口。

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
- [x] **S5 弹开表现**: 箭矢被弹开的实际表现是未击中，并且之后不会再命中任何实体；处置方式为 `ProjectileDisposition.KILL`（直接移除）或 `DROP`（坠落），不再提供反弹/反射伤害/速度倍率。本库判定并给出处置，实际实体操作由投射物执行层完成：第 5 步已内置原版 `AbstractArrow` 适配器（KILL 直接丢弃；DROP 生成可拾取掉落物后丢弃，见 P5-7），MotionValue 投射物由 MotionValue 依据回执执行。
- [x] **S6 单层与生命周期**: 同一目标再次 `addShield` 抛 `IllegalStateException`；由调用方在状态切换时 `removeShield`/`clearShield` 后添加新状态护盾；耐久归零立即移除；时长语义与修正器一致（负数永久, 0 与 1 当前 tick 末移除, N 生效 N tick）；服务端 tick END 到期, 离开世界/停服清理。
- [x] **S7 输入扩展**: `DamagePacket` 已增加 `attackForm`（MELEE/PROJECTILE/AREA/OTHER/UNSPECIFIED）与 `attackTraits`（不可变 `ResourceLocation` 集合），旧 8 参构造与旧 `of` 保留并缺省 UNSPECIFIED/空集；全通道带 `IGNORE_SHIELD` 的命中透传护盾（`ShieldResolver.passesThroughShield`），混合标志时免伤屏障仍按整击判定。
