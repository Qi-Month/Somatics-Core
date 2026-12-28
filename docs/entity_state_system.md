# 通用实体状态系统（原开发顺序第 6 步）

> 日期：2026-12-29。范围：仅 Somatics-Core。本文记录已落地的主创裁定 P6-1～P6-9、运行时序、持久化、网络同步与验证状态。

## 一、裁定与职责边界

| 编号 | 裁定摘要 | 落地结果 |
| --- | --- | --- |
| P6-1 范围与定义 | 只做通用状态系统，不预注册具体状态、不内置具体效果、不提供通用光环 API；定义只有默认时长 | `EntityStateDefinition(int defaultDurationTicks)`；钢龙黑风范围龙风压等由 MotionValue 或使用方在状态事件/自身逻辑中编排 |
| P6-2 时长取值 | `-1` 永久或非负整数；小于 `-1` 非法；`0`/`1` 当前 tick 末到期，`N>=1` 生效 N 个服务端 tick | `EntityStateDefinition.validateDuration` 统一校验；`EntityStateApi.add` 与进入事件 setter 均校验 |
| P6-3 退出原因与静默清理 | 退出原因只有 `DURATION_EXPIRED` 与 `REMOVED_BY_API`；死亡/销毁/离开世界/停服/读档过滤静默清理 | 仅到期与公开 API 移除/清空发布退出事件；死亡等不发布退出事件 |
| P6-4 公开 API | `getRemainingTicks -> OptionalInt`、`getActiveStates -> 不可变有序 Map`、`clear -> int`；客户端只读，写操作抛 `IllegalStateException` | `EntityStateApi` 完整落地 |
| P6-5 刷新通知 | 不增加额外刷新事件；重复添加只刷新时长 | 刷新保持首次加入位次，不发布进入/刷新事件，立即持久化并同步 |
| P6-6 时序与重入 | 进入前发布可取消；tick 在扣减前发布；退出在移除后发布；首次加入顺序；本轮刷新/移除不重复推进，本轮新增下一 tick 才 tick | `EntityStateStore` 单调版本号 + `EntityStateRuntime.onServerTick` 落地 |
| P6-7 同步 | 客户端本地倒计时 + 服务端变更驱动的完整快照；主创补充：状态转变的那一 tick 额外同步一次兜底 | 立即快照 + `TRANSITION_DIRTY` 在 tick END 合并补发一次完整快照 |
| P6-8 持久化与未知状态 | 剩余时长在未 tick 时冻结；重登/区块重载/跨维度保留；死亡清空、玩家重生不继承；未注册 id 静默丢弃并在下次保存前清理 | 写入宿主 `PersistentData` 的 `somatics_core:entity_states`；由 `LivingEntityStateMixin` 读档恢复并重写清理后数据 |
| P6-9 与其他子系统关系 | 独立账本、持久化、同步通道，不自动绑定护盾/修正器/伤害管线/异常积蓄 | 状态系统不直接改写其他子系统；使用方在状态事件中调用对应 API 或通过 `EntityStateApi.has/getActiveStates` 查询 |

**职责说明**：怪物可以同时拥有多个状态，状态可以影响肉质、出招、派生、护盾、受击结果等；本库负责状态的注册、权威计时、事件、同步与持久化。具体状态定义、效果、数值、光环范围管理与周期施加由 MotionValue/使用方编写；例如使用方在实体招式判定或受击侧扩展中查询 `EntityStateApi.has(...)`，或在 `EntityStateEnteredEvent`/`EntityStateExitedEvent` 中调用 `DamageShieldApi`、`DefenseModifierApi`、部位/肉质数据更新等。本库不会因为状态退出而自动清理同名来源的护盾或修正器，也不会自动把状态映射为肉质或硬直。

## 二、公开 API 与事件

包：`top.matcha.somatics.api.state`；纯内存账本与运行期在 `top.matcha.somatics.common.state`。

| 类型/方法 | 说明 |
| --- | --- |
| `EntityStateRegistry.register(id, definition)` / `get` / `isRegistered` / `getAll` | 线程安全静态注册表；重复 id 抛 `IllegalStateException` 且保留原定义；`getAll` 返回注册顺序不可变快照 |
| `EntityStateDefinition(int defaultDurationTicks)` / `validateDuration(int)` / `isPermanent()` | 不可变定义与时长校验；不承载回调 |
| `EntityStateApi.add(entity, stateId)` / `add(entity, stateId, durationTicks)` | 仅服务端；未注册 id 或非法时长抛 `IllegalArgumentException`；成功加入或刷新返回 true；新状态进入事件被取消返回 false |
| `EntityStateApi.remove(entity, stateId)` | 仅服务端；不存在返回 false 且无事件；移除成功发布 `REMOVED_BY_API` |
| `EntityStateApi.clear(entity)` | 仅服务端；按首次加入顺序逐个发布 `REMOVED_BY_API`，返回本次实际移除数量；监听者期间新加入的状态保留 |
| `EntityStateApi.has(entity, stateId)` | 两端可用；服务端读权威账本，客户端读同步快照 |
| `EntityStateApi.getRemainingTicks(entity, stateId)` | 返回 `OptionalInt`；不存在为空，永久为 `-1`，其余为剩余 tick（客户端为本地倒计时估值） |
| `EntityStateApi.getActiveStates(entity)` | 返回状态 id 到剩余时长的不可变有序 Map；客户端为快照副本 |
| `StateExitReason` | `DURATION_EXPIRED`、`REMOVED_BY_API` |
| `EntityStateEnteredEvent` | 服务端、`@Cancelable`；`getEntity/getStateId/getDurationTicks/setDurationTicks`；在写入账本前发布 |
| `EntityStateTickEvent` | 服务端、不可取消；`getEntity/getStateId/getRemainingTicks`；每个活跃状态每个服务端 tick 一次，值为扣减前剩余值 |
| `EntityStateExitedEvent` | 服务端、不可取消；`getEntity/getStateId/getReason`；在状态从账本移除后发布 |

