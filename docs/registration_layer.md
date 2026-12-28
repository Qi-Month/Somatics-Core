# 注册层落地说明：怪物部位与玩家状态值

> 日期：2026-12-27。范围：仅注册层（裁定见下）。本文件记录本轮已裁定并落地的内容、原项目 Dragon-Motion 的对照分析、验证结果与后续待办。`docs/design.md` 与 `docs/open_issues.md` 保持原样，未在本轮修改。

## 一、本轮裁定

| 事项 | 裁定 | 落地/备注 |
| --- | --- | --- |
| 本轮范围 | 仅注册层 | 怪物部位的定义/阶段/破坏行为/位置回调接口及按 `EntityType` 注册、查询；玩家状态值定义注册与查询。不含运行期数值 API、修正器、事件、同步、持久化、PartEntity/mixin。 |
| 事件与运行期类命名 | 注册层沿用设计稿提案名 | `BodyPartRegistry`、`BodyPartDefinition`、`BreakStage`、`BreakBehavior`、`PartPositioner`、`PlayerStateValueRegistry`、`PlayerStateValueDefinition`。事件与运行期类命名（open issue 2）继续留待后续轮次。 |
| 包路径 | `top.matcha.somatics.api.parts` / `top.matcha.somatics.api.playerstate` | 见对应 `package-info.java`。 |
| `PartPositioner` 签名 | `AABB[] resolve(LivingEntity host, float partialTick)` | 本轮无 `BodyPartEntity` 运行期类；回调按部位定义注册，闭包已知自身部位，省略 part 参数。 |
| 部位阶段列表 | 允许为空 | 空列表 = 不可破坏部位；非空时每段 durability 必须为有限正数。 |
| `BREAK` 与残肢实体 | `BREAK` 阶段携带非空 `severedEntity` 时注册期拒绝 | 抛 `IllegalArgumentException`；`SEVER` 阶段的 `severedEntity` 可为 null（由使用方自行处理）。 |
| 部位其他注册约束 | 接受推荐约束 | `boxCount >= 1`；肉质键非空，值 1..100（未配置类型默认 100）；`positioner`、`tags`、`hitzones`、`stages` 均不得为 null；所有集合防御复制且不可变；同一 `EntityType` 内 id 唯一；重复抛 `IllegalStateException`；只按精确 `EntityType` 查找，不继承（open issue 6 仍待裁定）。 |
| `PlayerStateValueDefinition` 字段 | `int initialValue` + `int baseMax` | `baseMax >= 0` 且 `0 <= initialValue <= baseMax`；消耗/恢复公式不入定义，由后续运行期 API 调用决定；本库不预注册具体状态值。 |
| 玩家状态值修正器（后续轮次口径） | 有效值叠加 | 存储基础值；有效上限 = `max(0, baseMax + ΣMAX固定值 + floor(baseMax × ΣMAX百分比 / 100))`；有效当前值 = `clamp(基础值 + ΣCURRENT固定/百分比修正, 0, 有效上限)`；修正器只影响读取，不写回存储；到期自动失效；同一 (玩家, 状态值, 来源) 覆盖旧修正器。**本轮仅记录口径，未实现修正器。** |
| 验证 | 允许本机运行 Gradle 编译与单测 | 已执行编译与自检任务；见第四节。 |

## 二、已落地 API

### 2.1 怪物部位：`top.matcha.somatics.api.parts`

| 类型 | 职责 |
| --- | --- |
| `BreakBehavior` | 枚举：`BREAK`（碰撞箱保留）与 `SEVER`（部位失活）。 |
| `BreakStage` | `record BreakStage(float durability, BreakBehavior behavior, @Nullable EntityType<?> severedEntity)`。校验 durability 有限且 > 0、behavior 非 null、`BREAK` 不得带残肢实体；提供两参构造（残肢为 null）。 |
| `PartPositioner` | 函数式接口：`AABB[] resolve(LivingEntity host, float partialTick)`。运行期约定返回长度等于 `boxCount` 的世界空间包围盒数组，两端各算一次；本轮只定义接口。 |
| `BodyPartDefinition` | `record BodyPartDefinition(ResourceLocation id, Map<ResourceLocation, Integer> hitzones, List<BreakStage> stages, int boxCount, PartPositioner positioner, Set<ResourceLocation> tags)`。紧凑构造器做全部校验与防御复制；常量 `MIN_HITZONE=1`、`MAX_HITZONE=100`、`DEFAULT_HITZONE=100`；`hitzoneFor(@Nullable ResourceLocation damageTypeTag)` 未配置或 null 返回 100；`unbreakable()` 表示阶段列表为空。 |
| `BodyPartRegistry` | 静态注册表：`register(EntityType<? extends LivingEntity> type, BodyPartDefinition... parts)`；`get(EntityType<?> type, ResourceLocation partId)` 返回 `Optional<BodyPartDefinition>`；`getAll(EntityType<?> type)` 返回按注册顺序的不可变 Map。 |

