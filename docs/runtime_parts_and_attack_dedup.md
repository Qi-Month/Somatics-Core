# 部位运行期补全与移动判定格挡去重论证

> 日期：2026-12-27。范围：本轮完成 Somatics-Core 的怪物部位实体与运行期状态（核心运行期闭环）；MotionValue 只做可行性与落点论证，不改其代码。前一轮的注册层见 [registration_layer.md](registration_layer.md)，设计基线见 [design.md](design.md) 与 [open_issues.md](open_issues.md)。

## 一、本轮裁定

| 议题 | 采用口径 |
| --- | --- |
| 运行期范围 | 核心运行期闭环：BodyPartEntity、宿主 LivingEntity mixin、每 tick 位置回调刷新、阶段/耐久/破坏/失活状态、受击入口、PartBreakEvent/PartBrokenEvent、SimpleChannel 同步、PersistentData 持久化、死亡清理。不含 PartStateApi 手动控制、遗体实体、完整受击管线（防御/耐性/硬直/回执/异常积蓄）。 |
| 受击入口 | 按 DamageSource 的 DamageType 标签取肉质，`actual = raw × 肉质 / 100`；扣当前阶段耐久并在归零时走阶段事件；同一次命中调用一次 `host.hurt(source, actual)` 走原版总血流程（原版无敌帧/减伤仍生效）。同 tick 同 DamageSource 实例同部位只结算一次，宿主 tick 末清空去重表。 |
| 破坏瞬间事件取消语义 | `PartBreakEvent` 可取消、带 `setRemainingDurability(float)`。取消时：阶段不推进、不发 `PartBrokenEvent`；监听者调用过 setter 则耐久为设定值（夹到 0..该阶段满值），未调用则保持命中前值。未取消时忽略 setter，进入下一阶段/完全破坏。宿主总血照扣一次。 |
| 死亡清理 | 宿主死亡即清除全部部位运行期数据与 PersistentData 中本库条目（恢复默认），全部碰撞箱失活、缩为 0、不刷新位置并同步清空。不生成遗体实体（open issue 9 未裁定）。宿主从世界移除时由实体实例自然释放附挂对象。 |
| 客户端读取接口 | 通用只读查询 API `PartQueryApi`，客户端与服务端共用；客户端读取本库同步快照，`BodyPartEntity` 同时提供只读 getter。 |
| 格挡后去重语义 | 已确认：同一攻击段实例内，玩家实体一旦命中且成功格挡即进入本段已格挡集合；本段剩余判定窗口内无论碰撞箱如何移动、玩家如何进出位置都不再对其做命中/格挡判定；只有进入下一段攻击（新判定段实例）才使用新集合。不同攻击者、不同段互不影响。 |

## 二、运行期架构总览

| 包 / 类 | 职责 |
| --- | --- |
| `api.parts.PartQueryApi` | 服务端/客户端通用只读查询：`getState(host, partId)`、`getAllStates(host)`、`getParts(host)`、`getParts(host, partId)`。 |
| `api.parts.PartSnapshot` | 不可变状态快照：partId、stageIndex、stageCount、durability、stageMaxDurability、durabilityPercent(0..1)、broken、severed、enabled、pickable、boxCount、tags。 |
| `api.parts.PartBreakEvent` | 阶段耐久即将归零时在服务端触发的可取消事件（Forge `@Cancelable`）。携带 part、stage、remainingDurability、boxIndex、damageSource 与 setter。 |
| `api.parts.PartBrokenEvent` | 一个阶段未被取消地完成、状态已推进后触发的不可取消事件；携带 fullyBroken、severed。 |
| `common.parts.PartState` | 纯 Java 状态机：阶段下标、当前阶段耐久、broken/severed、enabled/pickable；可离线自检。 |
| `common.parts.BodyPartEntity` | 继承 Forge `PartEntity<LivingEntity>` 的碰撞箱实体；一个实例对应一个部位的一个碰撞箱，共享所属部位的 `PartState`。 |
| `common.parts.PartAttachment` | 每个宿主实例一份：部位定义槽位、状态机、碰撞箱数组、碰撞箱本 tick 启用表、去重表、位置刷新、受击结算、持久化、快照应用。 |
| `common.parts.PartHost` / `PartAttachments` | 内部挂载接口与访问工具；由 mixin 实现/读取。 |
| `common.parts.PartEvents` | Forge 总线监听：玩家开始追踪宿主时发送快照；服务端宿主死亡时清理。 |
| `mixin.EntityCounterAccess` | Entity 的 `ENTITY_COUNTER` 静态访问器与 `id` 字段写访问器（用于预留实体 ID 块）。 |
| `mixin.EntityPartsMixin` | 在 `Entity.<init>` TAIL 为注册了部位的 LivingEntity 预留连续 ID 块；在 `setId` TAIL 同步部位 ID。 |
| `mixin.LivingEntityPartsMixin` | 挂载 `PartAttachment`；覆写 `isMultipartEntity()` / `getParts()`；在 `LivingEntity.tick` TAIL 刷新位置并清空去重表。 |
| `common.network.SomaticsNetwork` / `PartSyncPacket` | 本库唯一 SimpleChannel 与完整状态快照包。 |
| `client.ClientPartSync` | 客户端接收快照并应用；实体尚未到达时暂存，客户端 tick 结束重试；退出登录清空暂存。 |