事件订阅仍按项目标准：需要监听状态事件的类自行标注 `@Mod.EventBusSubscriber(modid = SomaticsCore.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)`，在同类中声明 `public static` 的 `@SubscribeEvent` 方法，不使用主类转发或手动 `addListener`。

## 三、时长、顺序与重入语义

- 时长：`-1` 永久；`0` 与 `1` 都在当前服务端 tick 末到期；`N>=1` 共生效 N 个服务端 tick。负数小于 `-1` 被拒绝。
- 进入：`add` 先校验服务端与注册 id，发布 `EntityStateEnteredEvent`。事件监听者可取消或通过 setter 改写时长；取消时状态不进入账本、不 tick、不写持久化、不同步、不清网关；`add` 返回 false。事件最终 `getDurationTicks()` 作为初始时长。
- 刷新：对已存在状态再次调用 `add`（无论默认还是显式时长）只重置剩余时长，不发布进入事件、没有额外刷新事件、保持首次加入顺序、立即覆盖持久化并发送完整快照。
- 退出：到期或公开 API `remove/clear` 才发布 `EntityStateExitedEvent`。`remove` 在从账本移除后发布；`clear` 按首次加入顺序逐个移除并发布，期间监听者新增的状态不属于本次清除范围。退出事件监听者查询 `has` 得到 false。
- tick：`EntityStateRuntime.onServerTick` 在 `TickEvent.ServerTickEvent` 的 `END` 阶段推进。每个 tick 开始时取稳定快照（目标/状态均按首次加入顺序），对每个仍未被修改的条目先发布 `EntityStateTickEvent`，事件结束后才扣减或到期。
- 重入：账本为每条记录维护单调递增版本号。tick 监听者在本轮移除该状态时，本轮不再处理到期、不重复发布退出；刷新该状态时本轮不扣减、不按旧版本到期；本轮新增状态不在本轮快照中，从下一 tick 才开始接收 tick 事件。永久状态每 tick 照常接收 tick 事件但剩余值保持 `-1`。

## 四、持久化与生命周期

- 键与结构：宿主 `LivingEntity.getPersistentData()` 中键 `somatics_core:entity_states`，内容 `{version:1, states:[{id:"namespace:path", remainingTicks:int}, ...]}`；`EntityStateNbt` 负责编解码，保持有序。
- 写入时机：加入、刷新、API 移除/清空、tick 中倒计时变化或到期时立即更新对应宿主的 `PersistentData`；每个目标每 tick 最多一次常规写回（到期路径会即时写一次并在轮末再确认）。永久状态不随时间改写。
- 读档：`LivingEntityStateMixin` 在 `LivingEntity.readAdditionalSaveData` 的 `TAIL` 注入（此时 Forge 已恢复 `ForgeData` 且 UUID 已就绪），调用 `EntityStateRuntime.onEntityLoadedFromNbt` 从 `PersistentData` 恢复账本，恢复过程不发布进入事件。
- 未知/损坏数据：未注册状态 id、重复 id（保留首个）、剩余时长小于 `-1`、缺失/类型错误字段、错误数据版本均静默丢弃；读档后把过滤后的结果写回 `PersistentData`（为空则移除键），因此下次保存不再包含脏条目。
- 未 tick 期间冻结：剩余时长按服务端 tick 数而非世界时间或真实时间计；区块卸载、玩家离线期间不流逝。
- 保留与清理：
  - 离开服务端世界（区块卸载、玩家离线、跨维度等）：只清空内存账本与运行期实体引用，保留 `PersistentData`；重载/重登/跨维度重新加入时由读档钩子或 `EntityJoinLevelEvent` 恢复原剩余时长；恢复不发布进入事件。
  - 死亡：`LivingDeathEvent` 中静默清空该目标状态、移除 `PersistentData` 键、清除运行期引用与待补发同步，并发送一次空快照通知客户端；不发布退出事件；玩家重生不继承死亡前状态。
  - 服务器停止：清空全部运行期账本、实体引用与待补发同步；各实体 `ForgeData` 中的持久化数据随存档保存。