注册语义：

- 空数组调用为无操作（no-op）；null type/数组抛 `NullPointerException`，数组内含 null 元素抛 `IllegalArgumentException`。
- 同一次调用内重复 id 或跨调用重复 id 都抛 `IllegalStateException`。
- 一次注册多个部位具有原子性：任一 id 冲突时本次调用不写入任何定义。
- 存储采用写时复制（copy-on-write）+ 不可变 Map，读取无锁；注册者之间用锁串行化。应在模组初始化阶段完成注册；运行期新增不会被已创建实体感知。
- 只精确匹配传入的 `EntityType`，不向父/子类型继承（open issue 6 未裁定）。不预注册任何具体部位。

示意用法（仅示意，示例部位与数值不属于本库）：

```java
BodyPartRegistry.register(EntityType.ZOMBIE,
        new BodyPartDefinition(
                ResourceLocation.fromNamespaceAndPath("mymod", "head"),
                Map.of(ResourceLocation.fromNamespaceAndPath("motion_value", "slash"), 75),
                List.of(new BreakStage(80.0F, BreakBehavior.BREAK),
                        new BreakStage(120.0F, BreakBehavior.SEVER)),
                1,
                (host, partialTick) -> new AABB[]{ host.getBoundingBox() },
                Set.of(ResourceLocation.fromNamespaceAndPath("mymod", "tag/head"))));
```

### 2.2 玩家状态值：`top.matcha.somatics.api.playerstate`

| 类型 | 职责 |
| --- | --- |
| `PlayerStateValueDefinition` | `record PlayerStateValueDefinition(int initialValue, int baseMax)`；校验 `baseMax >= 0` 且 `0 <= initialValue <= baseMax`。 |
| `PlayerStateValueRegistry` | `register(ResourceLocation id, PlayerStateValueDefinition definition)`；`get(ResourceLocation id)` 返回 `Optional`；`isRegistered(ResourceLocation id)`；`getAll()` 返回按注册顺序的不可变快照。 |

注册语义：id 或 definition 为 null 抛 `NullPointerException`；同 id 重复注册抛 `IllegalStateException` 且保留原定义；存储同样为写时复制 + 不可变 Map，读取无锁；不预注册任何具体状态值（耐力、翔虫等均由使用方注册）。

```java
PlayerStateValueRegistry.register(
        ResourceLocation.fromNamespaceAndPath("mymod", "stamina"),
        new PlayerStateValueDefinition(100, 100));
```

## 三、原项目 Dragon-Motion 分析与迁移映射

原项目为 Forge 1.20.1 多模块工程（`lib` HuntLib 190 个 Java 文件、`addition/hunter` 2144 个、`addition/huntmobs` 406 个）。部位与玩家数值相关代码的现状与迁移结论如下。

### 3.1 怪物部位

