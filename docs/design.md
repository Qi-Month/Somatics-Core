# Somatics-Core 设计方案

> 本文只记录已定稿的设计; 未决事项见 [open_issues.md](open_issues.md); 依赖的 Forge 机制见 [forge_multipart.md](forge_multipart.md); 受击结算管线的完整数值公式、数据模型与开发顺序见 [damage_resolution_pipeline.md](damage_resolution_pipeline.md).

## 项目定位

- Forge 1.20.1 库模组; 主创已豁免此前不依赖 GeckoLib 的限制, 允许使用 GeckoLib 编辑动作. 模型, 动画与渲染由使用方负责.
- 玩法参考怪物猎人: 实体有总血量与若干可破坏部位, 并可同时处于多种状态.
- 提供五件事: 部位注册, 部位破坏瞬间事件, 部位破坏后事件, 实体状态 tick 事件, 实体状态切换事件.
- 本库只提供 API 与机制, 不注册具体内容(具体怪物部位定义, 肉质数值, 具体状态等均由使用方注册).
- 同时提供玩家状态值(耐力, 翔虫等)的注册与管理 API; 具体状态值由使用方注册.
- 与 MotionValue 的分工见文末跨库衔接.
- 受击侧职责(2026-12-21 分工裁定, 2026-12-22 补充): 对攻击方完成攻击判定并输出攻击力/伤害包之后的内容做受击结算; 包括部位肉质, 防御力, 属性耐性/吸收等受击减伤, 阶段耐久与总血, 受击硬直, 异常状态与积蓄值, 以及相应数据接口与结果回执. 格挡/防御体系(普通格挡, 精准防御, 自动格挡, 防御性能/防御强化等武器动作与防御判定)归 MotionValue; 弱点特效, 超会心等基于受击位置/肉质的技能判定与加成(技能在玩家身上)也归 MotionValue, 本库只提供肉质只读查询接口. 受击结算管线, 通道公式, 防御/耐性口径与承伤数据接口(open_issues 原 19-22 条)已于 2026-12-28 定稿, 见 [damage_resolution_pipeline.md](damage_resolution_pipeline.md).
- 拆分来源与复用原则(2026-12-21): 本库与 MotionValue 同由 [Dragon-Motion](https://github.com/Rotten-flower/Dragon-Motion) 的 HuntLib 拆分而来; 受击、部位与承伤相关设计优先复用 Dragon-Motion 既有接口与数据模型(Hitzone/HitzoneProvider, PartAnchorProvider, Impact, Combat, HitEvent/HitEventResult, PartBreakEventPre/Post, PartRuleProfile, Ailment/StatusProfile 等), 不重复造轮子; 可复用对照见 [open_issues.md](open_issues.md) 的「Dragon-Motion 复用对照」.

## 术语

- 部位: 宿主身上可被命中的一块区域, 有自己的按伤害类型索引的肉质, 耐久与破坏阶段.
- 碰撞箱: 一个 PartEntity 实例, 是命中判定的几何体. 一个部位可对应多个碰撞箱.
- 阶段: 部位的一段耐久, 带破坏行为, 部位按阶段顺序破坏.
- 部位标签: 挂在部位定义上的使用方标签, 用于操虫棍点灯等按部位区分的机制.
- 遗体: 怪物死亡后在原地生成的实体, 不保留任何部位数据.
- 状态: 挂在实体上的计时标签, 同一实体可同时存在多个. 状态类型由使用方通过注册 API 注册, 本库不预注册任何具体状态.
- 伤害包: 攻击方完成攻击判定后输出的各伤害通道原始数值, 伤害类型标签与攻击侧标志; 是本库受击结算的输入.
- 受击减伤: 伤害包到达受击方后, 按部位肉质, 防御力, 属性耐性/吸收等受击侧规则进行的减免; 其规则细则由使用方注册或使用本库机制, 待裁定项见 open_issues.md.

## 部位系统

### 定义与注册

- 代码注册, 按 EntityType 登记部位定义.
- 部位 id 的作用域为所属 EntityType: 每个 EntityType 内唯一, 不同 EntityType 可各自使用相同的部位 id.
- 部位限定规则 API (PartRule): 使用方按部位声明参与哪些受击侧机制; 规则支持条件限定(状态/属性异常等), 状态或数值修正不得绕过部位限定, 除非规则显式允许; 可复用部位标签. 例: 常态下只有头部可以积攒眩晕(气绝积蓄), 即使处于雷属性异常状态, 也只有头部可以触发眩晕.
- 宿主只限 LivingEntity.
- 每个部位定义包含: 部位 id, 按伤害类型索引的肉质, 阶段列表, 碰撞箱数量, 位置回调, 部位标签集合.
- 部位标签由使用方在注册部位定义时提供, 用于操虫棍点灯等按部位区分的机制; 命中与部位事件可读取命中部位的标签(2026-12-22 裁定).
- 部位实体覆写 isPickable 返回 true (PartEntity 继承 Entity, 默认返回 false), 失活时返回 false.

### 肉质

- 肉质按伤害类型索引: 每个部位对每种伤害类型各有 0..100 的肉质(2026-12-28 统一修订为含 0), 是该类型伤害的百分比倍率; 0 表示该通道对部位不造成伤害, 100 为全额. 具体通道由 DamageChannelRegistry 登记, 未配置的通道默认 100; BreakStage 可声明可选的 hitzoneOverrides 作为阶段肉质覆盖.
- 伤害类型以 Minecraft 原版 DamageType 的标签标识; 肉质表的键是 DamageType 标签(ResourceLocation), 可由使用方扩展. MotionValue 的默认伤害类型标签为 motion_value:slash (斩), motion_value:blunt (打), motion_value:projectile (弹).
- 命中时从 DamageSource 的 DamageType 所带标签识别本次伤害类型并取对应肉质; 未匹配已知标签或该类型未配置肉质时使用默认肉质 100.
- 单一物理通道且无其它修正时, 部位受到的伤害 = 原始伤害 x 本次伤害类型对应肉质 / 100. 完整的分通道公式(肉质 -> 防御/耐性 -> 修正器 -> 取整保底; 护盾另行判定)见 [damage_resolution_pipeline.md](damage_resolution_pipeline.md) 第四节.
- 本库不内置具体肉质数值; 部位的各类型肉质由使用方在部位定义中提供.
- 物理肉质与属性肉质暂不分开(2026-12-22 裁定): 二者同属按 DamageType 标签索引的部位受击数值表(8 种通道), 由同一套 API 承载; 结算时按通道类型调用不同算法(物理与属性各自的公式见 [damage_resolution_pipeline.md](damage_resolution_pipeline.md) 第四节).
- 旋律, 爆炸等伤害类型可标记为无视肉质, 通过 DamagePacket 的伤害类型标签与通道标志表达(见受击机制细则).
- 部位受击数值表统一 API (HitzoneApi): 每部位 8 种按部位索引的百分比数值(物理肉质: 斩/打/弹; 属性吸收: 火/水/雷/冰/龙; 通道可扩展); 提供基础值只读查询与客户端读取; 物理肉质与属性肉质暂不分开, 同一 API 按通道类型调用不同算法; 不含伤口与软化等动态修正.

### 命中结算

1. 伤害落在某个碰撞箱上, 由该碰撞箱所属部位结算.
2. 同一次伤害对同一部位只结算一次. 同一次伤害指同一 tick 内同一个 DamageSource 实例.
3. 实际伤害 = 原始伤害 x 本次伤害类型对应的肉质 / 100.
4. 实际伤害从当前阶段的耐久里扣.
5. 宿主总血扣实际伤害, 走原版伤害流程. 部位破坏瞬间事件被取消也照扣, 且只扣一次.
6. 当前阶段耐久归零时触发部位破坏瞬间事件, 可取消.
7. 未取消: 进入下一阶段, 耐久重置为该阶段满值, 触发部位破坏后事件, 不可取消.
8. 阶段耗尽为完全破坏. 完全破坏后命中照扣总血, 不再有阶段事件.
9. 瞬间事件被取消时 lib 不改耐久, 由使用方在事件里自行设置. 部位不推进阶段.
10. 非 MotionValue 来源的范围伤害(如原版爆炸等经 getEntities 扫到宿主本体与部位的情形)由本库受击入口统一按距离优先判定部位(选取距伤害来源最近的部位), 并保证同一次范围伤害对同一宿主只结算一次, 避免宿主本体与部位重复结算(2026-12-22 裁定).

### 破坏行为

- 每个阶段带一个破坏行为, 取值 BREAK 或 SEVER.
- BREAK: 部位破坏, 碰撞箱保留, 后续命中照扣总血.
- SEVER: 部位失活, isPickable 置 false, 近战与投射物都不再命中. 碰撞箱不从 getParts() 里移除, 原因见 forge_multipart.md.
- SEVER 阶段可在定义里指定残肢实体类型, lib 负责生成残肢. 残肢在被破坏部位的原位置原地生成(例如被斩击破坏的尾部在尾部原位置生成). 未指定残肢实体类型时由使用方在事件里自行处理; 残肢的动量, 朝向与继承规则见 open_issues.md 第7条.
- 部位破坏条件与破坏规则 API (PartBreakRule / PartBreakApi): 每阶段可累积破坏的伤害类型标签/攻击类型标签, 破坏积蓄通道或倍率, 破坏免疫, 解锁条件, 阶段耐久与实际伤害及独立破坏积蓄的结算关系; PartBreakApi 提供破坏进度只读查询.
- 部位破坏报酬以掉落物形式生成(2026-12-22 裁定): PartBreakRewardRegistry 按实体类型/部位/阶段登记掉落物或战利品表, 生成位置偏移与生成方式为掉落物.

### 多碰撞箱

- 一个部位可挂多个碰撞箱, 实现为多个 PartEntity 实例共享同一部位 id. 耐久, 阶段, 破坏状态按部位共享, 碰撞箱只承担几何.
- 碰撞箱数量在注册时定死, 运行期只能改位置与尺寸. 原因见 forge_multipart.md.
- 本 tick 不用的碰撞箱把尺寸缩为 0 并置 isPickable 为 false.
- 事件里带命中的碰撞箱索引.

### 部位运行期状态控制

- 部位运行期状态控制 API (PartStateApi): 部位/碰撞箱运行期启用隐藏(非 SEVER 的临时不可命中), 可破坏性开关, 阶段推进/回退/修复耐久, 从 SEVER 恢复; 不新建 PartEntity, 只改状态并同步客户端.

### 位置回调

- 部位位置由定义上的位置回调提供. 每 tick 客户端与服务端各调用一次, lib 把结果写回 PartEntity 的位置与尺寸.
- lib 不读取动画数据. 跟随骨骼或动画的部位由使用方在回调里用同一套参数自行计算. 服务端不跑动画, 计算须能在两端复现.
- 失活部位不再刷新位置.

### 同步与持久化

- 部位阶段, 耐久, 破坏状态同步到客户端.
- 数据写入宿主 PersistentData, 随存档保存.

### 事件

- 部位事件只在服务端触发.
- 破坏瞬间事件可取消, 带剩余耐久 setter.
- 破坏后事件不可取消.

### 死亡与遗体

- 怪物死亡时, lib 清除该怪物的全部部位数据(阶段, 耐久, 破坏状态等, 包括已写入宿主 PersistentData 的部位数据), 然后在死亡位置原地生成一个遗体.
- 遗体不保留任何部位数据, 不参与部位命中与结算.
- 玩家右键怪物遗体可抽取战利品, 右键抽取次数受玩家技能影响(2026-12-22 裁定). 遗体实体类型的指定方式与状态数据清理见 open_issues.md 第9条.
- 剥取 API (CarveApi): 玩家右键怪物遗体抽取战利品; 提供剥取入口, 剥取次数查询与受玩家技能影响的修正扩展点, 产出为掉落物; 具体技能逻辑由使用方/MotionValue 提供.

## 状态系统

### 规则

- 一个实体可同时处于多个状态.
- 状态由 API 添加与移除, lib 不提供条件系统.
- 状态类型由使用方通过注册 API 注册; 本库不预注册任何具体状态, 也不内置具体状态的效果.
- 状态注册定义包含默认时长(defaultDurationTicks, -1 为永久). 添加状态时可显式给出 durationTicks 覆盖默认时长; 未显式给出时使用注册的默认时长. 时长由 lib 计时, 倒计时归零自动移除.
- 对已存在的状态再次添加: 刷新时长, 不重发进入事件.
- 状态仅注册(2026-12-22 裁定): 状态注册只登记状态 id 与默认时长等基础定义, 不承载激活/退出/tick 回调或其他使用方逻辑; 状态的激活(加入)与退出(移除)由具体事件或 API 调用触发, 或由持续时长归零自动执行; 状态效果由使用方在状态事件中实现.

### 事件

- 状态事件只在服务端触发.
- 状态 tick 事件: 每个活跃状态每 tick 触发一次.
- 状态切换拆成进入事件与退出事件: 进入可取消, 退出不可取消.
- 进入事件被取消时状态不加入, 不参与 tick, 添加接口返回 false.
- 进入事件允许修改本次状态的时长; 修改后的时长作为该状态的初始时长参与计时与同步.
- 取消用于拦截: 例如怪物处于特殊阶段时, 取消进入事件让眩晕, 闪光等状态加不上.
- 退出事件在时长归零或 API 移除时触发, 事件携带退出原因, 供使用方触发特殊事件; 原因至少区分时长归零与 API 移除.

### 同步与持久化

- 活跃状态集合与剩余时长同步到客户端.
- 数据写入宿主 PersistentData, 随存档保存.

### 状态类型注册与扩展 API

- 本库只提供状态系统的注册与管理 API, 不预注册任何具体状态.
- 使用方通过状态注册 API 登记状态 id 与定义(至少包含默认时长), 注册仅登记 id 与默认时长等基础定义, 不承载激活/退出回调; 通过 EntityStateApi 对任意 LivingEntity(玩家与怪物)添加, 移除与查询状态. 状态的激活与退出由具体事件或持续时长执行(2026-12-22 裁定).
- 具体状态(例如异常状态与特殊硬直)的定义, 触发条件, 时长, 数值与效果由使用方提供; 本库只通过状态注册与状态事件暴露扩展点.
- 库负责状态计时, 进入/退出/tick 事件, 取消进入, 同步到客户端与写入宿主 PersistentData.

### 实现口径（2026-12-29 第 6 步落地）

- **范围与定义**：只实现通用状态注册/账本/计时/事件/同步/持久化，不预注册具体状态、不内置效果、不提供通用光环 API；`EntityStateDefinition` 仅含 `defaultDurationTicks`。
- **时长校验**：只接受 `-1`（永久）或非负整数；小于 `-1` 抛 `IllegalArgumentException`；`0` 与 `1` 都在当前服务端 tick 末到期；`N>=1` 生效 N 个服务端 tick。
- **API**：`EntityStateApi.add/remove/clear/has/getRemainingTicks/getActiveStates`。`getRemainingTicks` 返回 `OptionalInt`（不存在为空，永久 -1）；`getActiveStates` 返回按首次加入顺序的不可变 Map；`clear` 返回移除数量并按顺序逐个发布 `REMOVED_BY_API` 退出事件，监听者期间新加入的状态保留。客户端只读，写操作抛 `IllegalStateException`。
- **事件补充**：不提供独立刷新事件；重复添加只刷新时长且保持首次加入顺序。进入事件取消时不进入账本、不参与 tick、不持久化、不同步；事件改写后的时长作为初始时长。退出原因枚举只有 `DURATION_EXPIRED` 与 `REMOVED_BY_API`；死亡、销毁、离开世界、停服、读档过滤等内部清理静默，不发布退出事件。
- **tick 与重入**：`EntityStateRuntime` 在 `ServerTickEvent` END 统一推进（非 LivingEntity.tick mixin）。每轮从稳定快照开始，先发布 `EntityStateTickEvent`（携带扣减前剩余值），事件返回后仅当条目版本未变才扣减或到期。监听者本轮移除的状态不再重复处理到期；本轮刷新的状态本轮不扣减；本轮新增的状态下一 tick 才接收 tick 事件；目标与状态均按首次加入顺序处理。
- **持久化**：写入宿主 `PersistentData` 的 `somatics_core:entity_states`（version 1 + 有序 states 列表），加入/刷新/移除/清空/倒计时变化/到期时更新；`LivingEntityStateMixin` 在 `readAdditionalSaveData` TAIL 恢复。未注册 id、重复项、非法时长与损坏数据静默丢弃并重写干净条目。剩余时长在未 tick 时冻结；离开世界只清内存、保留持久化；重载/重登/跨维度恢复且不发进入事件；死亡静默清空并移除持久化记录，玩家重生不继承；停服清空内存。
- **同步**：仍复用唯一 `SimpleChannel`（协议版本 2），新增实体状态完整快照消息（id 1，有序 id→remainingTicks，最多 4096 条）。变更时立即向追踪者/自身发送快照，追踪开始、玩家登录/重生时补发；客户端每 client tick 本地倒计时，永久不变，归零或不存在时移除；服务端为权威，下一次快照覆盖本地估值。主创补充：进入、退出/到期、清空等状态集合发生变化的 tick，在服务端 tick END 合并额外补发一次最终完整快照兜底；刷新由立即快照覆盖。
- **与其他子系统的关系**：状态使用独立账本与同步通道，不自动绑定护盾、修正器、伤害管线、异常积蓄。状态可广泛影响肉质、出招、派生、护盾等，但具体效果与光环范围由 MotionValue/使用方在状态事件或自身逻辑中调用相应 API/监听并查询 `EntityStateApi` 实现；本库不会在状态退出时自动清理同名来源的护盾或修正器。
- 详细实现说明与验证记录见 [entity_state_system.md](entity_state_system.md)。

## 玩家状态值

- 玩家状态值是一类可注册的数值型状态, 例如耐力, 翔虫等; 本库不内置任何具体状态值, 具体状态值由使用方注册.
- 玩家状态值仅指玩家自身的数值型状态, 不包含弹药, 气刃, 属性瓶, 旋律等武器招式资源; 后者归 MotionValue 的武器招式资源 API.
- 每个状态值有唯一 id; 同一玩家的各状态值独立保存当前值. 玩家状态值以整数注册与存储(2026-12-22 裁定). 初始值, 上限与消耗/恢复规则由使用方的注册定义或 API 调用决定(注册字段见 open_issues.md 第14条).
- 本库提供玩家状态值的注册, 查询, 设置, 增加, 消耗与上限管理 API, 以及变更事件; 玩家状态值作用于玩家.
- 本库支持临时上限修正(正向与负向均可, 以适配部分效果提高上限、部分异常降低上限), 并提供固定值与百分比修正器接口, 由本库统一结算(2026-12-22 裁定).
- 玩家状态值的具体实时改变(消耗, 恢复等)仍由 MotionValue 封装, 由使用端在实际改变时填入数值并调用本库 API; 本库不内置具体恢复/消耗公式.
- 玩家状态值与活跃状态一样同步到客户端, 并写入玩家 PersistentData 随存档保存.
- 本库不提供具体状态值的触发条件与效果.

## 受击机制细则(2026-12-22 裁定通过)

### 受击入口与伤害包
- 受击结算入口与伤害包数据 API: DamageResolver(服务端统一入口), DamagePacket(来源, 各通道原始数值与伤害类型标签, 伤害通道标志(含无视肉质/无视防御/固定等), 冲击源参数, 积蓄贡献, 命中上下文), HitContext, 只读 preview; 统一攻击方伤害包, 原版 DamageSource/部位 hurt, 范围伤害与直接伤害的入口及去重键. 伤害类型标签由使用方扩展, 旋律与爆炸等伤害类型可标记为无视肉质.
- 直接伤害与硬直/积蓄施加: 直接伤害不设单独的 API(2026-12-22 裁定); 环境伤害, 异常持续伤害, 旋律, 爆炸等直接伤害一律通过受击入口按伤害类型判定, 旋律与爆炸等伤害类型可以无视肉质. 非伤害的直接硬直/冲击与积蓄施加仍提供入口(DamageResolver.applyImpact, DamageResolver.applyAccumulation), 返回回执, 服务端权威并带来源标识.

### 异常状态与积蓄值
- 受击侧维护积蓄槽: 当前值, 阈值, 抗性层数, 到期时间; 未触发时按规则自然衰减; 达到阈值触发异常状态(具体状态由使用方注册), 触发后阈值提高或抗性层数递增.
- 攻击侧(伤害包/命中)只提供异常, 气绝(眩晕), 减气, 骑乘, 部位破坏的积蓄贡献值; 受击侧负责累积, 衰减, 阈值判定, 抗性增长与触发.
- 同一次命中先结算独立效果, 再依次尝试晕/麻/眠; 受阻异种控制时保留已有积累.
- 具体异常状态效果与部位限定规则由使用方注册(部位限定规则见部位系统的定义与注册).

### 通用受击计数器与战斗阶段
- 通用受击计数器与阈值 API (CombatCounterRegistry / CombatCounterApi): 非异常状态的通用受击计数(实体或部位作用域, 初始/上限, 积累来源规则, 衰减, 阈值表及阈值动作: 触发状态/抛事件/重置/递增抗性), 查询/增加/设置/重置与事件, 同步与持久化; 异常积蓄作为预设或共用数据结构.
- 怪物战斗阶段查询与修正 API (CombatPhaseApi / EnrageApi): 阶段 id 与进入/退出条件(计数器阈值, 总血阈值, 状态, 手动触发), 当前阶段查询与切换事件, 阶段修正表(伤害/耐性/异常阈值/硬直/速度由使用方注册; 不提供部位肉质动态修正), 对外只读查询.

### 弹刀
- 弹刀后的攻击方反震硬直、弹刀动作与斩味消耗属于攻击动作, 归 MotionValue; 本库不实现弹刀规则表或攻击侧硬直结果（2026-12-29 第 7 步 P7-2 裁定, 详见 MotionValue design.md）。本库保留 `DeflectionSpec` 输入、DEFLECTION 阶段、`DamageDeflectedEvent` 与回执 `deflected` 标志/`markDeflected()` 作为跨库接口; 心眼等攻击方修正留在 MotionValue.

### 受击硬直, 抗性与霸体/无敌帧
- 冲击5级(打断/后仰/坐倒/击倒/击飞)的攻击源参数由攻击方输出; 本库执行受击硬直条目、硬直位移与霸体/抗性结算, 详见 [stagger_system.md](stagger_system.md).
- 冲击类型由 `ImpactTypeRegistry` 可扩展注册: 内置物理与咆哮/风压/震击, 任意特殊硬直（包括气绝/睡眠/麻痹类硬直、自定义怪物硬直）由使用方注册类型并进入统一 STAGGER 账本; 气绝/睡眠/麻痹等持续状态效果与光环仍可由使用方注册到通用实体状态系统.
- 霸体等级比较(冲击等级不高于霸体等级时不被该冲击打断, 高于时正常生效); 硬直抗性按比例缩放时长与击退; 多硬直共存按类型优先级与冲击等级排序; 具体状态与数值由使用方注册.
- 受身/起身无敌帧由使用方基于通用实体状态与受击事件编排; 本库提供硬直查询/清除、事件与处理期改写接口, 不内置无敌帧时间轴（P7-8）.

### 受击事件与最终伤害回执
- 受击接收, 减伤计算前后可取消/可改写事件, 最终伤害, 部位命中与破坏, 弹刀等受击侧结果事件.
- 受击结果回执 (HitReceipt) 与受击侧事件集 API: HitReceipt 携带通道原始/最终伤害, 实际扣血, 是否被无效化, 命中部位/碰撞箱/部位标签, 阶段变化与破坏, 弹刀等受击侧结果, 硬直等级与状态, 异常/积蓄结果, 表现标志; 受击侧事件类族包含受击接收, 伤害计算前后, 硬直施加, 弹刀, 蓄积阈值, 异常触发, 总血阈值, 残肢生成, 并定义与回执的顺序. 格挡/防御等动作响应不属本库.
- 受击结果回执同时回传攻击方(最终伤害与受击结果); 受击侧客户端同步走本库 SimpleChannel.

### 肉质只读查询
- 提供按部位与 DamageType 标签查询受击方肉质的只读接口(由 HitzoneApi 提供); 客户端/服务端读取规则待 open_issues.md 第10条; 弱点特效与超会心等判定归 MotionValue.

### 受击侧数值修正器
- DefenseModifierApi / DamageTakenModifierApi: 对防御力, 实体级属性耐性, 异常阈值/抗性, 硬直抗性等非部位索引表类的受击侧数值提供固定值/百分比/乘区/覆盖修正; 含作用对象, 来源唯一标识, 优先级与顺序, 叠加/互斥/到期, 统一收集与只读查询生效值.

### 受击结算管线
- DamageResolutionPipeline(2026-12-28 定稿, 详见 [damage_resolution_pipeline.md](damage_resolution_pipeline.md)): 固定阶段顺序 RECEIVE -> DEDUPLICATE -> HITZONE -> DEFENSE -> ELEMENT_RESISTANCE -> DAMAGE_MODIFIER -> DEFLECTION -> SHIELD -> FINAL_DAMAGE -> DURABILITY_HEALTH -> STAGGER -> ACCUMULATION -> PART_BREAK -> RECEIPT; 每阶段可注册处理器与事件; 仅在 FINAL_DAMAGE 提交前可取消/改写, 提交后不可取消; 接收 MotionValue 的受击响应/动作判定结果; 格挡/防御等已归 MotionValue, 见切/GP/精确闪避/相杀等窗口边界以 S7-R 裁定为准. 原 SHIELD_ABSORB 阶段随护盾模型修订更名为 SHIELD（第 4 步已实现纯计算/回执/事件框架；第 5 步 2026-12-28 已完成运行期本体部位耐久/破坏事件/生命提交、原版 DamageSource/AbstractArrow 适配与护盾 AABB 路由；第 7 步 2026-12-29 已完成 STAGGER 阶段的可扩展冲击类型、霸体/抗性、多硬直优先级、运行期提交与同步；积蓄/部位破坏后处理留后续步骤）。性能口径：每 hit 通常至多 1 物理 + 1 属性通道，管线上下文预计算一次物理防御倍率与本次出现元素的耐性倍率（物理 3 通道共用、属性 5 通道共用），修正器链提供 0/1 匹配免分配快速路径并保留通用循环。
- 防御力/属性耐性: 本库独立属性作基础值(默认 0, 五种元素耐性范围 -100..100) + 修正器链; 物理伤害按 100/(100+D) 减免, 属性伤害按 clamp((100-R)/100,0,2) 减免; 固定/百分比总血通道跳过肉质、防御、耐性, 但仍受受伤修正. 最终按通道以 double 计算后四舍五入取整, 正伤害每通道至少 1 点, 除非该通道严格为 0. 护盾不参与本体逐通道数值内核.
- 承伤数据: 部位肉质/阶段覆盖归 BodyPartDefinition/BreakStage; 破坏规则归 PartBreakRule; 异常/气绝/减气/骑乘/胆怯等阈值与抗性归 CombatCounterRegistry（第 8 步）; 冲击类型、霸体、硬直抗性、多硬直优先级与执行归 STAGGER（第 7 步已落地）; 阶段修正归 CombatPhaseApi; 具体怪物数值与规则均由使用方注册. 回执字段、入口适配、与现有 PartState/PartBreakEvent 的提交顺序见定稿文档.

### 护盾/屏障（2026-12-28 主创裁定修订）
原“按优先级逐通道吸收伤害的护盾池”草案已废弃; 护盾分为两类, 一个怪物同一时刻最多只有一层护盾, 转状态或被打碎即移除:
- **免伤屏障（ShieldType.IMMUNITY）**: 匹配的整次受击直接无效——伤害, 冲击硬直, 异常/积蓄, 本体部位耐久与本体血量全部不生效; 无耐久, 不会被命中消耗, 由持续时间或所属状态退出移除. 2026-12-28 裁定 (B1): 炎王龙火缠、麒麟雷缠是怪物状态产生的护盾, 实际 ShieldFilter 为 `ALL`——完全免疫箭矢、弹药与近战攻击, 包括属性伤害也完全无效; 免伤屏障语义上等价于全伤害肉质 0、属性吸收 0, 没有肉质表与耐久. 钢龙黑风只拦箭矢（包括弩的弹药）, 用 IMMUNITY + ShieldFilter(attackForms = PROJECTILE, attackTraits 按 MotionValue 注册的共用箭矢/弩弹特性筛选; 本库不硬编码特性 id) 表达. 原“直接弹开箭矢的护盾”并入此类: 命中投射物时由 ImmunityShieldSpec.projectileDisposition 给出 KILL(直接移除) 或 DROP(坠落), 表现均为未击中, 且弹射物之后不再命中任何实体; 本库只做判定、给出处置决定并发布 `ShieldRicochetEvent`, 第 5 步已落地原版 `AbstractArrow` 家族的执行器（KILL 直接丢弃；DROP 生成可拾取掉落物后丢弃）与移动前耐久护盾 AABB 扫掠；MotionValue 投射物仍由 MotionValue 依据回执执行.
- **耐久护盾部位（ShieldType.DURABILITY）**: 怪物在指定状态下额外生成的受击部位, 拥有自己的碰撞箱（boxCount + ShieldPositioner 世界空间 AABB）、自己的肉质/属性吸收表（hitzones, 键为伤害类型标签, 0..100, 缺省 100, 旧 5 参构造保留）与耐久池（maxDurability / remainingDurability, double）. 裁定 A1(B): 护盾受击按标准数值流程计算——护盾肉质 → 宿主防御/耐性 → 宿主受伤修正 → 每通道最终整数取整 → 各通道整数之和即护盾受击值（ShieldResolver.calculateDurabilityDamage; FIXED/PERCENT_MAX_HEALTH 跳过护盾肉质/防御/耐性但参与受伤修正）; 以该整数和扣护盾耐久. 裁定 A2(A): 命中该部位只扣护盾耐久, 不扣本体血量, 不扣本体部位耐久, 不向本体传导冲击硬直或异常积蓄; 耐久归零即被打碎并移除, 过量伤害不转嫁. 波衣龙液纱属此类. 贯通弹/贯通箭矢是攻击侧投射物的几何穿透: 沿弹道可先后/同时命中液纱碰撞箱（1–2 次命中, 每次按护盾肉质扣液纱耐久）并穿透到下方本体碰撞箱另行结算; 不是护盾侧的“特性穿透/无视护盾”规则, 也不再把护盾视为吸收本击伤害的池.
- **黑风近战范围龙风压**: 钢龙黑风在近战攻击范围内向玩家施加龙风压使其无法攻击, 属于状态/光环效果与怪物招式行为（由通用实体状态系统承载状态存储/计时, MotionValue/使用方在状态事件中实现范围与效果）, 不归护盾判定 API; 护盾 API 只负责“箭矢被拦下且不再命中任何实体”.
- **实现（第 3–5 步，2026-12-28）**: `top.matcha.somatics.api.shield` 提供 ShieldType, ShieldFilter（channels/kinds/elements/damageTypeTags/attackForms/attackTraits）, ProjectileDisposition, ShieldPositioner, ShieldSpec（ImmunityShieldSpec / DurabilityShieldSpec 封闭接口; DurabilityShieldSpec 增加 hitzones 与旧 5 参重载）, ShieldState（ImmunityShieldState / DurabilityShieldState）, ImmunityResolution, DurabilityHitResult, ShieldResolver（纯 Java 免伤判定、calculateDurabilityDamage 护盾肉质计算、耐久扣除）, DamageShieldApi, 以及五个通知型不可取消服务端事件 `ShieldCreatedEvent`（addShield 成功后）/ `ShieldHitEvent`（扣耐久后）/ `ShieldBrokenEvent`（打碎后）/ `ShieldExpiredEvent`（时长到期移除后）/ `ShieldRicochetEvent`（免伤屏障拦截投射物, 原拟 ShieldProjectileDeflectedEvent 改名）. `top.matcha.somatics.common.shield` 提供单层 ShieldStore（tick() 返回到期记录）与 ShieldRuntime（按标准自动订阅: 服务端 tick END 到期并发布 ShieldExpiredEvent, 离开世界/停服清理, 已接入 SomaticsCore）. `DamagePacket` 新增 attackForm(AttackForm) 与 attackTraits(ResourceLocation 集合), 旧构造保留并缺省 UNSPECIFIED/空集. 全通道带 IGNORE_SHIELD 的命中透传护盾; 显式耐久护盾目标全通道带该标志时不结算到护盾（回执 INVALIDATED + shield_bypassed）; 免伤屏障按整击匹配（任一通道满足通道级条件即整击无效）. 第 4 步管线 `DamageResolutionPipeline` 已接入 SHIELD 阶段、护盾回执字段、护盾事件与显式入口 `DamageResolver.resolveShieldHit/previewShieldHit`（纯 Java: DamagePipelineRequest.shieldHit；第 5 步起运行期先提交耐久再发布护盾事件，并由 `VanillaDamageAdapter`/`VanillaProjectileAdapter`/`AbstractArrowMixin`/`LivingEntityPartsMixin` 接入原版来源映射、AOE 最近部位、护盾碰撞箱路由与箭矢 KILL/DROP，死亡时静默清空护盾；详见 damage_resolution_pipeline.md 4.7）.
  护盾账本当前仍为内存态; 网络同步与持久化留原第 9 步（现第 4 项），实体级碰撞命中路由、投射物 KILL/DROP 实际执行与本体部位/生命提交已在第 5 步完成.

### 捕获判定与捕获值
- CaptureApi: 捕获条件注册(总血比例阈值, 允许的控制状态/陷阱标签, 所需麻醉积蓄), 麻醉积蓄, isCapturable/getCaptureProgress, tryCapture/失败/解除, 捕获事件与回执; 奖励由使用方处理.

## API 草案

**类名与签名均为提案, 未定稿.**

> 注(2026-12-28): 受击结算相关的数据模型、枚举与入口签名已在 [damage_resolution_pipeline.md](damage_resolution_pipeline.md) 第二、三、五节定稿; 下方旧草案与定稿冲突处(如 ResolutionStage 枚举, DamageFlag, DamagePacket/HitReceipt, 修正器签名)以后者为准.

```java
BodyPartRegistry.register(EntityType<? extends LivingEntity> type, BodyPartDefinition... parts);

record BodyPartDefinition(ResourceLocation id, Map<ResourceLocation, Integer> hitzones, List<BreakStage> stages, int boxCount, PartPositioner positioner, Set<ResourceLocation> tags) {} // tags: 使用方部位标签

record BreakStage(float durability, BreakBehavior behavior, @Nullable EntityType<?> severedEntity) {}

enum BreakBehavior { BREAK, SEVER }

@FunctionalInterface
interface PartPositioner {
    AABB[] resolve(LivingEntity host, BodyPartEntity part, float partialTick);
}

record EntityStateDefinition(int defaultDurationTicks) {} // 提案: 状态注册定义, 至少包含默认时长(-1 为永久); 状态仅注册, 不承载回调

EntityStateRegistry.register(ResourceLocation id, EntityStateDefinition definition); // 使用方登记状态 id 与定义

EntityStateApi.add(LivingEntity entity, ResourceLocation state); // 使用注册的默认时长, 返回 boolean
EntityStateApi.add(LivingEntity entity, ResourceLocation state, int durationTicks); // 显式时长覆盖默认时长, 返回 boolean
EntityStateApi.remove(LivingEntity entity, ResourceLocation state);
EntityStateApi.has(LivingEntity entity, ResourceLocation state);
EntityStateApi.getRemainingTicks(LivingEntity entity, ResourceLocation state);

PlayerStateValueRegistry.register(ResourceLocation id, PlayerStateValueDefinition definition); // 使用方登记状态值(整数), 本库不预注册
PlayerStateValueApi.get(Player player, ResourceLocation id); // int
PlayerStateValueApi.set(Player player, ResourceLocation id, int value);
PlayerStateValueApi.add(Player player, ResourceLocation id, int delta);
PlayerStateValueApi.consume(Player player, ResourceLocation id, int amount); // 消耗, 返回是否成功
PlayerStateValueApi.getMax(Player player, ResourceLocation id); // 生效上限(含临时上限修正), int

// 玩家状态值修正器: 固定值与百分比, 可作用于当前值或上限并支持临时修正; 由本库统一结算
// 具体实时改变由 MotionValue 封装, 使用端填入实际数值后调用本库 API
enum StateModifierTarget { CURRENT, MAX }
enum StateModifierOp { FIXED, PERCENT }
PlayerStateValueModifierApi.add(Player player, ResourceLocation id, ResourceLocation sourceId, StateModifierTarget target, StateModifierOp op, float value, int durationTicks);
PlayerStateValueModifierApi.remove(Player player, ResourceLocation id, ResourceLocation sourceId);
```

```java
PartBreakEvent implements ICancellableEvent {
    BodyPartEntity getPart();
    BreakStage getStage();
    float getRemainingDurability();
    void setRemainingDurability(float value);
    int getBoxIndex();
    DamageSource getDamageSource();
}

PartBrokenEvent ...

EntityStateTickEvent {
	LivingEntity getEntity();
	ResourceLocation getState();
	int getRemainingTicks();
}

EntityStateEnteredEvent implements ICancellableEvent {
	LivingEntity getEntity();
	ResourceLocation getState();
	int getDurationTicks();
	void setDurationTicks(int durationTicks); // 进入事件允许修改本次状态的时长
}

EntityStateExitedEvent {
	LivingEntity getEntity();
	ResourceLocation getState();
	StateExitReason getReason();
}

enum StateExitReason { DURATION_EXPIRED, REMOVED_BY_API } // 提案: 退出原因至少区分时长归零与 API 移除, 可扩展
```

#### 部位相关

```java
// 部位限定规则: 使用方按部位声明参与哪些受击侧机制
record PartRule(ResourceLocation ruleId, ResourceLocation partId, ResourceLocation mechanismId,
                Predicate<PartRuleContext> condition, boolean allowBypass) {}
PartRuleRegistry.register(EntityType<? extends LivingEntity> type, PartRule... rules);

// 部位受击数值表(肉质 + 属性吸收 8 通道): 只读查询
record HitzoneProfile(Map<ResourceLocation, Integer> channels) {}
HitzoneApi.getProfile(LivingEntity entity, ResourceLocation partId); // -> HitzoneProfile
HitzoneApi.getBase(LivingEntity entity, ResourceLocation partId, ResourceLocation channel); // -> int(百分比)

// 部位破坏条件与规则
record PartBreakRule(Set<ResourceLocation> allowedDamageTags, Set<ResourceLocation> allowedAttackTags,
                     float buildupMultiplier, boolean immune, Predicate<LivingEntity> unlockCondition) {}
PartBreakApi.registerRule(EntityType<? extends LivingEntity> type, ResourceLocation partId, int stageIndex, PartBreakRule rule);
PartBreakApi.getProgress(LivingEntity entity, ResourceLocation partId); // -> float

// 部位破坏报酬(掉落物形式)与运行期状态控制
PartBreakRewardRegistry.registerDrop(EntityType<? extends LivingEntity> type, ResourceLocation partId, int stageIndex,
                                     ItemStack drop, Vec3 offset); // 生成位置偏移, 以掉落物实体生成
PartBreakRewardRegistry.registerLootTable(EntityType<? extends LivingEntity> type, ResourceLocation partId, int stageIndex,
                                          ResourceLocation lootTableId, Vec3 offset);
PartStateApi.setEnabled(LivingEntity entity, ResourceLocation partId, boolean enabled);
PartStateApi.setPickable(LivingEntity entity, ResourceLocation partId, boolean pickable);
PartStateApi.setBreakable(LivingEntity entity, ResourceLocation partId, boolean breakable);
PartStateApi.advanceStage(LivingEntity entity, ResourceLocation partId);
PartStateApi.resetStage(LivingEntity entity, ResourceLocation partId);
PartStateApi.repairDurability(LivingEntity entity, ResourceLocation partId, float amount);
PartStateApi.restore(LivingEntity entity, ResourceLocation partId);

// 遗体剥取: 右键怪物遗体抽取战利品, 剥取次数受玩家技能修正
@FunctionalInterface
interface CarveCountModifier { int apply(Player player, Entity corpse, int baseCount); }
CarveApi.getCarveCount(Player player, Entity corpse); // -> int(已含玩家技能修正)
CarveApi.carve(Player player, Entity corpse); // -> List<ItemStack>; 每次右键抽取一次
CarveApi.registerCarveCountModifier(ResourceLocation sourceId, CarveCountModifier modifier);
```

#### 受击入口与伤害包

```java
enum DamageFlag { IGNORE_HITZONE, IGNORE_DEFENSE, FIXED, PERCENT_MAX_HEALTH }
enum ImpactLevel { INTERRUPT, STAGGER, SIT_DOWN, KNOCKDOWN, LAUNCH } // 冲击5级
record DamageChannelEntry(ResourceLocation channelId, float rawDamage, ResourceLocation damageTypeTag,
                          @Nullable ResourceLocation elementId, Set<DamageFlag> flags) {}
record ImpactSpec(ImpactLevel level, int staggerTicks, Vec3 knockback) {}
record HitContext(Vec3 hitPosition, @Nullable Vec3 sourcePosition, float distance, float angle) {}
record DamagePacket(Entity source, @Nullable Entity attacker, List<DamageChannelEntry> channels,
                    @Nullable ImpactSpec impact, Map<ResourceLocation, Float> accumulation,
                    @Nullable HitContext hitContext) {}

// 统一受击入口; 直接伤害(旋律, 爆炸等)不设单独 API, 以伤害类型标签与 DamageFlag 表达
DamageResolver.resolve(ServerLevel level, DamagePacket packet, LivingEntity target, BodyPartEntity hitPart, int boxIndex); // -> HitReceipt
DamageResolver.preview(ServerLevel level, DamagePacket packet, LivingEntity target, BodyPartEntity hitPart, int boxIndex); // -> HitReceipt(只读)
DamageResolver.applyImpact(LivingEntity target, ImpactSpec impact, ResourceLocation sourceId); // -> HitReceipt
DamageResolver.applyAccumulation(LivingEntity target, ResourceLocation accumulationType, float amount, ResourceLocation sourceId); // -> HitReceipt

record HitReceipt(float finalDamage, float totalHealthDamage, boolean invalidated, @Nullable ResourceLocation partId,
                  int boxIndex, Set<ResourceLocation> partTags, int stageBefore, int stageAfter, boolean broken,
                  boolean deflected, @Nullable ImpactLevel staggerLevel, Map<ResourceLocation, Float> accumulations,
                  Set<ResourceLocation> triggeredStates, Set<ResourceLocation> flags) {}
```

#### 修正器, 计数器, 战斗阶段, 管线与护盾

```java
// 受击侧数值修正器
enum ModifierOperation { FIXED, PERCENT, MULTIPLY, OVERRIDE }
DefenseModifierApi.add(ResourceLocation sourceId, LivingEntity target, ResourceLocation statKey, ModifierOperation op, float value, int durationTicks);
DefenseModifierApi.remove(ResourceLocation sourceId, LivingEntity target, ResourceLocation statKey);
DamageTakenModifierApi.getEffective(LivingEntity target, ResourceLocation key); // -> float

// 通用受击计数器与阈值
record CombatCounterDefinition(ResourceLocation id, int initialValue, int maxValue, float decayPerTick, List<ThresholdRule> thresholds) {}
record ThresholdRule(float value, @Nullable ResourceLocation triggerState, @Nullable ResourceLocation eventId, boolean resetOnTrigger, float resistanceStep) {}
CombatCounterRegistry.register(ResourceLocation id, CombatCounterDefinition definition);
CombatCounterApi.get(LivingEntity entity, ResourceLocation counterId); // -> float
CombatCounterApi.add(LivingEntity entity, ResourceLocation counterId, float amount);
CombatCounterApi.set(LivingEntity entity, ResourceLocation counterId, float value);
CombatCounterApi.reset(LivingEntity entity, ResourceLocation counterId);

// 怪物战斗阶段(狂暴/疲劳/濒死等)
record CombatPhaseDefinition(ResourceLocation id, Predicate<LivingEntity> enterCondition, Predicate<LivingEntity> exitCondition,
                             List<ResourceLocation> modifierKeys) {}
CombatPhaseApi.register(EntityType<? extends LivingEntity> type, CombatPhaseDefinition definition);
CombatPhaseApi.getPhase(LivingEntity entity); // -> ResourceLocation
CombatPhaseApi.isInPhase(LivingEntity entity, ResourceLocation phaseId); // -> boolean
EnrageApi.enter(LivingEntity entity); // 进入/退出阶段(提案别名)
EnrageApi.exit(LivingEntity entity);

// 受击结算管线（2026-12-28 第 4 步已实现, 名称定稿）
enum ResolutionStage { RECEIVE, DEDUPLICATE, HITZONE, DEFENSE, ELEMENT_RESISTANCE, DAMAGE_MODIFIER, DEFLECTION, SHIELD, FINAL_DAMAGE, DURABILITY_HEALTH, STAGGER, ACCUMULATION, PART_BREAK, RECEIPT }
interface ResolutionHandler { void handle(ResolutionContext context); }
DamageResolutionPipeline.registerHandler(ResolutionStage stage, int priority, ResolutionHandler handler); // 仅 DAMAGE_MODIFIER/DEFLECTION/SHIELD/STAGGER/ACCUMULATION/PART_BREAK 接受外部处理器
DamageResolver.resolve(ServerLevel level, DamagePacket packet, LivingEntity target, @Nullable BodyPartEntity hitPart, int boxIndex); // -> HitReceipt
DamageResolver.preview(...); // 预测回执, 无副作用
DamageResolver.resolveShieldHit(ServerLevel level, DamagePacket packet, LivingEntity target, ResourceLocation shieldSourceId, int boxIndex); // -> HitReceipt, 耐久护盾命中
DamageResolver.previewShieldHit(...); // 耐久护盾预测
// 纯 Java: DamageResolver.resolve(DamagePipelineRequest) / preview(...) / resolve(request, gameTime, DamageDedupeTable, DamageEventPublisher)
// 管线事件（定名）: DamageReceiveEvent, DamageCalculatingEvent, DamageCalculatedEvent, DamageDeflectedEvent, DamageStaggerEvent, DamageResolvedEvent; 骨架: AccumulationThresholdEvent, AilmentTriggeredEvent, HealthThresholdEvent, PartBreakRewardEvent
// 护盾事件（定名）: ShieldCreatedEvent, ShieldHitEvent, ShieldBrokenEvent, ShieldExpiredEvent, ShieldRicochetEvent

// 护盾/屏障（2026-12-28 定稿，详细签名见 api.shield）
enum ShieldType { IMMUNITY, DURABILITY } // 免伤屏障 / 耐久护盾部位; 一个目标最多一层
enum ProjectileDisposition { KILL, DROP } // 免伤屏障拦下投射物后的处置
record ShieldFilter(Set<ResourceLocation> channels, Set<DamageChannelKind> kinds, Set<ResourceLocation> elements,
                    Set<ResourceLocation> damageTypeTags, Set<AttackForm> attackForms, Set<ResourceLocation> attackTraits) {}
sealed interface ShieldSpec permits ImmunityShieldSpec, DurabilityShieldSpec {}
record ImmunityShieldSpec(ResourceLocation sourceId, ShieldFilter filter, int durationTicks, ProjectileDisposition projectileDisposition) implements ShieldSpec {}
record DurabilityShieldSpec(ResourceLocation sourceId, int durationTicks, double maxDurability, int boxCount, ShieldPositioner positioner, Map<ResourceLocation, Integer> hitzones) implements ShieldSpec {} // 旧 5 参构造保留, 缺省空表=全100
DamageShieldApi.addShield(LivingEntity target, ShieldSpec spec); // 已有护盾抛 IllegalStateException
DamageShieldApi.removeShield(LivingEntity target, ResourceLocation sourceId); // -> boolean
DamageShieldApi.clearShield(LivingEntity target); // -> boolean
DamageShieldApi.getShield(LivingEntity target); // -> Optional<ShieldState>
DamageShieldApi.getShields(LivingEntity target); // -> List<ShieldState>（0 或 1 项）
DamageShieldApi.getRemaining(LivingEntity target, ResourceLocation sourceId); // -> OptionalDouble（仅耐久护盾）
DamageShieldApi.getHitboxes(LivingEntity target, float partialTick); // -> List<AABB>（仅耐久护盾）
DamageShieldApi.applyDurabilityDamage(LivingEntity target, double damage); // -> Optional<DurabilityHitResult>（仅扣护盾耐久, 归零即移除）
ShieldResolver.resolveImmunity(ImmunityShieldState state, DamagePacket packet); // -> ImmunityResolution
ShieldResolver.calculateDurabilityDamage(DamagePacket packet, DamageCalculationInput hostInput, DurabilityShieldSpec spec); // -> DamageCalculationResult（护盾肉质 + 宿主减伤, 标准取整）
ShieldResolver.applyDurabilityDamage(DurabilityShieldState state, double damage); // -> DurabilityHitResult
```

#### 捕获

```java
record CaptureRule(float healthRatioThreshold, Set<ResourceLocation> allowedStateTags, float requiredAnesthesia, ResourceLocation anesthesiaCounterId) {}
CaptureApi.registerRule(EntityType<? extends LivingEntity> type, CaptureRule rule);
CaptureApi.isCapturable(LivingEntity entity); // -> boolean
CaptureApi.getCaptureProgress(LivingEntity entity); // -> float
CaptureApi.tryCapture(LivingEntity entity, @Nullable Player source); // -> boolean
```


## 实现要点

- 部位: mixin 接管 isMultipartEntity 与 getParts, 按注册的类型返回对应的部位实体.
- 命中入口: 部位实体的 hurt.
- 结算去重表挂在宿主上, 宿主 tick 结束时清空.
- 实体状态计时: 服务端 ServerTickEvent END 统一推进; `LivingEntityStateMixin` 仅挂 `readAdditionalSaveData` TAIL 恢复持久化状态.
- 状态系统: 通用注册/计时/事件/同步/持久化已实现; 不预注册具体状态, 客户端本地倒计时并以服务端完整快照为权威.
- 玩家状态值: 通用注册, 数值存储, 查询与修改, 事件与同步实现; 不预注册具体状态值.
- 网络同步使用一个 SimpleChannel.
- 残肢由 lib 在其被破坏部位的原位置生成.
- 怪物死亡: 清除全部部位数据, 在死亡位置原地生成遗体, 遗体不保留任何部位数据.
- 伤害类型识别: 从 DamageSource 的 DamageType 标签读取伤害类型, 按类型索引部位肉质表.

## 跨库衔接

- 分工: MotionValue 为攻击方与动作库, 负责从输入到攻击判定完成并输出攻击力/伤害包的全部内容(招式数据, 攻击碰撞与命中检测, 伤害类型, 攻击侧伤害计算与攻击修正, 玩家侧动作状态与特殊判定, 武器格挡/防御体系, 弱点特效与超会心等攻击侧判定); 本库为受击方库, 负责伤害包送达受击方之后的全部受击结算: 部位注册, 部位碰撞箱, 按伤害类型索引的肉质, 防御力, 属性耐性/吸收等受击减伤, 阶段耐久与破坏, 总血扣减, 受击硬直, 残肢, 实体状态系统 API(具体状态由使用方注册), 异常状态与积蓄值, 以及玩家状态值的注册与管理 API(耐力, 翔虫等具体状态值由使用方注册). 定界标准: 攻击判定完成并输出攻击力/伤害包为界, 此前归 MotionValue, 此后归本库. 2026-12-22 分工裁定: 格挡/防御体系属武器动作, 归 MotionValue; 弱点特效, 超会心等受击位置/肉质判定属攻击侧技能判定, 也归 MotionValue.
- API 原则: 两库均只提供 API 与机制, 不注册具体内容; 具体武器, 招式, 怪物, 怪物攻击, 部位定义, 肉质数值, 状态定义与残肢实体等均由使用方注册.
- 依赖方向: MotionValue 单向依赖本库; 本库不依赖 MotionValue.
- 伤害交接: MotionValue 的一次命中对目标输出伤害包(各通道原始伤害与伤害类型标签及攻击侧标志), 由本库受击入口接收; 本库按 DamageType 标签识别伤害类型, 用对应肉质并叠加防御力, 属性耐性/吸收等受击减伤后得到实际伤害, 扣阶段耐久, 宿主总血扣实际伤害走原版伤害流程, 并把最终伤害与受击结果回执给 MotionValue; 攻击方不绕过部位直接扣宿主总血.
- 受击减伤: 肉质, 防御力, 属性耐性/吸收, 异常与积蓄值等均属本库; MotionValue 只输出攻击侧原始伤害与伤害通道标志, 不结算任何受击方减伤. 格挡/防御体系不属本库, 归 MotionValue. 肉质与承伤数据接口的结算口径见 [damage_resolution_pipeline.md](damage_resolution_pipeline.md).
- 格挡/防御与弱点技能(2026-12-22 分工裁定): 格挡/防御体系(普通格挡, 精准防御, 自动格挡, 防御性能/防御强化, 格挡耐力消耗, 削血, 格挡击退, 无法格挡攻击, 防御动作的判定窗口与响应规则)是武器动作, 归 MotionValue; 弱点特效, 超会心等技能判定依赖受击位置/肉质, 但技能在玩家身上, 属攻击侧界限判定, 也归 MotionValue. 本库只提供部位肉质只读查询接口供其读取.
- 事件顺序: MotionValue 命中检测 -> 输出伤害包 -> 本库受击接收, 去重与受击减伤结算 -> 本库扣耐久/总血并抛出受击侧事件 -> 结果回执 MotionValue 用于命中后事件与表现.
- 去重: MotionValue 以宿主为粒度, 同一段攻击对同一宿主只命中一个部位; 本库保留同一次伤害(同一 tick 同一个 DamageSource 实例)对同一部位只结算一次.
- 范围伤害: MotionValue 来源的范围伤害, 部位判定属于 MotionValue 的攻击过程逻辑; MotionValue 对同一宿主同一次 AOE 只选定一个部位, 并把选中的部位碰撞箱作为普通部位命中交给本库 hurt 结算. 非 MotionValue 来源的范围伤害(如原版爆炸等)由本库受击入口统一按距离优先判定部位并避免重复结算(2026-12-22 裁定, 见部位系统/命中结算).
- 玩家状态值: 耐力, 翔虫等玩家状态值以整数注册到本库的玩家状态值 API; MotionValue 的招式, 派生条件与闪避通过该 API 读取, 消耗或恢复; 本库提供固定值与百分比修正器(含临时上限修正)并统一结算, 具体实时改变由 MotionValue 封装, 使用端填入实际数值; 本库不内置具体状态值及其效果(2026-12-22 裁定). 弹药, 气刃, 属性瓶, 旋律等武器招式资源由 MotionValue 的武器招式资源 API 提供, 不注册为本库的玩家状态值.
- 网络与事件: 本库的部位, 状态与玩家状态值事件只在服务端触发, 数据由本库 SimpleChannel 同步并写入宿主或玩家 PersistentData; MotionValue 的命中与伤害结算在服务端进行, 客户端只做表现.
- 命中反馈显示(2026-12-28 裁定): 结算最终伤害后在发起伤害的玩家屏幕上显示伤害数值, 是否暴击与是否击中弱点归 MotionValue; 本库只通过 HitReceipt 提供最终伤害, 分通道结果, 命中部位与命中时有效肉质快照(ChannelReceipt.hitzonePercent), 不判定暴击/弱点, 不负责定向反馈发包与 HUD/浮动数字渲染. 详见 [damage_resolution_pipeline.md](damage_resolution_pipeline.md) 3.4 节.