## 五、网络同步与客户端读取

- 使用现有唯一 `SimpleChannel`（`somatics_core:main`），协议版本 `2`；部位快照消息 id 0，实体状态完整快照消息 id 1（`EntityStateSyncPacket`）。
- 包内容：实体数字 id + 有序 `(ResourceLocation stateId, int remainingTicks)` 列表，`remainingTicks` 允许 `-1`；单包最多 4096 条；服务端发送完整快照，客户端整表覆盖该实体缓存。
- 发送时机：
  - 变更驱动立即快照：加入、刷新、API 移除/清空、到期、死亡清空、实体重新加入时非空恢复、玩家自身登录/重生；发送给追踪该宿主的客户端，玩家自身通过 `TRACKING_ENTITY_AND_SELF` 包含。
  - 玩家开始追踪宿主（`PlayerEvent.StartTracking`）：向该玩家发送当前完整快照（包括空快照，用于覆盖旧缓存）。
  - 主创补充的兜底：进入、退出/到期、清空等状态集合发生变化时标记 `TRANSITION_DIRTY`，在该服务端 tick END 对所有变化实体合并补发一次完整快照；同一实体同一 tick 的多次转变只补发一次最终状态。刷新属于时长变化，已有立即快照，不再额外安排兜底。
- 客户端：`ClientEntityStateSync` 接收包；实体尚未到达客户端时暂存，`ClientTickEvent` END 重试应用；断开/登录切换清空待处理与缓存；每 client tick END 对正数剩余时长减一，为 `1` 时移除，`0` 立即移除，永久 `-1` 不变；实体不在客户端世界中即清理其缓存。
- 客户端不发布任何状态事件；服务端计时与快照始终为权威，下一次快照覆盖本地倒计时估值。客户端调用 `add/remove/clear` 抛 `IllegalStateException`；`has/getRemainingTicks/getActiveStates` 读取 `EntityStateClientCache`。

## 六、实现位置

- 公开层 `top.matcha.somatics.api.state`：`EntityStateDefinition`、`EntityStateRegistry`、`StateExitReason`、`EntityStateEnteredEvent`、`EntityStateTickEvent`、`EntityStateExitedEvent`、`EntityStateApi`。
- 公共运行层 `top.matcha.somatics.common.state`：`EntityStateStore`（纯 Java 账本、版本化 tick 推进）、`EntityStateNbt`（持久化编解码）、`EntityStateRuntime`（Forge 自动订阅、生命周期、持久化与同步）、`EntityStateClientCache`（纯 Java 客户端缓存/倒计时，可在纯 JVM 驱动）。
- 网络与客户端：`common/network/EntityStateSyncPacket`、`network/SomaticsNetwork`（消息注册与发送）、`client/ClientEntityStateSync`（客户端接收、重试、清理与本地 tick 调用）。
- Mixin：`mixin/LivingEntityStateMixin`（`readAdditionalSaveData` TAIL 恢复状态），登记于 `somatics_core.mixins.json`。
- 自检：`api/state/EntityStateChecks`（89 项）、`common/state/EntityStateStoreChecks`（105 项），接入 `RegistrySelfCheck`。

## 七、验证记录与边界

- 纯 JVM 自检（最终 clean 全量）：`registryCheck` 共 **1547 项通过**（其中 entity states 89、entity state store 105）。覆盖定义/注册表、NBT 编解码与脏数据容错、同步包往返与畸形包拒绝、客户端本地倒计时/快照覆盖、账本的唯一加入/刷新保序/移除重排/读档替换/到期与版本化重入。
- 真实 Forge 服务端运行期临时探针（`runGameTestServer` + 临时 `RuntimeProbe`，结果日志 `%TEMP%\somatics_step6_probe.log`，验证后源码已删除）：**220 项通过 / 0 失败**。覆盖：mixin 读档恢复、事件先后与取消/改写时长、重复添加刷新不重发进入、`0/1/N/-1` 到期、tick 事件扣减前值、tick 中刷新/移除/新增的重入规则、API 移除/清空原因与顺序、清空期间退出监听者新增状态的保留、逐 tick 持久化内容、完整 `saveWithoutId`→`load` 恢复、未知/重复/非法持久化条目过滤与清理重写、离开/重新加入冻结剩余时长、死亡静默清理与隔离其他实体。
- 测试边界：专用服务端探针不运行客户端，因此真实客户端网络收发、界面显示与渲染未实机验证；数据包编解码和客户端缓存倒计时已由纯 JVM 自检覆盖。探针的离开/加入使用真实 Forge 事件对象通过事件总线发布，完整世界存档往返/断线重连/跨维度实机切换尚未在游戏客户端验证。
- 本库仍未实现：具体状态、具体光环/龙风压效果、硬直/积蓄接入（后续原第 7、8 步）；状态系统不自动驱动肉质/招式/派生/护盾，使用方需按上述事件与查询接口组合；护盾/修正器/计数器的同步与持久化仍随原第 9 步。