| 原项目类/机制 | 原实现事实 | 本轮迁移结论 |
| --- | --- | --- |
| `huntlib.api.Hitzone` + `HitzoneProvider` | `Hitzone` 是固定九项百分比（cut/blunt/shot/fire/water/thunder/ice/dragon/stun）的 Lombok 不可变类；`HitzoneProvider` 由实体实现，运行时 `hitzone(Entity part, Vec3 origin)` 按命中来源返回数值，另有 `enraged()` 愤怒补正。不存在按 `EntityType` 的注册表。 | 设计改为按伤害类型标签（`ResourceLocation`）索引的可扩展肉质表，默认 100；本轮由 `BodyPartDefinition.hitzones` + `hitzoneFor` 承载。原九项中的 stun 不并入肉质表；`enraged()`、按命中原点的动态取肉与按 `DamageType` 标签的运行时解析留待运行期/受击轮次。 |
| `huntlib.api.parts.PartAnchor` / `PartAnchorProvider` | 稳定部位空间的命中锚点：`bind` 把世界接触点反变换到骨骼局部坐标（`BoneAnchor`），`world` 按渲染分数还原；`PartAnchorProvider.partPose(int part)` 返回相对实体的部位位姿矩阵，缺失返回 null；依赖动画骨骼姿态。 | 与设计里的 `PartPositioner` 不同：原类解决"命中后附着点跟随骨骼"，不是逐 tick 定位碰撞箱。本轮只定义新的位置回调接口 `(host, partialTick) -> AABB[]`；原 `BoneAnchor`/`partPose` 的骨骼计算在由使用方回调实现，未直接搬入。 |
| `huntlib.api.parts.PartRuleProfile` 及子类、`PartRuleRuntime` | schema=1 JSON 的部位计数器/伤害规则；`parse` 严格校验版本、未知字段、引用与有限数值，非法输入拒绝整份定义；`PartRuleRuntime` 由 `Combat` 按每只怪物的服务端实例持有并逐 tick 推进。 | **校验纪律被沿用**：不可变定义、构造期全量校验、失败即拒绝。JSON 解析器、计数器、阈值、伤害规则与运行期均未迁移（设计里属后续 `PartRuleRegistry` / `CombatCounter` 等轮次）。 |
| `huntlib.api.Combat` | 每只怪物一个服务端实例；组合 `CarveParts.rules()`、`PartRuleRuntime`、`StatusState`、`Buffs`；`hit` 回调实际扣血；破坏阶段来自计数器后缀 `:break`/`:sever`。 | 运行期受击/破坏结算与每怪实例未迁移；新设计将"阶段耐久与破坏行为"集中到 `BodyPartDefinition.stages` 定义中。 |
| `huntmobs.common.entity.BodyPart` / `Part` 及各怪物自建部件类 | 每只怪物各自继承 Forge `PartEntity` 写包内私有构造器，字段如 `bone`、`PartZone`、`group`；`isPickable` 依赖宿主存活，`hurt` 转发给宿主；未注册到通用注册表。 | 本轮用 `BodyPartDefinition` 统一描述 id、boxCount、阶段、位置回调、标签，用 `BodyPartRegistry` 按 `EntityType` 登记。通用 `BodyPartEntity`、mixin `isMultipartEntity/getParts`、碰撞箱与命中转发属于后续运行期工作。 |

### 3.2 玩家状态值

| 原项目类/机制 | 原实现事实 | 本轮迁移结论 |
| --- | --- | --- |
| `hunter...SharedStamina` / `SharedStaminaModifiers` / `SharedStaminaSync` / `ClientStamina` | 硬编码的单一浮点体力：PersistentData 键 `longsword_shared_stamina`；上限由食物条与 `FieldSupplies.staminaBonus` 算出；`commit` 只提交本次增量防止旧副本覆盖；技能/状态修正即时采样；客户端同步带上次值缓存去重；`PlayerEvent.Clone` 非死亡保留、死亡清除。 | 这是具体状态值的实现，不是可注册轮子；新设计明确不内置耐力，且玩家状态值以整数存储。本轮只迁移"定义 + 注册表"；服务端权威、增量提交、同步去重与 clone 语义留到运行期轮次。原浮点与食物/技能公式不迁移。 |
| `huntlib.api.Wirebugs` / `WirebugProfile` / `WirebugSync` / `WirebugSlots` / `WirebugUnlock` | 翔虫使用 Forge Capability（`huntlib:wirebugs`）存 `permanentWirebugs`、`CooldownPool`、`rechargeRate`、`wildWirebugUntil`；技能/冰异常通过静态回调注入；时间取主世界 gameTime；同步走自定义封包。 | 同样是具体状态值实现。新设计由使用方注册 id + 初始值/基础上限，后续运行期用统一整数存储与修正器替代 Capability 与硬编码；本轮未迁移翔虫、冷却池或封包。 |
| `hunter.common.status.State` / `StateRules` / `StatusLib` | 硬编码枚举状态目录（攻击提升、各种异常等）配集中规则执行。 | 属（实体）状态系统而非玩家状态值；新设计改为通用注册且不预注册。当时只做注册层；通用实体状态运行期已于 2026-12-29 原第 6 步实现（见 entity_state_system.md），具体状态与效果仍由使用方注册和实现。 |