模组入口 [SomaticsCore.java](../src/main/java/top/matcha/somatics/SomaticsCore.java) 在构造阶段注册网络消息、Forge 总线监听与客户端接收器。

## 三、宿主接入与实体 ID

1. **ID 块预留**：`EntityPartsMixin` 在 `Entity.<init>` 的 TAIL 判断 `this instanceof LivingEntity` 且该 EntityType 的 `BodyPartRegistry.totalBoxCount(type) > 0`，通过 `EntityCounterAccess` 取得 `ENTITY_COUNTER`，以 `getAndAdd(boxes + 1) + 1` 取出块首作为宿主 id，并通过 `@Accessor("id")` 直接写字段（不触发虚方法 `setId`，避免子类构造未完成时被覆写）。
2. **部位 id 公式**：`partId = hostId + 1 + flatIndex`，flatIndex 为按注册顺序展开全部部位碰撞箱后的下标（0..boxes-1）。`EntityPartsMixin` 在 `Entity.setId` TAIL 调用 `PartHost.somatics$onHostIdChanged` → `PartAttachment.refreshEntityIds`，保证客户端同步宿主 id 后部位 id 同步更新。
3. **多部位接口**：`LivingEntityPartsMixin` 实现 Forge 默认接口的等价方法：
   - `isMultipartEntity()`：该 EntityType 有注册部位（或已创建附挂）时为 true；
   - `getParts()`：首次调用时按注册定义创建附挂对象并缓存 `PartEntity<?>[]`（长度 = boxCount 总和），之后恒返回同一数组。
4. **Forge 部位表**：按映射后的 Forge 47.4.20 源码与运行期探针复核：`ServerLevel.getEntity(int)` **只查实体表**；按 id 取部位应使用 `ServerLevel.getEntityOrPart(int)`（先实体表后部位表），`getPartEntities()` 返回全部部位。部位表在 `onTrackingStart` 写入、`onTrackingEnd` 移除（本库已在 [forge_multipart.md](forge_multipart.md) 更正该条）。
5. **tick 挂点**：`LivingEntity.tick` TAIL 调用 `PartAttachment.tick()`：宿主存活且未移除时刷新全部部位位置，然后清空本 tick 受击去重表；宿主不存活或已移除时仅收缩失活碰撞箱并清空去重表。

## 四、部位实体与位置刷新

- `BodyPartEntity extends PartEntity<LivingEntity>`，从宿主构造；字段为 definition、slotIndex、boxIndex、flatIndex、size。
- `isPickable()` 由运行期判定：附挂存在、宿主存活未移除、状态 enabled/pickable、未 severed、且该碰撞箱本 tick 有效（`boxActive`）。
- `hurt(DamageSource, float)` 委托 `PartAttachment.hurt`；`shouldBeSaved()` 返回 false；`is(Entity)` 把宿主视为等价实体；`getPartTags()` 返回定义标签（注意 `Entity` 已有 `getTags(): Set<String>`，故不重名）。
- 位置刷新：每 tick 客户端与服务端各自以 `partialTick = 1.0F` 调用每个部位定义的 `PartPositioner.resolve(host, partialTick)` **一次**（同部位多个碰撞箱共用一次调用）。返回数组长度必须等于该部位 boxCount；逐箱检查 AABB 各坐标有限且三轴尺寸均 > 0。
  - 有效碰撞箱：写入 `applyBox(aabb)`：旧位置记录到 xo/yo/zo，位置设为 (中心 x, minY, 中心 z)，尺寸设为宽高，最终包围盒精确写为返回的 AABB，`boxActive = true`。
  - 本 tick 不可用（null、非有限或零/负体积）：该箱 `boxActive = false`，若此前有效则收缩为零尺寸并停在宿主当前位置，之后不再重复刷新。
  - 回调抛 `RuntimeException`、返回 null 或长度不符：记一次错误日志（同一部位恢复有效前不刷屏），该部位全部碰撞箱停用。
  - `enabled = false` 或部位 severed、宿主死亡/移除：对应碰撞箱全部停用，不再调用位置回调（失活部位不再刷新位置）。
