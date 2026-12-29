# 通用积蓄/计数器子系统（第 8 步）

> 2026-12-29 主创裁定 P8-1～P8-16 全部按推荐执行，并补充：异常不是严格意义上的实体状态，而是保留怪物当前状态的硬直（眠异常直接进入睡眠状态）；积蓄子系统不直接调用状态系统，也不直接施加硬直，由使用方监听事件后调用硬直/状态 API。

## 一、职责边界

- 本库只提供通用计数器、阈值、抗性递增、衰减、事件与同步持久化机制，不预注册任何计数器 id、阈值、具体状态或怪物数值。
- 异常、气绝、减气、骑乘、胆怯、口水硬及其他自定义积蓄统一使用同一套计数器与账本。
- `ACCUMULATION` 仅计算并写入计数器与回执，**不调用 `EntityStateApi`、`StaggerApi` 或 `StaggerRuntime`**。
- 阈值达到时依次发布 `AccumulationThresholdEvent`（不可取消）与 `AilmentTriggeredEvent`（可取消）。使用方在监听器中自行判断异种控制并调用硬直或状态 API；取消 `AilmentTriggeredEvent` 表示本次受阻，核心保留已达到的积累值、不重置、不增加抗性层数，下一次积累或显式施加时再次检查。
- 眠异常若需要直接进入睡眠状态，由使用方在异常事件中调用 `EntityStateApi.add`；核心仍不直接触碰实体状态。

## 二、公开 API（`top.matcha.somatics.api.counter`）

| 类 | 说明 |
| --- | --- |
| `CombatCounterRegistry` | 登记 `CombatCounterDefinition`，按 `ResourceLocation` 查询；重复 id 拒绝；快照不可变。 |
| `CombatCounterDefinition` | 作用域 `ENTITY`/`PART`、初始值、上限、每 tick 衰减、衰减延迟、最大抗性层数、定义优先级、`CounterGainRule` 列表与按阈值升序的 `ThresholdRule` 列表。 |
| `CounterGainRule` / `CounterGainSource` | 伤害派生增益：`PACKET_CONTRIBUTION`、`BASE_DAMAGE`、`ACCEPTED_DAMAGE`、`EFFECTIVE_DAMAGE`、`FIXED`，按 `source * scale + fixed` 汇总。每条规则可叠加。 |
| `ThresholdRule` | 单档阈值：基础值、异常触发 id、优先级、可选控制组标签、触发后是否重置、抗性步长。 |
| `CombatCounterState` | 不可变快照：作用域、部位 id、计数器 id、当前值、抗性层数、剩余衰减延迟、服务端计算的有效阈值列表。 |
| `CombatCounterTrigger` | 一次阈值达成的字段记录（计数器、规则、档位、前后值、有效阈值、当前抗性层数）。 |
| `PartRule` / `PartRuleRegistry` / `PartRuleContext` / `PartRuleCondition` | 部位白名单：可按实体类型、逻辑 `partId` 或部位标签限定，并可带实时条件；同一计数器存在规则时默认拒绝，无规则默认允许。 |
| `CombatCounterApi` | 数值/状态查询、有效阈值、抗性层数、衰减延迟、是否正在衰减；`add`、`setValue`、`resetValue`、`resetResistance`、`clearCounter`、`clearPart`、`clearAll`。 |

### 关键数值规则

- 当前值始终夹在 `[0, maxValue]`；一次增量跨越多个阈值时只触发**最低的已达成阈值**，被接受的触发按 `resetOnTrigger` 归零/回到初始值（不保留溢出），未接受则保留达到值。
- 每次触发（被接受）抗性层数 +1，受 `maxResistanceLayers` 限制；默认抗性层不自然衰减，仅由死亡、显式重置或清除处理。
- 有效阈值 = `max(0, ModifierChain(threshold, thresholdKey) applied to (rule.value + ModifierChain(resistanceStep, resistanceKey) * resistanceLayers))`。修正器键由 `ModifierKeys.counterThresholdKey(counterId)` 与 `counterResistanceKey(counterId)` 派生。
- 每次获得正增量重置衰减延迟；延迟按服务端 tick END 递减，为 0 后每 tick 扣减 `decayPerTick`；区块卸载/离线冻结，重新加载继续剩余延迟。默认值/零层条目自动清理。
- 伤害派生增量每目标每命中只汇总一次；免伤屏障/耐久护盾整击不进入积蓄；致死命中（提交生命后目标已死亡）跳过积蓄与触发。
- 同一命中多个计数器按定义 `priority` 升序、同优先级按注册顺序依次处理。