### 3.3 结论

- 原项目没有通用的"按 EntityType 注册部位定义"或"通用玩家状态值注册"轮子：部位依赖每只怪物自建 `PartEntity` + JSON 规则，玩家数值是具体实现（耐力浮点单例、翔虫 Capability、状态枚举）。
- 本轮按 `docs/design.md` 重建了这两个通用注册层，沿用原项目的不可变定义 + 严格校验纪律与服务端/存档集成思路；没有复制原类源码。
- 原项目的九项 `Hitzone`（含 stun）、`enraged()`、`PartAnchor` 骨骼锚点、`PartRuleProfile` 计数器、耐力浮点公式、翔虫容量/冷却等均未进入本轮注册层；是否/如何迁移在各自的运行期设计裁定中处理。

## 四、验证

| 项目 | 结果 |
| --- | --- |
| `gradlew.bat compileJava compileTestJava`（JDK 17） | `BUILD SUCCESSFUL`。 |
| `gradlew.bat registryCheck`（JDK 17） | `BUILD SUCCESSFUL`；`[registry-check] body parts: 81 checks passed`；`[registry-check] player state values: 31 checks passed`；`OK, total 112 checks passed`。 |

自检任务 `registryCheck`（`build.gradle` 中 `JavaExec`，源码在 `src/test/java`）不依赖第三方测试框架，覆盖：阶段耐久边界（0、负数、NaN、±Infinity、Float.MAX_VALUE）与残肢/行为约束；定义的防御复制与不可变；boxCount、肉质 1..100 边界与默认 100；空阶段不可破坏；重复 id（单次调用内、跨调用）、原子失败、空注册 no-op、跨 EntityType 同名允许与不继承；玩家状态值定义边界、查询、不可变快照与重复拒绝；null 参数。

注意事项：

- `registryCheck` 需要真实的 `EntityType` 实例作为注册键，因此在纯 JVM 中调用原版 `Bootstrap.bootStrap()`。Forge 47.4.20 的补丁在原版引导末尾追加 `NetworkHooks.init()`，在非模组加载的纯 JVM 中会抛 `ExceptionInInitializerError`；此时原版注册表已完成引导，自检捕获该 `LinkageError` 后继续。因此输出里会出现一行 
  `[registry-check] vanilla bootstrap completed before Forge network hook init failed: java.lang.ExceptionInInitializerError`
  这是预期现象，不代表自检失败（退出码为 0）。
- Forge 在原版引导后会冻结注册表，不能再通过 `EntityType.Builder.build` 造新类型；自检改用已注册的原版实体类型常量（`EntityType.PIG` 等）作为不同 EntityType 键。
- 自检中 Minecraft 日志写入 `build/registry-check/logs`，不会污染仓库根目录（`build/` 已被 `.gitignore` 忽略）。

## 五、尚未实现与仍待裁定

- 部位运行期：`BodyPartEntity`、mixin 接管 `isMultipartEntity`/`getParts`、位置每 tick 刷新、`hurt` 命中入口与去重、阶段推进、`PartBreakEventPre/Post`、残肢生成、同步与 PersistentData 持久化、`PartRule`/`HitzoneApi`/`PartBreakApi`/`PartStateApi`/`PartBreakRewardRegistry` 等。
- 通用实体状态系统已于 2026-12-29 原第 6 步实现（计时、进入/退出/tick 事件、取消进入与时长改写、同步、持久化；见 [entity_state_system.md](entity_state_system.md)）；具体状态与光环效果仍由使用方实现。
- 玩家状态值运行期：`get/set/add/consume/getMax`、固定值/百分比与临时上限修正器（口径见第一节，未实现）、变更事件、SimpleChannel 同步、PersistentData 持久化、玩家死亡/重生/跨维度的数据保留规则。
- 仍待裁定的既有条目：open issue 2（事件与运行期类最终命名）、open issue 6（EntityType 继承；本轮只做精确查找）、open issue 14 的变更事件字段等剩余细节。