- 折断行为：`BreakBehavior.BREAK` 完全破坏后碰撞箱仍有效、仍可命中并仅扣总血；`BreakBehavior.SEVER` 进入完全破坏时立即调用 `deactivateSlot` 停用该部位全部碰撞箱，isPickable 为 false，后续不再定位。
- 多碰撞箱：同一定义的 boxCount 个 `BodyPartEntity` 共享同一 `PartState`（耐久、阶段、broken/severed 按部位共享）；每个箱有独立 boxIndex 与 flatIndex。
- 位置刷新时机：在宿主 tick 末尾；若攻击方的命中检测在受击方 tick 之前执行，可能读到上一 tick 的碰撞箱位置。MotionValue 侧建议在服务端 tick 末（所有实体 tick 之后）做攻击判定，或采用扫掠体积容忍一 tick 误差。

## 五、状态机与阶段

`PartState` 字段：stageIndex（完全破坏/失活时等于 stageCount）、durability、broken、severed、enabled、pickable（后两者目前默认 true，由 reset 恢复；手动控制 API 本轮不做）。

| 情形 | 结果 |
| --- | --- |
| 初始 / reset | 无阶段：stageIndex=0、durability=0、broken=false、severed=false、enabled=true、pickable=true；有阶段：stageIndex=0、durability=首阶段满耐久。 |
| 无阶段（不可破坏） | `canTakeStageDamage()` 恒 false、无当前阶段、`completeCurrentStage()` 返回 null、耐久百分比为 1。 |
| 命中后当前阶段耐久仍 > 0 | 仅写入夹到 [0, 当前阶段满值] 的剩余耐久。 |
| 当前阶段耐久将 ≤ 0 且 Pre 事件被取消 | 不推进；按第一节的 setter 语义保留值并保存同步。 |
| 当前阶段耐久 ≤ 0 且未取消，当前阶段非末段且行为为 BREAK | stageIndex+1，durability 重置为新阶段满值；发 PartBrokenEvent（fullyBroken=false，severed=false）。 |
| 当前阶段为最后一个阶段（BREAK） | broken=true、severed=false、stageIndex=stageCount、durability=0；发 PartBrokenEvent（fullyBroken=true）。后续命中不再有阶段事件与耐久扣除。 |
| 当前阶段行为为 SEVER（任意位置） | broken=true、severed=true、stageIndex=stageCount、durability=0；立即停用该部位全部碰撞箱；发 PartBrokenEvent（fullyBroken=true，severed=true）。SEVER 之后声明的阶段视为不可达。 |
| 耐久百分比 | 当前阶段 durability / 该阶段满值，夹到 0..1；完全破坏或失活为 0；不可破坏为 1。 |
| 反序列化规范化 | stage 夹到 0..stageCount；stage==stageCount 时 broken=true、耐久 0、severed 仅在定义中存在 SEVER 阶段时保留；stage<stageCount 时 broken=false、severed=false、耐久有限时夹到该阶段满值，NaN/无穷回退到满值；无阶段定义忽略存档值回到初始。 |

## 六、受击入口与破坏事件流程

`BodyPartEntity.hurt(source, amount)` 的当前实现（服务端；客户端返回 false）：

1. 前置校验：source 非 null、amount 有限且 > 0、宿主存活未移除、碰撞箱属于本宿主、`isBoxPickable` 为 true。失败返回 false。
2. 去重：`IdentityHashMap<DamageSource, Set<ResourceLocation>>`，键为 DamageSource 实例身份（`==`），值为本 tick 已结算的部位 id 集合（同一部位的任一碰撞箱共用 id）。已存在则返回 false；否则先登记再结算。宿主 tick TAIL 清空整张表。去重发生在任何状态变更之前。
3. 肉质：取 `source.typeHolder().tags()` 的标签 id 集合；按部位定义 `hitzones` 的插入顺序找第一个命中的键，取其 1..100 的值；未配置、无标签或未匹配到任何配置键时使用默认 100。伤害类型以原版 DamageType 的标签标识，使用方扩展标签不会在注册期校验存在性。
4. 数值：`actual = min((double) amount × 肉质 / 100, Float.MAX_VALUE)`，转为 float。
5. 阶段耐久与事件（若当前可扣耐久）：
   - `previous = state.durability()`，`after = previous - actual`；
   - `after > 0` 且有限：写入 after，保存 PersistentData 并向追踪客户端广播快照；
   - 否则先把当前阶段耐久写为 0，构造 `PartBreakEvent(hitBox, stage, 0, boxIndex, source)` 并用 `MinecraftForge.EVENT_BUS.post` 在服务端触发；
   - 事件被取消：若监听者调用过 setter，状态保留 setter 写入值（setter 直接写入状态并夹到 0..stage.durability）；否则恢复为 previous；不推进阶段、不发 Post 事件；保存同步；
   - 事件未取消：`state.completeCurrentStage()` 推进/完全破坏/失活；构造并触发 `PartBrokenEvent(hitBox, stage, boxIndex, source, state.broken(), state.severed())`（不可取消）；若 severed 立即停用该部位全部碰撞箱；保存同步。
   - 当前部位不可破坏（无阶段）或已完全破坏：跳过阶段耐久与事件，但肉质换算与宿主扣血仍执行；已 severed 的碰撞箱因不可命中不会进入此路径。