## 三、管线接入

- `DamageResolutionPipeline` 在 `ACCUMULATION` 阶段：先复制 `DamagePacket.accumulation` 作为默认攻击方贡献，再执行外部处理器（`priority < 0` 可调用 `ResolutionContext.setAccumulationContribution/addAccumulationContribution` 修改），随后调用 `CombatCounterRuntime.applyDamageAccumulations(context)`，核心结束后再执行 `priority >= 0` 的只读处理器。
- `preview` 只做预测，不写入账本、不持久化、不发布事件、不触发同步，但会按定义预测阈值与抗性层数并反映到回执。
- `HitReceipt.accumulations` 记录本次被处理计数器的最终当前值；`triggeredAilments()` 为触发的异常 id 集合（`triggeredStates()` 保留为兼容别名）。
- `DamageResolver.applyAccumulation` 新增 `(LivingEntity target, @Nullable ResourceLocation partId, ResourceLocation counterId, float amount, ResourceLocation sourceId)` 重载；旧实体级四参重载保留。非伤害直接施加同样只产生阈值/异常事件与回执，不直接改状态。

## 四、事件

| 事件 | 时机与语义 |
| --- | --- |
| `AccumulationThresholdEvent` | 阈值达成后、异常事件前发布，不可取消；携带上下文/目标/来源、计数器、`CombatCounterTrigger`、可达值、有效阈值、档位序号与抗性层数。 |
| `AilmentTriggeredEvent` | 可取消；发布后使用方执行实际硬直/状态改变。取消即阻断：保留累积值、不重置、不增加抗性、不进入 `triggeredAilments`。 |

两个事件在管线命中中携带 `ResolutionContext` 与 `LivingEntity target`，直接 API 中 `context=null` 但目标与 `sourceId` 存在。

## 五、运行期、同步与持久化

- 实现位于 `top.matcha.somatics.common.counter`：`CombatCounterStore`（实体级与部位级账本）、`CombatCounterEngine`（纯 Java 阈值/抗性/预览决策）、`CombatCounterNbt`（版本 1 持久化）、`CombatCounterRuntime`（服务端生命周期、tick、事件、同步）、`CombatCounterClientCache`（客户端快照与本地衰减显示）。
- 持久化写入宿主 `PersistentData` 的 `somatics_core:combat_counters`，记录作用域、部位 id、计数器 id、当前值、抗性层数、剩余延迟；未注册、作用域不符、重复、损坏条目在读档时静默丢弃并重写。
- `LivingEntityCounterMixin` 在 `readAdditionalSaveData` TAIL 触发读档恢复。死亡/移除静默清空并移除 NBT；离开区块清内存保留 NBT；跨维度/重载由持久化恢复。
- 网络协议升至 v4，消息 id 3 为 `CombatCounterSyncPacket`：立即同步增加/设置/重置/清除/阈值/衰减到零等关键变化；衰减过程中客户端按定义本地推算，服务端每 20 tick 发送一次完整快照校准。完整快照覆盖作用域、部位 id、计数器 id、当前值、抗性层数、剩余延迟与服务端有效阈值。
- 部位级计数器在部位完全破坏/失活事件（`PartBrokenEvent` 的 `fullyBroken` 或 `severed`）时清空该部位全部计数器。

## 六、验证

- 纯 JVM `registryCheck`：新增 `CombatCounterChecks` 67 项与 `CombatCounterStoreChecks` 43 项，总数 1841 项通过。
- 真实 Forge 服务端临时探针（`runServer`，结果日志 `%TEMP%\somatics_step8_probe_server.log`）31 项通过/0 失败，覆盖管线伤害积蓄、阈值/抗性、直接施加、事件取消保留、部位白名单、NBT 恢复、运行期衰减清零；探针源码与编译产物已删除。
- 未在真实客户端验证网络收发与客户端本地衰减显示；数据包编解码与客户端缓存已由纯 JVM 自检覆盖。