6. 宿主总血：每次通过前置校验与去重的命中，无论阶段是否被扣减/完全破坏/事件是否取消，恰好调用一次 `host.hurt(source, actual)`。该调用走原版 LivingEntity 受击流程，原版无敌帧、护甲、抗性等照常生效；其返回值不作为否定部位结算的依据。若宿主因此死亡，`LivingDeathEvent` 监听执行死亡清理。
7. `BodyPartEntity.hurt` 对已结算命中返回 true；被去重、前置校验拒绝或已死亡返回 false。

顺序说明：当前实现先完成阶段耐久与部位事件，再调用一次 host.hurt；因此致命一击时部位事件先于 `LivingDeathEvent` 触发的死亡清理。

## 七、同步、持久化与死亡清理

### 网络同步

- 频道：SimpleChannel 名 `somatics_core:main`，协议版本 `"1"`；消息 id 0 = `PartSyncPacket`（`varInt entityId + NBT 状态快照`）。
- 同步数据仅包含各部位状态（id、stage、durability、severed），不包含碰撞箱位置；位置由两端各自调用位置回调计算。
- 触发时机：
  1. `PlayerEvent.StartTracking`：若被追踪实体是 LivingEntity 且服务端，向该 ServerPlayer 单发完整快照；
  2. 服务端每次 `PartAttachment.saveAndSync()`：向 `TRACKING_ENTITY_AND_SELF` 广播完整快照；
  3. 服务端死亡清理：重置后广播默认快照。
- 客户端处理：网络线程解码后 `enqueueWork` 回主线程，经 `DistExecutor.unsafeRunWhenOn(Dist.CLIENT, ...)` 调 `ClientPartSync.receive`；若 `ClientLevel.getEntity(entityId)` 暂时找不到实体，放入 PENDING，客户端 tick END 重试；退出登录清空。`ClientPartSync.apply` 取/建客户端附挂并调用 `applySnapshot`（只改状态，不写存档）。
- 快照应用/加载共用规范化逻辑：复位全部部位后按 id 匹配覆盖；未知 id 忽略；版本不为 1 则保持默认。

### 持久化

- 宿主 `getPersistentData()` 的键 `somatics_core:body_parts`；NBT 结构：

```text
CompoundTag {
  version: int = 1
  parts: List<CompoundTag> [
    { id: string(部位 ResourceLocation), stage: int, durability: float, severed: boolean }
  ]
}
```

- 服务端附挂对象创建时读取并规范化；每次耐久变化、阶段推进、取消破坏的耐久写回后写回；死亡时删除该键；客户端不读取也不写 PersistentData。
- 宿主实体卸载后重新加载时，由同一 NBT 恢复阶段、耐久、broken/severed；客户端重新接收快照。

### 死亡清理

`PartEvents.onLivingDeath`（仅服务端）→ `PartAttachment.clearForDeath()`：
1. 全部部位 state.reset() 恢复初始阶段与满耐久、broken/severed=false、enabled/pickable=true；
2. 清空去重表；
3. 从宿主 PersistentData 移除 `somatics_core:body_parts`；
4. 停用全部碰撞箱（已有效的收缩为零尺寸、不再刷新）；
5. 向追踪端广播默认状态快照。
不生成遗体实体（等待 open issue 9）。

### 客户端/只读查询

- `PartQueryApi.getState(host, partId)` 返回 `Optional<PartSnapshot>`；`getAllStates(host)` 返回不可变有序 Map；`getParts(host)` / `getParts(host, partId)` 返回不可变碰撞箱实体列表。附挂不存在时返回空。
- `BodyPartEntity` 提供 getPartId/getBoxIndex/getFlatIndex/getDefinition/getPartTags、getStageIndex/getRemainingDurability/getCurrentStageMaxDurability/getDurabilityPercent/isBroken/isSevered 等 getter。
- 服务端权威：客户端读取的是同步快照状态；碰撞箱位置由两端各自的位置回调计算，若两端回调结果不一致，目前不做客户端校正（open issue 11 仍待裁定）。

## 八、验证记录

| 验证 | 结果 |
| --- | --- |
| `gradlew --offline compileJava compileTestJava`（JDK 17.0.20） | BUILD SUCCESSFUL。Mixin APT 生成 refmap：EntityPartsMixin.setId→m_20234_，LivingEntityPartsMixin.tick→m_8119_，EntityCounterAccess.ENTITY_COUNTER→f_19843_、id→f_19848_。 |
| `gradlew --offline registryCheck` | BUILD SUCCESSFUL；81 项注册检查 + 31 项玩家状态值检查 + 59 项 PartState 运行期状态机检查 = 171 项通过。 |
| `gradlew --offline runGameTestServer` 启动验证 | 服务端成功启动并正常关闭；日志确认本模组被加载，三个 Mixin（EntityCounterAccess、EntityPartsMixin、LivingEntityPartsMixin）成功应用到 Entity / LivingEntity；本次未注册 GameTest，故 0 个测试运行。 |
| 临时运行期探针（真实 Forge 服务端 ServerStartedEvent，验证后已删除） | 通过：注册 Pig 部位后生成实体，`isMultipartEntity/getParts` 返回 2 个碰撞箱；部位 id = 宿主 id+1/+2；经 `getEntityOrPart` 与 `getPartEntities` 可取得；位置回调写入的包围盒与宽度正确；快照初始状态正确；首次命中扣耐久 3→1 并令宿主总血 10→8；同 DamageSource 实例同 tick 对同部位第二箱与再次调用被去重；手动 host.tick 后同源可再次命中并推进到第二阶段（耐久 2）、Post 事件计数 1；第二源命中触发 SEVER，Post 计数 2，阶段下标 2、broken/severed、碰撞箱零尺寸且 isPickable=false、not enabled；再 tick 不刷新失活箱；击杀宿主后状态重置、enabled/pickable=false、PersistentData 条目被清除、死亡宿主拒绝命中；第二只猪的 Pre 事件取消并 setRemainingDurability(1.5) 后阶段不推进、耐久为 1.5、宿主仍扣血一次。日志：`parts ids=161/162 hostId=160 posts=2 preCount=1`。 |

说明：
- 纯 JVM `registryCheck` 会出现 Forge 47.4.20 `NetworkHooks.init()` 在无模组加载环境下的 `ExceptionInInitializerError` 提示，属既有预期现象，引导已完成且自检通过。
- 本环境 ForgeGradle 插件在访问 maven.minecraftforge.net 时出现证书校验失败；仅运行任务时通过进程环境 `GRADLE_OPTS='-Dnet.minecraftforge.gradle.check.certs=false'` 绕过，未写入项目配置。
- 未验证或未实现：客户端真实网络收发/重连与渲染（无客户端运行）、玩家攻击格挡与 MotionValue 联动、存档重载后的实际恢复、真实 DamageType 标签肉质的运行时用例（只测了默认 100）、位置回调异常恢复、PartStateApi 手动控制、完整 DamageResolver 管线、遗体实体。

## 九、MotionValue 落点与可行性论证（移动碰撞箱 + 已格挡玩家去重）

### 结论

**可行，且该逻辑应归 MotionValue 的攻击碰撞/特殊判定子系统，不应加入 Somatics-Core。** 本轮按裁定不改 MotionValue 代码，只给出数据结构、生命周期与实现顺序。

### 归属论证

1. **信息边界**：Somatics-Core 是受击侧，只接收到达受击方的伤害包/部位 hurt，负责肉质、耐久、总血与部位事件。它看不到攻击方的招式段编号、判定窗口、命中检测扫描过程，也看不到“本次命中是否被格挡”的完整结果（格挡/防御体系按 2026-12-22 裁定归 MotionValue）。若把去重表放到 Somatics-Core，会出现“被格挡的命中是否还调用部位 hurt”取决于 MotionValue 实现；一旦格挡成功不产生伤害包，本库根本拿不到事件，去重不可能正确。
2. **职责一致性**：MotionValue 设计已经承担“玩家与怪物的攻击行为、攻击碰撞与命中判定”，并规定“同一段对同一目标只命中一次”与“命中检测由本库完成”。把“已格挡玩家在当前段内不再判定”作为攻击命中去重的一类结果，与既有职责一致。
3. **移动碰撞箱是攻击侧数据**：攻击者的判定碰撞箱或部位随动画移动属于攻击过程逻辑；受击方部位碰撞箱由 Somatics-Core 提供位置（本库运行期已按每 tick 位置回调更新）。攻击侧过滤必须绑定攻击段的身份，而不是绑定空间位置或受击方状态。
4. **不污染受击侧数据**：成功格挡不造成伤害，不应在受击侧产生耐久/总血/受击状态副作用；放入攻击侧可以在命中检测阶段直接跳过目标，零副作用且后患最少。

### 建议的数据模型与算法

- **段实例身份**：`AttackSegmentInstance`（或等价句柄）由“攻击者 + 招式/动作实例 + 判定段序号（或严格递增的 segmentToken）”唯一标识。每次开始一段新的攻击判定时创建新句柄；同一段内即使有多个判定碰撞箱、多个判定窗口时段、多次 tick 扫描/扫掠，都共享同一个句柄。
- **段运行期状态**（挂在攻击招式实例/动作运行时上，服务端权威）：

```text
AttackSegmentRuntime {
    segmentToken: long           // 本段实例的唯一令牌；新段必发新令牌
    attackerId: UUID
    blockedTargets: Set<UUID>    // 本段已成功格挡过的玩家实体
    resolvedTargets: Set<UUID>   // 可选：本段已命中（结算）过的目标，沿用既有“同段同目标一次”规则
}
```

- **判定流程（每 tick / 每次扫掠）**：
  1. 对当前段所有生效的判定体积（可能是多个移动碰撞箱/扫掠体），从空间广相得到候选实体，再对每个候选取得所拥有的玩家实体（或直接以玩家实体为候选，按现有目标选择规则）。
  2. 对候选目标先做过滤：若 `blockedTargets.contains(target.getUUID())` 或（若已有）`resolvedTargets.contains(target.getUUID())`，跳过，不调用任何格挡判定或伤害结算。
  3. 对未过滤目标执行现有格挡/特殊判定优先级解析：
     - 结果 **成功格挡**：`blockedTargets.add(target.getUUID())`，发出格挡相关事件/回执；**不**向 Somatics-Core 发送伤害包或部位 hurt；
     - 结果 **命中/受伤**：按既有每段同目标一次规则记入 `resolvedTargets`，输出伤害包到受击侧；
     - 结果 **闪避/无敌/未命中**：不加入 blockedTargets（除非该窗口的规则显式把“完全闪避”也定义为本段已解析；这不是本规则的内容）。
  4. 同段后续 tick 重复 1~3；由于集合按实体 UUID 记录，目标移动、离开再进入移动碰撞箱轨迹均不会清除记录。碰撞箱移动只改变候选集合，不改变段令牌与集合。
- **重置/生命周期**：
  - 只在开始“下一段攻击的判定”时创建新的 `AttackSegmentInstance`（换新 `segmentToken` 与新集合）；
  - 招式结束、攻击者被移除、取消后摇等终止情况：丢弃整个段运行时；
  - 不在以下时点重置：碰撞箱位置/尺寸变化、同一段的判定窗口开/关（除非业务把重新开窗定义为新段）、目标离开/重新进入判定体积、格挡动画结束、同 tick/跨 tick 时间流逝；
  - 连段中每一段显式开新段句柄；同一次 AOE/持续光束/持续吐息如果设计为多段伤害，必须由招式数据显式划分段（每段一个新令牌），否则按规则只会对该玩家格挡一次后剩余时间全部跳过。
- **与多碰撞箱的关系**：同一段内多个攻击碰撞箱（包括怪物不同部位在挥击过程中依次扫过玩家）必须引用同一个 `AttackSegmentRuntime`。不能用“每个碰撞箱一个已格挡集合”，否则玩家的移动会使另一个碰撞箱再次判定。
- **时间与位置可行性**：
  - 建议服务端在**所有实体 tick 之后**（例如 `ServerTickEvent.End` 或服务器攻击处理阶段末尾）执行攻击命中检测，这样 Somatics-Core 在受击方 `LivingEntity.tick` TAIL 刚刷新的部位包围盒已是本 tick 最新值；若攻击在攻击者实体 tick 内扫描，受击方尚未 tick 时会读到上一 tick 位置，因此应尽量集中到 tick 末，或对快速移动攻击使用从上一 tick 到当前 tick 的扫掠体积以补偿。Somatics-Core 当前每次位置回调只提供当 tick 的包围盒离散快照（`partialTick=1.0F`），不提供扫掠体；攻击侧应自行用自身碰撞箱的上一帧/当前帧做扫掠，受击方则接受一个 tick 的位置精度。
  - 客户端不参与去重与格挡成功判定；服务端权威，结果通过既有表现事件同步。
- **接口落地（2026-12-27）**：方案已写入 MotionValue 的 docs/design.md「攻击段与格挡后目标去重」并同步 open_issues.md；核心已实现为 `dev.celestiacraft.motion_value.api.attack.AttackSegmentRuntime` 与 `AttackSegmentHandle`：`beginNextSegment(segmentIndex)`、`endSegment(handle)`、`isActive`、`isTargetBlocked`、`isTargetResolved`、`markTargetBlocked`、`markTargetResolved`、`getBlockedTargets`、`getResolvedTargets`、`getSegmentToken`、`getActiveSegment`；攻击者与目标以 UUID 标识，招式实例以 Object 透传。
  - 攻击命中检测在生成伤害包前查询 `isTargetBlocked` / `isTargetResolved`，命中被过滤则直接跳过。
  - 格挡结算层仅在成功格挡时调用 `markTargetBlocked`（具体哪些结果算成功格挡见 MotionValue open_issues.md）。
- **边界情况**：
  - 多个攻击者/多个同时招式：各自段句柄独立，互不影响；
  - 同一玩家对象跨段：新段集合为空，可以再次格挡/被命中；
  - 玩家死亡重生后 UUID 一般不变（特定情况另论）；若业务希望重生后立即解锁，可在玩家死亡/重生事件中显式清理该玩家的 blocked 记录（待 MotionValue 使用端裁定）；
  - 投射物/持续光束：如果把投射物视为独立段，其整个生命周期内命中格挡后不再判定同一玩家；若需多次判定，必须按“每一段判定”创建新段令牌；溅射/爆炸若属同一次攻击的同一段，同样共享集合；
  - 目标引用失效/离线：按 UUID 集合惰性跳过，段结束时随段丢弃，不长期持有实体引用。

### 实施状态与后续接入顺序

MotionValue 目前仍无攻击碰撞/动作实例运行时代码；其 design.md / open_issues.md 已登记本条，纯 Java 核心 `AttackSegmentRuntime` / `AttackSegmentHandle` 已按用户确认的包 `dev.celestiacraft.motion_value.api.attack` 实现，并通过 78 项 JDK 17 离线 javac 自检（覆盖移动碰撞箱反复扫描、已格挡/已解析目标过滤、下一段重置、多攻击者隔离、过期句柄拒写、集合快照不可变）。尚未接入实际 Minecraft 命中检测与格挡结算：

1. 在 MotionValue 攻击碰撞检测（服务端，建议 tick 末）中通过 `beginNextSegment(segmentIndex)` 获取段句柄；同一段的多个判定碰撞箱与跨 tick 扫描复用同一句柄；候选过滤先于格挡/特殊判定与伤害包生成；
2. 格挡结算层把成功格挡结果（GuardOutcome 等，具体分类待裁定）回调到 `markTargetBlocked`，普通命中回调 `markTargetResolved`，普通命中不再调用 `markTargetBlocked`，并把“成功格挡不发伤害包”固定为契约；
3. 招式结束或取消时调用 `endSegment(handle)`；补充 GameTest/运行期探针与性能检查（每候选 O(1) UUID 查找；每段集合大小等于本段已成功格挡/解析过的目标数）。

**总结**：该规则与移动判定位置兼容，不依赖“目标停留在碰撞箱内”或“碰撞箱静止”；关键是去重键必须是**攻击段实例 + 目标 UUID**，并由 MotionValue 的攻击命中检测持有生命周期。Somatics-Core 本轮完成的部位实体、状态与位置刷新已经为攻击侧提供受击方的最新部位数据；格挡后的再判定过滤应留在 MotionValue 实现。

## 十、PartStateApi 手动部位控制（2026-12-27 补全）

`top.matcha.somatics.api.parts.PartStateApi` 已按设计稿签名实现：`setEnabled`、`setPickable`、`setBreakable`、`advanceStage`、`resetStage`、`repairDurability`、`restore`，委托给 `PartAttachment` 的对应方法。具体语义：

| 方法 | 语义 |
| --- | --- |
| setEnabled(false/true) | 写 `PartState.enabled`；每次调用立即重新执行位置刷新：false 时该部位全部碰撞箱立即收缩失活、不再刷新位置且不可命中；true 时宿主存活且未 severed 则重新调用位置回调并恢复碰撞箱。 |
| setPickable(false/true) | 只写 `PartState.pickable`，不改变启用、阶段、耐久与碰撞箱位置；false 时 `isBoxPickable` 为 false，碰撞箱与命中入口拒绝。 |
| setBreakable(false/true) | 写 `PartState.breakable`；false 时 `canTakeStageDamage()` 为 false，命中仍通过受击入口按肉质计算并调用一次 `host.hurt` 扣总血，但不扣阶段耐久、不触发 PartBreakEvent/PartBrokenEvent；恢复 true 后原有耐久与阶段继续生效。`PartSnapshot` 增加 `breakable` 字段。 |
| advanceStage | 直接调用 `PartState.completeCurrentStage()` 推进一个阶段（下一阶段满耐久；最后阶段或 SEVER 阶段进入完全破坏；SEVER 立即停用碰撞箱）。不触发破坏事件、不受 breakable 开关限制；无阶段或已破坏时无操作。 |
| resetStage | 回到第 0 阶段与首阶段满耐久，清除 broken/severed；保留 enabled/pickable/breakable 三项开关；重新执行位置刷新（原 severed 部位在 enabled 为 true 时重新激活碰撞箱并恢复命中）。 |
| repairDurability(amount) | 仅当前为未破坏、未失活的阶段部位生效；amount 必须有限且 >= 0（否则抛 IllegalArgumentException），结果夹到当前阶段满值；amount 为 0、不可破坏或已完全破坏/失活时无操作。 |
| restore | 等同 `PartState.reset()` 的完整恢复：阶段回到第 0 阶段满耐久、解除 broken/severed、enabled/pickable/breakable 全部恢复 true，并重新执行位置刷新；宿主死亡/移除状态下仍不会变为可命中。 |

公共约定：

- 所有方法服务端权威：客户端调用直接无操作；实体未挂载部位或 partId 未注册时无操作；entity/partId 为 null 抛 NullPointerException。
- 每次有效变更调用 `saveAndSync()`：写回 PersistentData 并广播完整状态快照。状态标签（版本仍为 1）为每个部位新增布尔键 `enabled`、`pickable`、`breakable`；旧标签缺键时按 true 读取。三项开关与阶段/耐久/severed 一起持久化；死亡清理与 restore 恢复默认 true。
- `PartState` 新增字段 `breakable`、`resetStage()`、`setEnabled/setPickable/setBreakable/applyControls`；`reset()` 恢复三项开关为 true 并调用 `resetStage()`；`load(...)` 将三项开关置 true 后由快照的 `applyControls` 覆写。`canTakeStageDamage()` 增加 `breakable` 条件。
- 新增离线自检（PartStateChecks 共 79 项）覆盖三项开关默认值/切换、breakable 与 enabled 对阶段伤害的门控、pickable 只影响命中不影响阶段伤害、resetStage 保留开关并可从 SEVER 恢复、reset/load 对开关的恢复，以及 applyControls 写入。
- 运行期验证（临时探针，验证后已删除）：在真实 Forge 服务端 ServerStartedEvent 中生成注册了双箱双阶段部位的 Pig，共 51 项检查通过——setBreakable(false) 时阶段耐久不变而宿主照扣血；setEnabled(false) 时碰撞箱零尺寸且拒绝命中，重新启用后双箱恢复；setPickable(false) 时拒绝命中但可恢复；repairDurability 夹到当前阶段满值并拒绝负数/NaN；advanceStage 推进到第二段 BREAK 再进入 SEVER，SEVER 后停用碰撞箱且再次推进无效果；resetStage 回到首段满耐久并保留 pickable=false，恢复 pickable 后可再次命中扣耐久；restore 清空 broken/severed 并恢复三项开关及碰撞箱；PersistentData 中 enabled/pickable/breakable 随变更写回；未知 partId 调用无异常。

## 十一、后续待办

- 完整受击结算管线：DamageResolver/DamagePacket/HitReceipt、防御力/属性耐性/弹刀/硬直/异常积蓄/护盾/捕获等。
- 完整受击结算管线：DamageResolver/DamagePacket/HitReceipt、防御力/属性耐性/弹刀/硬直/异常积蓄/护盾/捕获等。
- 遗体实体类型与清理规则（open issue 9）；残肢生成的动量/朝向/继承（open issue 7）；通用实体状态系统（已于 2026-12-29 原第 6 步实现，见 [entity_state_system.md](entity_state_system.md)）。
- 客户端同步的实机联调（SimpleChannel 收发、重连、重载）、客户端位置回调差异处理（open issue 11）、渲染部分 tick 位置（当前位置回调按 tick 整数时刻）。
- MotionValue：按第九节把攻击段实例与已格挡玩家集合纳入攻击碰撞/格挡反应设计，并补设计条款与实现。
